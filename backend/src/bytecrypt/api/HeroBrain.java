package bytecrypt.api;

public interface HeroBrain {
    default void onInit(Hero hero, World world) {}

    void tick(Hero hero, World world);
}
