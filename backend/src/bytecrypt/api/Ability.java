package bytecrypt.api;

public enum Ability {
    STRIKE(1, 0, 10, "Cyber-Blade Strike", "Melee arc slash hitting enemies within 64px"),
    PHASE_DASH(2, 20, 40, "Phase Dash", "Blink 125px through hazards & bullets with brief invulnerability"),
    PLASMA_BOLT(3, 16, 14, "Plasma Bolt", "Fire a high-speed neon projectile toward a target"),
    AEGIS_SHIELD(4, 28, 100, "Aegis Shield", "Deploy an energy barrier absorbing 70 incoming damage"),
    EMP_NOVA(5, 38, 130, "EMP Nova", "165px shockwave dealing AoE damage, stunning bots & disabling traps"),
    OVERDRIVE(6, 48, 170, "Overdrive Core", "100 ticks of +50% speed, +60% damage, and rapid cooldowns");

    public final int requiredLevel;
    public final int energyCost;
    public final int cooldownTicks;
    public final String displayName;
    public final String description;

    Ability(int requiredLevel, int energyCost, int cooldownTicks, String displayName, String description) {
        this.requiredLevel = requiredLevel;
        this.energyCost = energyCost;
        this.cooldownTicks = cooldownTicks;
        this.displayName = displayName;
        this.description = description;
    }
}
