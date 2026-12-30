package bytecrypt.api;

public enum Direction {
    NORTH(0, -1),
    SOUTH(0, 1),
    EAST(1, 0),
    WEST(-1, 0),
    NORTH_EAST(0.70710678, -0.70710678),
    NORTH_WEST(-0.70710678, -0.70710678),
    SOUTH_EAST(0.70710678, 0.70710678),
    SOUTH_WEST(-0.70710678, 0.70710678),
    NONE(0, 0);

    public final double dx;
    public final double dy;

    Direction(double dx, double dy) {
        this.dx = dx;
        this.dy = dy;
    }

    public static Direction fromVector(double dx, double dy) {
        if (Math.hypot(dx, dy) < 1e-4) {
            return NONE;
        }
        double angle = Math.atan2(dy, dx);
        double deg = Math.toDegrees(angle);
        if (deg < 0) deg += 360;
        if (deg >= 337.5 || deg < 22.5) return EAST;
        if (deg < 67.5) return SOUTH_EAST;
        if (deg < 112.5) return SOUTH;
        if (deg < 157.5) return SOUTH_WEST;
        if (deg < 202.5) return WEST;
        if (deg < 247.5) return NORTH_WEST;
        if (deg < 292.5) return NORTH;
        return NORTH_EAST;
    }

    public Direction opposite() {
        return switch (this) {
            case NORTH -> SOUTH;
            case SOUTH -> NORTH;
            case EAST -> WEST;
            case WEST -> EAST;
            case NORTH_EAST -> SOUTH_WEST;
            case NORTH_WEST -> SOUTH_EAST;
            case SOUTH_EAST -> NORTH_WEST;
            case SOUTH_WEST -> NORTH_EAST;
            case NONE -> NONE;
        };
    }
}
