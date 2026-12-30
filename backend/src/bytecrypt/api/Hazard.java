package bytecrypt.api;

public record Hazard(
    String id,
    HazardType type,
    double x,
    double y,
    double endX,
    double endY,
    double radius,
    boolean active,
    int ticksUntilActive,
    double damage,
    double distanceToHero
) {}
