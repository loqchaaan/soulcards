package com.dragon.soulcards.game;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Lets the tests look into the package. */
public final class Probe {
    private Probe() {}

    /** Runs one rule no matter what its conditions, luck and waiting time say. */
    public static boolean force(Rule r, ServerPlayer p, LivingEntity t) {
        SoulData d = SoulStore.get(p);
        for (Rule.Cond c : r.conds()) Conds.check(c.name(), r.card(), p, d, t);
        Perks.acting++;
        try {
            return Acts.run(r, p, d, t);
        } finally {
            Perks.acting--;
        }
    }

    public static String state(ServerPlayer p) {
        Live v = live(p);
        return "sneak " + v.sneak + " breath " + v.breath + " stare " + v.stare + " water " + p.isInWater() + " alive " + p.isAlive() + " rules " + Perks.rules(SoulStore.get(p)).size();
    }

    public static double mimic(ServerPlayer p) {
        return live(p).mimic;
    }

    /** Ready again, but still knows how often it was used. */
    public static void forgetWaitingOnly(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        for (Rule r : Perks.rules(d)) d.startCooldown(r.key(), p.level().getGameTime(), 0);
    }

    /** Forget what was seen around, so that changes count at once. */
    public static void lookAgain(ServerPlayer p) {
        live(p).looked = live(p).met = Live.NEVER;
    }

    /** As if nothing had happened to this player yet. */
    public static void reset(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        d.live.until.clear();
        d.live.counts.clear();
        Live v = d.live;
        v.hurt = v.attacked = v.killed = v.unaware = v.spared = v.surfed = v.dashed = v.lavaOut = v.stoodUp = v.swapped = v.shieldLost = Live.NEVER;
        v.wet = v.fightStart = p.level().getGameTime();
        v.still = v.sneak = v.run = v.streak = v.rage = v.loaded = v.plates = v.breath = v.gaze = v.stare = 0;
        v.ran = 0;
        v.streakId = v.preyId = v.stareId = -1;
        v.charged = true;
        v.drawn = v.inWater = v.inLava = v.wasRunning = v.wasSneaking = false;
        v.fell = v.absorption = 0;
        v.health = -1;
        v.regen = 0;
        v.held = null;
        forgetWaitingOnly(p);
        d.startCooldown("revive", p.level().getGameTime(), 0);
        d.standing = 0;
        d.standingFor = null;
        d.swords = 0;
        v.roundId = v.circledId = -1;
        v.round = 0;
        v.beats = 0;
        v.beatAt = Live.NEVER;
        v.worn = 0;
        d.biteUntil = 0;
        d.belly.clear();
        d.lastOre = null;
        d.lastX = p.getX();
        d.lastY = p.getY();
        d.lastZ = p.getZ();
        d.shots.clear();
        Things.clear(p);
        lookAgain(p);
    }

    /** How likely the first rule of this kind is that would apply now. */
    public static double chance(ServerPlayer p, String trigger, LivingEntity t) {
        SoulData d = SoulStore.get(p);
        for (Rule r : Perks.rules(d)) if (r.trigger().equals(trigger) && Conds.all(r, p, d, t)) return r.chance();
        return 0;
    }

    public static int swords(ServerPlayer p) {
        return SoulStore.get(p).swords;
    }

    public static int standing(ServerPlayer p) {
        return SoulStore.get(p).standing;
    }

    public static void standNormally(ServerPlayer p) {
        SoulStore.get(p).standing = 0;
    }

    public static boolean bitten(ServerPlayer p) {
        return sum(p, "airjump") > 0;
    }

    /** One step of everything that flies, stands or waits. */
    public static void things() {
        Things.step();
    }

    /** How much is still to fall from the sky. */
    public static int rainCount(ServerPlayer p) {
        return SoulStore.get(p).live.falling;
    }

    public static double sum(ServerPlayer p, String stat) {
        return Perks.sum(p, SoulStore.get(p), stat);
    }

    public static boolean on(ServerPlayer p, String state) {
        return live(p).on(state, p.level().getGameTime());
    }

    public static void attackedLongAgo(ServerPlayer p) {
        live(p).hurt = live(p).attacked = Live.NEVER;
    }

    public static void setTimes(ServerPlayer p, String what, int ago) {
        long t = p.level().getGameTime() - ago;
        switch (what) {
            case "wet" -> live(p).wet = t;
            case "kill" -> live(p).killed = t;
            case "fight" -> live(p).fightStart = t;
            default -> throw new IllegalArgumentException(what);
        }
    }

    public static int plates(ServerPlayer p) {
        return live(p).plates;
    }

    public static boolean slimed(LivingEntity e) {
        return Passives.isSlimed(e);
    }

    public static int pals(ServerPlayer p, String kind) {
        return Things.count(p, kind);
    }

    public static void watch(java.util.function.Consumer<Rule> who) {
        Perks.watcher = who;
    }

    public static boolean condition(ServerPlayer p, Card c, String name, LivingEntity t) {
        return Conds.check(name, c, p, SoulStore.get(p), t);
    }

    public static Live live(ServerPlayer p) {
        return SoulStore.get(p).live;
    }

    public static void still(ServerPlayer p, int ticks) {
        live(p).still = ticks;
    }

    public static void run(ServerPlayer p, int ticks, double far) {
        live(p).run = ticks;
        live(p).ran = far;
    }

    public static int loaded(ServerPlayer p) {
        return live(p).loaded;
    }

    public static void forgetWaiting(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        long now = p.level().getGameTime();
        for (Rule r : Perks.rules(d)) d.startCooldown(r.key(), now, 0);
        d.startCooldown("revive", now, 0);
        live(p).until.clear();
        live(p).counts.clear();
    }

    public static net.minecraft.core.BlockPos treasure(ServerPlayer p) {
        return SoulStore.get(p).treasure;
    }

    public static boolean acting() {
        return Perks.acting != 0 || Skills.followUp;
    }

    public static boolean stun(ServerPlayer p, LivingEntity e, int ticks) {
        return Passives.stun(p, e, ticks);
    }

    public static boolean stunned(LivingEntity e) {
        return Passives.isStunned(e);
    }
}
