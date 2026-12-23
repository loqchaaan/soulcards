package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.network.FanfarePacket;
import com.dragon.soulcards.network.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityTeleportEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** What the cards do. Server side, except {@link #touchingWall} which the client's climbing also uses. */
public final class Skills {
    private Skills() {}

    /** True while a card's own damage is being dealt: other cards don't react to it (no chains). */
    static boolean followUp;

    // ---- skill key

    public static void use(ServerPlayer p, Card c) {
        SoulData d = SoulStore.get(p);
        if (c == null || !c.active || !d.has(c) || !p.isAlive() || p.isSpectator()) return;
        int wait = d.cooldown(c.id, p.level().getGameTime());
        if (wait > 0) {
            fail(p, Component.translatable("message.soulcards.cooldown", c.title(), (wait + 19) / 20));
            return;
        }
        if (c == Card.CREEPER) startFuse(p, d);
        if (c == Card.ENDERMAN) warp(p, d);
    }

    private static void fail(ServerPlayer p, Component why) {
        Souls.tell(p, why.copy().withStyle(ChatFormatting.RED));
    }

    private static void cooldown(ServerPlayer p, SoulData d, String skill, int ticks) {
        d.startCooldown(skill, p.level().getGameTime(), ticks);
        Souls.sync(p);
    }

    // ---- creeper

    private static void startFuse(ServerPlayer p, SoulData d) {
        if (d.fuse > 0) return;
        if (!p.getAbilities().instabuild && p.getFoodData().getFoodLevel() <= Balance.CREEPER_FOOD) {
            fail(p, Component.translatable("message.soulcards.hungry"));
            return;
        }
        d.fuse = Balance.CREEPER_FUSE;
        p.level().playSound(null, p, SoundEvents.CREEPER_PRIMED, SoundSource.PLAYERS, 1, 1);
    }

    static void cancelFuse(ServerPlayer p, SoulData d) {
        if (d.fuse <= 0) return;
        d.fuse = 0;
        fail(p, Component.translatable("message.soulcards.fuse_broken"));
        cooldown(p, d, Card.CREEPER.id, Balance.CREEPER_CANCEL_COOLDOWN);
    }

    private static void tickFuse(ServerPlayer p, SoulData d) {
        if (d.fuse <= 0) return;
        d.fuse--;
        p.serverLevel().sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1, p.getZ(), 4, 0.3, 0.5, 0.3, 0.01);
        if (d.fuse > 0) return;
        if (!p.getAbilities().instabuild) p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - Balance.CREEPER_FOOD));
        cooldown(p, d, Card.CREEPER.id, Balance.CREEPER_COOLDOWN);
        boom(p, p.position().add(0, 0.8, 0), Balance.CREEPER_RADIUS, Balance.CREEPER_DAMAGE, true);
    }

    /** An explosion that only hurts enemies: no blocks, no players, no pets, no farm animals. */
    static void boom(ServerPlayer p, Vec3 at, double radius, float damage, boolean big) {
        ServerLevel level = p.serverLevel();
        level.sendParticles(big ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, big ? 2 : 1, big ? 1 : 1.4F);
        boolean before = followUp;
        followUp = true;
        try {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), e -> isFoe(p, e))) {
                double dist = Math.sqrt(e.getBoundingBox().distanceToSqr(at));
                if (dist > radius) continue;
                float seen = Explosion.getSeenPercent(at, e);
                if (seen <= 0) continue;
                e.hurt(level.damageSources().explosion(p, p), (float) (damage * (1 - 0.6 * dist / radius) * seen));
                e.knockback(big ? 1.2 : 0.6, at.x - e.getX(), at.z - e.getZ());
            }
        } finally {
            followUp = before;
        }
    }

    static boolean isFoe(ServerPlayer p, LivingEntity e) {
        if (e == p || e instanceof Player || !e.isAlive()) return false;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return false;
        return e instanceof Enemy || e instanceof Mob m && m.getTarget() == p;
    }

    // ---- enderman

    private static void warp(ServerPlayer p, SoulData d) {
        if (p.isInWaterOrRain()) {
            fail(p, Component.translatable("message.soulcards.wet"));
            return;
        }
        Vec3 to = warpTarget(p);
        if (to == null) {
            fail(p, Component.translatable("message.soulcards.no_room"));
            return;
        }
        EntityTeleportEvent.EnderEntity event = ForgeEventFactory.onEnderTeleport(p, to.x, to.y, to.z);
        if (event.isCanceled()) return;
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 1);
        if (p.isPassenger()) p.stopRiding();
        p.teleportTo(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        p.resetFallDistance();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1.2F);
        cooldown(p, d, Card.ENDERMAN.id, Balance.WARP_COOLDOWN);
    }

    /** The furthest place along the view where the player fits, or null. */
    static Vec3 warpTarget(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        HitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(Balance.WARP_RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        AABB box = p.getBoundingBox().move(p.position().scale(-1));
        for (double far = hit.getLocation().distanceTo(eye); far > 0; far -= 0.25) {
            Vec3 at = eye.add(look.scale(far));
            for (double down : new double[]{0, p.getBbHeight() / 2, p.getEyeHeight()}) {
                Vec3 feet = at.subtract(0, down - 0.01, 0);
                if (feet.distanceTo(p.position()) < Balance.WARP_MIN || feet.y < p.level().getMinBuildHeight()) continue;
                if (p.level().noCollision(p, box.move(feet))) return feet;
            }
        }
        return null;
    }

    // ---- spider

    public static boolean touchingWall(Player p) {
        return !p.level().noCollision(p, p.getBoundingBox().inflate(0.06, 0, 0.06).contract(0, 0.05, 0));
    }

    /** The client moves the player up the wall; here we only notice it (no fall damage, more damage taken). */
    private static void tickClimbing(ServerPlayer p, SoulData d) {
        double dy = Double.isNaN(d.lastY) ? 0 : p.getY() - d.lastY;
        d.lastY = p.getY();
        d.climbing = d.has(Card.SPIDER) && !p.onGround() && !p.getAbilities().flying && dy > -0.05 && touchingWall(p);
        if (d.climbing) p.resetFallDistance();
    }

    // ---- wolf: who has hit what lately

    /** target -> player or pet -> game time of the last hit */
    private static final Map<LivingEntity, Map<UUID, Long>> HITS = new WeakHashMap<>();

    static void rememberHit(LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof Player || attacker instanceof OwnableEntity o && o.getOwnerUUID() != null)) return;
        long now = target.level().getGameTime();
        Map<UUID, Long> hits = HITS.computeIfAbsent(target, t -> new HashMap<>());
        hits.values().removeIf(time -> now - time > Balance.KILL_MEMORY);
        hits.put(attacker.getUUID(), now);
    }

    /** A pet or another player has hit it in the last few seconds. */
    static boolean friendHit(LivingEntity target, ServerPlayer p) {
        long now = target.level().getGameTime();
        for (Map.Entry<UUID, Long> h : HITS.getOrDefault(target, Map.of()).entrySet()) {
            if (!h.getKey().equals(p.getUUID()) && now - h.getValue() <= Balance.WOLF_MEMORY) return true;
        }
        return false;
    }

    /** This player has hit it lately, not only their pets. */
    static boolean tookPart(LivingEntity target, ServerPlayer p) {
        Long time = HITS.getOrDefault(target, Map.of()).get(p.getUUID());
        return time != null && target.level().getGameTime() - time <= Balance.KILL_MEMORY;
    }

    // ---- shared

    /** Healing from cards: all cards together have one limit. Returns what was healed. */
    static float heal(ServerPlayer p, SoulData d, float amount) {
        float ok = d.takeHeal(Math.min(amount, p.getMaxHealth() - p.getHealth()), p.level().getGameTime());
        if (ok > 0) p.heal(ok);
        return ok;
    }

    static boolean inDaylight(Player p) {
        Level level = p.level();
        return level.isDay() && level.canSeeSky(p.blockPosition());
    }

    public static void tick(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        Souls.tickWatching(p, d);
        tickFuse(p, d);
        tickClimbing(p, d);
    }

    // ---- combos

    /** Creeper + chicken: a thrown egg blows up. */
    static void eggHit(ServerPlayer p, Vec3 at) {
        SoulData d = SoulStore.get(p);
        if (!d.has(Combo.BOMB_EGG) || d.cooldown(Combo.BOMB_EGG.id, p.level().getGameTime()) > 0) return;
        cooldown(p, d, Combo.BOMB_EGG.id, Balance.BOMB_EGG_COOLDOWN);
        boom(p, at, Balance.BOMB_EGG_RADIUS, Balance.BOMB_EGG_DAMAGE, false);
        discover(p, d, Combo.BOMB_EGG);
    }

    private static void discover(ServerPlayer p, SoulData d, Combo c) {
        if (!d.combos.add(c)) return;
        Souls.sync(p);
        Net.send(p, FanfarePacket.combo(c));
        if (SoulCards.ANNOUNCE_COMBO.get()) {
            p.server.getPlayerList().broadcastSystemMessage(Component.translatable("message.soulcards.combo_all", p.getDisplayName(), c.title()).withStyle(ChatFormatting.GOLD), false);
        }
    }
}
