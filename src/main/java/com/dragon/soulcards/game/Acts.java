package com.dragon.soulcards.game;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** What the listed cards ({@link Rule}) can do. Server side only. */
final class Acts {
    private Acts() {}

    static final double AROUND = 5.5, FRIENDS = 10, SPLASH = 3;

    /** Verbs without a scope that work without an enemy. */
    private static final Set<String> FREE = Set.of("shot", "cone", "beam", "latebeam", "line", "rain", "pillar", "volcano", "wall", "zone", "pal", "burst", "replant", "fangdown", "grapple", "passfoe", "tofront", "boom", "chain", "seek", "lateseek", "loosesword", "heads", "gulp", "turnfoe");

    /** Does everything the rule says. t = the enemy it is about, or null. Returns false if there was nobody to do it to. */
    static boolean run(Rule r, ServerPlayer p, SoulData d, LivingEntity t) {
        List<Rule.Act> acts = r.acts();
        if (acts.isEmpty()) return true;
        if (r.mode() == Rule.Mode.ANY) acts = List.of(acts.get(p.getRandom().nextInt(acts.size())));
        if (r.mode() == Rule.Mode.CYCLE) {
            int n = d.live.counts.merge(r.key() + "/next", 1, Integer::sum) - 1;
            acts = List.of(acts.get(n % acts.size()));
        }
        boolean done = false;
        double power = Conds.scale(r, p, d, t);
        for (Rule.Act a : acts) done |= one(r, a, p, d, t, power);
        return done;
    }

    /** Is there an enemy it needs but doesn't have? */
    static boolean needsEnemy(Rule r) {
        return r.acts().stream().anyMatch(a -> a.scope().equals("splash") || a.scope().isEmpty() && (!FREE.contains(a.verb()) || Set.of("seek", "tofront", "boom", "chain", "loosesword", "turnfoe").contains(a.verb())));
    }

    private static boolean one(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        switch (a.scope()) {
            case "me" -> {
                return self(r, a, p, d, t, power);
            }
            case "foes" -> {
                boolean any = false;
                for (LivingEntity e : foes(p, p.position(), AROUND)) {
                    if (!Conds.some(r, p, d, e, true)) continue;
                    to(r, a, p, d, e, power);
                    any = true;
                }
                if (r.trigger().equals("key")) Things.puff(p.serverLevel(), "slash", p.position().add(0, 0.3, 0), 30, 2);
                return any || r.trigger().equals("key");
            }
            case "splash" -> {
                if (t == null) return false;
                for (LivingEntity e : foes(p, t.position(), SPLASH)) if (e != t) to(r, a, p, d, e, power);
                return true;
            }
            case "allies" -> {
                return allies(a, p, power);
            }
            default -> {
                if (FREE.contains(a.verb())) return free(r, a, p, d, t, power);
                if (t == null || !t.isAlive() && !a.verb().equals("prey")) return false;
                to(r, a, p, d, t, power);
                return true;
            }
        }
    }

    static List<LivingEntity> foes(ServerPlayer p, Vec3 at, double range) {
        return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(range), e -> Skills.isFoe(p, e) && e.getBoundingBox().distanceToSqr(at) <= range * range && Skills.sees(p.level(), at, e));
    }

    static List<LivingEntity> friends(ServerPlayer p) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(FRIENDS), e -> Conds.isAlly(p, e));
    }

    // ---- to an enemy

    static void effect(ServerPlayer p, LivingEntity t, MobEffect e, double seconds, int amplifier) {
        t.addEffect(new MobEffectInstance(e, Math.max(1, (int) Math.round(seconds * 20)), amplifier), p);
    }

    static void freeze(ServerPlayer p, LivingEntity t, double seconds) {
        effect(p, t, MobEffects.MOVEMENT_SLOWDOWN, seconds, 1);
        if (t.canFreeze()) t.setTicksFrozen(Math.max(t.getTicksFrozen(), (int) (t.getTicksRequiredToFreeze() + seconds * 20)));
    }

    static void bleed(ServerPlayer p, LivingEntity t, double seconds, float each, String look) {
        Things.add(new Things.Often(p, (int) (seconds * 20) + 1, 20, () -> {
            ServerPlayer q = p.server.getPlayerList().getPlayer(p.getUUID());
            if (q == null || !t.isAlive()) return false;
            Skills.quietDamage(q, t, each);
            if (look.equals("fire")) Things.puff((ServerLevel) t.level(), "fire", t.getBoundingBox().getCenter(), 6, 0.25);
            else ((ServerLevel) t.level()).sendParticles(ParticleTypes.DAMAGE_INDICATOR, t.getX(), t.getY(0.6), t.getZ(), 2, 0.2, 0.2, 0.2, 0);
            return true;
        }));
    }

    /** Time until which some mobs miss with their attacks, have weak armour, or can't pay attention. */
    private static final Map<LivingEntity, Long> MISS = new WeakHashMap<>(), BROKEN = new WeakHashMap<>();

    static boolean misses(LivingEntity attacker) {
        Long until = MISS.get(attacker);
        return until != null && attacker.level().getGameTime() < until && attacker.getRandom().nextInt(5) < 2;
    }

    static boolean isBroken(LivingEntity t) {
        Long until = BROKEN.get(t);
        return until != null && t.level().getGameTime() < until;
    }

    static void breakArmor(LivingEntity t, double seconds) {
        BROKEN.put(t, t.level().getGameTime() + Math.round(seconds * 20));
        ((ServerLevel) t.level()).sendParticles(ParticleTypes.CRIT, t.getX(), t.getY(0.7), t.getZ(), 5, 0.3, 0.2, 0.3, 0);
    }

    static void forget(LivingEntity t) {
        if (t instanceof Mob m && !Skills.isBoss(t)) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
    }

    private static void to(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        double n = a.num() * power;
        boolean boss = Skills.isBoss(t);
        long now = p.level().getGameTime();
        switch (a.verb()) {
            case "poison" -> effect(p, t, MobEffects.POISON, n, 0);
            case "wither" -> effect(p, t, MobEffects.WITHER, n, 0);
            case "slow" -> effect(p, t, MobEffects.MOVEMENT_SLOWDOWN, n, 1);
            case "weak" -> effect(p, t, MobEffects.WEAKNESS, n, 0);
            case "hunger" -> {
                effect(p, t, MobEffects.HUNGER, n, 0);
                effect(p, t, MobEffects.WEAKNESS, n, 0);
            }
            case "blind" -> {
                effect(p, t, MobEffects.BLINDNESS, n, 0);
                miss(t, n);
                forget(t);
            }
            case "miss", "fatigue" -> {
                miss(t, n);
                if (a.verb().equals("fatigue")) effect(p, t, MobEffects.DIG_SLOWDOWN, n, 1);
            }
            case "web" -> effect(p, t, MobEffects.MOVEMENT_SLOWDOWN, n, boss ? 1 : 4);
            case "freeze" -> freeze(p, t, n);
            case "fire" -> t.setSecondsOnFire((int) Math.ceil(n));
            case "hellburn" -> bleed(p, t, n, 1, "fire");
            case "bleed" -> bleed(p, t, n, 1, "");
            case "acid" -> {
                bleed(p, t, n, 1, "");
                breakArmor(t, n);
            }
            case "break" -> breakArmor(t, n);
            case "mark" -> Passives.mark(t, (int) (n * 20));
            case "prey" -> {
                if (!(p.level().getEntity(d.live.preyId) instanceof LivingEntity old && old.isAlive())) d.live.preyId = t.getId();
                if (d.live.preyId == t.getId()) effect(p, t, MobEffects.GLOWING, 8, 0);
            }
            case "dmg" -> Skills.freshDamage(p, t, (float) n);
            case "crush" -> Skills.freshDamage(p, t, (float) Math.min(8 * power, t.getMaxHealth() * n / 100));
            case "swarm" -> {
                // blood in the water: the weaker the prey, the more of them come
                float life = t.getHealth() / t.getMaxHealth();
                for (int i = 0; i < (life > 0.66F ? 1 : life > 0.33F ? 2 : 3); i++) {
                    Vec3 from = t.position().add((p.getRandom().nextDouble() - 0.5) * 5, 0.3 + p.getRandom().nextDouble(), (p.getRandom().nextDouble() - 0.5) * 5);
                    Things.add(new Things.Seek(p, from, t, "fish", (float) n, power));
                }
                p.level().playSound(null, t, SoundEvents.TROPICAL_FISH_FLOP, SoundSource.PLAYERS, 1, 0.7F);
            }
            case "tether" -> {
                if (!boss) Things.tether(p, t, (int) (n * 20));
            }
            case "doom" -> Things.add(new Things.Doom(p, t, (float) n));
            case "stun" -> Passives.stun(p, t, Math.min(30, (int) Math.round(n * 20)));
            case "knock" -> t.knockback(a.num() * 0.6, p.getX() - t.getX(), p.getZ() - t.getZ());
            case "launch" -> {
                if (boss) return;
                t.setDeltaMovement(t.getDeltaMovement().x, Math.min(1.3, a.num() * 0.75), t.getDeltaMovement().z);
                t.hurtMarked = true;
            }
            case "pull" -> {
                if (!boss) Skills.pull(p, d, t);
            }
            case "bolt" -> {
                LightningBolt b = EntityType.LIGHTNING_BOLT.create(p.level());
                if (b != null) {
                    b.moveTo(t.position());
                    b.setVisualOnly(true);
                    p.level().addFreshEntity(b);
                }
                Skills.freshDamage(p, t, (float) n);
            }
            case "execute" -> {
                if (!boss && t.getHealth() <= t.getMaxHealth() * 0.2F) Skills.freshDamage(p, t, t.getMaxHealth() * 10);
            }
            case "shieldbreak" -> {
                if (t.isUsingItem()) t.stopUsingItem();
            }
            case "disarm" -> disarm(p, t);
            case "pickpocket" -> {
                for (EquipmentSlot s : EquipmentSlot.values()) if (!boss && t instanceof Mob && !t.getItemBySlot(s).isEmpty()) {
                    ItemStack got = t.getItemBySlot(s);
                    t.setItemSlot(s, ItemStack.EMPTY);
                    t.spawnAtLocation(got);
                    return;
                }
            }
            case "witherstack" -> {
                int more = Math.min(3, d.live.stare / 40);
                effect(p, t, MobEffects.WITHER, n, more);
            }
            case "scare" -> scare(p, t, (int) (n * 20));
            case "charm" -> charm(p, t, (int) (n * 20));
            default -> Vanilla.to(r, a, p, d, t, power);
        }
    }

    private static void miss(LivingEntity t, double seconds) {
        MISS.put(t, t.level().getGameTime() + Math.round(seconds * 20));
    }

    private static void disarm(ServerPlayer p, LivingEntity t) {
        ItemStack s = t.getMainHandItem();
        if (Skills.isBoss(t) || !(t instanceof Mob) || s.isEmpty()) return;
        t.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        t.spawnAtLocation(s);
        p.level().playSound(null, t, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.7F, 1.5F);
    }

    static void scare(ServerPlayer p, LivingEntity t, int ticks) {
        if (!(t instanceof Mob m) || Skills.isBoss(t)) return;
        Things.add(new Things.Often(p, ticks + 1, 5, () -> {
            if (!m.isAlive()) return false;
            forget(m);
            Vec3 away = m.position().subtract(p.position()).multiply(1, 0, 1);
            away = m.position().add((away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize()).scale(6));
            m.getNavigation().moveTo(away.x, m.getY(), away.z, 1.4);
            return true;
        }));
    }

    /** Comes closer in a daze and doesn't attack. */
    private static void charm(ServerPlayer p, LivingEntity t, int ticks) {
        if (!(t instanceof Mob m) || Skills.isBoss(t)) return;
        miss(m, 0);
        Things.add(new Things.Often(p, ticks + 1, 3, () -> {
            if (!m.isAlive()) return false;
            forget(m);
            m.getNavigation().moveTo(p.getX(), p.getY(), p.getZ(), 0.8);
            ((ServerLevel) m.level()).sendParticles(ParticleTypes.NOTE, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 1, 0.2, 0.1, 0.2, 1);
            return true;
        }));
        SoulStore.get(p).live.set("charm", p.level().getGameTime(), ticks / 20.0);
    }

    // ---- without an enemy, or towards one

    private static Vec3 aimedPlace(ServerPlayer p, LivingEntity t, double range) {
        if (t != null) return Things.ground(p.serverLevel(), t.position().add(0, 0.2, 0));
        Vec3 eye = p.getEyePosition();
        HitResult h = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return Things.ground(p.serverLevel(), h.getLocation().subtract(p.getLookAngle().scale(0.3)));
    }

    private static boolean free(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        ServerLevel level = p.serverLevel();
        float n = (float) (a.num() * power);
        String kind = a.kind();
        Vec3 eye = p.getEyePosition().subtract(0, 0.15, 0), look = p.getLookAngle();
        switch (a.verb()) {
            case "shot" -> {
                // beside each other like a fan; at someone if there is someone
                Vec3 way = t != null ? t.getBoundingBox().getCenter().subtract(eye).normalize() : look;
                for (int i = 0; i < a.count(); i++) {
                    double turn = (i - (a.count() - 1) / 2.0) * (kind.equals("feather") ? 0.24 : 0.14), c = Math.cos(turn), s = Math.sin(turn);
                    Things.add(new Things.Bolt(p, eye, new Vec3(way.x * c - way.z * s, way.y, way.x * s + way.z * c).scale(1.1), kind, n, power));
                }
                sound(p, SoundEvents.SNOWBALL_THROW, 0.8F);
            }
            case "burst" -> {
                for (int i = 0; i < a.count(); i++) {
                    double w = Math.PI * 2 * i / a.count();
                    Things.add(new Things.Bolt(p, eye.subtract(0, 0.4, 0), new Vec3(Math.cos(w), 0, Math.sin(w)), kind, n, power));
                }
                sound(p, SoundEvents.GLASS_BREAK, 1.5F);
            }
            case "seek", "lateseek" -> {
                LivingEntity to = t != null && t.isAlive() ? t : Skills.nearestFoe(p, p.position(), 14);
                if (to == null) return false;
                for (int i = 0; i < a.count(); i++) {
                    Vec3 from = p.position().add((p.getRandom().nextDouble() - 0.5) * 1.6, 1 + p.getRandom().nextDouble(), (p.getRandom().nextDouble() - 0.5) * 1.6);
                    // web only binds: its number is seconds
                    Things.Seek s = new Things.Seek(p, from, to, kind, kind.equals("web") ? 0 : n, power);
                    if (a.verb().equals("lateseek")) Things.add(new Things.Later(p, 20, q -> Things.add(s)));
                    else Things.add(s);
                }
                sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 1.6F);
            }
            case "cone" -> {
                for (int i = 0; i < 24; i++) {
                    Vec3 v = eye.add(look.scale(0.5 + i * 0.22));
                    Things.puff(level, kind, v, 1, 0.05 + i * 0.035);
                }
                for (LivingEntity e : foes(p, p.position(), a.count() > 1 ? a.count() : 6)) {
                    Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
                    if (to.length() > 1.5 && to.normalize().dot(look) < 0.75 || !p.hasLineOfSight(e)) continue;
                    Skills.freshDamage(p, e, n);
                    Things.touch(p, e, kind, power);
                    if (r.trigger().equals("breath")) Combos.breathed(p, d, r.card(), e, kind);
                }
                if (p.tickCount % 3 == 0 || r.cooldown() > 0 && !r.trigger().equals("breath")) sound(p, kind.equals("fire") ? SoundEvents.BLAZE_SHOOT : SoundEvents.PLAYER_ATTACK_SWEEP, 1);
            }
            case "latebeam" -> Things.add(new Things.Later(p, 20, q -> free(r, new Rule.Act("", "beam", "", a.num(), 1), q, SoulStore.get(q), null, power)) {
                @Override
                void during(ServerPlayer q) {
                    Vec3 v = q.getEyePosition().add(q.getLookAngle().scale(0.8));
                    if (left % 2 == 0) Things.puff(q.serverLevel(), "soul", v, 2, 0.1);
                }
            });
            case "beam" -> {
                d.live.struck = null;
                Vec3 end = level.clip(new ClipContext(eye, eye.add(look.scale(24)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
                for (double f = 0; f < 1; f += 0.6 / Math.max(1, end.distanceTo(eye))) Things.puff(level, "soul", eye.lerp(end, f), 1, 0.02);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), e -> Things.mayHit(p, e) && (Skills.isFoe(p, e) || e == t))) {
                    if (e.getBoundingBox().inflate(0.4).clip(eye, end).isEmpty() && !e.getBoundingBox().inflate(0.4).contains(eye)) continue;
                    // light goes through part of the armour
                    if (d.live.struck == null || e.distanceToSqr(p) < d.live.struck.distanceToSqr(p)) d.live.struck = e;
                    breakArmor(e, 0.1);
                    Skills.freshDamage(p, e, n);
                }
                sound(p, SoundEvents.GUARDIAN_ATTACK, 1.6F);
            }
            case "chain" -> {
                // from the enemy that was hit; together with a beam that is the one the beam found
                LivingEntity struck = r.acts().stream().anyMatch(o -> o.verb().equals("beam")) ? d.live.struck : t, from = struck;
                if (r.trigger().equals("hurt") || r.trigger().equals("struck")) from = p; // it goes off around the player, whoever set it off included
                if (from == null) return false;
                double range = a.count() > 1 ? a.count() : 6;
                int hits = 0;
                List<LivingEntity> near = new ArrayList<>(foes(p, from.position(), range));
                Vec3 middle = from.position();
                near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(middle)));
                for (LivingEntity e : near) {
                    if (e == from) continue;
                    Vec3 x = from.getBoundingBox().getCenter(), y = e.getBoundingBox().getCenter();
                    for (double f = 0; f <= 1; f += 0.12) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x.lerp(y, f).x, x.lerp(y, f).y, x.lerp(y, f).z, 1, 0.05, 0.05, 0.05, 0);
                    Skills.freshDamage(p, e, n);
                    if (++hits == 3) break;
                }
                return hits > 0;
            }
            case "line" -> {
                Vec3 way = Vec3.directionFromRotation(0, p.getYRot());
                List<LivingEntity> hit = new ArrayList<>();
                for (int i = 1; i <= 8; i++) {
                    Vec3 at = Things.ground(level, p.position().add(way.scale(i)).add(0, 1, 0));
                    for (double y = 0; y < 1.2; y += 0.3) Things.puff(level, kind, at.add(0, y, 0), 2, 0.15);
                    for (LivingEntity e : foes(p, at.add(0, 0.5, 0), 1.1)) if (!hit.contains(e)) {
                        hit.add(e);
                        Skills.freshDamage(p, e, n);
                        Things.touch(p, e, kind, power);
                    }
                }
                sound(p, SoundEvents.EVOKER_FANGS_ATTACK, 1);
            }
            case "fangdown" -> {
                Vec3 at = Things.ground(level, p.position());
                Things.puff(level, "fang", at.add(0, 0.4, 0), 30, 1);
                for (LivingEntity e : foes(p, at, 2.8)) Skills.freshDamage(p, e, n);
                sound(p, SoundEvents.EVOKER_FANGS_ATTACK, 1.2F);
            }
            case "rain" -> {
                Vec3 at = aimedPlace(p, t, 20);
                d.live.falling = a.count();
                for (int i = 0; i < a.count(); i++) {
                    Vec3 v = a.count() == 1 ? at.add(0, 7, 0) : overSomeone(p, at, 7);
                    drop(p, v, kind, n, power, 1 + i * 5);
                }
            }
            case "volcano" -> {
                Vec3 at = aimedPlace(p, t, 12);
                Things.add(new Things.Often(p, 100, 5, () -> {
                    Things.puff(level, "fire", at.add(0, 0.5, 0), 6, 0.2);
                    if (p.getRandom().nextInt(2) == 0) drop(p, overSomeone(p, at, 5), "fire", n, power, 1);
                    // too close: the player gets burned as well
                    if (p.level() == level && p.position().distanceTo(at) < 2 && p.getHealth() > 2) p.hurt(level.damageSources().inFire(), 1);
                    return true;
                }));
                sound(p, SoundEvents.FIRECHARGE_USE, 0.6F);
            }
            case "pillar" -> {
                Vec3 at = aimedPlace(p, t, 10);
                Things.add(new Things.Later(p, 50, q -> Skills.boom(q, at.add(0, 1, 0), 4, n, true)) {
                    @Override
                    void during(ServerPlayer q) {
                        if (left % 4 == 0) for (double y = 0; y < 2.4; y += 0.3) Things.puff(level, "stone", at.add(0, y, 0), 2, 0.2);
                    }
                });
                sound(p, SoundEvents.STONE_PLACE, 0.6F);
            }
            case "wall" -> Things.add(new Things.Wall(p, kind, (int) (n * 20)));
            case "zone" -> Things.add(new Things.Zone(p, aimedPlace(p, t, 12), kind, 3, (int) (n * 20), power));
            case "pal" -> {
                Vec3 at = (t != null ? t : p).position().add(0, 0.6, 0);
                for (int i = 0; i < a.count(); i++) {
                    if (kind.equals("maggot") && Things.count(p, kind) >= 3) break;
                    Things.add(new Things.Pal(p, at.add((p.getRandom().nextDouble() - 0.5) * 2, 0, (p.getRandom().nextDouble() - 0.5) * 2), kind, (int) (n * 20), (float) (2 * power)));
                }
                sound(p, SoundEvents.EVOKER_PREPARE_SUMMON, 1.5F);
            }
            case "boom" -> {
                if (t == null) return false;
                // a little on the player's side, so that it throws the enemy away
                Vec3 mid = t.getBoundingBox().getCenter(), way = p.position().subtract(t.position()).multiply(1, 0, 1);
                Skills.boom(p, way.lengthSqr() < 0.01 ? mid : mid.add(way.normalize().scale(0.4)), 2.5, n, false);
            }
            case "tofront" -> {
                if (t == null) return false;
                Vec3 side = t.position().subtract(p.position()).multiply(1, 0, 1);
                if (side.lengthSqr() < 4) return false;
                Vec3 to = t.position().subtract(side.normalize().scale(1 + t.getBbWidth() / 2));
                if (!jump(p, to)) return false;
            }
            case "grapple" -> {
                LivingEntity e = Skills.aimed(p, LivingEntity.class, 16, 0.3, x -> Skills.isFoe(p, x) && !Skills.isBoss(x));
                if (e != null) {
                    Skills.pull(p, d, e);
                } else {
                    HitResult h = level.clip(new ClipContext(eye, eye.add(look.scale(18)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                    if (h.getType() == HitResult.Type.MISS) return false;
                    Vec3 way = h.getLocation().subtract(p.position());
                    push(p, way.normalize().scale(Math.min(1.8, 0.5 + way.length() * 0.09)).add(0, 0.25, 0));
                    p.resetFallDistance();
                }
                sound(p, SoundEvents.FISHING_BOBBER_RETRIEVE, 0.7F);
            }
            case "passfoe" -> {
                LivingEntity e = Skills.nearestFoe(p, p.position(), 8);
                if (e == null) return false;
                for (MobEffectInstance x : List.copyOf(p.getActiveEffects())) if (x.getEffect().getCategory() == MobEffectCategory.HARMFUL) {
                    e.addEffect(new MobEffectInstance(x.getEffect(), x.getDuration(), x.getAmplifier()), p);
                    p.removeEffect(x.getEffect());
                    Things.add(new Things.Seek(p, p.getEyePosition(), e, "ink", 0, power));
                    break;
                }
            }
            case "loosesword" -> {
                if (d.swords == 0) Souls.tell(p, Component.translatable("message.soulcards.no_swords").withStyle(ChatFormatting.GRAY));
                if (t == null || d.swords == 0) return false;
                for (int i = 0; i < d.swords; i++) {
                    double w = Math.PI * 2 / d.swords * i;
                    Things.add(new Things.Seek(p, p.position().add(Math.cos(w) * 0.8, 2, Math.sin(w) * 0.8), t, "sword", n, power));
                }
                d.swords = 0;
                Souls.syncState(p);
                sound(p, SoundEvents.TRIDENT_THROW, 1.3F);
            }
            case "replant" -> {} // done where the block was broken
            default -> {
                return Vanilla.free(r, a, p, d, t, power);
            }
        }
        return true;
    }

    /** A place above the ground around here, mostly above an enemy. */
    private static Vec3 overSomeone(ServerPlayer p, Vec3 at, double high) {
        List<LivingEntity> near = foes(p, at.add(0, 0.5, 0), 4);
        if (!near.isEmpty() && p.getRandom().nextInt(4) > 0) {
            LivingEntity e = near.get(p.getRandom().nextInt(near.size()));
            return e.position().add((p.getRandom().nextDouble() - 0.5) * 0.6, high, (p.getRandom().nextDouble() - 0.5) * 0.6);
        }
        return at.add((p.getRandom().nextDouble() - 0.5) * 6, high, (p.getRandom().nextDouble() - 0.5) * 6);
    }

    /** Something falls from above and hits whoever stands there. */
    private static void drop(ServerPlayer p, Vec3 from, String kind, float damage, double power, int wait) {
        Things.add(new Things.Later(p, wait, q -> Things.add(new Things.Bolt(q, from, new Vec3(0, -0.8, 0), kind, damage, power))));
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
        p.level().playSound(null, p, s, SoundSource.PLAYERS, 0.7F, pitch);
    }

    static void push(ServerPlayer p, Vec3 v) {
        p.setDeltaMovement(v);
        p.hurtMarked = true;
    }

    /** Teleports if there is room. */
    private static boolean jump(ServerPlayer p, Vec3 to) {
        AABB box = p.getBoundingBox().move(p.position().scale(-1));
        for (double up = 0; up <= 1.5; up += 0.5) {
            Vec3 v = to.add(0, up, 0);
            if (!p.level().noCollision(p, box.move(v))) continue;
            Things.puff(p.serverLevel(), "void", p.position().add(0, 1, 0), 20, 0.3);
            if (p.isPassenger()) p.stopRiding();
            p.teleportTo(v.x, v.y, v.z);
            p.resetFallDistance();
            p.level().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.2F);
            Resonances.warped(p);
            return true;
        }
        return false;
    }

    /** To a safe place some blocks away, away from the enemies if possible. */
    static boolean flee(LivingEntity e, double far) {
        Vec3 best = null;
        double most = -1;
        for (int i = 0; i < 24; i++) {
            double a = e.getRandom().nextDouble() * Math.PI * 2, f = far * (0.6 + e.getRandom().nextDouble() * 0.4);
            Vec3 v = Things.ground((ServerLevel) e.level(), e.position().add(Math.cos(a) * f, 2, Math.sin(a) * f));
            BlockPos b = BlockPos.containing(v);
            if (!e.level().getBlockState(b.below()).isFaceSturdy(e.level(), b.below(), net.minecraft.core.Direction.UP) || !e.level().getFluidState(b).isEmpty()
                    || !e.level().noCollision(e, e.getBoundingBox().move(e.position().scale(-1)).move(v))) continue;
            double room = 20;
            for (Mob m : e.level().getEntitiesOfClass(Mob.class, new AABB(v, v).inflate(12), m -> m instanceof net.minecraft.world.entity.monster.Enemy)) room = Math.min(room, m.position().distanceTo(v));
            if (room > most) {
                most = room;
                best = v;
            }
        }
        if (best == null) return false;
        if (e instanceof ServerPlayer p) return jump(p, best);
        e.teleportTo(best.x, best.y, best.z);
        return true;
    }

    // ---- to friends

    private static boolean allies(Rule.Act a, ServerPlayer p, double power) {
        List<LivingEntity> friends = friends(p);
        double n = a.num() * power;
        if (a.verb().equals("healworst")) {
            friends.stream().filter(e -> e.getHealth() < e.getMaxHealth()).min(Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth())).ifPresent(e -> {
                e.heal((float) n);
                hearts(e);
            });
            return !friends.isEmpty();
        }
        for (LivingEntity e : friends) {
            switch (a.verb()) {
                case "heal" -> {
                    if (e.getHealth() >= e.getMaxHealth()) continue;
                    e.heal((float) n);
                    hearts(e);
                }
                case "petheal" -> {
                    if (e instanceof Player || e.getHealth() >= e.getMaxHealth()) continue;
                    e.heal((float) n);
                    hearts(e);
                }
                case "might" -> effect(p, e, MobEffects.DAMAGE_BOOST, n, 0);
                case "swift" -> effect(p, e, MobEffects.MOVEMENT_SPEED, n, 0);
                case "shield" -> {
                    if (e.getAbsorptionAmount() < n) e.setAbsorptionAmount((float) n);
                }
                case "air" -> e.setAirSupply(e.getMaxAirSupply());
                case "flee" -> flee(e, n);
                default -> throw new IllegalStateException("allies can't " + a.verb());
            }
        }
        return !friends.isEmpty();
    }

    private static void hearts(LivingEntity e) {
        ((ServerLevel) e.level()).sendParticles(ParticleTypes.HEART, e.getX(), e.getY() + e.getBbHeight() + 0.2, e.getZ(), 1, 0.2, 0.1, 0.2, 0);
    }

    // ---- to the player

    private static boolean self(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        Live v = d.live;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        double n = a.num() * power;
        String id = r.card().id;
        switch (a.verb()) {
            case "heal" -> Skills.heal(p, d, (float) n);
            case "shield" -> {
                if (p.getAbsorptionAmount() < n) p.setAbsorptionAmount((float) n);
            }
            case "cocoon" -> {
                // like a shield, but it falls off after ten seconds
                if (p.getAbsorptionAmount() < n) p.setAbsorptionAmount((float) n);
                float had = p.getAbsorptionAmount();
                long until = now + 200;
                v.set(id + "/cocoon", now, 10);
                Things.add(new Things.Later(p, 200, q -> {
                    Live w = SoulStore.get(q).live;
                    // another kill in the meantime has made a new one
                    if (w.until.getOrDefault(id + "/cocoon", 0L) <= until && q.getAbsorptionAmount() <= had) q.setAbsorptionAmount(0);
                }));
            }
            case "might" -> effect(p, p, MobEffects.DAMAGE_BOOST, n, 0);
            case "swift" -> effect(p, p, MobEffects.MOVEMENT_SPEED, n, 1);
            case "tough" -> effect(p, p, MobEffects.DAMAGE_RESISTANCE, n, 0);
            case "regen" -> effect(p, p, MobEffects.REGENERATION, n, 0);
            case "leaping" -> effect(p, p, MobEffects.JUMP, n, 1);
            case "floaty" -> effect(p, p, MobEffects.SLOW_FALLING, n, 0);
            case "unseen" -> effect(p, p, MobEffects.INVISIBILITY, n, 0);
            case "slow" -> effect(p, p, MobEffects.MOVEMENT_SLOWDOWN, a.num() * weaker(r, d), 1);
            case "root" -> effect(p, p, MobEffects.MOVEMENT_SLOWDOWN, a.num() * weaker(r, d), 6);
            case "ready", "true" -> v.set(id + "/" + a.verb(), now, n);
            case "after" -> v.set(id + "/after", now, a.num());
            case "open" -> v.set("open", now, a.num() * weaker(r, d));
            case "dull" -> {
                v.set("dull", now, a.num() * weaker(r, d));
                v.dull = a.count() > 1 ? a.count() / 100.0 : 0.2;
            }
            case "steady" -> v.set("steady", now, n);
            case "ghost" -> v.set("ghost", now, n);
            case "sword" -> {
                if (d.swords >= 5) return false;
                d.swords++;
                level.playSound(null, p, SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.6F, 1.2F + d.swords * 0.12F);
                Souls.syncState(p);
            }
            case "wear" -> {
                // t = whoever has just fallen
                double armor = t == null ? 0 : Math.min(20, t.getArmorValue());
                // a worse one is left lying: otherwise zombies would keep the armour of a knight on for ever
                if (armor <= 0 || v.on(id + "/worn", now) && armor < v.worn) return false;
                v.worn = armor;
                v.set(id + "/worn", now, a.num());
                level.playSound(null, p, SoundEvents.ARMOR_EQUIP_CHAIN, SoundSource.PLAYERS, 1, 0.8F);
                Souls.tell(p, Component.translatable("message.soulcards.worn", (int) v.worn).withStyle(ChatFormatting.AQUA));
            }
            case "gift" -> {
                BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
                for (ItemStack s : loot(level, "gift")) {
                    ItemEntity e = new ItemEntity(level, bed.getX() + 0.5, bed.getY() + 0.8, bed.getZ() + 0.5, s, 0, 0.1, 0);
                    e.setDefaultPickUpDelay();
                    level.addFreshEntity(e);
                }
                p.playNotifySound(SoundEvents.CAT_PURREOW, SoundSource.PLAYERS, 1, 0.8F);
                p.sendSystemMessage(Component.translatable("message.soulcards.gift").withStyle(ChatFormatting.GOLD));
            }
            case "bite" -> {
                d.biteUntil = now + Math.round(n * 20);
                Souls.syncState(p);
            }
            case "laststand" -> {
                d.standing = (int) Math.round(n * 20);
                p.setHealth(1);
                level.playSound(null, p, SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 0.8F, 0.6F);
                Souls.tell(p, Component.translatable("message.soulcards.standing").withStyle(ChatFormatting.DARK_RED));
            }
            case "mimic" -> {
                double attack = t != null && t.getAttribute(Attributes.ATTACK_DAMAGE) != null ? t.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2;
                v.mimic = Math.min(8, attack * 0.6) * power;
                v.set("mimic", now, a.num());
            }
            case "decoy" -> decoy(p, d, n);
            case "burnlife" -> Things.add(new Things.Often(p, (int) (a.num() * 20), 60, () -> pay(p, 1)));
            case "pay" -> pay(p, (float) a.num());
            case "food" -> p.getFoodData().eat((int) Math.round(n), 0.3F);
            case "autoeat" -> autoEat(p);
            case "nibble" -> {
                int slot = Skills.find(p, ItemStack::isEdible);
                if (slot >= 0) p.getInventory().getItem(slot).shrink(1);
            }
            case "clean" -> {
                p.clearFire();
                for (MobEffectInstance x : List.copyOf(p.getActiveEffects())) if (x.getEffect().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(x.getEffect());
            }
            case "unhunger" -> {
                p.removeEffect(MobEffects.HUNGER);
                p.removeEffect(MobEffects.POISON);
            }
            case "shed" -> p.getActiveEffects().stream().filter(x -> x.getEffect().getCategory() == MobEffectCategory.HARMFUL).findFirst().map(MobEffectInstance::getEffect).ifPresent(p::removeEffect);
            case "undoom" -> Things.undoom(p);
            case "revive" -> {
                p.setHealth((float) Math.max(1, p.getMaxHealth() * Math.min(0.5, n / 100)));
                p.clearFire();
                level.broadcastEntityEvent(p, (byte) 35);
            }
            case "endure" -> {
                p.setHealth(1);
                level.playSound(null, p, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.5F, 1.6F);
            }
            case "boom" -> {
                Skills.boom(p, p.position().add(0, 0.4, 0), 4, (float) n, true);
                Combos.parent(p, d, r.card());
            }
            case "deathboom" -> {
                // the weakness of the mungus: this one hurts everybody but doesn't touch blocks
                level.explode(null, p.getX(), p.getY() + 0.5, p.getZ(), 2, Level.ExplosionInteraction.NONE);
            }
            case "lateboom" -> Things.add(new Things.Later(p, 15, q -> Skills.boom(q, q.position().add(0, 0.6, 0), 5, (float) n, true)));
            case "mine" -> Things.add(new Things.Mine(p, (float) n));
            case "zone" -> Things.add(new Things.Zone(p, p.position(), a.kind(), a.kind().equals("monolith") ? 4 : a.kind().equals("ban") ? 5 : 3, (int) (n * 20), power));
            case "hop" -> push(p, new Vec3(p.getLookAngle().x * 0.7, a.num(), p.getLookAngle().z * 0.7));
            case "dash", "latedash" -> {
                double speed = a.num();
                if (a.verb().equals("dash")) dash(p, d, speed);
                else Things.add(new Things.Later(p, 20, q -> {
                    q.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    dash(q, SoulStore.get(q), speed);
                }));
            }
            case "airstep" -> {
                push(p, new Vec3(p.getDeltaMovement().x, 0.42, p.getDeltaMovement().z));
                p.resetFallDistance();
                Things.puff(level, "stone", p.position(), 20, 0.4);
            }
            case "blink" -> {
                Vec3 to = Skills.warpTarget(p, n);
                if (to == null || !jump(p, to)) return false;
            }
            case "flee" -> {
                return flee(p, n);
            }
            case "rescue" -> {
                if (v.safe == null) return false;
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(v.safe.x, v.safe.y, v.safe.z);
                p.resetFallDistance();
                level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 0.8F);
            }
            case "burrow" -> burrow(p, d, a.num(), power);
            case "fly" -> {
                v.set("fly", now, n);
                push(p, p.getDeltaMovement().add(0, 0.6, 0));
                Souls.syncState(p);
            }
            case "warn" -> {
                p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8F, 0.7F);
                Souls.tell(p, Component.translatable("message.soulcards.warn").withStyle(ChatFormatting.RED));
            }
            case "reveal" -> {
                for (LivingEntity e : foes(p, p.position(), a.kind().equals("near") ? 12 : 24)) effect(p, e, MobEffects.GLOWING, n, 0);
                p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 0.8F);
            }
            case "callall" -> {
                for (LivingEntity e : foes(p, p.position(), 24)) if (e instanceof Mob m) m.setTarget(p);
                level.playSound(null, p, SoundEvents.GHAST_SCREAM, SoundSource.PLAYERS, 1.5F, 1.2F);
            }
            case "chests" -> {
                return chests(p);
            }
            case "oreslook" -> {
                return oresAhead(p);
            }
            case "oremem" -> {
                return sameOre(p, d);
            }
            case "grow" -> grow(p, p.blockPosition(), 3);
            case "growlook" -> {
                HitResult h = p.pick(6, 1, false);
                if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) grow(p, b.getBlockPos(), 0);
            }
            case "lure" -> {
                for (Animal m : level.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(14))) if (m.getTarget() == null && m.distanceTo(p) > 3) m.getNavigation().moveTo(p, 1.1);
            }
            case "rain" -> level.setWeatherParameters(0, 2400, true, false);
            case "mend" -> {
                List<ItemStack> worn = new ArrayList<>();
                for (EquipmentSlot s : EquipmentSlot.values()) if (p.getItemBySlot(s).isDamaged()) worn.add(p.getItemBySlot(s));
                if (worn.isEmpty()) return false;
                ItemStack s = worn.get(p.getRandom().nextInt(worn.size()));
                s.setDamageValue(Math.max(0, s.getDamageValue() - (int) Math.round(n)));
            }
            case "stash" -> {
                return stash(p);
            }
            case "swallow" -> {} // done with the drops of the mob
            case "spitout" -> {
                if (d.belly.isEmpty()) {
                    Souls.tell(p, Component.translatable("message.soulcards.belly_empty").withStyle(ChatFormatting.GRAY));
                    return true;
                }
                for (ItemStack s : d.belly) spit(p, s);
                d.belly.clear();
                sound(p, SoundEvents.PLAYER_BURP, 0.6F);
            }
            case "spill" -> {
                if (!d.belly.isEmpty()) spit(p, d.belly.remove(p.getRandom().nextInt(d.belly.size())));
            }
            case "eatbone" -> {
                int slot = Skills.find(p, s -> s.is(Items.BONE));
                if (slot < 0) {
                    Souls.tell(p, Component.translatable("message.soulcards.no_bone").withStyle(ChatFormatting.RED));
                    return false;
                }
                p.getInventory().getItem(slot).shrink(1);
                Skills.heal(p, d, (float) n);
                sound(p, SoundEvents.SKELETON_HURT, 1.4F);
            }
            case "load" -> {
                BlockState under = level.getBlockState(p.blockPosition().below());
                if (v.loaded >= 4 || !p.onGround() || under.isAir()) return false;
                v.loaded++;
                level.playSound(null, p, under.getSoundType().getBreakSound(), SoundSource.PLAYERS, 0.8F, 0.8F);
                Souls.tell(p, Component.translatable("message.soulcards.loaded", v.loaded).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            case "drainallies" -> {
                float got = 2;
                for (LivingEntity e : friends(p)) {
                    if (e instanceof ServerPlayer || e.getHealth() <= 2) continue;
                    float take = Math.min(4, e.getHealth() - 1);
                    e.setHealth(e.getHealth() - take);
                    got += take;
                    Things.puff(level, "wart", e.getBoundingBox().getCenter(), 10, 0.3);
                }
                p.heal(Math.min(got, (float) n));
            }
            case "delayward" -> {
                for (Rule o : r.card().rules) if (o.trigger().startsWith("ward") && d.cooldown(o.key(), now) > 0)
                    d.startCooldown(o.key(), now, d.cooldown(o.key(), now) + (int) (a.num() * 20));
            }
            case "grudge" -> v.set("grudge", now, a.num());
            case "negate", "moreore" -> {} // done where the damage or the block is handled
            case "find" -> {
                for (ItemStack s : loot(level, a.kind())) {
                    if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
                }
                p.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.6F);
            }
            default -> {
                return Vanilla.self(r, a, p, d, power);
            }
        }
        return true;
    }

    /** Drawbacks inside of a skill also get half as long at level 3. */
    static double weaker(Rule r, SoulData d) {
        return d.level(r.card()) >= Balance.MAX_LEVEL ? 0.5 : 1;
    }

    /** Costs life, but never the last bit. */
    static boolean pay(ServerPlayer p, float amount) {
        if (!p.isAlive() || p.getAbilities().invulnerable) return true;
        if (p.getHealth() > amount + 0.5F) p.setHealth(p.getHealth() - amount);
        return true;
    }

    private static void dash(ServerPlayer p, SoulData d, double speed) {
        Vec3 way = Vec3.directionFromRotation(Math.min(0, p.getXRot() * 0.5F), p.getYRot());
        push(p, new Vec3(way.x * speed, Math.max(0.25, way.y * speed), way.z * speed));
        d.live.dashed = p.level().getGameTime();
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F);
    }

    static void decoy(ServerPlayer p, SoulData d, double seconds) {
        d.live.set("decoy", p.level().getGameTime(), seconds);
        Vec3 at = p.position();
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p)) forget(m);
        Things.add(new Things.Often(p, (int) (seconds * 20), 4, () -> {
            if (!d.live.on("decoy", p.level().getGameTime())) return false;
            for (double y = 0.2; y < 1.9; y += 0.3) Things.puff(p.serverLevel(), "ink", at.add(0, y, 0), 1, 0.12);
            for (LivingEntity e : foes(p, at, 16)) if (e instanceof Mob m && m.getTarget() == null && !Skills.isBoss(m)) m.getNavigation().moveTo(at.x, at.y, at.z, 1);
            return true;
        }));
    }

    private static void burrow(ServerPlayer p, SoulData d, double seconds, double power) {
        long now = p.level().getGameTime();
        d.live.set("ghost", now, seconds);
        d.live.set("under", now, seconds);
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, (int) (seconds * 20), 0, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, (int) (seconds * 20), 2, false, false));
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p)) forget(m);
        sound(p, SoundEvents.SAND_BREAK, 0.6F);
        Things.add(new Things.Later(p, (int) (seconds * 20), q -> {
            if (!q.isAlive()) return;
            for (LivingEntity e : foes(q, q.position(), 3)) {
                Skills.freshDamage(q, e, (float) (6 * power));
                if (Skills.isBoss(e)) continue;
                e.setDeltaMovement(e.getDeltaMovement().x, 0.85, e.getDeltaMovement().z);
                e.hurtMarked = true;
            }
            Things.puff(q.serverLevel(), "mud", q.position().add(0, 0.3, 0), 40, 0.8);
            sound(q, SoundEvents.GENERIC_EXPLODE, 1.4F);
        }) {
            @Override
            void during(ServerPlayer q) {
                if (left % 2 == 0) Things.puff(q.serverLevel(), "mud", q.position().add(0, 0.1, 0), 4, 0.25);
            }
        });
    }

    private static void autoEat(ServerPlayer p) {
        int best = -1, value = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEdible() || s.getFoodProperties(p) == null || s.getItem().hasCraftingRemainingItem(s)) continue;
            // nothing that makes ill
            if (s.getFoodProperties(p).getEffects().stream().anyMatch(e -> e.getFirst() != null && e.getFirst().getEffect().getCategory() == MobEffectCategory.HARMFUL)) continue;
            if (s.getFoodProperties(p).getNutrition() > value) {
                value = s.getFoodProperties(p).getNutrition();
                best = i;
            }
        }
        if (best >= 0) p.getInventory().setItem(best, p.eat(p.level(), p.getInventory().getItem(best)));
    }

    private static void spit(ServerPlayer p, ItemStack s) {
        ItemEntity e = p.drop(s, false);
        if (e != null) e.setNoPickUpDelay();
    }

    static List<ItemStack> loot(ServerLevel level, String table) {
        return level.getServer().getLootData().getLootTable(new ResourceLocation("soulcards", "gameplay/" + table)).getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY));
    }

    // ---- the world

    /** Crops get a few more chances to grow. radius 0 = only this block. */
    private static void grow(ServerPlayer p, BlockPos at, int radius) {
        ServerLevel level = p.serverLevel();
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-radius, -1, -radius), at.offset(radius, 1, radius))) {
            BlockState s = level.getBlockState(b);
            if (!(s.getBlock() instanceof BonemealableBlock) || !(s.is(BlockTags.CROPS) || s.is(BlockTags.SAPLINGS) || radius == 0 && s.getBlock() instanceof net.minecraft.world.level.block.MushroomBlock)) continue;
            BlockPos pos = b.immutable();
            for (int i = 0; i < (radius == 0 ? 8 : 3) && level.getBlockState(pos).equals(s); i++) level.getBlockState(pos).randomTick(level, pos, level.random);
            if (!level.getBlockState(pos).equals(s)) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0);
        }
    }

    /** Chests and barrels in the ground or in the open, up to 12 blocks away: a sound and a trail towards the nearest. */
    private static boolean chests(ServerPlayer p) {
        BlockEntity best = null;
        for (int x = p.blockPosition().getX() - 12 >> 4; x <= p.blockPosition().getX() + 12 >> 4; x++) for (int z = p.blockPosition().getZ() - 12 >> 4; z <= p.blockPosition().getZ() + 12 >> 4; z++) {
            if (!p.level().hasChunk(x, z)) continue;
            for (BlockEntity e : p.level().getChunk(x, z).getBlockEntities().values()) {
                if (!(e instanceof ChestBlockEntity || e instanceof BarrelBlockEntity) || !e.getBlockPos().closerThan(p.blockPosition(), 12)) continue;
                if (best == null || e.getBlockPos().distSqr(p.blockPosition()) < best.getBlockPos().distSqr(p.blockPosition())) best = e;
            }
        }
        if (best == null) return false;
        p.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
        trail(p, Vec3.atCenterOf(best.getBlockPos()));
        return true;
    }

    private static void trail(ServerPlayer p, Vec3 to) {
        Vec3 from = p.getEyePosition().subtract(0, 0.4, 0);
        for (int i = 2; i < 9; i++) {
            Vec3 v = from.lerp(to, i / 12.0);
            p.serverLevel().sendParticles(p, ParticleTypes.WAX_ON, true, v.x, v.y, v.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** Ore behind the wall the player looks at sparkles through it. */
    private static boolean oresAhead(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        int shown = 0;
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(eye).offset(-10, -10, -10), BlockPos.containing(eye).offset(10, 10, 10))) {
            Vec3 to = Vec3.atCenterOf(b).subtract(eye);
            if (to.length() > 10 || to.normalize().dot(look) < 0.9 || !p.level().getBlockState(b).is(Tags.Blocks.ORES)) continue;
            spark(p, b);
            if (++shown == 12) break;
        }
        return shown > 0;
    }

    private static void spark(ServerPlayer p, BlockPos b) {
        p.serverLevel().sendParticles(p, ParticleTypes.GLOW, true, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 6, 0.35, 0.35, 0.35, 0);
        // the block itself hides them: a sign on the way there
        Vec3 v = p.getEyePosition().lerp(Vec3.atCenterOf(b), Math.min(0.5, 1.6 / Math.max(1, Math.sqrt(b.distSqr(p.blockPosition())))));
        p.serverLevel().sendParticles(p, ParticleTypes.WAX_ON, true, v.x, v.y, v.z, 1, 0.02, 0.02, 0.02, 0);
    }

    private static boolean sameOre(ServerPlayer p, SoulData d) {
        if (d.lastOre == null) return false;
        for (BlockPos b : BlockPos.withinManhattan(p.blockPosition(), 6, 6, 6)) {
            if (!p.level().getBlockState(b).is(d.lastOre)) continue;
            spark(p, b);
            Souls.tell(p, Component.translatable("message.soulcards.ore_near", d.lastOre.getName()).withStyle(ChatFormatting.GOLD));
            return true;
        }
        return false;
    }

    /** What the player holds flies home, into a chest near the bed. */
    private static boolean stash(ServerPlayer p) {
        ItemStack s = p.getMainHandItem();
        if (!sendHome(p, s)) {
            Souls.tell(p, Component.translatable(s.isEmpty() ? "message.soulcards.stash_empty" : "message.soulcards.stash_home").withStyle(ChatFormatting.RED));
            return false;
        }
        Souls.tell(p, Component.translatable("message.soulcards.stashed").withStyle(ChatFormatting.GREEN));
        p.level().playSound(null, p, SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 1, 1);
        return true;
    }

    /** Into the chests and barrels near the bed. Takes away from the stack what has found room; false = nothing has. */
    static boolean sendHome(ServerPlayer p, ItemStack s) {
        ServerLevel level = p.getRespawnPosition() == null ? null : p.server.getLevel(p.getRespawnDimension());
        if (s.isEmpty() || level == null) return false;
        boolean any = false;
        for (BlockPos b : BlockPos.withinManhattan(p.getRespawnPosition(), 10, 4, 10)) {
            BlockState state = level.getBlockState(b);
            Container box = state.getBlock() instanceof ChestBlock c ? ChestBlock.getContainer(c, state, level, b, true) : level.getBlockEntity(b) instanceof BarrelBlockEntity x ? x : null;
            if (box == null) continue;
            int before = s.getCount();
            for (int i = 0; i < box.getContainerSize() && !s.isEmpty(); i++) {
                ItemStack in = box.getItem(i);
                if (in.isEmpty()) {
                    box.setItem(i, s.split(Math.min(s.getMaxStackSize(), box.getMaxStackSize())));
                } else if (ItemStack.isSameItemSameTags(in, s)) {
                    int more = Math.min(s.getCount(), Math.min(in.getMaxStackSize(), box.getMaxStackSize()) - in.getCount());
                    if (more > 0) {
                        in.grow(more);
                        s.shrink(more);
                    }
                }
            }
            box.setChanged();
            any |= s.getCount() < before;
            if (s.isEmpty()) break;
        }
        return any;
    }

    /** Ore drops once more, unless it was taken as a block. */
    static void moreOre(ServerPlayer p, BlockState state, BlockPos pos) {
        if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, p.getMainHandItem()) > 0 || !p.hasCorrectToolForDrops(state)) return;
        Block.dropResources(state, p.level(), pos, null, p, p.getMainHandItem());
    }
}
