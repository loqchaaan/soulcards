package com.dragon.soulcards.game;

/**
 * All the numbers in one place. Times in ticks (20 = 1 second), damage and healing in half hearts.
 * Arrays are per card level: {level 1, level 2, level 3}.
 */
public final class Balance {
    private Balance() {}

    // getting cards
    /** Chance that the n-th kill (1, 2, ...) of a mob gives its first card. */
    public static double firstChance(int kill) {
        return kill >= 20 ? 1 : kill >= 10 ? 0.2 : 0.1;
    }
    public static final double EXTRA_CHANCE = 0.02, EXTRA_CHANCE_SPAWNER = 0.005, EXTRA_CHANCE_FISH = 0.05, EXTRA_CHANCE_BOSS = 0.25;
    public static final double RAINBOW_CHANCE = 0.03;
    /** Shy birds flee from 16 blocks, from sneaking players a little later: watching has to work from there. */
    public static final double WATCH_RANGE = 16;
    public static final int WATCH_TIME = 60;
    /** A kill by fire, a fall or a pet counts if the player hit the mob within this time. */
    public static final int KILL_MEMORY = 200;
    /** Everyone who hit the boss, or was hit by it, within this time gets a card. */
    public static final int BOSS_MEMORY = 1200;

    // upgrades
    public static final int MAX_LEVEL = 3, SHARDS_PER_LEVEL = 5;

    // rules shared by all cards
    /** What is left of a skill in the wrong place, at the wrong time or alone. */
    public static final float PART = 0.5F;
    public static final float HEAL_CAP = 4;
    public static final int HEAL_WINDOW = 100;
    public static final float MAX_ATTACK_MULTIPLIER = 1.5F;
    /** An enemy that was stopped can't be stopped again for a while. Never longer than 30 ticks. */
    public static final int STUN_IMMUNE = 100;
    /** From this much health on (or by tag) a mob counts as a boss: it can't be pulled or stopped. */
    public static final float BOSS_HEALTH = 90;

    // spider
    public static final double[] CLIMB_SPEED = {0.15, 0.2, 0.2};
    public static final float CLIMB_HURT = 1.2F;
    public static final double WALL_JUMP = 0.55, WALL_JUMP_FORWARD = 0.6;

    // creeper; A = wide, B = quick
    public static final int CREEPER_FUSE = 30, CREEPER_FUSE_QUICK = 15, CREEPER_CANCEL_COOLDOWN = 60, CREEPER_FOOD = 3;
    public static final int[] CREEPER_COOLDOWN = {400, 320, 320};
    public static final double CREEPER_RADIUS = 4.5, CREEPER_RADIUS_WIDE = 6;
    public static final float CREEPER_DAMAGE = 16;

    // chicken; A = one more jump, B = glide
    public static final double[] DOUBLE_JUMP = {0.5, 0.58, 0.58};
    public static final double GLIDE = -0.12;
    public static final float CHICKEN_KNOCKBACK = 1.25F;

    // enderman; A = quick, B = daze
    public static final double[] WARP_RANGE = {12, 16, 16};
    public static final double WARP_MIN = 1.5, WARP_DAZE_RADIUS = 4;
    public static final int WARP_COOLDOWN = 160, WARP_COOLDOWN_QUICK = 100, WARP_DAZE = 60;

    // zombie, bat, wolf
    public static final float[] FLESH_HEAL = {2, 3, 4};
    public static final float ZOMBIE_FIRE_HURT = 1.2F;
    public static final float BAT_SHARE = 0.2F, BAT_MAX = 2;
    public static final int[] BAT_COOLDOWN = {40, 32, 24};
    public static final float[] WOLF_DAMAGE = {1.2F, 1.25F, 1.3F};
    public static final int WOLF_MEMORY = 100;

    // platypus; A = names the ore, B = wide
    public static final int[] SENSE_LENGTH = {6, 8, 8};
    public static final int SENSE_COOLDOWN = 60;

    // rhino; A = poison too, B = lasts longer
    public static final int[] HORN_HITS = {3, 4, 4};
    public static final int HORN_DRY = 600, HORN_EFFECT = 100, HORN_EFFECT_LONG = 200, HORN_COOLDOWN = 20;

    // terrapin; A = tough while sliding, B = longer slide
    public static final int SHELL_READY = 100, SLIDE = 8, SLIDE_LONG = 14;
    public static final double SLIDE_SPEED = 0.85;
    public static final float[] SLIDE_DAMAGE = {4, 6, 6};
    public static final float SLIDE_ARMOR = 0.6F;

    // lyrebird; A = two more effects, B = longer
    public static final int[] ECHO = {60, 100, 100};
    public static final int ECHO_LONG = 160;

    // the simple cards of other mods
    public static final double[] LOBSTER_CHANCE = {0.3, 0.4, 0.5};
    public static final float LOBSTER_DAMAGE = 3;
    public static final int[] RATTLE = {40, 50, 60};
    public static final float RATTLED_MELEE = 0.95F;
    public static final int[] ICY_SLOW = {40, 60, 80};
    public static final float ICY_FIRE_HURT = 1.2F;
    public static final int[] SLIME_MARK = {80, 120, 160};
    public static final float SLIME_DAMAGE = 1.2F, SLIME_AIR_HURT = 1.2F;
    public static final double[] HIPPO_SWIM = {0.3, 0.4, 0.5};
    public static final double HIPPO_LAND = -0.07;
    public static final int[] BLUEJAY_SPEED = {40, 60, 80};
    public static final int BLUEJAY_COOLDOWN = 100;
    public static final double BLUEJAY_HEALTH = -1;
    public static final double[] KIWI_CHANCE = {0.08, 0.11, 0.14};
    public static final double KIWI_JUMP = 0.965;
    /** Every n-th tick of waiting for a fish counts twice. */
    public static final int[] MINNOW_TICK = {4, 3, 2};
    public static final double MINNOW_HEALTH = -1;
    public static final double[] TUNA_SWIM = {0.6, 0.8, 1.0};
    public static final int TUNA_FULL = 100, TUNA_TIRED = 60;
    public static final double TUNA_TIRED_SWIM = -0.3, SWIM_CAP = 1.2;

    // crimson mosquito; A = drinks, B = two shots
    public static final int BLOOD_SHOT = 3, BLOOD_COOLDOWN = 10, BLOOD_FLIGHT = 16;
    public static final double BLOOD_SPEED = 1.5;
    public static final float[] BLOOD_DAMAGE = {10, 13, 13};
    public static final float BLOOD_HEAL = 2, BLOOD_FULL_HURT = 1.2F;

    // warped toad; A = everything around it too, B = sticky
    public static final double[] TONGUE = {6, 8, 8};
    public static final double TONGUE_AROUND = 2.5, TONGUE_WIDTH = 1, TONGUE_HEIGHT = 2;
    public static final int TONGUE_COOLDOWN = 60, TONGUE_STUCK = 20, TONGUE_STICKY = 60;

    // spider queen; A = poison, B = web
    public static final float[] BROOD_DAMAGE = {5, 7, 7};
    /** Knockback also moves the player back: the egg waits this long after a hit. */
    public static final int EGG_COOLDOWN = 100, EGG_REST = 12, EGG_BACK = 4, BROOD_POISON = 80, BROOD_WEB = 60, BROOD_FLIGHT = 60;
    public static final double BROOD_RANGE = 12, BROOD_SPEED = 0.7;

    // gorgon; A = brittle, B = longer
    public static final double GAZE_RANGE = 12;
    public static final int[] GAZE = {30, 24, 24};
    public static final int GAZE_START = 6, STUN = 20, STUN_LONG = 30, GAZE_BOSS_SLOW = 40;
    public static final float BRITTLE = 1.3F;
    /** Cancels out sprinting (+30%). */
    public static final double GAZE_SPEED = 1 / 1.3 - 1;

    // combos
    public static final int BOMB_EGG_COOLDOWN = 80;
    public static final double BOMB_EGG_RADIUS = 3;
    public static final float BOMB_EGG_DAMAGE = 8;
    public static final int FLOAT_COOLDOWN = 200;
    public static final int TREASURE_RANGE = 5, TREASURE_TIME = 600;
    public static final float CRADLE_DAMAGE = 1.6F;
}
