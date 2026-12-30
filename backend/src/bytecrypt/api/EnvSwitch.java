package bytecrypt.api;

public record EnvSwitch(
    String id,
    String label,
    String effectType,
    double x,
    double y,
    boolean ready,
    int cooldownTicks,
    double distanceToHero
) {}
