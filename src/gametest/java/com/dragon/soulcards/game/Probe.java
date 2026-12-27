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
        return "sneak " + v.sneak + " stare " + v.stare + " water " + p.isInWater() + " alive " + p.isAlive() + " rules " + Perks.rules(SoulStore.get(p)).size();
    }

    /** The wool is on again, the anger full, so many things in the bag. */
    public static void wool(ServerPlayer p) {
        SoulStore.get(p).wool = true;
    }

    public static void noise(ServerPlayer p, int n) {
        live(p).noise = n;
        live(p).noiseAt = p.level().getGameTime();
    }

    public static void fillBag(ServerPlayer p, int n) {
        emptyBag(p);
        for (int i = 0; i < n; i++) SoulStore.get(p).bag.setItem(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT));
    }

    /** The first waiting time of this card that is running, in ticks. */
    public static int waiting(ServerPlayer p, Card c) {
        for (Rule r : c.rules) if (SoulStore.get(p).cooldown(r.key(), p.level().getGameTime()) > 0) return SoulStore.get(p).cooldown(r.key(), p.level().getGameTime());
        return 0;
    }

    public static void ready(ServerPlayer p, String skill) {
        SoulStore.get(p).startCooldown(skill, p.level().getGameTime(), 0);
    }

    public static void discover(ServerPlayer p, Combo c) {
        Skills.discover(p, SoulStore.get(p), c);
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
        v.still = v.sneak = v.run = v.streak = v.rage = v.loaded = v.plates = v.gaze = v.stare = 0;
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
        v.top = Live.NEVER;
        v.healthWas = -1;
        v.flyAt = Live.NEVER;
        v.forgetStored();
        v.jelly = 0;
        v.foodBefore = v.hookId = -1;
        v.chestLooked = Live.NEVER;
        v.trampled = null;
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

    public static void grow(ServerPlayer p, int ticks) {
        SoulStore.get(p).grown = ticks;
        SoulStore.get(p).grownTo = 0;
    }

    public static void mount(ServerPlayer p, net.minecraft.world.entity.Entity e) {
        SoulData d = SoulStore.get(p);
        d.mount = e.getUUID();
        d.mountAt = e.blockPosition();
        d.mountLevel = e.level().dimension();
    }

    public static void forgetMount(ServerPlayer p) {
        SoulStore.get(p).mount = null;
    }

    public static void emptyBag(ServerPlayer p) {
        SoulStore.get(p).bag.clearContent();
    }

    public static int inBag(SoulData d) {
        int n = 0;
        for (int i = 0; i < d.bag.getContainerSize(); i++) if (!d.bag.getItem(i).isEmpty()) n++;
        return n;
    }

    /** The last one hit isn't remembered, so that the next blow doesn't tie it to another. */
    public static void unlink(ServerPlayer p) {
        live(p).linkWith = null;
    }

    public static void untrampled(ServerPlayer p) {
        live(p).trampled = null;
    }

    /** All cards off, as with a click. */
    public static void takeOff(ServerPlayer p) {
        for (int i = 0; i < SoulData.SLOTS; i++) Souls.equip(p, i, null);
    }

    /** How many lights are left behind, and one more right here. */
    public static int lamps(ServerPlayer p) {
        return SoulStore.get(p).lamps.size();
    }

    public static int mood(ServerPlayer p) {
        return Vanilla.mood(p);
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

    public static int walls(ServerPlayer p) {
        return (int) Things.each(Things.Wall.class, p).size();
    }

    public static int inkClouds(ServerPlayer p) {
        return (int) Things.each(Things.Zone.class, p).size();
    }

    /** Its weaknesses that are gone at level 3, and whether they really are. */
    public static int fading(Card c) {
        int n = 0;
        for (Rule r : c.rules) if (r.fades()) {
            if (!r.weak() || r.scale(1) != 1 || r.scale(2) != 1 || r.scale(3) != 0) throw new IllegalStateException(c.id + " doesn't fade");
            n++;
        }
        return n;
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
