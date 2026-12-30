package bytecrypt.api;

public record Pickup(
    String id,
    PickupType type,
    double x,
    double y,
    double distanceToHero
) {}
