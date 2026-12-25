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
    Item held;
    /** Hits in a row on the same mob. */
    int streakId = -1, streak;
    long streakTime = NEVER;
    int preyId = -1, gazeId = -1, gaze, stareId = -1, stare;
    int rage, loaded, plates, breath;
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
    int allies, crowd;
    boolean creature, foe, undead, stuckFoe, weakFoe, sneakUp;

    boolean on(String what, long now) {
        return now < until.getOrDefault(what, NEVER);
    }

    void set(String what, long now, double seconds) {
        until.put(what, now + Math.round(seconds * 20));
    }
}
