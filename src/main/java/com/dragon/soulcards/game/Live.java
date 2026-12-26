package com.dragon.soulcards.game;

import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** What the listed cards ({@link Rule}) have to remember for a moment. Never saved; times are game time. */
final class Live {
    static final long NEVER = -100000;

    /** Ticks without moving, sneaking, running; blocks run without a stop. */
    int still, sneak, run, beat;
    double ran, dx, dy, dz;
    float yaw;
    long hurt = NEVER, attacked = NEVER, killed = NEVER, fightStart = NEVER, unaware = NEVER, spared = NEVER, surfed = NEVER, dashed = NEVER,
            lavaOut = NEVER, wet = NEVER, stoodUp = NEVER, swapped = NEVER, shieldLost = NEVER;
    boolean inWater, inLava, wasRunning, wasSneaking, wasOnGround = true, charged = true, drawn, wasFlying;
    float fell, absorption, health = -1, exhaustion;
    /** How far the nearest enemy is that looks away. */
    double sneakUpFar = 99;
    /** Part of the damage that is missing while "dull". */
    double dull = 0.2;
    Item held;
    /** Whom the last beam hit first. */
    net.minecraft.world.entity.LivingEntity struck;
    /** Hits in a row on the same mob. */
    int streakId = -1, streak;
    long streakTime = NEVER;
    int preyId = -1, gazeId = -1, gaze, stareId = -1, stare;
    /** How many things the last rain dropped. */
    int falling;
    /** Hammerhead: whom the player goes round, how far so far (radians, both ways), and who has been gone round. */
    int roundId = -1, circledId = -1;
    double round, roundAt;
    /** Cockatoo: hits in the same rhythm, the last one, and how long the last pause was. */
    int beats, pause;
    long beatAt = NEVER;
    /** Dread thrall: the armour of the last enemy. */
    double worn;
    /** Cards of the vanilla mobs ({@link Vanilla}): what they have stored or counted. */
    int claws, scratches, snow, spree, hops, leaps, warm, puff, bake, side, mood = -1, foodBefore = -1, hookId = -1;
    double stream, noise, shove;
    float jelly, incoming;
    long scratchAt = NEVER, spreeAt = NEVER, leapAt = NEVER, noiseAt = NEVER, shoveAt = NEVER, swungAt = NEVER, ranAt = NEVER, fishedAt = NEVER, linkAt = NEVER, boneAt = NEVER, chestLooked = NEVER;
    boolean chest, nibbled, quick, throughWall, posed, leapt;
    net.minecraft.world.InteractionHand hand = net.minecraft.world.InteractionHand.MAIN_HAND;
    net.minecraft.core.BlockPos trampled;
    net.minecraft.world.entity.LivingEntity linkWith;
    /** Who hit whom first, and who has hurt a friend. */
    final java.util.Set<Integer> hitFirst = new java.util.HashSet<>(), struckBy = new java.util.HashSet<>(), avenge = new java.util.HashSet<>(), avenged = new java.util.HashSet<>();

    /** Cards were changed: nothing is carried over. */
    void forgetStored() {
        claws = scratches = snow = spree = hops = leaps = warm = puff = bake = 0;
        fishRow = wind = flies = 0;
        sensed.clear();
        mood = -1;
        stream = noise = shove = 0;
        linkWith = null;
        swungAt = ranAt = fishedAt = NEVER;
        hitFirst.clear();
        struckBy.clear();
        avenge.clear();
        avenged.clear();
    }

    // hidden combos and resonances ({@link Combos}, {@link Resonances})
    /** Quick catches in a row; the highest place since the player last stood; gusts of the tailwind; flies around the player. */
    int fishRow, wind, flies;
    double top = NEVER;
    long flyAt = NEVER;
    float healthWas = -1;
    /** Whom the wild sense has noticed, and when: below zero as long as the player has not hit them. */
    final Map<Integer, Long> sensed = new HashMap<>();

    int rage, loaded, plates;
    double mimic, regen;
    Vec3 safe;
    /** Things that hold until a time: "ready", "ghost", ... also per card as id/name. */
    final Map<String, Long> until = new HashMap<>();
    /** Per rule: how many times so far (every fifth hit), which one is next (cycle). */
    final Map<String, Integer> counts = new HashMap<>();

    // the surroundings, looked at once a second
    long looked = NEVER;
    boolean leaves, flowers, water, lava, village, cat, green;
    // enemies and friends, looked at every quarter second
    long met = NEVER;
    int allies, crowd, foes;
    boolean creature, foe, undead, stuckFoe, weakFoe, sneakUp;

    boolean on(String what, long now) {
        return now < until.getOrDefault(what, NEVER);
    }

    void set(String what, long now, double seconds) {
        until.put(what, now + Math.round(seconds * 20));
    }
}
