package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** What three cards of the same group do ({@link Resonance}), decided in mob-traits (コンボ・ごほうび・共鳴の案). */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
final class Resonances {
    private Resonances() {}

    private static long now(ServerPlayer p) {
        return p.level().getGameTime();
    }

    private static void sound(ServerPlayer p, SoundEvent s, float loud, float pitch) {
        p.level().playSound(null, p, s, SoundSource.PLAYERS, loud, pitch);
    }

    private static boolean ready(ServerPlayer p, SoulData d, Resonance r) {
        return d.cooldown(r.id, now(p)) == 0;
    }

    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double range, LivingEntity not) {
        return Acts.foes(p, at, range).stream().filter(e -> e != not).sorted(Comparator.comparingDouble(e -> e.distanceToSqr(at))).toList();
    }

    /** Cards were changed: says so when a set is complete. */
    static void changed(ServerPlayer p, SoulData d, Resonance before) {
        Resonance now = Resonance.of(d);
        if (now == null || now == before) return;
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5F, 1);
        Souls.tell(p, Component.translatable("message.soulcards.resonance", now.group.title(), now.title()).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ---- damage dealt

    /** The bonus for this blow or shot; only the highest of all counts. */
    static double attack(ServerPlayer p, SoulData d, LivingEntity t) {
        Resonance r = Resonance.of(d);
        if (r == Resonance.WILD_SENSE && d.live.sensed.getOrDefault(t.getId(), 0L) < 0) return 0.3;
        if (r == Resonance.BASKING && d.live.on("basked", now(p))) return 0.1;
        return 0;
    }

    /** Marked by someone with three cards of people: until when, by whom. */
    private record Mark(UUID by, long until) {}
    private static final Map<LivingEntity, Mark> MARKED = new WeakHashMap<>();

    /** More damage for friends and pets of whoever has marked it (1 = none). */
    static float focus(LivingEntity t, LivingEntity by) {
        if (MARKED.isEmpty() || by == null) return 1;
        Mark m = MARKED.get(t);
        if (m == null || t.level().getGameTime() >= m.until || t.getServer() == null || by.getUUID().equals(m.by)) return 1;
        ServerPlayer p = t.getServer().getPlayerList().getPlayer(m.by);
        return p != null && Conds.isAlly(p, by) ? 1.2F : 1;
    }

    /** A hit of the player got through. */
    static void hit(ServerPlayer p, SoulData d, LivingEntity t, String how) {
        Resonance r = Resonance.of(d);
        if (r == null) return;
        Live v = d.live;
        long now = now(p);
        switch (r) {
            // the first hit was the strong one
            case WILD_SENSE -> v.sensed.computeIfPresent(t.getId(), (id, at) -> Math.abs(at));
            case FOCUS -> {
                if (!Skills.isFoe(p, t)) return;
                if (now >= (MARKED.containsKey(t) ? MARKED.get(t).until : 0)) sound(p, SoundEvents.NOTE_BLOCK_SNARE.value(), 0.8F, 1.4F);
                MARKED.put(t, new Mark(p.getUUID(), now + 100));
                p.serverLevel().sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + t.getBbHeight() + 0.4, t.getZ(), 4, 0.2, 0.1, 0.2, 0);
            }
            case SWARM -> {
                // one for a blow, not for everyone a sweep reaches
                if (!how.equals("melee") || v.flyAt == now || !Skills.isFoe(p, t)) return;
                v.flyAt = now;
                if (++v.flies < 5) return;
                v.flies = 0;
                Skills.freshDamage(p, t, 6);
                if (t.isAlive()) Acts.effect(p, t, MobEffects.POISON, 3, 0);
                Things.puff(p.serverLevel(), "bee", t.getBoundingBox().getCenter(), 30, 0.4);
                sound(p, SoundEvents.BEE_STING, 1, 0.8F);
            }
            default -> {}
        }
    }

    static void killed(ServerPlayer p, SoulData d, LivingEntity dead) {
        Resonance r = Resonance.of(d);
        Vec3 at = dead.position().add(0, 0.5, 0);
        if (r == Resonance.RISING_SHADOW && ready(p, d, r)) {
            LivingEntity next = near(p, at, 8, dead).stream().findFirst().orElse(null);
            if (next == null) return;
            d.startCooldown(r.id, now(p), 120);
            Things.puff(p.serverLevel(), "soul", at, 15, 0.3);
            Things.add(new Things.Later(p, 10, q -> Things.add(new Things.Seek(q, at.add(0, 0.5, 0), next, "ghost", 5, 1))));
            sound(p, SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 0.5F, 1.4F);
        }
        if (r == Resonance.LEAPING_FLAME && dead.isOnFire()) {
            int n = 0;
            for (LivingEntity e : near(p, at, 6, dead)) {
                if (e.isOnFire() || e.fireImmune()) continue;
                e.setSecondsOnFire(5);
                for (double f = 0; f < 1; f += 0.1) Things.puff(p.serverLevel(), "fire", at.lerp(e.getBoundingBox().getCenter(), f), 1, 0.05);
                if (++n == 2) break;
            }
            if (n > 0) sound(p, SoundEvents.FIRECHARGE_USE, 0.8F, 1.2F);
        }
    }

    // ---- damage taken

    /** The whole hit is gone: a fish was in the way, or it went right through. */
    static boolean spared(ServerPlayer p, SoulData d, DamageSource s) {
        if (!(s.getEntity() instanceof LivingEntity by) || by == p) return false;
        Resonance r = Resonance.of(d);
        boolean fish = r == Resonance.SHOAL && p.isInWater();
        boolean ghost = r == Resonance.TRANSLUCENT && s.getDirectEntity() == by && (Conds.check("night", d.slots[0], p, d, null) || Conds.check("dark", d.slots[0], p, d, null));
        if (!fish && !ghost || !ready(p, d, r) || p.getRandom().nextInt(fish ? 4 : 5) != 0) return false;
        d.startCooldown(r.id, now(p), 60);
        Things.puff(p.serverLevel(), fish ? "fish" : "ghost", p.position().add(0, 1, 0), 20, 0.4);
        sound(p, fish ? SoundEvents.TROPICAL_FISH_FLOP : SoundEvents.SOUL_ESCAPE, 1.5F, 0.9F);
        return true;
    }

    /** Protection against everything, a part of the 40% all cards share. */
    static double guard(SoulData d) {
        return d.live.still >= 40 && Resonance.UNMOVED.on(d) ? 0.15 : 0;
    }

    /** What is left of a single hit. */
    static double reduce(ServerPlayer p, SoulData d, DamageSource s) {
        if (!d.live.on("waver", now(p)) || !Resonance.WAVERING.on(d)) return 1;
        d.live.until.remove("waver");
        Things.puff(p.serverLevel(), "void", p.position().add(0, 1, 0), 25, 0.4);
        sound(p, SoundEvents.ENDERMAN_HURT, 0.6F, 1.6F);
        return 0.5;
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent e) {
        ServerPlayer p = Events.real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (guard(d) > 0) e.setCanceled(true);
    }

    // ---- moving

    /** The player was somewhere else a moment ago. */
    static void warped(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        if (!Resonance.WAVERING.on(d) || !ready(p, d, Resonance.WAVERING)) return;
        d.startCooldown(Resonance.WAVERING.id, now(p), 160);
        d.live.set("waver", now(p), 3);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pearl(EntityTeleportEvent.EnderPearl e) {
        ServerPlayer p = Events.real(e.getPlayer());
        if (p == null) return;
        warped(p);
        // the pearl hurts as well: that is not the hit it is meant for
        if (d(p).on("waver", now(p))) {
            d(p).until.remove("waver");
            Things.add(new Things.Later(p, 1, q -> d(q).set("waver", now(q), 3)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void chorus(EntityTeleportEvent.ChorusFruit e) {
        ServerPlayer p = Events.real(e.getEntityLiving());
        if (p != null) warped(p);
    }

    private static Live d(ServerPlayer p) {
        return SoulStore.get(p).live;
    }

    @SubscribeEvent
    public static void jumped(LivingEvent.LivingJumpEvent e) {
        ServerPlayer p = Events.real(e.getEntity());
        if (p == null || !p.isSprinting() || !p.level().canSeeSky(p.blockPosition())) return;
        SoulData d = SoulStore.get(p);
        if (!Resonance.TAILWIND.on(d) || d.live.wind >= 5) return;
        d.live.wind++;
        p.playNotifySound(SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.4F, 1 + d.live.wind * 0.15F);
    }

    /** More speed, 1 = twice as fast. */
    static double speed(ServerPlayer p, SoulData d) {
        if (d.live.wind > 0) return d.live.wind * 0.05;
        return d.live.on("basked", now(p)) && Resonance.BASKING.on(d) ? 0.1 : 0;
    }

    /** On land for a while as in the water. */
    static boolean tide(SoulData d, long now) {
        return d.live.on("tide", now) && Resonance.HIGH_TIDE.on(d);
    }

    // ---- skills

    /** A skill was used with the key: the others are ready sooner. */
    static void used(ServerPlayer p, SoulData d, Card c) {
        if (!Resonance.FLOW.on(d)) return;
        boolean any = false;
        for (Card o : d.slots) if (o != null && o != c) for (Rule r : o.rules) {
            int left = d.cooldown(r.key(), now(p));
            // getting up again has one waiting time for all cards
            if (left <= 0 || r.trigger().equals("death")) continue;
            d.hasten(r.key(), now(p), 0.8);
            any = true;
        }
        if (!any) return;
        p.serverLevel().sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.5, p.getZ(), 25, 0.4, 0.4, 0.4, 0.5);
        Souls.syncState(p);
    }

    // ---- every tick

    static void tick(ServerPlayer p, SoulData d) {
        Live v = d.live;
        Resonance r = Resonance.of(d);
        long now = now(p);
        if (r != Resonance.TAILWIND || v.still >= 10) v.wind = 0;
        if (r != Resonance.SWARM) v.flies = 0;
        float was = v.healthWas;
        v.healthWas = p.getHealth();
        if (r == null) return;
        switch (r) {
            case WILD_SENSE -> {
                if (now % 5 == 0) sense(p, v, now);
            }
            case HIGH_TIDE -> {
                if (p.isInWater()) v.set("tide", now, 15);
            }
            case BASKING -> {
                boolean sun = Skills.inDaylight(p) && !p.level().isRaining() || Conds.check("hot", d.slots[0], p, d, null);
                if (!sun || v.still < 100) return;
                if (!v.on("basked", now)) {
                    Souls.tell(p, Component.translatable("message.soulcards.basked").withStyle(ChatFormatting.GOLD));
                    sound(p, SoundEvents.FIRE_AMBIENT, 0.6F, 1.4F);
                }
                v.set("basked", now, 60);
            }
            case SWARM -> {
                for (int i = 0; i < v.flies && now % 3 == 0; i++) {
                    double w = now * 0.25 + Math.PI * 2 / v.flies * i;
                    Things.puff(p.serverLevel(), "bee", p.position().add(Math.cos(w) * 0.7, 1.4 + Math.sin(now * 0.2 + i) * 0.2, Math.sin(w) * 0.7), 1, 0.02);
                }
            }
            case ROAR -> {
                float half = p.getMaxHealth() * 0.5F;
                if (was > half && p.getHealth() <= half && ready(p, d, r)) roar(p, d);
            }
            default -> {}
        }
    }

    /** Someone comes from behind. Below zero = sensed, but not hit yet. */
    private static void sense(ServerPlayer p, Live v, long now) {
        v.sensed.values().removeIf(at -> now - Math.abs(at) > 600);
        boolean any = false;
        for (LivingEntity e : near(p, p.position(), 8, null)) {
            Long at = v.sensed.get(e.getId());
            if (at != null) {
                // still about: not another warning
                v.sensed.put(e.getId(), at < 0 ? -now : now);
                continue;
            }
            if (Conds.facing(p, e) >= 0) continue;
            v.sensed.put(e.getId(), -now);
            p.serverLevel().sendParticles(p, ParticleTypes.ANGRY_VILLAGER, true, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ(), 5, 0.3, 0.2, 0.3, 0);
            any = true;
        }
        if (!any) return;
        p.playNotifySound(SoundEvents.WOLF_GROWL, SoundSource.PLAYERS, 1, 1.3F);
        Souls.tell(p, Component.translatable("message.soulcards.sensed").withStyle(ChatFormatting.RED));
    }

    private static void roar(ServerPlayer p, SoulData d) {
        d.startCooldown(Resonance.ROAR.id, now(p), 1200);
        for (LivingEntity e : near(p, p.position(), 8, null)) {
            if (Skills.isBoss(e) || e instanceof Player) continue;
            Acts.effect(p, e, MobEffects.MOVEMENT_SLOWDOWN, 3, 4);
            Acts.effect(p, e, MobEffects.WEAKNESS, 3, 1);
        }
        p.serverLevel().sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 3, 0.5, 0.3, 0.5, 0);
        sound(p, SoundEvents.RAVAGER_ROAR, 1.5F, 0.8F);
    }
}
