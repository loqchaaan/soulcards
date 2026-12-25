package com.dragon.soulcards.game;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;

/**
 * Something a card sends flying: the blood shot (straight on until it hits) or the shadow of a spiderling (follows its
 * target through anything). Not an entity, only particles: it belongs to the player and is gone when they leave.
 */
final class Shot {
    private static final ParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.75F, 0.05F, 0.1F), 1.4F);

    private final ServerLevel level;
    private Vec3 at;
    /** The way of a blood shot, null for a spiderling. */
    private final Vec3 step;
    /** Whom a spiderling is after. */
    private final LivingEntity target;
    private final float damage;
    private int left;

    private Shot(ServerLevel level, Vec3 at, Vec3 step, LivingEntity target, float damage, int left) {
        this.level = level;
        this.at = at;
        this.step = step;
        this.target = target;
        this.damage = damage;
        this.left = left;
    }

    static void blood(ServerPlayer p, SoulData d) {
        d.shots.add(new Shot(p.serverLevel(), p.getEyePosition().subtract(0, 0.15, 0), p.getLookAngle().scale(Balance.BLOOD_SPEED), null, d.at(Card.MOSQUITO, Balance.BLOOD_DAMAGE), Balance.BLOOD_FLIGHT));
    }

    static void spiderling(ServerPlayer p, SoulData d, LivingEntity target, float power) {
        d.shots.add(new Shot(p.serverLevel(), p.position().add(0, 0.3, 0), null, target, d.at(Card.QUEEN, Balance.BROOD_DAMAGE) * power, Balance.BROOD_FLIGHT));
        p.level().playSound(null, p, SoundEvents.TURTLE_EGG_HATCH, SoundSource.PLAYERS, 1, 1.2F);
        p.level().playSound(null, p, SoundEvents.SPIDER_AMBIENT, SoundSource.PLAYERS, 0.6F, 1.8F);
    }

    static void tick(ServerPlayer p, SoulData d) {
        if (d.shots.isEmpty()) return;
        // a hit may send off the next one
        for (Shot s : new ArrayList<>(d.shots)) if (s.level != p.level() || s.left-- <= 0 || !s.move(p, d)) d.shots.remove(s);
    }

    /** Returns false when it is over. */
    private boolean move(ServerPlayer p, SoulData d) {
        return step != null ? fly(p, d) : follow(p, d);
    }

    private boolean fly(ServerPlayer p, SoulData d) {
        Vec3 to = at.add(step);
        HitResult wall = level.clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean blocked = wall.getType() != HitResult.Type.MISS;
        if (blocked) to = wall.getLocation();
        LivingEntity hit = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, to).inflate(1), e -> mayHit(p, e))) {
            AABB box = e.getBoundingBox().inflate(0.35);
            double far = box.contains(at) ? 0 : box.clip(at, to).map(at::distanceToSqr).orElse(Double.MAX_VALUE);
            if (far < best) {
                best = far;
                hit = e;
            }
        }
        for (double t = 0; t < 1; t += 0.2) {
            Vec3 v = at.lerp(to, t);
            level.sendParticles(BLOOD, v.x, v.y, v.z, 1, 0.03, 0.03, 0.03, 0);
        }
        at = to;
        if (hit == null && !blocked) return true;
        Vec3 end = hit != null ? hit.getBoundingBox().getCenter() : to;
        level.sendParticles(BLOOD, end.x, end.y, end.z, 25, 0.3, 0.3, 0.3, 0);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.HONEY_BLOCK_BREAK, SoundSource.PLAYERS, 1, 0.7F);
        if (hit != null) Skills.bloodHit(p, d, hit, damage);
        return false;
    }

    /** What the player aims at is hit, but never players, pets or armor stands. */
    private static boolean mayHit(ServerPlayer p, LivingEntity e) {
        return e != p && e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand) && !Skills.isPet(p, e);
    }

    private boolean follow(ServerPlayer p, SoulData d) {
        if (!target.isAlive() || target.level() != level) return false;
        Vec3 way = target.position().add(0, target.getBbHeight() * 0.4, 0).subtract(at);
        double reach = 0.5 + target.getBbWidth() / 2;
        if (way.length() > reach + Balance.BROOD_SPEED) {
            at = at.add(way.normalize().scale(Balance.BROOD_SPEED));
            level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 3, 0.12, 0.05, 0.12, 0);
            level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.1, at.z, 1, 0.05, 0.05, 0.05, 0);
            if (left % 4 == 0) level.playSound(null, at.x, at.y, at.z, SoundEvents.SPIDER_STEP, SoundSource.PLAYERS, 0.4F, 1.8F);
            return true;
        }
        Skills.freshDamage(p, target, damage);
        if (target.isAlive()) {
            if (d.hasA(Card.QUEEN)) target.addEffect(new MobEffectInstance(MobEffects.POISON, Balance.BROOD_POISON), p);
            if (d.hasB(Card.QUEEN)) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.BROOD_WEB, 3), p);
        }
        level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY(0.5), target.getZ(), 15, 0.3, 0.3, 0.3, 0.05);
        level.playSound(null, target, SoundEvents.SPIDER_HURT, SoundSource.PLAYERS, 0.8F, 1.7F);
        return false;
    }
}
