package bytecrypt.engine;

import bytecrypt.api.*;
import bytecrypt.server.CodePresets;
import java.util.*;

public final class StageDefinitions {
    public static final double ARENA_WIDTH = 960.0;
    public static final double ARENA_HEIGHT = 600.0;

    public record WallRect(double x, double y, double w, double h) {}
    public record EnemySpawn(EnemyType type, double x, double y) {}
    public record PickupSpawn(PickupType type, double x, double y) {}
    public record HazardSpawn(
        HazardType type, double x, double y, double endX, double endY,
        double radius, int cycleTicks, int activeTicks, int phaseOffset, double damage
    ) {}
    public record SwitchSpawn(String label, String effectType, double x, double y, int cooldownTicks) {}
    public record CommandTip(String code, String explain, boolean topOfTick) {}

    public record StageConfig(
        int floor,
        String name,
        String conceptTag,
        String goalText,
        String hintText,
        String winCondition, // "PORTAL", "PICKUPS", "ELIMINATE", "ENDLESS"
        double portalX,
        double portalY,
        boolean showHpBar,
        boolean showEnergyBar,
        boolean showPotions,
        boolean showAbilities,
        int startHealthPotions,
        int startEnergyPotions,
        int startOverclockPotions,
        int unlockedUpToLevel,
        boolean endless,
        int totalWaves,
        double heroStartX,
        double heroStartY,
        List<CommandTip> commands,
        String starterCode,
        String solutionCode,
        List<WallRect> walls,
        List<HazardSpawn> hazards,
        List<SwitchSpawn> switches,
        List<PickupSpawn> initialPickups,
        List<List<EnemySpawn>> waves
    ) {}

    private static final List<StageConfig> STAGES = List.of(
        // LEVEL 1: First Step — Movement
        new StageConfig(
            1,
            "First Step",
            "MOVEMENT",
            "Move right into the glowing green GOAL PORTAL.",
            "Inside tick(), call hero.move(Direction.EAST); to walk right every tick.",
            "PORTAL",
            760, 300,
            false, false, false, false,
            0, 0, 0, 1,
            false, 1,
            180, 300,
            List.of(
                new CommandTip("hero.move(Direction.EAST);", "Walk right every tick", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Move right (EAST) toward the Goal Portal

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    hero.move(Direction.EAST);
                }
            }
            """,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(List.of())
        ),

        // LEVEL 2: Find & Collect — Sensors
        new StageConfig(
            2,
            "Find & Collect",
            "SENSORS",
            "Collect all 3 glowing XP Crystals scattered across the arena.",
            "Check if (item != null) { hero.moveToward(item); } to walk to each crystal.",
            "PICKUPS",
            -1, -1,
            false, false, false, false,
            0, 0, 0, 1,
            false, 1,
            160, 300,
            List.of(
                new CommandTip("Pickup item = world.nearestPickup();", "Find the closest crystal", false),
                new CommandTip("hero.moveToward(item);", "Walk toward a Pickup, Enemy, or Pylon", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Collect all 3 crystals

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    Pickup item = world.nearestPickup();
                    if (item != null) {
                        hero.moveToward(item);
                    }
                }
            }
            """,
            List.of(
                new WallRect(455, 240, 50, 120)
            ),
            List.of(),
            List.of(),
            List.of(
                new PickupSpawn(PickupType.XP_SHARD, 340, 130),
                new PickupSpawn(PickupType.XP_SHARD, 720, 160),
                new PickupSpawn(PickupType.XP_SHARD, 640, 470)
            ),
            List.of(List.of())
        ),

        // LEVEL 3: First Strike — Combat
        new StageConfig(
            3,
            "First Strike",
            "COMBAT",
            "Close in on the Scout Drone and destroy it with your Cyber-Blade.",
            "When foe.distanceToHero() <= 55, call hero.attack(foe);",
            "ELIMINATE",
            -1, -1,
            true, false, false, true,
            0, 0, 0, 1,
            false, 1,
            180, 300,
            List.of(
                new CommandTip("Enemy foe = world.nearestEnemy();", "Find the closest enemy", false),
                new CommandTip("hero.attack(foe);", "Melee slash (range ~68px)", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Destroy the Scout Drone

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    Enemy foe = world.nearestEnemy();
                    if (foe == null) return;

                    if (foe.distanceToHero() > 55) {
                        hero.moveToward(foe);
                    } else {
                        hero.attack(foe);
                    }
                }
            }
            """,
            List.of(),
            List.of(),
            List.of(),
            List.of(
                new PickupSpawn(PickupType.POWER_CORE, 440, 300)
            ),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.SCOUT_DRONE, 720, 300)
                )
            )
        ),

        // LEVEL 4: Drink to Survive — Potions (requires Health Potions to survive 5-bot ambush!)
        new StageConfig(
            4,
            "Drink to Survive",
            "POTIONS",
            "Survive the 5-bot ambush! Code your hero to drink Health Potions when HP drops.",
            "At the top of tick(), check hero.hpPercent() < 60 && hero.potionCount(PotionType.HEALTH) > 0 and call hero.drinkPotion(PotionType.HEALTH);",
            "ELIMINATE",
            -1, -1,
            true, false, true, true,
            3, 0, 0, 1,
            false, 1,
            160, 300,
            List.of(
                new CommandTip("hero.drinkPotion(PotionType.HEALTH);", "Restores +58 HP (check hero.hpPercent() & hero.potionCount(...))", true)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Survive the ambush using Health Potions

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    if (hero.hpPercent() < 60 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    }

                    Enemy foe = world.nearestEnemy();
                    if (foe == null) return;

                    if (foe.distanceToHero() > 55) {
                        hero.moveToward(foe);
                    } else {
                        hero.attack(foe);
                    }
                }
            }
            """,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.TURRET, 760, 110),
                    new EnemySpawn(EnemyType.TURRET, 830, 300),
                    new EnemySpawn(EnemyType.TURRET, 760, 490),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 670, 300),
                    new EnemySpawn(EnemyType.STALKER, 560, 160),
                    new EnemySpawn(EnemyType.STALKER, 560, 440)
                )
            )
        ),

        // LEVEL 5: Phase Dash — Dual Laser Firewall (walking through burns you; Phase Dash blinks cleanly!)
        new StageConfig(
            5,
            "Phase Dash",
            "DASH & LASERS",
            "Twin high-voltage lasers guard the arena! Phase Dash through danger and clear the bots.",
            "Check if (world.dangerAt(hero.x(), hero.y()) > 0 && hero.canUse(Ability.PHASE_DASH)) and call hero.dashToward(foe.x(), foe.y());",
            "ELIMINATE",
            -1, -1,
            true, true, true, true,
            2, 1, 0, 2,
            false, 1,
            130, 300,
            List.of(
                new CommandTip("hero.dash(Direction.EAST);", "Blink 130px with invulnerability (check world.dangerAt(x, y) & hero.canUse(Ability.PHASE_DASH))", true)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Phase Dash past the lasers and defeat the bots

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    if (hero.hpPercent() < 60 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    }

                    Enemy foe = world.nearestEnemy();
                    if (foe == null) return;

                    if (world.dangerAt(hero.x(), hero.y()) > 0 && hero.canUse(Ability.PHASE_DASH)) {
                        hero.dashToward(foe.x(), foe.y());
                        return;
                    }

                    if (foe.distanceToHero() > 55) {
                        hero.moveToward(foe);
                    } else {
                        hero.attack(foe);
                    }
                }
            }
            """,
            List.of(),
            List.of(
                new HazardSpawn(HazardType.LASER_BEAM, 390, 20, 390, 580, 22, 9999, 9999, 0, 75),
                new HazardSpawn(HazardType.LASER_BEAM, 445, 20, 445, 580, 22, 9999, 9999, 0, 75)
            ),
            List.of(),
            List.of(
                new PickupSpawn(PickupType.ENERGY_POTION, 250, 300)
            ),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.TURRET, 760, 160),
                    new EnemySpawn(EnemyType.TURRET, 760, 440),
                    new EnemySpawn(EnemyType.STALKER, 680, 300)
                )
            )
        ),

        // LEVEL 6: Plasma & Pylons — Ranged Fire + Shock Pylon (starter melee gets shredded by turrets!)
        new StageConfig(
            6,
            "Plasma & Pylons",
            "RANGED & WORLD",
            "Turrets lock on from afar! Fire ranged Plasma Bolts and trigger the center Shock Pylon.",
            "Trigger ready switches with hero.interact() when within 75px, and fire hero.fireBolt(foe) when foe.distanceToHero() > 80.",
            "ELIMINATE",
            -1, -1,
            true, true, true, true,
            2, 2, 1, 3,
            false, 2,
            140, 300,
            List.of(
                new CommandTip("hero.interact();", "Trigger nearby ready Pylon (<75px from world.readySwitches())", true),
                new CommandTip("hero.fireBolt(foe);", "Fire ranged Plasma Bolt (Ability.PLASMA_BOLT)", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Use Plasma Bolt & the center Shock Pylon to clear both waves

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    if (hero.hpPercent() < 60 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    }
                    if (hero.energy() < 25 && hero.potionCount(PotionType.ENERGY) > 0) {
                        hero.drinkPotion(PotionType.ENERGY);
                    }

                    for (EnvSwitch sw : world.readySwitches()) {
                        if (sw.distanceToHero() < 75) {
                            hero.interact();
                        } else if (sw.distanceToHero() < 260) {
                            hero.moveToward(sw);
                            return;
                        }
                    }

                    Enemy foe = world.nearestEnemy();
                    if (foe == null) return;

                    if (world.dangerAt(hero.x(), hero.y()) > 0 && hero.canUse(Ability.PHASE_DASH)) {
                        hero.dashToward(foe.x(), foe.y());
                        return;
                    }

                    if (hero.canUse(Ability.PLASMA_BOLT) && foe.distanceToHero() > 80) {
                        hero.fireBolt(foe);
                    }
                    if (foe.distanceToHero() > 60) {
                        hero.moveToward(foe);
                    } else {
                        hero.attack(foe);
                    }
                }
            }
            """,
            List.of(
                new WallRect(320, 140, 48, 92),
                new WallRect(320, 368, 48, 92)
            ),
            List.of(),
            List.of(
                new SwitchSpawn("SHOCK PYLON", "SHOCK_GRID", 480, 300, 130)
            ),
            List.of(
                new PickupSpawn(PickupType.SHIELD_ORB, 240, 300),
                new PickupSpawn(PickupType.POWER_CORE, 480, 110)
            ),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.TURRET, 830, 100),
                    new EnemySpawn(EnemyType.TURRET, 850, 240),
                    new EnemySpawn(EnemyType.TURRET, 850, 360),
                    new EnemySpawn(EnemyType.TURRET, 830, 500),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 700, 300)
                ),
                List.of(
                    new EnemySpawn(EnemyType.TURRET, 830, 120),
                    new EnemySpawn(EnemyType.TURRET, 830, 480),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 760, 200),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 760, 400)
                )
            )
        ),

        // LEVEL 7: Shield & EMP Nova (Heavy Golem swarm requires Shield + EMP + Overclock!)
        new StageConfig(
            7,
            "Shield & EMP",
            "DEFENSE & AOE",
            "Heavy Golems & swarm breach the vault! Deploy Aegis Shield and stun them with EMP Nova.",
            "Call hero.activateShield() when hero.shield() < 15, cast hero.castEmpNova() when enemies are within 165px, and drink Overclock!",
            "ELIMINATE",
            -1, -1,
            true, true, true, true,
            2, 2, 1, 5,
            false, 2,
            480, 300,
            List.of(
                new CommandTip("hero.activateShield();", "Deploy Aegis Shield (Ability.AEGIS_SHIELD)", true),
                new CommandTip("hero.castEmpNova();", "Radial stun + bullet clear (Ability.EMP_NOVA)", false),
                new CommandTip("hero.drinkPotion(PotionType.OVERCLOCK);", "+38% speed & +35% damage buff", true)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Use Aegis Shield & EMP Nova to survive the Heavy Golem swarm

                }
            }
            """,
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    if (hero.hpPercent() < 62 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    } else if (hero.energy() < 28 && hero.potionCount(PotionType.ENERGY) > 0) {
                        hero.drinkPotion(PotionType.ENERGY);
                    } else if (!hero.isOverclocked() && hero.potionCount(PotionType.OVERCLOCK) > 0) {
                        hero.drinkPotion(PotionType.OVERCLOCK);
                    }

                    if (hero.canUse(Ability.AEGIS_SHIELD) && hero.shield() < 15) {
                        hero.activateShield();
                    }

                    for (EnvSwitch sw : world.readySwitches()) {
                        if (sw.distanceToHero() < 75) hero.interact();
                    }

                    Enemy foe = world.nearestEnemy();
                    if (foe == null) return;

                    if (hero.canUse(Ability.EMP_NOVA) && foe.distanceToHero() < 165) {
                        hero.castEmpNova();
                    } else if (world.dangerAt(hero.x(), hero.y()) > 0 && hero.canUse(Ability.PHASE_DASH)) {
                        hero.dashAwayFrom(foe.x(), foe.y());
                        return;
                    } else if (hero.canUse(Ability.PLASMA_BOLT) && foe.distanceToHero() > 80) {
                        hero.fireBolt(foe);
                    }

                    if (foe.distanceToHero() > 60) {
                        hero.moveToward(foe);
                    } else {
                        hero.attack(foe);
                    }
                }
            }
            """,
            List.of(
                new WallRect(230, 240, 48, 120),
                new WallRect(682, 240, 48, 120)
            ),
            List.of(
                new HazardSpawn(HazardType.LASER_BEAM, 140, 150, 820, 150, 16, 130, 38, 0, 16),
                new HazardSpawn(HazardType.LASER_BEAM, 140, 450, 820, 450, 16, 130, 38, 65, 16)
            ),
            List.of(
                new SwitchSpawn("SHOCK PYLON", "SHOCK_GRID", 480, 95, 140),
                new SwitchSpawn("HEAL NODE", "HEAL_STATION", 480, 505, 180)
            ),
            List.of(
                new PickupSpawn(PickupType.POWER_CORE, 360, 300),
                new PickupSpawn(PickupType.HEALTH_POTION, 600, 300)
            ),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.TURRET, 120, 100),
                    new EnemySpawn(EnemyType.TURRET, 840, 100),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 160, 480),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 800, 480),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 480, 530)
                ),
                List.of(
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 150, 240),
                    new EnemySpawn(EnemyType.HEAVY_GOLEM, 810, 240),
                    new EnemySpawn(EnemyType.TURRET, 120, 500),
                    new EnemySpawn(EnemyType.TURRET, 840, 500),
                    new EnemySpawn(EnemyType.STALKER, 480, 90)
                )
            )
        ),

        // LEVEL 8: Boss Fight — The Null Warden (starter fails; Overdrive + Shield + EMP + Dash conquers Boss!)
        new StageConfig(
            8,
            "The Null Warden",
            "FINAL BOSS",
            "Defeat the 3-phase NULL WARDEN boss using Overdrive, Shield, EMP & Phase Dash!",
            "Cast hero.castOverdrive(), shield up, clear bullet rings with hero.castEmpNova(), dodge slams with Phase Dash, and trigger the center Shock Pylon!",
            "ELIMINATE",
            -1, -1,
            true, true, true, true,
            3, 2, 2, 6,
            false, 1,
            150, 300,
            List.of(
                new CommandTip("hero.castOverdrive();", "Lv 6 Ultimate: speed, damage & 2x cooldowns (Ability.OVERDRIVE)", true),
                new CommandTip("Enemy boss = world.boss();", "Reference the Null Warden directly", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Defeat the 3-phase Null Warden boss!

                }
            }
            """,
            CodePresets.ALL.get(2).code(),
            List.of(
                new WallRect(290, 145, 44, 88),
                new WallRect(290, 367, 44, 88)
            ),
            List.of(
                new HazardSpawn(HazardType.SPIKE_TRAP, 480, 110, 480, 110, 38, 120, 40, 0, 15),
                new HazardSpawn(HazardType.SPIKE_TRAP, 480, 490, 480, 490, 38, 120, 40, 60, 15)
            ),
            List.of(
                new SwitchSpawn("SHOCK PYLON", "SHOCK_GRID", 480, 300, 150),
                new SwitchSpawn("SHIELD GEN", "SHIELD_GEN", 130, 100, 170),
                new SwitchSpawn("HEAL NODE", "HEAL_STATION", 130, 500, 190)
            ),
            List.of(
                new PickupSpawn(PickupType.OVERCLOCK_POTION, 230, 300),
                new PickupSpawn(PickupType.POWER_CORE, 480, 70),
                new PickupSpawn(PickupType.SPEED_NODE, 480, 530)
            ),
            List.of(
                List.of(
                    new EnemySpawn(EnemyType.NULL_WARDEN, 760, 300),
                    new EnemySpawn(EnemyType.SCOUT_DRONE, 700, 160),
                    new EnemySpawn(EnemyType.SCOUT_DRONE, 700, 440)
                )
            )
        ),

        // LEVEL 9: Endless Arena — High-Score Survival Sandbox
        new StageConfig(
            9,
            "Endless Arena",
            "HIGH SCORE ∞",
            "Post-boss survival benchmark: waves scale infinitely (+14% enemy HP/wave). Beat your Best Wave!",
            "Combine pickup routing, bullet dodging via world.dangerAt(), pylon triggers, and Overdrive burst cycles.",
            "ENDLESS",
            -1, -1,
            true, true, true, true,
            3, 2, 2, 6,
            true, 999,
            480, 300,
            List.of(
                new CommandTip("world.isPointSafe(x, y)", "Check if a coordinate is walkable and hazard-free", false),
                new CommandTip("hero.drawLine(hero.x(), hero.y(), x, y, \"#05d9e8\");", "Draw custom targeting vectors on the arena", false)
            ),
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {
                @Override
                public void tick(Hero hero, World world) {
                    // Build your ultimate Endless survival AI!

                }
            }
            """,
            CodePresets.ALL.get(2).code(),
            List.of(
                new WallRect(260, 160, 48, 86),
                new WallRect(652, 160, 48, 86),
                new WallRect(260, 354, 48, 86),
                new WallRect(652, 354, 48, 86)
            ),
            List.of(
                new HazardSpawn(HazardType.LASER_BEAM, 480, 50, 480, 220, 16, 130, 40, 0, 16),
                new HazardSpawn(HazardType.LASER_BEAM, 480, 380, 480, 550, 16, 130, 40, 65, 16)
            ),
            List.of(
                new SwitchSpawn("SHOCK PYLON", "SHOCK_GRID", 480, 300, 150),
                new SwitchSpawn("HEAL NODE", "HEAL_STATION", 120, 300, 200),
                new SwitchSpawn("SHIELD GEN", "SHIELD_GEN", 840, 300, 180)
            ),
            List.of(
                new PickupSpawn(PickupType.POWER_CORE, 360, 110),
                new PickupSpawn(PickupType.SPEED_NODE, 600, 490),
                new PickupSpawn(PickupType.HEALTH_POTION, 360, 490),
                new PickupSpawn(PickupType.OVERCLOCK_POTION, 600, 110)
            ),
            List.of()
        )
    );

    public static List<StageConfig> all() {
        return STAGES;
    }

    public static StageConfig get(int floor) {
        for (StageConfig s : STAGES) {
            if (s.floor() == floor) return s;
        }
        return STAGES.get(0);
    }

    public static String toJsonList() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < STAGES.size(); i++) {
            StageConfig s = STAGES.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"floor\":").append(s.floor())
              .append(",\"name\":").append(JsonUtil.escape(s.name()))
              .append(",\"conceptTag\":").append(JsonUtil.escape(s.conceptTag()))
              .append(",\"goalText\":").append(JsonUtil.escape(s.goalText()))
              .append(",\"hintText\":").append(JsonUtil.escape(s.hintText()))
              .append(",\"winCondition\":").append(JsonUtil.escape(s.winCondition()))
              .append(",\"showHpBar\":").append(s.showHpBar())
              .append(",\"showEnergyBar\":").append(s.showEnergyBar())
              .append(",\"showPotions\":").append(s.showPotions())
              .append(",\"showAbilities\":").append(s.showAbilities())
              .append(",\"unlockedUpToLevel\":").append(s.unlockedUpToLevel())
              .append(",\"endless\":").append(s.endless())
              .append(",\"totalWaves\":").append(s.totalWaves())
              .append(",\"starterCode\":").append(JsonUtil.escape(s.starterCode()))
              .append(",\"solutionCode\":").append(JsonUtil.escape(s.solutionCode()))
              .append(",\"commands\":[");
            for (int j = 0; j < s.commands().size(); j++) {
                CommandTip tip = s.commands().get(j);
                if (j > 0) sb.append(',');
                sb.append("{\"code\":").append(JsonUtil.escape(tip.code()))
                  .append(",\"explain\":").append(JsonUtil.escape(tip.explain()))
                  .append(",\"topOfTick\":").append(tip.topOfTick()).append('}');
            }
            sb.append("]}");
        }
        sb.append(']');
        return sb.toString();
    }
}
