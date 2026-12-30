package bytecrypt.api;

public interface Hero {
    double x();
    double y();
    double hp();
    double maxHp();
    double hpPercent();
    double energy();
    double maxEnergy();
    double shield();
    int level();
    int xp();
    int xpToNextLevel();
    double facingAngle();
    double attackPower();
    double moveSpeed();

    int potionCount(PotionType type);
    boolean isUnlocked(Ability ability);
    boolean canUse(Ability ability);
    int cooldown(Ability ability);
    boolean isOverclocked();
    boolean isOverdrive();
    boolean isInvulnerable();

    // Movement controls
    void move(Direction dir);
    void move(double dx, double dy);
    void moveToward(double x, double y);
    void moveToward(Enemy enemy);
    void moveToward(Pickup pickup);
    void moveToward(EnvSwitch pylon);
    void moveAwayFrom(double x, double y);
    void moveAwayFrom(Enemy enemy);
    void stop();

    // Combat & ability controls
    void strike();
    void attack(Enemy enemy);
    void dash(Direction dir);
    void dashToward(double x, double y);
    void dashAwayFrom(double x, double y);
    void fireBolt(double targetX, double targetY);
    void fireBolt(Enemy enemy);
    void activateShield();
    void castEmpNova();
    void castOverdrive();

    // Potions & arena interaction
    void drinkPotion(PotionType type);
    void interact();

    // Debugging & tactical canvas overlays
    void log(String message);
    void drawLine(double x1, double y1, double x2, double y2, String color);
    void drawMarker(double x, double y, String label, String color);
}
