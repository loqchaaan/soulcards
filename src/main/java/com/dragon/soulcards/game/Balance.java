package com.dragon.soulcards.game;

/** All the numbers in one place. Times in ticks (20 = 1 second), damage and healing in half hearts. */
public final class Balance {
    private Balance() {}

    // getting cards
    /** Chance that the n-th kill (1, 2, ...) of a mob gives its first card. */
    public static double firstChance(int kill) {
        return kill >= 20 ? 1 : kill >= 10 ? 0.2 : 0.1;
    }
    public static final double EXTRA_CHANCE = 0.02, EXTRA_CHANCE_SPAWNER = 0.005;
    public static final double WATCH_RANGE = 8;
    public static final int WATCH_TIME = 60;
    /** A kill by fire, a fall or a pet counts if the player hit the mob within this time. */
    public static final int KILL_MEMORY = 200;

    // rules shared by all cards
    public static final float HEAL_CAP = 4;
    public static final int HEAL_WINDOW = 100;
    public static final float MAX_ATTACK_MULTIPLIER = 1.5F;

    // cards
    public static final double CLIMB_SPEED = 0.15;
    public static final float CLIMB_HURT = 1.2F;

    public static final int CREEPER_FUSE = 30, CREEPER_COOLDOWN = 400, CREEPER_CANCEL_COOLDOWN = 60, CREEPER_FOOD = 3;
    public static final double CREEPER_RADIUS = 4.5;
    public static final float CREEPER_DAMAGE = 16;

    public static final double DOUBLE_JUMP = 0.5;
    public static final float CHICKEN_KNOCKBACK = 1.5F;

    public static final double WARP_RANGE = 12, WARP_MIN = 1.5;
    public static final int WARP_COOLDOWN = 160;

    public static final float FLESH_HEAL = 2, ZOMBIE_FIRE_HURT = 1.2F;

    public static final float BAT_SHARE = 0.2F, BAT_MAX = 2;
    public static final int BAT_COOLDOWN = 40;

    public static final float WOLF_DAMAGE = 1.2F;
    public static final int WOLF_MEMORY = 100;

    // combos
    public static final int BOMB_EGG_COOLDOWN = 80;
    public static final double BOMB_EGG_RADIUS = 3;
    public static final float BOMB_EGG_DAMAGE = 8;
}
