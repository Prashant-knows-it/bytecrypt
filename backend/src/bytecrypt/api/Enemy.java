package bytecrypt.api;

public record Enemy(
    String id,
    EnemyType type,
    double x,
    double y,
    double vx,
    double vy,
    double hp,
    double maxHp,
    double attackDamage,
    double attackRange,
    double radius,
    double distanceToHero,
    boolean stunned,
    boolean boss
) {
    public double hpPercent() {
        return maxHp > 0 ? (hp / maxHp) * 100.0 : 0.0;
    }
}
