package com.dragon.soulcards.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * What the listed cards leave in the world for a while: shots, shadows that fight along, clouds, walls, mines, things
 * that happen a moment later. Only particles, no entities and no blocks: nothing stays behind when the server stops.
 */
@Mod.EventBusSubscriber(modid = com.dragon.soulcards.SoulCards.MODID)
final class Things {
    private Things() {}

    abstract static class Thing {
        final UUID owner;
        final ServerLevel level;
        int left;

        Thing(ServerPlayer p, int left) {
            owner = p.getUUID();
            level = p.serverLevel();
            this.left = left;
        }

        /** The player of today (they may have died since), or null if they are gone or in another world. */
        ServerPlayer player() {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(owner);
            return p != null && p.serverLevel() == level ? p : null;
        }

        /** Returns false when it is over. */
        abstract boolean tick(ServerPlayer p);
    }

    private static final List<Thing> ALL = new ArrayList<>();
    private static final int MOST = 60;

    static void add(Thing t) {
        // never more than this per player: the oldest goes
        int n = 0;
        for (Thing o : ALL) if (o.owner.equals(t.owner)) n++;
        if (n >= MOST) for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).owner.equals(t.owner)) {
            ALL.remove(i);
            break;
        }
        ALL.add(t);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && !ALL.isEmpty()) step();
    }

    static void step() {
        for (Thing t : new ArrayList<>(ALL)) {
            ServerPlayer p = t.player();
            if (p == null || t.left-- <= 0 || !t.tick(p)) ALL.remove(t);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        ALL.clear();
    }

    /** How many shadows of this kind the player has (only three maggots at a time). */
    static int count(ServerPlayer p, String kind) {
        int n = 0;
        for (Thing t : ALL) if (t instanceof Pal o && o.owner.equals(p.getUUID()) && o.kind.equals(kind)) n++;
        return n;
    }

    static void clear(ServerPlayer p) {
        ALL.removeIf(t -> t.owner.equals(p.getUUID()));
    }

    /** All of one kind, of this player or (null) of everybody. */
    static <T extends Thing> List<T> each(Class<T> what, ServerPlayer p) {
        List<T> out = new ArrayList<>();
        for (Thing t : ALL) if (what.isInstance(t) && (p == null || t.owner.equals(p.getUUID()))) out.add(what.cast(t));
        return out;
    }

    static void remove(Thing t) {
        ALL.remove(t);
    }

    static void undoom(ServerPlayer p) {
        ALL.removeIf(t -> t instanceof Doom && t.owner.equals(p.getUUID()));
    }

    // ---- looks

    static ParticleOptions look(String kind) {
        return switch (kind) {
            case "fire", "hellfire", "bomb" -> ParticleTypes.FLAME;
            case "ice", "iceball", "frost" -> ParticleTypes.SNOWFLAKE;
            case "spit" -> ParticleTypes.SPIT;
            case "ban" -> dust(0.35F, 0.85F, 0.75F);
            case "poison", "acid", "stink" -> dust(0.45F, 0.8F, 0.2F);
            case "bone", "feather" -> dust(0.95F, 0.93F, 0.85F);
            case "web" -> dust(0.9F, 0.9F, 0.95F);
            case "skull", "witherfire" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "soul", "ghost" -> ParticleTypes.SOUL;
            case "sword", "slash", "monolith", "guard" -> dust(0.55F, 0.6F, 0.95F);
            case "stone", "cube" -> new BlockParticleOption(ParticleTypes.BLOCK, kind.equals("cube") ? Blocks.REDSTONE_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState());
            case "mud" -> new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState());
            case "goo" -> dust(1, 0.5F, 0.15F);
            case "fish" -> ParticleTypes.BUBBLE;
            case "void" -> ParticleTypes.PORTAL;
            case "wart" -> dust(0.6F, 0.15F, 0.25F);
            case "pollen", "bee" -> dust(1, 0.85F, 0.3F);
            case "trident", "whip" -> ParticleTypes.SPLASH;
            case "vine" -> ParticleTypes.HAPPY_VILLAGER;
            case "fang" -> ParticleTypes.CRIT;
            default -> ParticleTypes.SQUID_INK;
        };
    }

    private static ParticleOptions dust(float r, float g, float b) {
        return new DustParticleOptions(new Vector3f(r, g, b), 1.1F);
    }

    static void puff(ServerLevel level, String kind, Vec3 at, int n, double wide) {
        level.sendParticles(look(kind), at.x, at.y, at.z, n, wide, wide, wide, 0.02);
    }

    /** What a hit of this kind does besides its damage. */
    static void touch(ServerPlayer p, LivingEntity t, String kind, double power) {
        switch (kind) {
            case "fire", "bomb", "goo" -> t.setSecondsOnFire(4);
            case "hellfire" -> Acts.bleed(p, t, 4, 1, "fire");
            case "ice" -> Acts.freeze(p, t, 3 * power);
            case "iceball" -> {
                for (LivingEntity e : Acts.foes(p, t.position(), 3)) Acts.freeze(p, e, 4 * power);
                Acts.freeze(p, t, 4 * power);
            }
            case "poison" -> Acts.effect(p, t, MobEffects.POISON, 4 * power, 0);
            case "web" -> Acts.effect(p, t, MobEffects.MOVEMENT_SLOWDOWN, 3 * power, 4);
            case "mud" -> Acts.effect(p, t, MobEffects.MOVEMENT_SLOWDOWN, 4 * power, 1);
            case "witherfire" -> {
                t.setSecondsOnFire(4);
                Acts.effect(p, t, MobEffects.WITHER, 4 * power, 0);
            }
            case "wart" -> Skills.heal(p, SoulStore.get(p), 2);
            default -> {}
        }
    }

    static boolean mayHit(ServerPlayer p, LivingEntity e) {
        return e != p && e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand) && !Skills.isPet(p, e);
    }

    // ---- straight on

    static final class Bolt extends Thing {
        private final String kind;
        private final float damage;
        private final double power;
        private Vec3 at, step;

        Bolt(ServerPlayer p, Vec3 at, Vec3 step, String kind, float damage, double power) {
            super(p, 24);
            this.at = at;
            this.step = step;
            this.kind = kind;
            this.damage = damage;
            this.power = power;
        }

        @Override
        boolean tick(ServerPlayer p) {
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
            for (double f = 0; f < 1; f += 0.25) puff(level, kind, at.lerp(to, f), 1, 0.05);
            at = to;
            if (kind.equals("bomb") || kind.equals("mud") || kind.equals("stone") || kind.equals("goo")) step = step.add(0, -0.03, 0);
            if (hit == null && !blocked) return true;
            if (kind.equals("bomb")) {
                Skills.boom(p, at, 3.5, damage, false);
                return false;
            }
            puff(level, kind, at, 10, 0.2);
            if (hit != null) {
                if (damage > 0) Skills.freshDamage(p, hit, damage);
                touch(p, hit, kind, power);
            }
            return false;
        }
    }

    // ---- after someone

    static final class Seek extends Thing {
        private final String kind;
        private final float damage;
        private final double power;
        private final LivingEntity target;
        private Vec3 at;

        Seek(ServerPlayer p, Vec3 at, LivingEntity target, String kind, float damage, double power) {
            super(p, 60);
            this.at = at;
            this.target = target;
            this.kind = kind;
            this.damage = damage;
            this.power = power;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (!target.isAlive() || target.level() != level) return false;
            Vec3 way = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(at);
            if (way.length() > 1.2 + target.getBbWidth() / 2) {
                at = at.add(way.normalize().scale(0.7));
                puff(level, kind, at, 2, 0.06);
                return true;
            }
            if (kind.equals("skull")) {
                Skills.boom(p, target.getBoundingBox().getCenter(), 2, damage, false);
            } else if (damage > 0) {
                Skills.freshDamage(p, target, damage);
            }
            if (target.isAlive()) touch(p, target, kind, power);
            puff(level, kind, at, 12, 0.25);
            return false;
        }
    }

    // ---- a shadow that fights along

    static final class Pal extends Thing {
        final String kind;
        private final float damage;
        private Vec3 at;
        private int rest = 10;

        Pal(ServerPlayer p, Vec3 at, String kind, int ticks, float damage) {
            super(p, ticks);
            this.at = at;
            this.kind = kind;
            this.damage = damage;
        }

        @Override
        boolean tick(ServerPlayer p) {
            LivingEntity foe = Skills.nearestFoe(p, at, 10);
            // a player on the death screen has no side to stay at: it holds its place
            Vec3 goal = foe != null ? foe.position().add(0, foe.getBbHeight() * 0.4, 0)
                    : p.isAlive() && p.position().distanceTo(at) > 2.5 ? p.position().add(0, 0.6, 0) : at;
            Vec3 way = goal.subtract(at);
            if (way.length() > 0.8) at = at.add(way.normalize().scale(Math.min(0.35, way.length())));
            if (left % 2 == 0) {
                level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 3, 0.15, 0.12, 0.15, 0);
                puff(level, kind, at.add(0, 0.2, 0), 1, 0.15);
            }
            if (--rest <= 0 && foe != null && foe.getBoundingBox().inflate(0.9).contains(at)) {
                rest = 24;
                Skills.freshDamage(p, foe, damage);
                level.playSound(null, foe, SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.7F, 1.4F);
            }
            return true;
        }
    }

    // ---- bound to each other

    /** Slime between the player and an enemy: neither gets further than four blocks from the other. */
    static final class Tether extends Thing {
        static final double LONG = 4;
        private final LivingEntity t;
        private Vec3 lastPlayer, lastEnemy;

        Tether(ServerPlayer p, LivingEntity t, int ticks) {
            super(p, ticks);
            this.t = t;
            lastPlayer = p.position();
            lastEnemy = t.position();
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (!p.isAlive() || !t.isAlive() || t.level() != level || Skills.isBoss(t)) return false;
            double far = p.distanceTo(t);
            if (far > LONG + 1.5) {
                // one of them has jumped or warped away: back to where it was
                if (p.position().distanceTo(lastPlayer) > t.position().distanceTo(lastEnemy)) {
                    p.teleportTo(lastPlayer.x, lastPlayer.y, lastPlayer.z);
                    p.resetFallDistance();
                } else {
                    t.teleportTo(lastEnemy.x, lastEnemy.y, lastEnemy.z);
                }
            } else if (far > LONG - 0.3) {
                Vec3 way = p.position().subtract(t.position()).normalize();
                double pull = 0.12 + (far - LONG + 0.3) * 0.5;
                hold(t, way, pull);
                hold(p, way.scale(-1), pull);
            }
            lastPlayer = p.position();
            lastEnemy = t.position();
            if (left % 2 == 0) {
                Vec3 a = p.position().add(0, 0.9, 0), b = t.getBoundingBox().getCenter();
                for (double f = 0; f <= 1; f += 0.12) puff(level, "goo", a.lerp(b, f), 1, 0.02);
            }
            return true;
        }

        /** Takes away what leads outwards and draws back a little. */
        private static void hold(LivingEntity e, Vec3 way, double pull) {
            Vec3 v = e.getDeltaMovement();
            double out = v.dot(way);
            if (out < 0) v = v.subtract(way.scale(out));
            e.setDeltaMovement(v.add(way.x * pull, 0, way.z * pull));
            e.hurtMarked = true;
        }
    }

    /** One at a time: hitting the same enemy again makes it last longer, another one takes its place. */
    static void tether(ServerPlayer p, LivingEntity t, int ticks) {
        ALL.removeIf(o -> o instanceof Tether && o.owner.equals(p.getUUID()));
        add(new Tether(p, t, ticks));
        p.level().playSound(null, t, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 0.8F, 0.8F);
    }

    // ---- places

    static final class Zone extends Thing {
        private final String kind;
        private final double radius, power;
        final Vec3 at;
        /** Damage the obsidian pillar takes before it breaks. */
        private float strength = 12;

        Zone(ServerPlayer p, Vec3 at, String kind, double radius, int ticks, double power) {
            super(p, ticks);
            this.at = at;
            this.kind = kind;
            this.radius = radius;
            this.power = power;
        }

        boolean is(String what) {
            return kind.equals(what);
        }

        boolean covers(LivingEntity e) {
            return e.level() == level && e.position().distanceTo(at) <= radius + 0.5;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (left % 4 == 0) for (int i = 0; i < 8; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, r = guards() || kind.equals("ban") ? radius : radius * Math.sqrt(level.random.nextDouble());
                puff(level, kind, at.add(Math.cos(a) * r, 0.15, Math.sin(a) * r), 1, 0.05);
            }
            if (kind.equals("monolith") && left % 4 == 0) for (double y = 0; y < 3; y += 0.4) puff(level, "monolith", at.add(0, y, 0), 1, 0.12);
            // the circle of the sea bear is gone as soon as the player leaves it
            if (kind.equals("guard") && !covers(p)) return false;
            if (kind.equals("ban")) for (Projectile o : level.getEntitiesOfClass(Projectile.class, new AABB(at, at).inflate(radius), o -> o.position().distanceTo(at) <= radius && Vanilla.hostile(p, o))) {
                puff(level, "ban", o.position(), 10, 0.15);
                level.playSound(null, o.getX(), o.getY(), o.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.15F, 2);
                o.discard();
            }
            if (guards() || left % 10 != 0) return strength > 0;
            for (LivingEntity e : Acts.foes(p, at, radius)) {
                switch (kind) {
                    case "fire" -> {
                        e.setSecondsOnFire(3);
                        Skills.quietDamage(p, e, (float) power);
                    }
                    case "ice" -> Acts.freeze(p, e, 2);
                    case "frost" -> Acts.effect(p, e, MobEffects.MOVEMENT_SLOWDOWN, 2, 1);
                    case "inkcloud" -> {
                        Vanilla.loseSight(p, e, power);
                        Combos.inked(p, e);
                    }
                    case "acid" -> {
                        Skills.quietDamage(p, e, (float) power);
                        Acts.breakArmor(e, 3);
                    }
                    case "stink" -> {
                        Acts.effect(p, e, MobEffects.CONFUSION, 4, 0);
                        Acts.effect(p, e, MobEffects.MOVEMENT_SLOWDOWN, 2, 1);
                        Acts.forget(e);
                    }
                    default -> {}
                }
            }
            return true;
        }

        private boolean guards() {
            return kind.equals("guard") || kind.equals("monolith");
        }
    }

    /** How much less damage the player takes because of a circle or pillar, in %. The pillar breaks after a while. */
    static double guarded(ServerPlayer p, float amount) {
        double best = 0;
        for (Thing t : new ArrayList<>(ALL)) {
            if (!(t instanceof Zone z) || !z.guards() || !z.owner.equals(p.getUUID()) || !z.covers(p)) continue;
            best = Math.max(best, z.kind.equals("monolith") ? 40 : 30);
            if (z.kind.equals("monolith") && (z.strength -= amount) <= 0) {
                ALL.remove(z);
                puff(z.level, "stone", z.at.add(0, 1, 0), 40, 0.5);
                p.level().playSound(null, p, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1, 0.6F);
                SoulStore.get(p).live.set("open", p.level().getGameTime(), 5);
            }
        }
        return best;
    }

    /** Circles and pillars that protect go with their card: no putting them up and changing cards. */
    static void unguard(ServerPlayer p, SoulData d) {
        ALL.removeIf(t -> t instanceof Zone z && (z.guards() || z.kind.equals("ban")) && z.owner.equals(p.getUUID())
                && Perks.rules(d).stream().noneMatch(r -> r.acts().stream().anyMatch(a -> a.verb().equals("zone") && a.kind().equals(z.kind))));
    }

    /** A wall in front of the player: enemies are pushed back, their shots stop. */
    static final class Wall extends Thing {
        private final String kind;
        private final Vec3 at, way, side;

        Wall(ServerPlayer p, String kind, int ticks) {
            super(p, ticks);
            this.kind = kind;
            way = Vec3.directionFromRotation(0, p.getYRot());
            side = new Vec3(-way.z, 0, way.x);
            at = p.position().add(way.scale(2.5));
        }

        private boolean inFire(AABB box) {
            for (double a = -2.4; a <= 2.4; a += 0.8) for (int y = 0; y < 3; y++) for (double d = -0.6; d <= 0.6; d += 0.6) {
                var s = level.getBlockState(BlockPos.containing(at.add(side.scale(a)).add(way.scale(d)).add(0, y + 0.2, 0)));
                if (s.is(net.minecraft.tags.BlockTags.FIRE) || s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return true;
            }
            return !level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box, e -> e.isOnFire() && !(e instanceof Player) && inside(e.position().add(0, 0.5, 0), 0.9)).isEmpty();
        }

        private boolean inside(Vec3 v, double thick) {
            Vec3 d = v.subtract(at);
            return Math.abs(d.dot(way)) < thick && Math.abs(d.dot(side)) < 2.6 && d.y > -1 && d.y < 3.2;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (left % 3 == 0) for (double a = -2.4; a <= 2.4; a += 0.6) for (double y = 0.2; y < 3; y += 0.7) puff(level, kind, at.add(side.scale(a)).add(0, y, 0), 1, 0.1);
            AABB box = new AABB(at, at).inflate(3.5);
            if ((kind.equals("vine") || kind.equals("ice")) && inFire(box)) {
                // vines go up in flames, ice melts
                for (double a = -2.4; a <= 2.4; a += 0.4) puff(level, kind.equals("vine") ? "fire" : "trident", at.add(side.scale(a)).add(0, 1, 0), 4, 0.4);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1, 1);
                return false;
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> Skills.isFoe(p, e) && inside(e.position().add(0, 0.5, 0), 0.7 + e.getBbWidth() / 2))) {
                if (Skills.isBoss(e)) continue;
                double s = Math.signum(e.position().subtract(at).dot(way));
                e.setDeltaMovement(way.x * 0.35 * (s == 0 ? 1 : s), e.getDeltaMovement().y, way.z * 0.35 * (s == 0 ? 1 : s));
                e.hurtMarked = true;
            }
            for (Projectile o : level.getEntitiesOfClass(Projectile.class, box, o -> o.getOwner() != p && !(o.getOwner() instanceof Player) && (inside(o.position(), 0.8) || inside(o.position().add(o.getDeltaMovement().scale(0.5)), 0.8)))) {
                puff(level, kind, o.position(), 6, 0.1);
                o.discard();
            }
            if (left == 0 && kind.equals("ice")) for (LivingEntity e : Acts.foes(p, at, 4)) Acts.effect(p, e, MobEffects.MOVEMENT_SLOWDOWN, 4, 1);
            return true;
        }
    }

    static final class Mine extends Thing {
        private final Vec3 at;
        private final float damage;

        Mine(ServerPlayer p, float damage) {
            super(p, 600);
            at = p.position().add(0, 0.1, 0);
            this.damage = damage;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (left % 5 == 0) puff(level, "cube", at, 2, 0.15);
            if (left > 580 || Acts.foes(p, at, 1.8).isEmpty()) return true;
            Skills.boom(p, at.add(0, 0.3, 0), 3, damage, false);
            return false;
        }
    }

    // ---- later

    static class Later extends Thing {
        private final java.util.function.Consumer<ServerPlayer> what;

        Later(ServerPlayer p, int ticks, java.util.function.Consumer<ServerPlayer> what) {
            super(p, ticks);
            this.what = what;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (left <= 0) {
                what.accept(p);
                return false;
            }
            during(p);
            return true;
        }

        void during(ServerPlayer p) {}
    }

    static final class Doom extends Later {
        private final LivingEntity t;

        Doom(ServerPlayer p, LivingEntity t, float damage) {
            super(p, 80, q -> {
                if (!t.isAlive()) return;
                Skills.freshDamage(q, t, damage);
                puff((ServerLevel) t.level(), "void", t.getBoundingBox().getCenter(), 40, 0.4);
            });
            this.t = t;
        }

        @Override
        void during(ServerPlayer p) {
            if (left % 10 == 0 && t.isAlive()) puff(level, "void", t.getBoundingBox().getCenter(), 3, 0.3);
        }
    }

    /** Again and again: every few ticks until the time is up or it says stop. */
    static final class Often extends Thing {
        private final int every;
        private final BooleanSupplier what;

        Often(ServerPlayer p, int ticks, int every, BooleanSupplier what) {
            super(p, ticks);
            this.every = every;
            this.what = what;
        }

        @Override
        boolean tick(ServerPlayer p) {
            return left % every != 0 || what.getAsBoolean();
        }
    }

    static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos b = BlockPos.containing(at);
        for (int i = 0; i < 6 && level.getBlockState(b.below()).getCollisionShape(level, b.below()).isEmpty(); i++) b = b.below();
        return new Vec3(at.x, b.getY() + 0.05, at.z);
    }
}
