package bytecrypt.api;

public record Projectile(
    String id,
    double x,
    double y,
    double vx,
    double vy,
    boolean fromHero,
    double damage,
    double radius,
    double distanceToHero
) {}
