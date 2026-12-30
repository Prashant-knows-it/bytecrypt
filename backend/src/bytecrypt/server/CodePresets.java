package bytecrypt.server;

import bytecrypt.engine.JsonUtil;
import java.util.*;

public final class CodePresets {
    public record Preset(String id, String name, String badge, String description, String code) {}

    public static final List<Preset> ALL = List.of(
        new Preset(
            "starter",
            "Starter Runner",
            "LV 1+",
            "Clean combat loop: heals with potions, triggers shock pylons, collects upgrades, and slashes enemies.",
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {

                @Override
                public void onInit(Hero hero, World world) {
                    hero.log("Neural link online // Sector " + world.floor() + ": " + world.stageName());
                }

                @Override
                public void tick(Hero hero, World world) {
                    // 1. Auto-potion survival
                    if (hero.hpPercent() < 55 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                        hero.log("Drinking Health Vial!");
                    }
                    if (hero.energy() < 25 && hero.potionCount(PotionType.ENERGY) > 0) {
                        hero.drinkPotion(PotionType.ENERGY);
                    }

                    // 2. Activate ready arena pylons when nearby
                    for (EnvSwitch pylon : world.readySwitches()) {
                        if (pylon.distanceToHero() < 75 && !world.enemies().isEmpty()) {
                            hero.interact();
                            hero.log("Triggered " + pylon.label() + "!");
                        } else if (pylon.distanceToHero() < 150 && world.enemies().size() >= 2
                                && pylon.effectType().equals("SHOCK_GRID")) {
                            hero.moveToward(pylon);
                            hero.drawLine(hero.x(), hero.y(), pylon.x(), pylon.y(), "#05d9e8");
                            return;
                        }
                    }

                    // 3. Grab nearby power-ups & potions
                    Pickup loot = world.nearestPickup();
                    if (loot != null && loot.distanceToHero() < 145) {
                        hero.moveToward(loot);
                        hero.drawMarker(loot.x(), loot.y(), "LOOT", "#00ff9f");
                        return;
                    }

                    // 4. Engage nearest enemy
                    Enemy target = world.nearestEnemy();
                    if (target == null) {
                        hero.moveToward(world.width() / 2, world.height() / 2);
                        return;
                    }

                    hero.drawLine(hero.x(), hero.y(), target.x(), target.y(), "#ff2a6d");

                    // Use unlocked abilities!
                    if (hero.canUse(Ability.EMP_NOVA) && target.distanceToHero() < 145) {
                        hero.castEmpNova();
                    } else if (hero.canUse(Ability.AEGIS_SHIELD) && hero.shield() < 15 && target.distanceToHero() < 220) {
                        hero.activateShield();
                    } else if (hero.canUse(Ability.PLASMA_BOLT) && target.distanceToHero() > 95) {
                        hero.fireBolt(target);
                    }

                    // Close in & strike with cyber-blade
                    if (target.distanceToHero() > 54) {
                        hero.moveToward(target);
                    } else {
                        hero.attack(target);
                    }
                }
            }
            """
        ),
        new Preset(
            "tactical",
            "Hazard Dodger",
            "LV 2–3+",
            "Uses dangerAt() spatial scanning to sidestep lasers & bullets, blinks with Phase Dash, and kites with Plasma Bolt.",
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {

                @Override
                public void tick(Hero hero, World world) {
                    // Potions & Overclock buff
                    if (hero.hpPercent() < 60 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    } else if (!hero.isOverclocked() && hero.potionCount(PotionType.OVERCLOCK) > 0
                            && world.enemies().size() >= 2) {
                        hero.drinkPotion(PotionType.OVERCLOCK);
                        hero.log("Overclock Serum active!");
                    } else if (hero.energy() < 22 && hero.potionCount(PotionType.ENERGY) > 0) {
                        hero.drinkPotion(PotionType.ENERGY);
                    }

                    // 1. Danger scanner — dodge active lasers, slams & enemy bolts!
                    double myDanger = world.dangerAt(hero.x(), hero.y());
                    if (myDanger > 0) {
                        Direction bestDir = findSafestDirection(hero, world);
                        hero.drawMarker(hero.x(), hero.y() - 26, "EVADE!", "#f9c80e");
                        if (myDanger >= 24 && hero.canUse(Ability.PHASE_DASH)) {
                            hero.dash(bestDir);
                            hero.log("Phase-dashed out of danger!");
                        } else {
                            hero.move(bestDir);
                        }
                        Enemy e = world.nearestEnemy();
                        if (e != null && hero.canUse(Ability.PLASMA_BOLT)) {
                            hero.fireBolt(e);
                        }
                        return;
                    }

                    // 2. Pylon interaction
                    for (EnvSwitch sw : world.readySwitches()) {
                        if (sw.distanceToHero() < 75) {
                            hero.interact();
                        }
                    }

                    // 3. Pick up nearby upgrades safely
                    Pickup loot = world.nearestPickup();
                    if (loot != null && loot.distanceToHero() < 180 && world.isPointSafe(loot.x(), loot.y())) {
                        hero.moveToward(loot);
                        hero.drawLine(hero.x(), hero.y(), loot.x(), loot.y(), "#00ff9f");
                        return;
                    }

                    // 4. Tactical kiting & ability rotation
                    Enemy target = world.nearestEnemy();
                    if (target == null) return;

                    hero.drawLine(hero.x(), hero.y(), target.x(), target.y(), "#05d9e8");

                    if (hero.canUse(Ability.AEGIS_SHIELD) && hero.shield() < 10) {
                        hero.activateShield();
                    } else if (hero.canUse(Ability.EMP_NOVA) && target.distanceToHero() < 150) {
                        hero.castEmpNova();
                    } else if (hero.canUse(Ability.PLASMA_BOLT) && target.distanceToHero() > 75) {
                        hero.fireBolt(target);
                    } else if (target.distanceToHero() <= 72) {
                        hero.attack(target);
                    }

                    // Strafe / kite distance based on unlocked Plasma Bolt
                    double preferredRange = hero.isUnlocked(Ability.PLASMA_BOLT) ? 155 : 46;
                    if (target.distanceToHero() < preferredRange - 25 && hero.isUnlocked(Ability.PLASMA_BOLT)) {
                        hero.moveAwayFrom(target);
                    } else if (target.distanceToHero() > preferredRange) {
                        // Only advance if step ahead is safe
                        double stepX = hero.x() + ((target.x() - hero.x()) / target.distanceToHero()) * 28;
                        double stepY = hero.y() + ((target.y() - hero.y()) / target.distanceToHero()) * 28;
                        if (world.dangerAt(stepX, stepY) == 0) {
                            hero.moveToward(target);
                        } else if (hero.canUse(Ability.PHASE_DASH)) {
                            hero.dashToward(target.x(), target.y());
                        }
                    }
                }

                private Direction findSafestDirection(Hero hero, World world) {
                    Direction best = Direction.NONE;
                    double bestScore = Double.POSITIVE_INFINITY;
                    for (Direction d : Direction.values()) {
                        if (d == Direction.NONE) continue;
                        double nx = hero.x() + d.dx * 55;
                        double ny = hero.y() + d.dy * 55;
                        if (!world.isWalkable(nx, ny)) continue;
                        double score = world.dangerAt(nx, ny);
                        if (score < bestScore) {
                            bestScore = score;
                            best = d;
                        }
                    }
                    return best;
                }
            }
            """
        ),
        new Preset(
            "warden_slayer",
            "Null Warden Slayer",
            "LV 5–6 BOSS",
            "Full endgame AI: vector-field bullet evasion, Overdrive burst cycles, EMP interrupts, Shield cycling & Shock Pylons.",
            """
            import bytecrypt.api.*;

            public class PlayerBrain implements HeroBrain {

                @Override
                public void onInit(Hero hero, World world) {
                    hero.log("WARDEN SLAYER v3.0 initialized.");
                }

                @Override
                public void tick(Hero hero, World world) {
                    // Instant potions
                    if (hero.hpPercent() < 62 && hero.potionCount(PotionType.HEALTH) > 0) {
                        hero.drinkPotion(PotionType.HEALTH);
                    } else if (hero.energy() < 32 && hero.potionCount(PotionType.ENERGY) > 0) {
                        hero.drinkPotion(PotionType.ENERGY);
                    } else if (!hero.isOverclocked() && hero.potionCount(PotionType.OVERCLOCK) > 0) {
                        hero.drinkPotion(PotionType.OVERCLOCK);
                    }

                    // Priority defensive/offensive cooldowns
                    Enemy boss = world.boss();
                    Enemy nearest = world.nearestEnemy();
                    Enemy target = (nearest != null && nearest.distanceToHero() < 150) ? nearest
                                 : (boss != null ? boss : nearest);

                    if (hero.canUse(Ability.OVERDRIVE) && target != null) {
                        hero.castOverdrive();
                        hero.log("OVERDRIVE ENGAGED!");
                    } else if (hero.canUse(Ability.AEGIS_SHIELD) && hero.shield() < 20) {
                        hero.activateShield();
                    } else if (hero.canUse(Ability.EMP_NOVA) && countNearbyEnemies(world, 165) >= 2) {
                        hero.castEmpNova();
                        hero.log("EMP NOVA shockwave!");
                    } else if (hero.canUse(Ability.EMP_NOVA) && world.enemyProjectiles().size() >= 6) {
                        hero.castEmpNova();
                        hero.log("EMP vaporized bullet storm!");
                    }

                    // Check shock/heal/shield pylons
                    EnvSwitch bestPylon = null;
                    for (EnvSwitch sw : world.readySwitches()) {
                        if (sw.distanceToHero() < 74) {
                            hero.interact();
                            hero.log("Activated " + sw.label());
                        } else if (sw.effectType().equals("SHOCK_GRID") && sw.distanceToHero() < 210 && target != null) {
                            bestPylon = sw;
                        } else if (sw.effectType().equals("HEAL_STATION") && hero.hpPercent() < 70 && sw.distanceToHero() < 240) {
                            bestPylon = sw;
                        }
                    }

                    // Compute steering vector: avoid hazards & projectiles + move to goal
                    double steerX = 0, steerY = 0;
                    double danger = world.dangerAt(hero.x(), hero.y());

                    if (danger > 0) {
                        Direction safe = safestStep(hero, world);
                        if (danger >= 26 && hero.canUse(Ability.PHASE_DASH)) {
                            hero.dash(safe);
                            return;
                        }
                        steerX += safe.dx * 3.0;
                        steerY += safe.dy * 3.0;
                        hero.drawMarker(hero.x(), hero.y() - 28, "DODGE", "#f9c80e");
                    } else if (bestPylon != null) {
                        steerX += (bestPylon.x() - hero.x());
                        steerY += (bestPylon.y() - hero.y());
                        hero.drawLine(hero.x(), hero.y(), bestPylon.x(), bestPylon.y(), "#05d9e8");
                    } else {
                        Pickup loot = world.nearestPickup();
                        if (loot != null && loot.distanceToHero() < 165 && world.isPointSafe(loot.x(), loot.y())) {
                            steerX += (loot.x() - hero.x());
                            steerY += (loot.y() - hero.y());
                        } else if (target != null) {
                            double ideal = target.boss() ? 190 : 120;
                            double dx = target.x() - hero.x();
                            double dy = target.y() - hero.y();
                            double dist = Math.max(1, target.distanceToHero());
                            if (dist > ideal + 25) {
                                steerX += dx / dist;
                                steerY += dy / dist;
                            } else if (dist < ideal - 25) {
                                steerX -= dx / dist;
                                steerY -= dy / dist;
                            } else {
                                // Orbit-strafe smoothly around boss/target
                                steerX += -dy / dist;
                                steerY += dx / dist;
                            }
                        }
                    }

                    if (Math.hypot(steerX, steerY) > 0.01) {
                        hero.move(steerX, steerY);
                    }

                    // Fire or slash target
                    if (target != null) {
                        hero.drawLine(hero.x(), hero.y(), target.x(), target.y(), "#d300c5");
                        if (target.distanceToHero() <= 72) {
                            hero.attack(target);
                        } else if (hero.canUse(Ability.PLASMA_BOLT)) {
                            hero.fireBolt(target);
                        }
                    }
                }

                private int countNearbyEnemies(World world, double radius) {
                    int c = 0;
                    for (Enemy e : world.enemies()) {
                        if (e.distanceToHero() <= radius) c++;
                    }
                    return c;
                }

                private Direction safestStep(Hero hero, World world) {
                    Direction best = Direction.EAST;
                    double lowest = Double.POSITIVE_INFINITY;
                    for (Direction d : Direction.values()) {
                        if (d == Direction.NONE) continue;
                        double nx = hero.x() + d.dx * 65;
                        double ny = hero.y() + d.dy * 65;
                        if (!world.isWalkable(nx, ny)) continue;
                        double score = world.dangerAt(nx, ny);
                        if (score < lowest) {
                            lowest = score;
                            best = d;
                        }
                    }
                    return best;
                }
            }
            """
        )
    );

    public static String toJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < ALL.size(); i++) {
            Preset p = ALL.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(JsonUtil.escape(p.id()))
              .append(",\"name\":").append(JsonUtil.escape(p.name()))
              .append(",\"badge\":").append(JsonUtil.escape(p.badge()))
              .append(",\"description\":").append(JsonUtil.escape(p.description()))
              .append(",\"code\":").append(JsonUtil.escape(p.code())).append('}');
        }
        sb.append(']');
        return sb.toString();
    }
}
