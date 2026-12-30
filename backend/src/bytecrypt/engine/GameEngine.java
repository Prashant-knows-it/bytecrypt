package bytecrypt.engine;

import bytecrypt.api.*;
import java.util.*;
import java.util.concurrent.*;

public class GameEngine {
    public static final double ARENA_W = StageDefinitions.ARENA_WIDTH;
    public static final double ARENA_H = StageDefinitions.ARENA_HEIGHT;
    private static final double WALL_MARGIN = 22.0;
    private static final double HERO_RADIUS = 18.0;

    private static final ExecutorService SANDBOX_EXEC = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "bytecrypt-brain-worker");
        t.setDaemon(true);
        return t;
    });

    private final StageDefinitions.StageConfig stage;
    private final HeroBrain brain;
    private final boolean unlockAll;
    private final Random rng;

    private int tick = 0;
    private int wave = 1;
    private int waveDelayTicks = 0;
    private String status = "RUNNING"; // RUNNING, VICTORY, DEFEAT, ERROR
    private String errorMessage = null;

    // Hero state
    private double heroX, heroY;
    private double heroVx, heroVy;
    private double heroHp, heroMaxHp;
    private double heroEnergy, heroMaxEnergy;
    private double heroShield = 0;
    private int heroShieldTicks = 0;
    private int heroLevel;
    private int heroXp;
    private int heroXpToNext;
    private double heroFacing = 0.0;
    private double heroAttackBonus = 0.0;
    private double heroSpeedBonus = 0.0;
    private int overclockTicks = 0;
    private int overdriveTicks = 0;
    private int invulnTicks = 0;
    private int hurtFlashTicks = 0;
    private final EnumMap<PotionType, Integer> potions = new EnumMap<>(PotionType.class);
    private final EnumMap<Ability, Integer> cooldowns = new EnumMap<>(Ability.class);

    // World entities
    private final List<StageDefinitions.WallRect> walls;
    private final List<EnemyState> enemies = new ArrayList<>();
    private final List<PickupState> pickups = new ArrayList<>();
    private final List<HazardState> hazards = new ArrayList<>();
    private final List<ProjectileState> projectiles = new ArrayList<>();
    private final List<SwitchState> switches = new ArrayList<>();

    // Per-tick transient outputs for rich visuals
    private final List<VisualEvent> tickEvents = new ArrayList<>();
    private final List<DebugShape> tickDebug = new ArrayList<>();
    private final List<String> tickLogs = new ArrayList<>();

    // Run telemetry
    private int kills = 0;
    private int totalDamageDealt = 0;
    private int totalDamageTaken = 0;
    private int potionsUsed = 0;
    private int abilitiesUsed = 0;
    private int xpEarned = 0;
    private int nextEntityId = 1;
    private boolean initialized = false;

    public GameEngine(int floor, int startLevel, int startXp, boolean unlockAll, HeroBrain brain) {
        this.stage = StageDefinitions.get(floor);
        this.brain = brain;
        this.unlockAll = unlockAll;
        this.rng = new Random(1337L + floor * 97L);
        this.walls = new ArrayList<>(stage.walls());

        this.heroLevel = Math.max(stage.unlockedUpToLevel(), Math.max(1, Math.min(20, startLevel)));
        this.heroXp = Math.max(0, startXp);
        this.heroXpToNext = xpRequiredFor(this.heroLevel);

        this.heroX = stage.heroStartX();
        this.heroY = stage.heroStartY();
        this.heroMaxHp = 120 + (heroLevel - 1) * 18;
        this.heroHp = this.heroMaxHp;
        this.heroMaxEnergy = 100 + (heroLevel - 1) * 10;
        this.heroEnergy = this.heroMaxEnergy;

        potions.put(PotionType.HEALTH, stage.startHealthPotions());
        potions.put(PotionType.ENERGY, stage.startEnergyPotions());
        potions.put(PotionType.OVERCLOCK, stage.startOverclockPotions());
        for (Ability a : Ability.values()) {
            cooldowns.put(a, 0);
        }

        // Load hazards
        for (StageDefinitions.HazardSpawn h : stage.hazards()) {
            HazardState hs = new HazardState();
            hs.id = "hz-" + (nextEntityId++);
            hs.type = h.type();
            hs.x = h.x();
            hs.y = h.y();
            hs.endX = h.endX();
            hs.endY = h.endY();
            hs.radius = h.radius();
            hs.cycleTicks = h.cycleTicks();
            hs.activeTicks = h.activeTicks();
            hs.phaseOffset = h.phaseOffset();
            hs.damage = h.damage();
            hs.permanent = true;
            hazards.add(hs);
        }

        // Load switches
        for (StageDefinitions.SwitchSpawn sw : stage.switches()) {
            SwitchState ss = new SwitchState();
            ss.id = "sw-" + (nextEntityId++);
            ss.label = sw.label();
            ss.effectType = sw.effectType();
            ss.x = sw.x();
            ss.y = sw.y();
            ss.maxCooldown = sw.cooldownTicks();
            ss.cooldown = 0;
            switches.add(ss);
        }

        // Initial pickups
        for (StageDefinitions.PickupSpawn p : stage.initialPickups()) {
            spawnPickup(p.type(), p.x(), p.y());
        }

        // Spawn wave 1
        spawnWave(1);
    }

    private int xpRequiredFor(int level) {
        return 75 + (level - 1) * 35;
    }

    public String getStatus() {
        return status;
    }

    public int getTick() {
        return tick;
    }

    public String getInitialFrameJson() {
        if (!initialized) {
            initialized = true;
            tickEvents.clear();
            tickDebug.clear();
            tickLogs.clear();
            WorldSnapshot world = buildWorldSnapshot();
            HeroCommandProxy proxy = new HeroCommandProxy();
            runSandboxed(() -> brain.onInit(proxy, world), 300);
        }
        return serializeFrameJson();
    }

    public String stepTickJson() {
        if (!"RUNNING".equals(status)) {
            tickEvents.clear();
            tickDebug.clear();
            tickLogs.clear();
            return serializeFrameJson();
        }

        tick++;
        tickEvents.clear();
        tickDebug.clear();
        tickLogs.clear();
        heroVx = 0;
        heroVy = 0;

        // 1. Regenerate energy, decay buffs & cooldowns
        double energyRegen = overdriveTicks > 0 ? 1.05 : 0.6;
        heroEnergy = Math.min(heroMaxEnergy, heroEnergy + energyRegen);

        if (overclockTicks > 0) overclockTicks--;
        if (overdriveTicks > 0) overdriveTicks--;
        if (invulnTicks > 0) invulnTicks--;
        if (hurtFlashTicks > 0) hurtFlashTicks--;
        if (heroShieldTicks > 0) {
            heroShieldTicks--;
            if (heroShieldTicks == 0) heroShield = 0;
        }
        for (Ability a : Ability.values()) {
            int cd = cooldowns.get(a);
            if (cd > 0) {
                int dec = overdriveTicks > 0 ? 2 : 1;
                cooldowns.put(a, Math.max(0, cd - dec));
            }
        }
        for (SwitchState sw : switches) {
            if (sw.cooldown > 0) sw.cooldown--;
        }

        // 2. Update hazards timing before brain sees snapshot
        updateHazardStates();

        // 3. Execute Player Java Brain
        WorldSnapshot world = buildWorldSnapshot();
        HeroCommandProxy proxy = new HeroCommandProxy();
        long timeoutMs = tick <= 2 ? 320 : 180;
        boolean ok = runSandboxed(() -> brain.tick(proxy, world), timeoutMs);
        if (!ok) {
            return serializeFrameJson();
        }

        // 4. Execute Hero Commands
        applyHeroCommands(proxy);

        // 5. Auto-collect nearby pickups
        collectPickups();

        // 6. Update Projectiles
        updateProjectiles();

        // 7. Apply Hazard Damage & Boss Slams
        applyHazards();

        // 8. Update Enemies AI & Attacks
        updateEnemies();

        // 9. Handle Win Condition / Wave Progression / Victory / Defeat
        if (heroHp <= 0) {
            heroHp = 0;
            status = "DEFEAT";
            emit("HERO_DEATH", heroX, heroY, 0, 0, "#ff2a6d", "SYSTEM FAILURE");
        } else if ("PORTAL".equals(stage.winCondition())) {
            if (stage.portalX() >= 0 && Math.hypot(heroX - stage.portalX(), heroY - stage.portalY()) <= 44.0) {
                status = "VICTORY";
                int clearBonus = 50;
                awardXp(clearBonus);
                emit("VICTORY", stage.portalX(), stage.portalY(), clearBonus, 0, "#00ff9f", "PORTAL REACHED!");
            }
        } else if ("PICKUPS".equals(stage.winCondition())) {
            if (pickups.isEmpty()) {
                status = "VICTORY";
                int clearBonus = 60;
                awardXp(clearBonus);
                emit("VICTORY", heroX, heroY, clearBonus, 0, "#00ff9f", "ALL CRYSTALS COLLECTED!");
            }
        } else if (enemies.isEmpty()) {
            if (stage.endless()) {
                if (waveDelayTicks == 0) {
                    waveDelayTicks = 28;
                    wave++;
                    emit("WAVE_CLEAR", ARENA_W / 2, ARENA_H / 2, wave, 0, "#05d9e8", "WAVE " + wave + " INCOMING");
                    spawnPickup(PickupType.HEALTH_POTION, 180 + rng.nextDouble() * 600, 120 + rng.nextDouble() * 360);
                    if (wave % 2 == 0) {
                        spawnPickup(PickupType.POWER_CORE, 200 + rng.nextDouble() * 560, 120 + rng.nextDouble() * 360);
                    }
                } else {
                    waveDelayTicks--;
                    if (waveDelayTicks == 0) {
                        spawnWave(wave);
                    }
                }
            } else if (wave < stage.totalWaves()) {
                if (waveDelayTicks == 0) {
                    waveDelayTicks = 24;
                    wave++;
                    emit("WAVE_CLEAR", ARENA_W / 2, ARENA_H / 2, wave, 0, "#05d9e8", "WAVE " + wave + " BREACH!");
                    spawnPickup(PickupType.HEALTH_POTION, 480, 300);
                } else {
                    waveDelayTicks--;
                    if (waveDelayTicks == 0) {
                        spawnWave(wave);
                    }
                }
            } else {
                status = "VICTORY";
                int clearBonus = 60 + stage.floor() * 25;
                awardXp(clearBonus);
                emit("VICTORY", heroX, heroY, clearBonus, 0, "#00ff9f", "LEVEL CLEARED! +" + clearBonus + " XP");
            }
        }

        return serializeFrameJson();
    }

    private boolean runSandboxed(Runnable task, long timeoutMs) {
        Future<?> future = SANDBOX_EXEC.submit(task);
        try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS);
            return true;
        } catch (TimeoutException te) {
            future.cancel(true);
            status = "ERROR";
            errorMessage = "Tick timeout (>" + timeoutMs + "ms): possible infinite loop in PlayerBrain.tick()";
            tickLogs.add("[ERROR] " + errorMessage);
            return false;
        } catch (ExecutionException ee) {
            Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
            status = "ERROR";
            String lineInfo = extractPlayerLine(cause);
            errorMessage = cause.getClass().getSimpleName() + ": " + (cause.getMessage() != null ? cause.getMessage() : "") + lineInfo;
            tickLogs.add("[RUNTIME ERROR] " + errorMessage);
            return false;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            status = "ERROR";
            errorMessage = "Execution interrupted";
            return false;
        }
    }

    private String extractPlayerLine(Throwable t) {
        for (StackTraceElement ste : t.getStackTrace()) {
            if (ste.getClassName().contains("PlayerBrain")) {
                return " (PlayerBrain.java:" + ste.getLineNumber() + ")";
            }
        }
        return "";
    }

    private void applyHeroCommands(HeroCommandProxy cmd) {
        // Potion use (instant)
        if (cmd.requestedPotion != null) {
            usePotion(cmd.requestedPotion);
        }

        // Movement
        if (cmd.hasMove) {
            double len = Math.hypot(cmd.moveDx, cmd.moveDy);
            if (len > 1e-4) {
                double nx = cmd.moveDx / len;
                double ny = cmd.moveDy / len;
                double spd = currentHeroSpeed();
                heroVx = nx * spd;
                heroVy = ny * spd;
                heroFacing = Math.atan2(ny, nx);
                moveEntityWithWalls(heroX + heroVx, heroY + heroVy);
            }
        }

        // Interact with switch
        if (cmd.requestedInteract) {
            tryInteract();
        }

        // Ability / Attack
        if (cmd.requestedAbility != null) {
            executeAbility(cmd.requestedAbility, cmd.abilityTargetX, cmd.abilityTargetY, cmd.abilityDir);
        }
    }

    private void usePotion(PotionType type) {
        int count = potions.getOrDefault(type, 0);
        if (count <= 0) return;
        potions.put(type, count - 1);
        potionsUsed++;
        switch (type) {
            case HEALTH -> {
                double heal = Math.min(heroMaxHp - heroHp, 58.0);
                heroHp = Math.min(heroMaxHp, heroHp + 58.0);
                emit("POTION", heroX, heroY, heal, 0, "#00ff9f", "+" + Math.round(heal) + " HP");
            }
            case ENERGY -> {
                double gain = Math.min(heroMaxEnergy - heroEnergy, 68.0);
                heroEnergy = Math.min(heroMaxEnergy, heroEnergy + 68.0);
                emit("POTION", heroX, heroY, gain, 0, "#05d9e8", "+" + Math.round(gain) + " EN");
            }
            case OVERCLOCK -> {
                overclockTicks = 85;
                emit("BUFF", heroX, heroY, 85, 0, "#f9c80e", "OVERCLOCK!");
            }
        }
    }

    private void tryInteract() {
        SwitchState best = null;
        double bestDist = 78.0;
        for (SwitchState sw : switches) {
            if (sw.cooldown == 0) {
                double d = Math.hypot(sw.x - heroX, sw.y - heroY);
                if (d < bestDist) {
                    bestDist = d;
                    best = sw;
                }
            }
        }
        if (best == null) return;
        best.cooldown = best.maxCooldown;
        switch (best.effectType) {
            case "SHOCK_GRID" -> {
                emit("PYLON_SHOCK", best.x, best.y, 420, 0, "#05d9e8", "SHOCK GRID!");
                for (EnemyState e : enemies) {
                    double d = Math.hypot(e.x - best.x, e.y - best.y);
                    if (d <= 440) {
                        double dmg = e.boss ? 65.0 : 52.0;
                        damageEnemy(e, dmg, false);
                        e.stunTicks = Math.max(e.stunTicks, e.boss ? 22 : 36);
                        emit("LIGHTNING", best.x, best.y, e.x, e.y, "#05d9e8", "");
                    }
                }
                cleanupDeadEnemies();
            }
            case "HEAL_STATION" -> {
                heroHp = Math.min(heroMaxHp, heroHp + 55);
                heroEnergy = Math.min(heroMaxEnergy, heroEnergy + 50);
                emit("POTION", best.x, best.y, 55, 0, "#00ff9f", "NANO-REPAIR +55");
            }
            case "SHIELD_GEN" -> {
                heroShield = Math.max(heroShield, 65);
                heroShieldTicks = 90;
                emit("SHIELD", heroX, heroY, 65, 0, "#38bdf8", "PYLON SHIELD +65");
            }
        }
    }

    private void executeAbility(Ability ability, double tx, double ty, Direction dir) {
        if (!isAbilityUnlocked(ability)) return;
        if (cooldowns.get(ability) > 0) return;
        if (heroEnergy < ability.energyCost) return;

        heroEnergy -= ability.energyCost;
        cooldowns.put(ability, ability.cooldownTicks);
        abilitiesUsed++;

        switch (ability) {
            case STRIKE -> {
                double angle = heroFacing;
                if (!Double.isNaN(tx) && !Double.isNaN(ty)) {
                    angle = Math.atan2(ty - heroY, tx - heroX);
                    heroFacing = angle;
                }
                double range = 72.0;
                emit("SLASH", heroX, heroY, angle, range, "#05d9e8", "");
                double baseDmg = currentAttackPower();
                for (EnemyState e : enemies) {
                    double dx = e.x - heroX;
                    double dy = e.y - heroY;
                    double dist = Math.hypot(dx, dy);
                    if (dist <= range + e.radius) {
                        double enemyAngle = Math.atan2(dy, dx);
                        double diff = Math.abs(normalizeAngle(enemyAngle - angle));
                        if (diff <= 1.25 || dist < e.radius + 26) {
                            boolean crit = rng.nextDouble() < (overdriveTicks > 0 ? 0.35 : 0.16);
                            double dmg = crit ? baseDmg * 1.55 : baseDmg;
                            damageEnemy(e, dmg, crit);
                            // Knockback
                            if (!e.boss && dist > 1) {
                                pushEnemy(e, (dx / dist) * 14, (dy / dist) * 14);
                            }
                        }
                    }
                }
                cleanupDeadEnemies();
            }
            case PHASE_DASH -> {
                double startX = heroX, startY = heroY;
                double dx = 0, dy = 0;
                if (dir != null && dir != Direction.NONE) {
                    dx = dir.dx;
                    dy = dir.dy;
                } else if (!Double.isNaN(tx) && !Double.isNaN(ty)) {
                    double len = Math.hypot(tx - heroX, ty - heroY);
                    if (len > 1e-4) {
                        dx = (tx - heroX) / len;
                        dy = (ty - heroY) / len;
                    }
                } else {
                    dx = Math.cos(heroFacing);
                    dy = Math.sin(heroFacing);
                }
                if (Math.hypot(dx, dy) < 1e-4) {
                    dx = Math.cos(heroFacing);
                    dy = Math.sin(heroFacing);
                }
                heroFacing = Math.atan2(dy, dx);
                invulnTicks = Math.max(invulnTicks, 14);
                // Step smoothly along dash distance so hero stops cleanly at walls
                double dashDist = 130.0;
                int steps = 13;
                for (int s = 0; s < steps; s++) {
                    double nx = heroX + dx * (dashDist / steps);
                    double ny = heroY + dy * (dashDist / steps);
                    if (!isInsideWall(nx, ny, HERO_RADIUS - 2) && nx >= WALL_MARGIN && nx <= ARENA_W - WALL_MARGIN && ny >= WALL_MARGIN && ny <= ARENA_H - WALL_MARGIN) {
                        heroX = nx;
                        heroY = ny;
                    } else {
                        break;
                    }
                }
                emit("DASH", startX, startY, heroX, heroY, "#00f5d4", "PHASE DASH");
            }
            case PLASMA_BOLT -> {
                double angle = heroFacing;
                if (!Double.isNaN(tx) && !Double.isNaN(ty)) {
                    angle = Math.atan2(ty - heroY, tx - heroX);
                    heroFacing = angle;
                }
                ProjectileState p = new ProjectileState();
                p.id = "pr-" + (nextEntityId++);
                p.x = heroX + Math.cos(angle) * 20;
                p.y = heroY + Math.sin(angle) * 20;
                p.vx = Math.cos(angle) * 14.5;
                p.vy = Math.sin(angle) * 14.5;
                p.fromHero = true;
                p.damage = currentAttackPower() * 0.92;
                p.radius = 7.0;
                p.lifeTicks = 32;
                projectiles.add(p);
                emit("BOLT_FIRE", p.x, p.y, angle, 0, "#d300c5", "");
            }
            case AEGIS_SHIELD -> {
                heroShield = 72.0 + heroLevel * 6.0;
                heroShieldTicks = 80;
                emit("SHIELD", heroX, heroY, heroShield, 0, "#38bdf8", "AEGIS SHIELD");
            }
            case EMP_NOVA -> {
                double radius = 175.0;
                emit("EMP_NOVA", heroX, heroY, radius, 0, "#a855f7", "EMP NOVA!");
                double dmg = currentAttackPower() * 1.35;
                for (EnemyState e : enemies) {
                    if (Math.hypot(e.x - heroX, e.y - heroY) <= radius + e.radius) {
                        damageEnemy(e, dmg, false);
                        e.stunTicks = Math.max(e.stunTicks, e.boss ? 28 : 48);
                    }
                }
                // Also disable nearby hazards & vaporize nearby enemy projectiles!
                for (HazardState h : hazards) {
                    if (h.type != HazardType.BOSS_SLAM && distanceToHazard(h, heroX, heroY) <= radius) {
                        h.disabledTicks = 75;
                    }
                }
                projectiles.removeIf(p -> !p.fromHero && Math.hypot(p.x - heroX, p.y - heroY) <= radius);
                cleanupDeadEnemies();
            }
            case OVERDRIVE -> {
                overdriveTicks = 105;
                emit("OVERDRIVE", heroX, heroY, 105, 0, "#ff2a6d", "OVERDRIVE!");
            }
        }
    }

    private void collectPickups() {
        Iterator<PickupState> it = pickups.iterator();
        while (it.hasNext()) {
            PickupState p = it.next();
            if (Math.hypot(p.x - heroX, p.y - heroY) <= 34.0) {
                switch (p.type) {
                    case HEALTH_POTION -> {
                        potions.merge(PotionType.HEALTH, 1, Integer::sum);
                        emit("PICKUP", p.x, p.y, 0, 0, "#00ff9f", "+1 HP VIAL");
                    }
                    case ENERGY_POTION -> {
                        potions.merge(PotionType.ENERGY, 1, Integer::sum);
                        emit("PICKUP", p.x, p.y, 0, 0, "#05d9e8", "+1 EN CELL");
                    }
                    case OVERCLOCK_POTION -> {
                        potions.merge(PotionType.OVERCLOCK, 1, Integer::sum);
                        emit("PICKUP", p.x, p.y, 0, 0, "#f9c80e", "+1 OVERCLOCK");
                    }
                    case POWER_CORE -> {
                        heroAttackBonus += 6.0;
                        emit("PICKUP", p.x, p.y, 0, 0, "#ff2a6d", "+6 ATK CORE");
                    }
                    case SPEED_NODE -> {
                        heroSpeedBonus += 0.65;
                        emit("PICKUP", p.x, p.y, 0, 0, "#00f5d4", "+SPD NODE");
                    }
                    case SHIELD_ORB -> {
                        heroShield = Math.max(heroShield, 45.0);
                        heroShieldTicks = Math.max(heroShieldTicks, 85);
                        emit("SHIELD", heroX, heroY, 45, 0, "#38bdf8", "+45 SHIELD");
                    }
                    case XP_SHARD -> {
                        awardXp(35);
                        emit("PICKUP", p.x, p.y, 35, 0, "#c084fc", "+35 XP");
                    }
                }
                it.remove();
            }
        }
    }

    private void updateProjectiles() {
        Iterator<ProjectileState> it = projectiles.iterator();
        while (it.hasNext()) {
            ProjectileState p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.lifeTicks--;

            if (p.lifeTicks <= 0 || p.x < 10 || p.x > ARENA_W - 10 || p.y < 10 || p.y > ARENA_H - 10 || isInsideWall(p.x, p.y, p.radius)) {
                emit("SPARK", p.x, p.y, 0, 0, p.fromHero ? "#d300c5" : "#ff5e7e", "");
                it.remove();
                continue;
            }

            if (p.fromHero) {
                boolean hit = false;
                for (EnemyState e : enemies) {
                    if (Math.hypot(e.x - p.x, e.y - p.y) <= e.radius + p.radius) {
                        boolean crit = rng.nextDouble() < 0.15;
                        damageEnemy(e, crit ? p.damage * 1.45 : p.damage, crit);
                        hit = true;
                        break;
                    }
                }
                if (hit) {
                    it.remove();
                }
            } else {
                if (Math.hypot(heroX - p.x, heroY - p.y) <= HERO_RADIUS + p.radius) {
                    damageHero(p.damage);
                    it.remove();
                }
            }
        }
        cleanupDeadEnemies();
    }

    private void updateHazardStates() {
        Iterator<HazardState> it = hazards.iterator();
        while (it.hasNext()) {
            HazardState h = it.next();
            if (h.disabledTicks > 0) {
                h.disabledTicks--;
                h.active = false;
                h.ticksUntilActive = h.disabledTicks;
                continue;
            }
            if (!h.permanent) {
                // Telegraph slam countdown
                if (h.ticksUntilActive > 0) {
                    h.ticksUntilActive--;
                    h.active = (h.ticksUntilActive == 0);
                } else {
                    h.activeTicks--;
                    if (h.activeTicks <= 0) {
                        it.remove();
                    }
                }
            } else if (h.type == HazardType.PLASMA_POOL) {
                h.active = true;
                h.ticksUntilActive = 0;
            } else {
                int cyclePos = (tick + h.phaseOffset) % h.cycleTicks;
                int inactiveWindow = h.cycleTicks - h.activeTicks;
                if (cyclePos >= inactiveWindow) {
                    h.active = true;
                    h.ticksUntilActive = 0;
                } else {
                    h.active = false;
                    h.ticksUntilActive = inactiveWindow - cyclePos;
                }
            }
        }
    }

    private void applyHazards() {
        for (HazardState h : hazards) {
            if (!h.active) continue;
            if (h.type == HazardType.BOSS_SLAM) {
                if (!h.exploded) {
                    h.exploded = true;
                    emit("EXPLOSION", h.x, h.y, h.radius, 0, "#ff2a6d", "SHOCK SLAM!");
                    if (Math.hypot(heroX - h.x, heroY - h.y) <= h.radius + HERO_RADIUS * 0.7) {
                        damageHero(h.damage);
                    }
                }
                continue;
            }
            // Periodic hazard damage every 10 ticks while touching
            if (tick % 10 == 0 && distanceToHazard(h, heroX, heroY) <= h.radius + HERO_RADIUS * 0.55) {
                damageHero(h.damage);
            }
        }
    }

    private void updateEnemies() {
        List<EnemyState> newlySummoned = new ArrayList<>();
        for (EnemyState e : enemies) {
            e.vx = 0;
            e.vy = 0;
            if (e.stunTicks > 0) {
                e.stunTicks--;
                continue;
            }
            if (e.attackCooldown > 0) e.attackCooldown--;

            double dx = heroX - e.x;
            double dy = heroY - e.y;
            double dist = Math.hypot(dx, dy);
            double nx = dist > 1e-4 ? dx / dist : 0;
            double ny = dist > 1e-4 ? dy / dist : 0;

            switch (e.type) {
                case SCOUT_DRONE -> {
                    if (dist > e.attackRange - 6) {
                        moveEnemy(e, nx * e.speed, ny * e.speed);
                    }
                    if (dist <= e.attackRange + HERO_RADIUS && e.attackCooldown == 0) {
                        e.attackCooldown = 26;
                        damageHero(e.attackDamage);
                        emit("ENEMY_HIT", heroX, heroY, e.x, e.y, "#ff9f1c", "");
                    }
                }
                case STALKER -> {
                    // Fast flanking movement
                    double flankAngle = Math.atan2(dy, dx) + Math.sin(tick * 0.14 + e.seed) * 0.55;
                    if (dist > e.attackRange - 4) {
                        moveEnemy(e, Math.cos(flankAngle) * e.speed, Math.sin(flankAngle) * e.speed);
                    }
                    if (dist <= e.attackRange + HERO_RADIUS && e.attackCooldown == 0) {
                        e.attackCooldown = 20;
                        damageHero(e.attackDamage);
                        emit("ENEMY_HIT", heroX, heroY, e.x, e.y, "#ff2a6d", "");
                    }
                }
                case TURRET -> {
                    if (e.attackCooldown == 0 && dist <= e.attackRange) {
                        e.attackCooldown = 42;
                        fireEnemyProjectile(e, Math.atan2(dy, dx), 7.8, e.attackDamage);
                    }
                }
                case HEAVY_GOLEM -> {
                    if (dist > 64) {
                        moveEnemy(e, nx * e.speed, ny * e.speed);
                    }
                    if (dist <= 95 && e.attackCooldown == 0) {
                        e.attackCooldown = 58;
                        spawnTelegraphSlam(heroX, heroY, 68, 22, e.attackDamage);
                    }
                }
                case NULL_WARDEN -> {
                    updateBossAI(e, dx, dy, dist, newlySummoned);
                }
            }
        }
        enemies.addAll(newlySummoned);
    }

    private void updateBossAI(EnemyState b, double dx, double dy, double dist, List<EnemyState> summons) {
        double hpPct = b.hp / b.maxHp;
        // Phase summons (spawned in guaranteed open arena spots, never inside walls!)
        if (hpPct < 0.65 && b.phase == 1) {
            b.phase = 2;
            emit("BOSS_PHASE", b.x, b.y, 2, 0, "#ff2a6d", "PHASE 2: DRONE SWARM");
            double[] p1 = findSafeSpawn(Math.max(90, b.x - 110), Math.max(90, b.y - 100), 18);
            double[] p2 = findSafeSpawn(Math.max(90, b.x - 110), Math.min(ARENA_H - 90, b.y + 100), 18);
            summons.add(createEnemy(EnemyType.SCOUT_DRONE, p1[0], p1[1]));
            summons.add(createEnemy(EnemyType.SCOUT_DRONE, p2[0], p2[1]));
        } else if (hpPct < 0.32 && b.phase == 2) {
            b.phase = 3;
            emit("BOSS_PHASE", b.x, b.y, 3, 0, "#ff2a6d", "PHASE 3: OVERLOAD!");
            double[] p1 = findSafeSpawn(480, 95, 18);
            double[] p2 = findSafeSpawn(480, 505, 18);
            summons.add(createEnemy(EnemyType.STALKER, p1[0], p1[1]));
            summons.add(createEnemy(EnemyType.STALKER, p2[0], p2[1]));
        }

        // Orbit arena right/center smoothly
        double orbitX = 640 + Math.cos(tick * 0.025) * 145;
        double orbitY = 300 + Math.sin(tick * 0.04) * 165;
        double odx = orbitX - b.x;
        double ody = orbitY - b.y;
        double odist = Math.hypot(odx, ody);
        if (odist > 4) {
            moveEnemy(b, (odx / odist) * b.speed, (ody / odist) * b.speed);
        }

        if (b.attackCooldown == 0) {
            b.patternIndex = (b.patternIndex + 1) % 3;
            if (b.patternIndex == 0) {
                // Aimed 3-bolt fan
                double baseAngle = Math.atan2(dy, dx);
                for (int i = -1; i <= 1; i++) {
                    fireEnemyProjectile(b, baseAngle + i * 0.24, 7.2, 16);
                }
                b.attackCooldown = b.phase >= 3 ? 34 : 44;
            } else if (b.patternIndex == 1) {
                // Telegraphed slam on hero's current spot
                spawnTelegraphSlam(heroX, heroY, 82, 26, 28);
                b.attackCooldown = b.phase >= 3 ? 38 : 48;
            } else {
                // Radial plasma ring
                int bolts = b.phase >= 3 ? 10 : 8;
                double offset = (tick * 0.1) % (Math.PI * 2);
                for (int i = 0; i < bolts; i++) {
                    double ang = offset + (Math.PI * 2 * i) / bolts;
                    fireEnemyProjectile(b, ang, 5.8, 14);
                }
                b.attackCooldown = b.phase >= 3 ? 42 : 52;
            }
        }
    }

    private void fireEnemyProjectile(EnemyState source, double angle, double speed, double damage) {
        ProjectileState p = new ProjectileState();
        p.id = "ep-" + (nextEntityId++);
        p.x = source.x + Math.cos(angle) * (source.radius + 6);
        p.y = source.y + Math.sin(angle) * (source.radius + 6);
        p.vx = Math.cos(angle) * speed;
        p.vy = Math.sin(angle) * speed;
        p.fromHero = false;
        p.damage = damage;
        p.radius = 6.5;
        p.lifeTicks = 85;
        projectiles.add(p);
    }

    private void spawnTelegraphSlam(double x, double y, double radius, int delayTicks, double damage) {
        HazardState h = new HazardState();
        h.id = "slam-" + (nextEntityId++);
        h.type = HazardType.BOSS_SLAM;
        h.x = x;
        h.y = y;
        h.endX = x;
        h.endY = y;
        h.radius = radius;
        h.permanent = false;
        h.ticksUntilActive = delayTicks;
        h.activeTicks = 6;
        h.damage = damage;
        hazards.add(h);
    }

    private void damageEnemy(EnemyState e, double amount, boolean crit) {
        if (e.hp <= 0) return;
        e.hp -= amount;
        e.hitFlashTicks = 5;
        totalDamageDealt += (int) Math.round(amount);
        emit("DAMAGE", e.x, e.y - e.radius, amount, crit ? 1 : 0, crit ? "#f9c80e" : "#ffffff",
            (crit ? "CRIT -" : "-") + Math.round(amount));
    }

    private void cleanupDeadEnemies() {
        Iterator<EnemyState> it = enemies.iterator();
        while (it.hasNext()) {
            EnemyState e = it.next();
            if (e.hp <= 0) {
                kills++;
                emit("KILL", e.x, e.y, e.radius, e.boss ? 1 : 0, e.boss ? "#ff2a6d" : "#05d9e8",
                    e.boss ? "WARDEN TERMINATED!" : "+" + e.xpValue + " XP");
                awardXp(e.xpValue);
                maybeDropLoot(e);
                it.remove();
            }
        }
    }

    private void maybeDropLoot(EnemyState e) {
        double r = rng.nextDouble();
        if (e.type == EnemyType.HEAVY_GOLEM || r < 0.24) {
            PickupType[] pool = {
                PickupType.HEALTH_POTION, PickupType.HEALTH_POTION,
                PickupType.ENERGY_POTION, PickupType.POWER_CORE,
                PickupType.SHIELD_ORB, PickupType.OVERCLOCK_POTION
            };
            spawnPickup(pool[rng.nextInt(pool.length)], e.x, e.y);
        }
    }

    private void damageHero(double amount) {
        if (invulnTicks > 0 || heroHp <= 0) return;
        double remaining = amount;
        if (heroShield > 0) {
            double absorbed = Math.min(heroShield, remaining);
            heroShield -= absorbed;
            remaining -= absorbed;
            if (heroShield <= 0) {
                heroShield = 0;
                heroShieldTicks = 0;
            }
            if (remaining <= 0) {
                emit("SHIELD_BLOCK", heroX, heroY, absorbed, 0, "#38bdf8", "BLOCKED -" + Math.round(absorbed));
                return;
            }
        }
        heroHp = Math.max(0, heroHp - remaining);
        totalDamageTaken += (int) Math.round(remaining);
        hurtFlashTicks = 6;
        emit("HERO_HURT", heroX, heroY, remaining, 0, "#ff2a6d", "-" + Math.round(remaining));
    }

    private void awardXp(int amount) {
        heroXp += amount;
        xpEarned += amount;
        while (heroXp >= heroXpToNext) {
            heroXp -= heroXpToNext;
            heroLevel++;
            heroXpToNext = xpRequiredFor(heroLevel);
            heroMaxHp += 18;
            heroHp = Math.min(heroMaxHp, heroHp + 42);
            heroMaxEnergy += 10;
            heroEnergy = Math.min(heroMaxEnergy, heroEnergy + 45);
            String unlockedMsg = "LEVEL " + heroLevel + "!";
            for (Ability a : Ability.values()) {
                if (a.requiredLevel == heroLevel) {
                    unlockedMsg = "LV " + heroLevel + " UNLOCKED: " + a.displayName.toUpperCase() + "!";
                }
            }
            emit("LEVEL_UP", heroX, heroY, heroLevel, 0, "#f9c80e", unlockedMsg);
        }
    }

    private void spawnWave(int waveNum) {
        if (stage.endless()) {
            int count = Math.min(10, 3 + waveNum);
            for (int i = 0; i < count; i++) {
                double angle = (Math.PI * 2 * i) / count + rng.nextDouble() * 0.3;
                double rx = ARENA_W / 2 + Math.cos(angle) * 340;
                double ry = ARENA_H / 2 + Math.sin(angle) * 220;
                rx = Math.max(60, Math.min(ARENA_W - 60, rx));
                ry = Math.max(60, Math.min(ARENA_H - 60, ry));
                EnemyType t;
                if (waveNum >= 4 && i == 0 && waveNum % 3 == 0) {
                    t = EnemyType.HEAVY_GOLEM;
                } else if (waveNum >= 2 && i % 3 == 0) {
                    t = EnemyType.TURRET;
                } else if (i % 2 == 0) {
                    t = EnemyType.STALKER;
                } else {
                    t = EnemyType.SCOUT_DRONE;
                }
                double[] safe = findSafeSpawn(rx, ry, t == EnemyType.HEAVY_GOLEM ? 26 : 20);
                EnemyState es = createEnemy(t, safe[0], safe[1]);
                double scale = 1.0 + (waveNum - 1) * 0.14;
                es.maxHp *= scale;
                es.hp = es.maxHp;
                enemies.add(es);
            }
            return;
        }
        int idx = waveNum - 1;
        if (idx >= 0 && idx < stage.waves().size()) {
            for (StageDefinitions.EnemySpawn sp : stage.waves().get(idx)) {
                double[] safe = findSafeSpawn(sp.x(), sp.y(), 22);
                enemies.add(createEnemy(sp.type(), safe[0], safe[1]));
            }
        }
    }

    private double[] findSafeSpawn(double x, double y, double radius) {
        double cx = Math.max(WALL_MARGIN + radius, Math.min(ARENA_W - WALL_MARGIN - radius, x));
        double cy = Math.max(WALL_MARGIN + radius, Math.min(ARENA_H - WALL_MARGIN - radius, y));
        if (!isInsideWall(cx, cy, radius + 2)) {
            return new double[]{cx, cy};
        }
        for (int r = 24; r <= 180; r += 24) {
            for (int a = 0; a < 8; a++) {
                double ang = (Math.PI / 4) * a;
                double tx = Math.max(WALL_MARGIN + radius, Math.min(ARENA_W - WALL_MARGIN - radius, cx + Math.cos(ang) * r));
                double ty = Math.max(WALL_MARGIN + radius, Math.min(ARENA_H - WALL_MARGIN - radius, cy + Math.sin(ang) * r));
                if (!isInsideWall(tx, ty, radius + 2)) {
                    return new double[]{tx, ty};
                }
            }
        }
        return new double[]{ARENA_W / 2, ARENA_H / 2};
    }

    private EnemyState createEnemy(EnemyType type, double x, double y) {
        EnemyState e = new EnemyState();
        e.id = "en-" + (nextEntityId++);
        e.type = type;
        e.x = x;
        e.y = y;
        e.seed = rng.nextDouble() * 100.0;
        switch (type) {
            case SCOUT_DRONE -> {
                e.maxHp = 58;
                e.speed = 2.6;
                e.attackDamage = 11;
                e.attackRange = 36;
                e.radius = 16;
                e.xpValue = 30;
            }
            case STALKER -> {
                e.maxHp = 66;
                e.speed = 3.85;
                e.attackDamage = 15;
                e.attackRange = 38;
                e.radius = 15;
                e.xpValue = 42;
            }
            case TURRET -> {
                e.maxHp = 82;
                e.speed = 0.0;
                e.attackDamage = 14;
                e.attackRange = 460;
                e.radius = 19;
                e.xpValue = 48;
                e.attackCooldown = 25;
            }
            case HEAVY_GOLEM -> {
                e.maxHp = 165;
                e.speed = 1.75;
                e.attackDamage = 24;
                e.attackRange = 75;
                e.radius = 25;
                e.xpValue = 75;
            }
            case NULL_WARDEN -> {
                e.maxHp = 520;
                e.speed = 2.45;
                e.attackDamage = 22;
                e.attackRange = 460;
                e.radius = 36;
                e.xpValue = 280;
                e.boss = true;
                e.phase = 1;
                e.attackCooldown = 25;
            }
        }
        e.hp = e.maxHp;
        return e;
    }

    private void spawnPickup(PickupType type, double x, double y) {
        PickupState p = new PickupState();
        p.id = "pk-" + (nextEntityId++);
        p.type = type;
        p.x = Math.max(40, Math.min(ARENA_W - 40, x));
        p.y = Math.max(40, Math.min(ARENA_H - 40, y));
        pickups.add(p);
    }

    private void moveEntityWithWalls(double targetX, double targetY) {
        double dx = targetX - heroX;
        double dy = targetY - heroY;
        double clampedX = Math.max(WALL_MARGIN, Math.min(ARENA_W - WALL_MARGIN, targetX));
        boolean blockedX = isInsideWall(clampedX, heroY, HERO_RADIUS);
        if (!blockedX) {
            heroX = clampedX;
        }
        double clampedY = Math.max(WALL_MARGIN, Math.min(ARENA_H - WALL_MARGIN, targetY));
        boolean blockedY = isInsideWall(heroX, clampedY, HERO_RADIUS);
        if (!blockedY) {
            heroY = clampedY;
        }
        // Smooth corner-sliding when pushing head-on into a pillar
        if (blockedX && Math.abs(dy) < 0.8) {
            StageDefinitions.WallRect w = findBlockingWall(clampedX, heroY, HERO_RADIUS);
            if (w != null) {
                double slideDir = (heroY < w.y() + w.h() / 2.0) ? -1.0 : 1.0;
                double ny = Math.max(WALL_MARGIN, Math.min(ARENA_H - WALL_MARGIN, heroY + slideDir * Math.abs(dx) * 0.85));
                if (!isInsideWall(heroX, ny, HERO_RADIUS)) heroY = ny;
            }
        } else if (blockedY && Math.abs(dx) < 0.8) {
            StageDefinitions.WallRect w = findBlockingWall(heroX, clampedY, HERO_RADIUS);
            if (w != null) {
                double slideDir = (heroX < w.x() + w.w() / 2.0) ? -1.0 : 1.0;
                double nx = Math.max(WALL_MARGIN, Math.min(ARENA_W - WALL_MARGIN, heroX + slideDir * Math.abs(dy) * 0.85));
                if (!isInsideWall(nx, heroY, HERO_RADIUS)) heroX = nx;
            }
        }
    }

    private void moveEnemy(EnemyState e, double vx, double vy) {
        e.vx = vx;
        e.vy = vy;
        double nx = Math.max(WALL_MARGIN, Math.min(ARENA_W - WALL_MARGIN, e.x + vx));
        boolean blockedX = isInsideWall(nx, e.y, e.radius);
        if (!blockedX) e.x = nx;
        double ny = Math.max(WALL_MARGIN, Math.min(ARENA_H - WALL_MARGIN, e.y + vy));
        boolean blockedY = isInsideWall(e.x, ny, e.radius);
        if (!blockedY) e.y = ny;

        if (blockedX && Math.abs(vy) < 0.8) {
            StageDefinitions.WallRect w = findBlockingWall(nx, e.y, e.radius);
            if (w != null) {
                double slideDir = (e.y < w.y() + w.h() / 2.0) ? -1.0 : 1.0;
                double sy = Math.max(WALL_MARGIN, Math.min(ARENA_H - WALL_MARGIN, e.y + slideDir * Math.abs(vx) * 0.85));
                if (!isInsideWall(e.x, sy, e.radius)) e.y = sy;
            }
        } else if (blockedY && Math.abs(vx) < 0.8) {
            StageDefinitions.WallRect w = findBlockingWall(e.x, ny, e.radius);
            if (w != null) {
                double slideDir = (e.x < w.x() + w.w() / 2.0) ? -1.0 : 1.0;
                double sx = Math.max(WALL_MARGIN, Math.min(ARENA_W - WALL_MARGIN, e.x + slideDir * Math.abs(vy) * 0.85));
                if (!isInsideWall(sx, e.y, e.radius)) e.x = sx;
            }
        }
    }

    private StageDefinitions.WallRect findBlockingWall(double x, double y, double radius) {
        for (StageDefinitions.WallRect w : walls) {
            double closestX = Math.max(w.x(), Math.min(x, w.x() + w.w()));
            double closestY = Math.max(w.y(), Math.min(y, w.y() + w.h()));
            double dx = x - closestX;
            double dy = y - closestY;
            if (dx * dx + dy * dy < radius * radius) {
                return w;
            }
        }
        return null;
    }

    private void pushEnemy(EnemyState e, double dx, double dy) {
        double nx = Math.max(WALL_MARGIN, Math.min(ARENA_W - WALL_MARGIN, e.x + dx));
        double ny = Math.max(WALL_MARGIN, Math.min(ARENA_H - WALL_MARGIN, e.y + dy));
        if (!isInsideWall(nx, ny, e.radius)) {
            e.x = nx;
            e.y = ny;
        }
    }

    private boolean isInsideWall(double x, double y, double radius) {
        for (StageDefinitions.WallRect w : walls) {
            double closestX = Math.max(w.x(), Math.min(x, w.x() + w.w()));
            double closestY = Math.max(w.y(), Math.min(y, w.y() + w.h()));
            double dx = x - closestX;
            double dy = y - closestY;
            if (dx * dx + dy * dy < radius * radius) {
                return true;
            }
        }
        return false;
    }

    private double distanceToHazard(HazardState h, double px, double py) {
        if (h.type == HazardType.LASER_BEAM) {
            return pointToSegmentDistance(px, py, h.x, h.y, h.endX, h.endY);
        }
        return Math.hypot(px - h.x, py - h.y);
    }

    private static double pointToSegmentDistance(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-6) return Math.hypot(px - x1, py - y1);
        double t = Math.max(0, Math.min(1, ((px - x1) * dx + (py - y1) * dy) / lenSq));
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private static double normalizeAngle(double a) {
        while (a > Math.PI) a -= Math.PI * 2;
        while (a < -Math.PI) a += Math.PI * 2;
        return a;
    }

    private double currentAttackPower() {
        double base = 24.0 + (heroLevel - 1) * 5.0 + heroAttackBonus;
        double mult = 1.0;
        if (overclockTicks > 0) mult += 0.35;
        if (overdriveTicks > 0) mult += 0.60;
        return base * mult;
    }

    private double currentHeroSpeed() {
        double base = 5.5 + heroSpeedBonus;
        double mult = 1.0;
        if (overclockTicks > 0) mult += 0.38;
        if (overdriveTicks > 0) mult += 0.48;
        return base * mult;
    }

    private boolean isAbilityUnlocked(Ability ability) {
        return unlockAll || heroLevel >= ability.requiredLevel;
    }

    private void emit(String type, double x, double y, double a, double b, String color, String text) {
        tickEvents.add(new VisualEvent(type, x, y, a, b, color, text));
    }

    private WorldSnapshot buildWorldSnapshot() {
        List<Enemy> enemyList = new ArrayList<>(enemies.size());
        for (EnemyState e : enemies) {
            enemyList.add(new Enemy(
                e.id, e.type, e.x, e.y, e.vx, e.vy, e.hp, e.maxHp,
                e.attackDamage, e.attackRange, e.radius,
                Math.hypot(e.x - heroX, e.y - heroY),
                e.stunTicks > 0, e.boss
            ));
        }
        List<Pickup> pickupList = new ArrayList<>(pickups.size());
        for (PickupState p : pickups) {
            pickupList.add(new Pickup(p.id, p.type, p.x, p.y, Math.hypot(p.x - heroX, p.y - heroY)));
        }
        List<Hazard> hazardList = new ArrayList<>(hazards.size());
        for (HazardState h : hazards) {
            hazardList.add(new Hazard(
                h.id, h.type, h.x, h.y, h.endX, h.endY, h.radius,
                h.active, h.ticksUntilActive, h.damage,
                distanceToHazard(h, heroX, heroY)
            ));
        }
        List<Projectile> projList = new ArrayList<>(projectiles.size());
        for (ProjectileState p : projectiles) {
            projList.add(new Projectile(
                p.id, p.x, p.y, p.vx, p.vy, p.fromHero, p.damage, p.radius,
                Math.hypot(p.x - heroX, p.y - heroY)
            ));
        }
        List<EnvSwitch> swList = new ArrayList<>(switches.size());
        for (SwitchState s : switches) {
            swList.add(new EnvSwitch(
                s.id, s.label, s.effectType, s.x, s.y, s.cooldown == 0, s.cooldown,
                Math.hypot(s.x - heroX, s.y - heroY)
            ));
        }
        return new WorldSnapshot(enemyList, pickupList, hazardList, projList, swList);
    }

    // ---- Serialization to JSON ----
    public String serializeFrameJson() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append('{');
        sb.append("\"tick\":").append(tick);
        sb.append(",\"status\":").append(JsonUtil.escape(status));
        sb.append(",\"error\":").append(JsonUtil.escape(errorMessage));
        sb.append(",\"floor\":").append(stage.floor());
        sb.append(",\"stageName\":").append(JsonUtil.escape(stage.name()));
        sb.append(",\"wave\":").append(wave);
        sb.append(",\"totalWaves\":").append(stage.totalWaves());
        sb.append(",\"endless\":").append(stage.endless());
        sb.append(",\"winCondition\":").append(JsonUtil.escape(stage.winCondition()));
        if (stage.portalX() >= 0 && stage.portalY() >= 0) {
            sb.append(",\"portal\":{\"x\":").append(JsonUtil.num(stage.portalX()))
              .append(",\"y\":").append(JsonUtil.num(stage.portalY())).append('}');
        } else {
            sb.append(",\"portal\":null");
        }
        sb.append(",\"arenaW\":").append(JsonUtil.num(ARENA_W));
        sb.append(",\"arenaH\":").append(JsonUtil.num(ARENA_H));

        // Hero
        sb.append(",\"hero\":{");
        sb.append("\"x\":").append(JsonUtil.num(heroX));
        sb.append(",\"y\":").append(JsonUtil.num(heroY));
        sb.append(",\"vx\":").append(JsonUtil.num(heroVx));
        sb.append(",\"vy\":").append(JsonUtil.num(heroVy));
        sb.append(",\"facing\":").append(JsonUtil.num(heroFacing));
        sb.append(",\"hp\":").append(JsonUtil.num(heroHp));
        sb.append(",\"maxHp\":").append(JsonUtil.num(heroMaxHp));
        sb.append(",\"energy\":").append(JsonUtil.num(heroEnergy));
        sb.append(",\"maxEnergy\":").append(JsonUtil.num(heroMaxEnergy));
        sb.append(",\"shield\":").append(JsonUtil.num(heroShield));
        sb.append(",\"level\":").append(heroLevel);
        sb.append(",\"xp\":").append(heroXp);
        sb.append(",\"xpToNext\":").append(heroXpToNext);
        sb.append(",\"attackPower\":").append(JsonUtil.num(currentAttackPower()));
        sb.append(",\"moveSpeed\":").append(JsonUtil.num(currentHeroSpeed()));
        sb.append(",\"overclockTicks\":").append(overclockTicks);
        sb.append(",\"overdriveTicks\":").append(overdriveTicks);
        sb.append(",\"invulnTicks\":").append(invulnTicks);
        sb.append(",\"hurtFlash\":").append(hurtFlashTicks > 0);
        sb.append(",\"potions\":{");
        sb.append("\"HEALTH\":").append(potions.getOrDefault(PotionType.HEALTH, 0));
        sb.append(",\"ENERGY\":").append(potions.getOrDefault(PotionType.ENERGY, 0));
        sb.append(",\"OVERCLOCK\":").append(potions.getOrDefault(PotionType.OVERCLOCK, 0));
        sb.append("},\"abilities\":[");
        Ability[] allAb = Ability.values();
        for (int i = 0; i < allAb.length; i++) {
            Ability a = allAb[i];
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"id\":").append(JsonUtil.escape(a.name()))
              .append(",\"name\":").append(JsonUtil.escape(a.displayName))
              .append(",\"reqLevel\":").append(a.requiredLevel)
              .append(",\"unlocked\":").append(isAbilityUnlocked(a))
              .append(",\"cooldown\":").append(cooldowns.get(a))
              .append(",\"maxCooldown\":").append(a.cooldownTicks)
              .append(",\"energyCost\":").append(a.energyCost)
              .append('}');
        }
        sb.append("]}");

        // Walls
        sb.append(",\"walls\":[");
        for (int i = 0; i < walls.size(); i++) {
            StageDefinitions.WallRect w = walls.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"x\":").append(JsonUtil.num(w.x()))
              .append(",\"y\":").append(JsonUtil.num(w.y()))
              .append(",\"w\":").append(JsonUtil.num(w.w()))
              .append(",\"h\":").append(JsonUtil.num(w.h())).append('}');
        }
        sb.append(']');

        // Enemies
        sb.append(",\"enemies\":[");
        for (int i = 0; i < enemies.size(); i++) {
            EnemyState e = enemies.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(e.id))
              .append(",\"type\":").append(JsonUtil.escape(e.type.name()))
              .append(",\"x\":").append(JsonUtil.num(e.x))
              .append(",\"y\":").append(JsonUtil.num(e.y))
              .append(",\"hp\":").append(JsonUtil.num(e.hp))
              .append(",\"maxHp\":").append(JsonUtil.num(e.maxHp))
              .append(",\"radius\":").append(JsonUtil.num(e.radius))
              .append(",\"stunned\":").append(e.stunTicks > 0)
              .append(",\"boss\":").append(e.boss)
              .append(",\"phase\":").append(e.phase)
              .append(",\"hitFlash\":").append(e.hitFlashTicks > 0)
              .append('}');
            if (e.hitFlashTicks > 0) e.hitFlashTicks--;
        }
        sb.append(']');

        // Pickups
        sb.append(",\"pickups\":[");
        for (int i = 0; i < pickups.size(); i++) {
            PickupState p = pickups.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(p.id))
              .append(",\"type\":").append(JsonUtil.escape(p.type.name()))
              .append(",\"x\":").append(JsonUtil.num(p.x))
              .append(",\"y\":").append(JsonUtil.num(p.y)).append('}');
        }
        sb.append(']');

        // Hazards
        sb.append(",\"hazards\":[");
        for (int i = 0; i < hazards.size(); i++) {
            HazardState h = hazards.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(h.id))
              .append(",\"type\":").append(JsonUtil.escape(h.type.name()))
              .append(",\"x\":").append(JsonUtil.num(h.x))
              .append(",\"y\":").append(JsonUtil.num(h.y))
              .append(",\"endX\":").append(JsonUtil.num(h.endX))
              .append(",\"endY\":").append(JsonUtil.num(h.endY))
              .append(",\"radius\":").append(JsonUtil.num(h.radius))
              .append(",\"active\":").append(h.active)
              .append(",\"ticksUntilActive\":").append(h.ticksUntilActive)
              .append(",\"disabled\":").append(h.disabledTicks > 0).append('}');
        }
        sb.append(']');

        // Projectiles
        sb.append(",\"projectiles\":[");
        for (int i = 0; i < projectiles.size(); i++) {
            ProjectileState p = projectiles.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(p.id))
              .append(",\"x\":").append(JsonUtil.num(p.x))
              .append(",\"y\":").append(JsonUtil.num(p.y))
              .append(",\"vx\":").append(JsonUtil.num(p.vx))
              .append(",\"vy\":").append(JsonUtil.num(p.vy))
              .append(",\"fromHero\":").append(p.fromHero)
              .append(",\"radius\":").append(JsonUtil.num(p.radius)).append('}');
        }
        sb.append(']');

        // Switches
        sb.append(",\"switches\":[");
        for (int i = 0; i < switches.size(); i++) {
            SwitchState s = switches.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(s.id))
              .append(",\"label\":").append(JsonUtil.escape(s.label))
              .append(",\"effectType\":").append(JsonUtil.escape(s.effectType))
              .append(",\"x\":").append(JsonUtil.num(s.x))
              .append(",\"y\":").append(JsonUtil.num(s.y))
              .append(",\"ready\":").append(s.cooldown == 0)
              .append(",\"cooldown\":").append(s.cooldown)
              .append(",\"maxCooldown\":").append(s.maxCooldown).append('}');
        }
        sb.append(']');

        // Events
        sb.append(",\"events\":[");
        for (int i = 0; i < tickEvents.size(); i++) {
            VisualEvent ev = tickEvents.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"type\":").append(JsonUtil.escape(ev.type))
              .append(",\"x\":").append(JsonUtil.num(ev.x))
              .append(",\"y\":").append(JsonUtil.num(ev.y))
              .append(",\"a\":").append(JsonUtil.num(ev.a))
              .append(",\"b\":").append(JsonUtil.num(ev.b))
              .append(",\"color\":").append(JsonUtil.escape(ev.color))
              .append(",\"text\":").append(JsonUtil.escape(ev.text)).append('}');
        }
        sb.append(']');

        // Debug shapes
        sb.append(",\"debug\":[");
        for (int i = 0; i < tickDebug.size(); i++) {
            DebugShape d = tickDebug.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"kind\":").append(JsonUtil.escape(d.kind))
              .append(",\"x1\":").append(JsonUtil.num(d.x1))
              .append(",\"y1\":").append(JsonUtil.num(d.y1))
              .append(",\"x2\":").append(JsonUtil.num(d.x2))
              .append(",\"y2\":").append(JsonUtil.num(d.y2))
              .append(",\"label\":").append(JsonUtil.escape(d.label))
              .append(",\"color\":").append(JsonUtil.escape(d.color)).append('}');
        }
        sb.append(']');

        // Logs
        sb.append(",\"logs\":[");
        for (int i = 0; i < tickLogs.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(JsonUtil.escape(tickLogs.get(i)));
        }
        sb.append(']');

        // Stats
        sb.append(",\"stats\":{")
          .append("\"kills\":").append(kills)
          .append(",\"damageDealt\":").append(totalDamageDealt)
          .append(",\"damageTaken\":").append(totalDamageTaken)
          .append(",\"potionsUsed\":").append(potionsUsed)
          .append(",\"abilitiesUsed\":").append(abilitiesUsed)
          .append(",\"xpEarned\":").append(xpEarned)
          .append('}');

        sb.append('}');
        return sb.toString();
    }

    // ---- Internal State Classes ----
    private static final class EnemyState {
        String id;
        EnemyType type;
        double x, y, vx, vy;
        double hp, maxHp;
        double speed, attackDamage, attackRange, radius;
        int attackCooldown, stunTicks, hitFlashTicks;
        int xpValue, phase;
        int patternIndex;
        boolean boss;
        double seed;
    }

    private static final class PickupState {
        String id;
        PickupType type;
        double x, y;
    }

    private static final class HazardState {
        String id;
        HazardType type;
        double x, y, endX, endY, radius, damage;
        int cycleTicks, activeTicks, phaseOffset, ticksUntilActive, disabledTicks;
        boolean permanent, active, exploded;
    }

    private static final class ProjectileState {
        String id;
        double x, y, vx, vy, damage, radius;
        boolean fromHero;
        int lifeTicks;
    }

    private static final class SwitchState {
        String id, label, effectType;
        double x, y;
        int cooldown, maxCooldown;
    }

    private record VisualEvent(String type, double x, double y, double a, double b, String color, String text) {}

    private record DebugShape(String kind, double x1, double y1, double x2, double y2, String label, String color) {}

    // ---- World & Hero API Implementations ----
    private final class WorldSnapshot implements World {
        private final List<Enemy> enemyList;
        private final List<Pickup> pickupList;
        private final List<Hazard> hazardList;
        private final List<Projectile> projList;
        private final List<EnvSwitch> switchList;

        WorldSnapshot(List<Enemy> e, List<Pickup> p, List<Hazard> h, List<Projectile> pr, List<EnvSwitch> sw) {
            this.enemyList = Collections.unmodifiableList(e);
            this.pickupList = Collections.unmodifiableList(p);
            this.hazardList = Collections.unmodifiableList(h);
            this.projList = Collections.unmodifiableList(pr);
            this.switchList = Collections.unmodifiableList(sw);
        }

        @Override public double width() { return ARENA_W; }
        @Override public double height() { return ARENA_H; }
        @Override public int tick() { return tick; }
        @Override public int floor() { return stage.floor(); }
        @Override public int wave() { return wave; }
        @Override public int totalWaves() { return stage.totalWaves(); }
        @Override public String stageName() { return stage.name(); }
        @Override public List<Enemy> enemies() { return enemyList; }

        @Override public Enemy nearestEnemy() {
            Enemy best = null;
            for (Enemy e : enemyList) {
                if (best == null || e.distanceToHero() < best.distanceToHero()) best = e;
            }
            return best;
        }

        @Override public Enemy lowestHpEnemy() {
            Enemy best = null;
            for (Enemy e : enemyList) {
                if (best == null || e.hp() < best.hp()) best = e;
            }
            return best;
        }

        @Override public Enemy boss() {
            for (Enemy e : enemyList) {
                if (e.boss()) return e;
            }
            return null;
        }

        @Override public List<Pickup> pickups() { return pickupList; }

        @Override public Pickup nearestPickup() {
            Pickup best = null;
            for (Pickup p : pickupList) {
                if (best == null || p.distanceToHero() < best.distanceToHero()) best = p;
            }
            return best;
        }

        @Override public Pickup nearestPickup(PickupType type) {
            Pickup best = null;
            for (Pickup p : pickupList) {
                if (p.type() == type && (best == null || p.distanceToHero() < best.distanceToHero())) best = p;
            }
            return best;
        }

        @Override public List<Hazard> hazards() { return hazardList; }

        @Override public List<Hazard> activeHazards() {
            return hazardList.stream().filter(h -> h.active() || h.ticksUntilActive() <= 16).toList();
        }

        @Override public List<Projectile> projectiles() { return projList; }

        @Override public List<Projectile> enemyProjectiles() {
            return projList.stream().filter(p -> !p.fromHero()).toList();
        }

        @Override public List<EnvSwitch> switches() { return switchList; }

        @Override public List<EnvSwitch> readySwitches() {
            return switchList.stream().filter(EnvSwitch::ready).toList();
        }

        @Override public boolean isWalkable(double x, double y) {
            if (x < WALL_MARGIN || x > ARENA_W - WALL_MARGIN || y < WALL_MARGIN || y > ARENA_H - WALL_MARGIN) {
                return false;
            }
            return !isInsideWall(x, y, HERO_RADIUS);
        }

        @Override public double distance(double x1, double y1, double x2, double y2) {
            return Math.hypot(x2 - x1, y2 - y1);
        }

        @Override public double dangerAt(double x, double y) {
            double danger = 0.0;
            for (HazardState h : hazards) {
                if (h.disabledTicks > 0) continue;
                double d = distanceToHazard(h, x, y);
                if (d <= h.radius + 26) {
                    if (h.active) danger += h.damage * 2.0;
                    else if (h.ticksUntilActive <= 22) danger += h.damage * 1.2;
                }
            }
            for (ProjectileState p : projectiles) {
                if (p.fromHero) continue;
                // Check current & next 4 ticks along bullet trajectory
                for (int t = 0; t <= 5; t++) {
                    double px = p.x + p.vx * t;
                    double py = p.y + p.vy * t;
                    if (Math.hypot(px - x, py - y) <= p.radius + HERO_RADIUS + 8) {
                        danger += p.damage * 1.5;
                        break;
                    }
                }
            }
            return danger;
        }

        @Override public boolean isPointSafe(double x, double y) {
            return isWalkable(x, y) && dangerAt(x, y) < 1.0;
        }
    }

    private final class HeroCommandProxy implements Hero {
        boolean hasMove = false;
        double moveDx = 0, moveDy = 0;
        Ability requestedAbility = null;
        double abilityTargetX = Double.NaN, abilityTargetY = Double.NaN;
        Direction abilityDir = null;
        PotionType requestedPotion = null;
        boolean requestedInteract = false;

        @Override public double x() { return heroX; }
        @Override public double y() { return heroY; }
        @Override public double hp() { return heroHp; }
        @Override public double maxHp() { return heroMaxHp; }
        @Override public double hpPercent() { return heroMaxHp > 0 ? (heroHp / heroMaxHp) * 100.0 : 0.0; }
        @Override public double energy() { return heroEnergy; }
        @Override public double maxEnergy() { return heroMaxEnergy; }
        @Override public double shield() { return heroShield; }
        @Override public int level() { return heroLevel; }
        @Override public int xp() { return heroXp; }
        @Override public int xpToNextLevel() { return heroXpToNext; }
        @Override public double facingAngle() { return heroFacing; }
        @Override public double attackPower() { return currentAttackPower(); }
        @Override public double moveSpeed() { return currentHeroSpeed(); }
        @Override public int potionCount(PotionType type) { return potions.getOrDefault(type, 0); }
        @Override public boolean isUnlocked(Ability ability) { return isAbilityUnlocked(ability); }
        @Override public boolean canUse(Ability ability) {
            return isAbilityUnlocked(ability) && cooldowns.get(ability) == 0 && heroEnergy >= ability.energyCost;
        }
        @Override public int cooldown(Ability ability) { return cooldowns.get(ability); }
        @Override public boolean isOverclocked() { return overclockTicks > 0; }
        @Override public boolean isOverdrive() { return overdriveTicks > 0; }
        @Override public boolean isInvulnerable() { return invulnTicks > 0; }

        @Override public void move(Direction dir) {
            if (dir == null || dir == Direction.NONE) { stop(); return; }
            hasMove = true;
            moveDx = dir.dx;
            moveDy = dir.dy;
        }

        @Override public void move(double dx, double dy) {
            hasMove = true;
            moveDx = dx;
            moveDy = dy;
        }

        @Override public void moveToward(double x, double y) {
            move(x - heroX, y - heroY);
        }

        @Override public void moveToward(Enemy enemy) {
            if (enemy != null) moveToward(enemy.x(), enemy.y());
        }

        @Override public void moveToward(Pickup pickup) {
            if (pickup != null) moveToward(pickup.x(), pickup.y());
        }

        @Override public void moveToward(EnvSwitch pylon) {
            if (pylon != null) moveToward(pylon.x(), pylon.y());
        }

        @Override public void moveAwayFrom(double x, double y) {
            move(heroX - x, heroY - y);
        }

        @Override public void moveAwayFrom(Enemy enemy) {
            if (enemy != null) moveAwayFrom(enemy.x(), enemy.y());
        }

        @Override public void stop() {
            hasMove = false;
            moveDx = 0;
            moveDy = 0;
        }

        @Override public void strike() {
            requestedAbility = Ability.STRIKE;
            abilityTargetX = Double.NaN;
            abilityTargetY = Double.NaN;
        }

        @Override public void attack(Enemy enemy) {
            requestedAbility = Ability.STRIKE;
            if (enemy != null) {
                abilityTargetX = enemy.x();
                abilityTargetY = enemy.y();
            }
        }

        @Override public void dash(Direction dir) {
            requestedAbility = Ability.PHASE_DASH;
            abilityDir = dir;
            abilityTargetX = Double.NaN;
            abilityTargetY = Double.NaN;
        }

        @Override public void dashToward(double x, double y) {
            requestedAbility = Ability.PHASE_DASH;
            abilityDir = null;
            abilityTargetX = x;
            abilityTargetY = y;
        }

        @Override public void dashAwayFrom(double x, double y) {
            dashToward(heroX + (heroX - x), heroY + (heroY - y));
        }

        @Override public void fireBolt(double targetX, double targetY) {
            requestedAbility = Ability.PLASMA_BOLT;
            abilityTargetX = targetX;
            abilityTargetY = targetY;
        }

        @Override public void fireBolt(Enemy enemy) {
            if (enemy != null) fireBolt(enemy.x(), enemy.y());
        }

        @Override public void activateShield() {
            requestedAbility = Ability.AEGIS_SHIELD;
        }

        @Override public void castEmpNova() {
            requestedAbility = Ability.EMP_NOVA;
        }

        @Override public void castOverdrive() {
            requestedAbility = Ability.OVERDRIVE;
        }

        @Override public void drinkPotion(PotionType type) {
            requestedPotion = type;
        }

        @Override public void interact() {
            requestedInteract = true;
        }

        @Override public void log(String message) {
            if (message != null && tickLogs.size() < 12) {
                tickLogs.add("[T" + tick + "] " + message);
            }
        }

        @Override public void drawLine(double x1, double y1, double x2, double y2, String color) {
            if (tickDebug.size() < 24) {
                tickDebug.add(new DebugShape("line", x1, y1, x2, y2, "", color != null ? color : "#05d9e8"));
            }
        }

        @Override public void drawMarker(double x, double y, String label, String color) {
            if (tickDebug.size() < 24) {
                tickDebug.add(new DebugShape("marker", x, y, 0, 0, label != null ? label : "", color != null ? color : "#f9c80e"));
            }
        }
    }
}
