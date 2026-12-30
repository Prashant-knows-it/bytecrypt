package bytecrypt.api;

import java.util.List;

public interface World {
    double width();
    double height();
    int tick();
    int floor();
    int wave();
    int totalWaves();
    String stageName();

    List<Enemy> enemies();
    Enemy nearestEnemy();
    Enemy lowestHpEnemy();
    Enemy boss();

    List<Pickup> pickups();
    Pickup nearestPickup();
    Pickup nearestPickup(PickupType type);

    List<Hazard> hazards();
    List<Hazard> activeHazards();

    List<Projectile> projectiles();
    List<Projectile> enemyProjectiles();

    List<EnvSwitch> switches();
    List<EnvSwitch> readySwitches();

    boolean isWalkable(double x, double y);
    double distance(double x1, double y1, double x2, double y2);
    double dangerAt(double x, double y);
    boolean isPointSafe(double x, double y);
}
