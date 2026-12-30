package bytecrypt.api;

public enum PotionType {
    HEALTH("Health Vial", "Restores 55 HP instantly"),
    ENERGY("Energy Cell", "Restores 65 Energy instantly"),
    OVERCLOCK("Overclock Serum", "+40% speed & +35% damage for 80 ticks");

    public final String displayName;
    public final String description;

    PotionType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
