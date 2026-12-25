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

    public static boolean stunned(LivingEntity e) {
        return Passives.isStunned(e);
    }
}
