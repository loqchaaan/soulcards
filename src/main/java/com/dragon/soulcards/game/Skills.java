package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.network.FanfarePacket;
import com.dragon.soulcards.network.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** What the cards do. Server side, except {@link #touchingWall} which the client's climbing also uses. */
public final class Skills {
    private Skills() {}

    /** True while a card's own damage is being dealt: other cards don't react to it (no chains). */
    static boolean followUp;

    // ---- skill key

    public static void use(ServerPlayer p, Card c) {
        SoulData d = SoulStore.get(p);
        if (c == null || !c.active() || !d.has(c) || !p.isAlive() || p.isSpectator()) return;
        int wait = d.cooldown(c.id, p.level().getGameTime());
        if (wait > 0) {
            fail(p, Component.translatable("message.soulcards.cooldown", c.title(), (wait + 19) / 20));
            return;
        }
        if (!c.byHand()) {
            Perks.key(p, d, c);
            if (d.cooldown(c.id, p.level().getGameTime()) > 0) Resonances.used(p, d, c);
        }
        if (c == Card.CREEPER) startFuse(p, d);
        if (c == Card.ENDERMAN) warp(p, d);
        if (c == Card.PLATYPUS) sense(p, d);
        if (c == Card.RHINO) paintHorn(p, d);
        if (c == Card.MOSQUITO) bloodShot(p, d);
        if (c == Card.TOAD) tongue(p, d);
    }

    private static void fail(ServerPlayer p, Component why) {
        Souls.tell(p, why.copy().withStyle(ChatFormatting.RED));
    }

    private static void cooldown(ServerPlayer p, SoulData d, String skill, int ticks) {
        d.startCooldown(skill, p.level().getGameTime(), ticks);
        Souls.syncState(p);
    }

    // ---- creeper

    private static void startFuse(ServerPlayer p, SoulData d) {
        if (d.fuse > 0) return;
        if (!p.getAbilities().instabuild && p.getFoodData().getFoodLevel() <= Balance.CREEPER_FOOD) {
            fail(p, Component.translatable("message.soulcards.hungry"));
            return;
        }
        d.fuse = d.hasB(Card.CREEPER) ? Balance.CREEPER_FUSE_QUICK : Balance.CREEPER_FUSE;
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
        cooldown(p, d, Card.CREEPER.id, d.at(Card.CREEPER, Balance.CREEPER_COOLDOWN));
        boom(p, p.position().add(0, 0.8, 0), d.hasA(Card.CREEPER) ? Balance.CREEPER_RADIUS_WIDE : Balance.CREEPER_RADIUS, Balance.CREEPER_DAMAGE, true);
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

    /** Damage by a card itself. */
    static void cardDamage(ServerPlayer p, LivingEntity target, float amount) {
        boolean before = followUp;
        followUp = true;
        try {
            target.hurt(p.level().damageSources().playerAttack(p), amount);
        } finally {
            followUp = before;
        }
    }

    /** The same, even right after another hit. For the few big hits that have to be earned first. */
    static void freshDamage(ServerPlayer p, LivingEntity target, float amount) {
        target.invulnerableTime = 0;
        cardDamage(p, target, amount);
    }

    /** For clouds and bleeding: hurts without pushing the enemy away each time. */
    static void quietDamage(ServerPlayer p, LivingEntity target, float amount) {
        Vec3 before = target.getDeltaMovement();
        freshDamage(p, target, amount);
        target.setDeltaMovement(before);
    }

    static boolean isFoe(ServerPlayer p, LivingEntity e) {
        if (e == p || e instanceof Player || !e.isAlive() || isPet(p, e)) return false;
        return e instanceof Enemy || e instanceof Mob m && m.getTarget() == p || owner(p, e) instanceof Enemy;
    }

    /** Belongs to a player. Other mods also use the owner for the helpers of enemies: those are no pets. */
    static boolean isPet(ServerPlayer p, LivingEntity e) {
        if (!(e instanceof OwnableEntity o) || o.getOwnerUUID() == null) return false;
        Entity owner = owner(p, e);
        // an owner who isn't there: a player who is offline, or an enemy that is already dead
        return owner instanceof Player || owner == null && !(e instanceof Mob m && !(e instanceof TamableAnimal) && m.getTarget() == p);
    }

    private static Entity owner(ServerPlayer p, LivingEntity e) {
        if (!(e instanceof OwnableEntity o) || o.getOwnerUUID() == null) return null;
        Player player = p.server.getPlayerList().getPlayer(o.getOwnerUUID());
        return player != null ? player : p.serverLevel().getEntity(o.getOwnerUUID());
    }

    private static final TagKey<EntityType<?>> MINI_BOSSES = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("goety", "mini_bosses"));

    /** Too strong to be pulled or stopped. */
    static boolean isBoss(LivingEntity e) {
        Card c = Card.byMob(e.getType());
        return c != null && c.source == Card.Source.BOSS || e.getMaxHealth() >= Balance.BOSS_HEALTH
                || e.getType().is(Tags.EntityTypes.BOSSES) || e.getType().is(MINI_BOSSES);
    }

    /** The nearest of these the player looks straight at (give or take the margin), or null. */
    static <T extends Entity> T aimed(ServerPlayer p, Class<T> type, double range, double margin, Predicate<T> what) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(range));
        T best = null;
        double nearest = Double.MAX_VALUE;
        for (T e : p.level().getEntitiesOfClass(type, new AABB(eye, end).inflate(margin + 0.5), what)) {
            AABB box = e.getBoundingBox().inflate(margin);
            double far = box.contains(eye) ? 0 : box.clip(eye, end).map(eye::distanceTo).orElse(Double.MAX_VALUE);
            if (far < nearest && e != p && (p.hasLineOfSight(e) || e instanceof ItemEntity && overIt(p, e))) {
                best = e;
                nearest = far;
            }
        }
        return best;
    }

    /** Things that were dug up lie in a hole: seeing the space above is enough. */
    private static boolean overIt(ServerPlayer p, Entity item) {
        return p.level().clip(new ClipContext(p.getEyePosition(), item.position().add(0, 1.1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    // ---- enderman

    private static void warp(ServerPlayer p, SoulData d) {
        if (p.isInWaterOrRain()) {
            fail(p, Component.translatable("message.soulcards.wet"));
            return;
        }
        Vec3 from = p.position(), home = Combos.home(p, d);
        Vec3 to = home != null ? home : warpTarget(p, d.at(Card.ENDERMAN, Balance.WARP_RANGE));
        if (to == null) {
            fail(p, Component.translatable("message.soulcards.no_room"));
            return;
        }
        EntityTeleportEvent.EnderEntity event = ForgeEventFactory.onEnderTeleport(p, to.x, to.y, to.z);
        if (event.isCanceled()) return;
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 1);
        if (d.hasB(Card.ENDERMAN)) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(Balance.WARP_DAZE_RADIUS), e -> isFoe(p, e))) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.WARP_DAZE, 2), p);
            }
        }
        if (p.isPassenger()) p.stopRiding();
        p.teleportTo(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        p.resetFallDistance();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1.2F);
        cooldown(p, d, Card.ENDERMAN.id, d.hasA(Card.ENDERMAN) ? Balance.WARP_COOLDOWN_QUICK : Balance.WARP_COOLDOWN);
        Resonances.warped(p);
        if (home != null) Combos.cameHome(p, d);
        Combos.leftBehind(p, d, from);
    }

    /** The furthest place along the view where the player fits, or null. */
    static Vec3 warpTarget(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        HitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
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

    // ---- platypus

    /** One redstone: is there ore straight ahead? With the minnow and a line in the water: call a fish. */
    private static void sense(ServerPlayer p, SoulData d) {
        boolean fish = d.has(Combo.ELECTRIC_FLOAT) && p.fishing != null && onWater(p.fishing);
        if (fish) {
            int wait = d.cooldown(Combo.ELECTRIC_FLOAT.id, p.level().getGameTime());
            if (wait > 0) {
                fail(p, Component.translatable("message.soulcards.cooldown", Combo.ELECTRIC_FLOAT.title(), (wait + 19) / 20));
                return;
            }
            if (p.fishing.nibble > 0 || p.fishing.timeUntilHooked > 0) {
                fail(p, Component.translatable("message.soulcards.fish_coming"));
                return;
            }
        }
        if (!p.getAbilities().instabuild) {
            int slot = find(p, s -> s.is(Items.REDSTONE));
            if (slot < 0) {
                fail(p, Component.translatable("message.soulcards.no_redstone"));
                return;
            }
            p.getInventory().getItem(slot).shrink(1);
        }
        ServerLevel level = p.serverLevel();
        if (fish) {
            FishingHook hook = p.fishing;
            hook.timeUntilLured = 20;
            d.floatHook = hook.getId();
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hook.getX(), hook.getY() + 0.2, hook.getZ(), 15, 0.4, 0.1, 0.4, 0.1);
            level.playSound(null, hook.getX(), hook.getY(), hook.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.4F, 2);
            cooldown(p, d, Combo.ELECTRIC_FLOAT.id, Balance.FLOAT_COOLDOWN);
            discover(p, d, Combo.ELECTRIC_FLOAT);
            return;
        }
        BlockState ore = oreAhead(p, d.at(Card.PLATYPUS, Balance.SENSE_LENGTH), d.hasB(Card.PLATYPUS) ? 2 : 1);
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(1.5));
        if (ore == null) {
            Souls.tell(p, Component.translatable("message.soulcards.no_ore").withStyle(ChatFormatting.GRAY));
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.8F, 0.6F);
        } else {
            Souls.tell(p, (d.hasA(Card.PLATYPUS) ? Component.translatable("message.soulcards.ore_named", ore.getBlock().getName())
                    : Component.translatable("message.soulcards.ore")).withStyle(ChatFormatting.YELLOW));
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.6F);
            level.sendParticles(p, ParticleTypes.ELECTRIC_SPARK, false, at.x, at.y, at.z, 15, 0.2, 0.2, 0.2, 0.1);
        }
        cooldown(p, d, Card.PLATYPUS.id, Balance.SENSE_COOLDOWN);
    }

    /** The float bobs: now and then it is just above the surface. */
    private static boolean onWater(FishingHook hook) {
        return hook.isInWater() || hook.level().getFluidState(BlockPos.containing(hook.getX(), hook.getY() - 0.4, hook.getZ())).is(FluidTags.WATER);
    }

    /** The nearest ore in a square tunnel in the direction the player faces, or null. */
    public static BlockState oreAhead(ServerPlayer p, int length, int radius) {
        Vec3 look = p.getLookAngle();
        Direction dir = Direction.getNearest(look.x, look.y, look.z);
        Direction side = dir.getAxis() == Direction.Axis.X ? Direction.NORTH : Direction.EAST;
        Direction up = dir.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        for (int i = 1; i <= length; i++) for (int a = -radius; a <= radius; a++) for (int b = -radius; b <= radius; b++) {
            BlockState s = p.level().getBlockState(eye.relative(dir, i).relative(side, a).relative(up, b));
            if (s.is(Tags.Blocks.ORES)) return s;
        }
        return null;
    }

    static int find(ServerPlayer p, Predicate<ItemStack> what) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (what.test(p.getInventory().getItem(i))) return i;
        return -1;
    }

    // ---- rhino

    private static MobEffectInstance hornEffect(SoulData d, ItemStack s) {
        if (!s.is(Items.POTION)) return null;
        for (MobEffectInstance e : PotionUtils.getMobEffects(s)) {
            if (e.getEffect() == MobEffects.WEAKNESS || e.getEffect() == MobEffects.MOVEMENT_SLOWDOWN
                    || e.getEffect() == MobEffects.POISON && d.hasA(Card.RHINO)) return e;
        }
        return null;
    }

    private static void paintHorn(ServerPlayer p, SoulData d) {
        int slot = find(p, s -> hornEffect(d, s) != null);
        if (slot < 0) {
            fail(p, Component.translatable(d.hasA(Card.RHINO) ? "message.soulcards.no_potion_a" : "message.soulcards.no_potion"));
            return;
        }
        ItemStack potion = p.getInventory().getItem(slot);
        d.horn = hornEffect(d, potion);
        d.hornHits = d.at(Card.RHINO, Balance.HORN_HITS);
        d.hornDry = p.level().getGameTime() + Balance.HORN_DRY;
        d.hornEchoed = false;
        if (!p.getAbilities().instabuild) {
            potion.shrink(1);
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (!p.getInventory().add(bottle)) p.drop(bottle, false);
        }
        p.level().playSound(null, p, SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1, 1.2F);
        Souls.tell(p, Component.translatable("message.soulcards.horn", d.horn.getEffect().getDisplayName(), d.hornHits).withStyle(ChatFormatting.LIGHT_PURPLE));
        cooldown(p, d, Card.RHINO.id, Balance.HORN_COOLDOWN);
    }

    // ---- crimson mosquito

    private static void bloodShot(ServerPlayer p, SoulData d) {
        if (d.blood < Balance.BLOOD_SHOT) {
            fail(p, Component.translatable("message.soulcards.no_blood", d.blood, Balance.BLOOD_SHOT));
            return;
        }
        d.blood -= Balance.BLOOD_SHOT;
        Shot.blood(p, d);
        p.level().playSound(null, p, SoundEvents.LLAMA_SPIT, SoundSource.PLAYERS, 1, 0.7F);
        cooldown(p, d, Card.MOSQUITO.id, Balance.BLOOD_COOLDOWN);
    }

    /** A blood shot arrived. With an egg of the spider queen a spiderling smells it. */
    static void bloodHit(ServerPlayer p, SoulData d, LivingEntity target, float damage) {
        freshDamage(p, target, damage);
        if (d.hasA(Card.MOSQUITO)) heal(p, d, Balance.BLOOD_HEAL);
        if (!d.egg || !d.has(Combo.BLOOD_CRADLE)) return;
        LivingEntity prey = target.isAlive() ? target : nearestFoe(p, target.position(), Balance.BROOD_RANGE);
        if (prey == null) return;
        d.egg = false;
        Shot.spiderling(p, d, prey, Balance.CRADLE_DAMAGE);
        Souls.syncState(p);
        discover(p, d, Combo.BLOOD_CRADLE);
    }

    /** Free sight from a place to someone: skills leave those behind walls and in the caves below alone. */
    static boolean sees(Level level, Vec3 at, LivingEntity e) {
        if (e.getBoundingBox().inflate(0.3).contains(at)) return true;
        for (double up : new double[]{0.7, 1.6}) for (Vec3 to : new Vec3[]{e.getEyePosition(), e.getBoundingBox().getCenter()})
            if (level.clip(new ClipContext(at.add(0, up, 0), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS) return true;
        return false;
    }

    /** Leaves those alone who are peaceful until someone hurts them (endermen, zombified piglins). */
    static LivingEntity nearestFoe(ServerPlayer p, Vec3 at, double range) {
        return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(range), e -> isFoe(p, e) && !(e instanceof NeutralMob n && n.getTarget() != p) && !Perks.takesForDead(p, SoulStore.get(p), e) && e.distanceToSqr(at) <= range * range && sees(p.level(), at, e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
    }

    // ---- warped toad

    /** On items the kiwi has dug up: who did it. Not on what comes out of a treasure, so there are no chains. */
    static final String DUG = "SoulDug";

    /** Pulls an item or a small enemy over. A miss glues the feet to the ground for a moment. */
    private static void tongue(ServerPlayer p, SoulData d) {
        double range = d.at(Card.TOAD, Balance.TONGUE);
        ItemEntity item = aimed(p, ItemEntity.class, range, 0.4, e -> mayLick(p, e));
        LivingEntity foe = aimed(p, LivingEntity.class, range, 0.2, e -> isFoe(p, e));
        if (item != null && foe != null) {
            if (foe.distanceToSqr(p) < item.distanceToSqr(p)) item = null;
            else foe = null;
        }
        boolean heavy = foe != null && (isBoss(foe) || foe.getBbWidth() > Balance.TONGUE_WIDTH || foe.getBbHeight() > Balance.TONGUE_HEIGHT || foe.isPassenger() || foe.isVehicle());
        Vec3 from = p.getEyePosition().subtract(0, 0.25, 0);
        Vec3 to = item != null ? item.position().add(0, 0.2, 0) : foe != null ? foe.getBoundingBox().getCenter() : from.add(p.getLookAngle().scale(range));
        for (double t = 0.1; t <= 1; t += 0.05) {
            Vec3 v = from.lerp(to, t);
            p.serverLevel().sendParticles(TONGUE, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
        p.level().playSound(null, p, SoundEvents.FROG_TONGUE, SoundSource.PLAYERS, 1.5F, 1);
        cooldown(p, d, Card.TOAD.id, Balance.TONGUE_COOLDOWN);
        if (item != null) {
            lick(p, d, item);
        } else if (foe != null && !heavy) {
            pull(p, d, foe);
        } else {
            fail(p, Component.translatable(heavy ? "message.soulcards.too_heavy" : "message.soulcards.tongue_missed"));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.TONGUE_STUCK, 6, false, false, true));
        }
    }

    private static final DustParticleOptions TONGUE = new DustParticleOptions(new Vector3f(0.95F, 0.45F, 0.55F), 0.8F);

    /** Not what lies there for show (it can never be picked up), and not the cards of other players. */
    static boolean mayLick(ServerPlayer p, ItemEntity e) {
        return e.isAlive() && !e.getItem().isEmpty() && e.pickupDelay != 32767 && SoulCardItem.mayPickUp(e.getItem(), p);
    }

    private static void lick(ServerPlayer p, SoulData d, ItemEntity item) {
        List<ItemEntity> items = new ArrayList<>(List.of(item));
        if (d.hasA(Card.TOAD)) items.addAll(p.level().getEntitiesOfClass(ItemEntity.class, item.getBoundingBox().inflate(Balance.TONGUE_AROUND), e -> e != item && mayLick(p, e)));
        boolean dug = false;
        for (ItemEntity e : items) {
            CompoundTag tag = e.getPersistentData();
            dug |= tag.hasUUID(DUG) && tag.getUUID(DUG).equals(p.getUUID());
            tag.remove(DUG);
            // straight to the player: thrown over it would get stuck in the hole it lies in
            e.setPos(p.getX(), p.getY() + 0.2, p.getZ());
            e.setDeltaMovement(Vec3.ZERO);
            e.setNoPickUpDelay();
        }
        p.level().playSound(null, p, SoundEvents.FROG_EAT, SoundSource.PLAYERS, 1, 1);
        if (dug && d.has(Combo.TREASURE_TONGUE) && Passives.hideTreasure(p, d)) discover(p, d, Combo.TREASURE_TONGUE);
    }

    static void pull(ServerPlayer p, SoulData d, LivingEntity foe) {
        Vec3 way = p.position().subtract(foe.position());
        double far = Math.sqrt(way.x * way.x + way.z * way.z), v = Math.max(0, far - 1.3) / 7;
        if (far > 0.01) foe.setDeltaMovement(way.x / far * v, 0.35 + Math.max(0, way.y) * 0.1, way.z / far * v);
        foe.hurtMarked = true;
        foe.resetFallDistance();
        if (d.hasB(Card.TOAD)) foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.TONGUE_STICKY, 3), p);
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

    /** boss -> player -> game time they last hit it or were hit by it */
    private static final Map<LivingEntity, Map<UUID, Long>> FIGHTS = new WeakHashMap<>();

    static void rememberFight(LivingEntity target, LivingEntity attacker) {
        LivingEntity boss = target instanceof ServerPlayer ? attacker : target, player = boss == attacker ? target : attacker;
        Card c = Card.byMob(boss.getType());
        if (c == null || c.source != Card.Source.BOSS || !(player instanceof ServerPlayer) || player instanceof FakePlayer) return;
        FIGHTS.computeIfAbsent(boss, b -> new HashMap<>()).put(player.getUUID(), boss.level().getGameTime());
    }

    /** Everyone who took part in the fight against this boss and is still in the same world. */
    static List<ServerPlayer> fighters(LivingEntity boss) {
        List<ServerPlayer> out = new ArrayList<>();
        long now = boss.level().getGameTime();
        FIGHTS.getOrDefault(boss, Map.of()).forEach((id, time) -> {
            ServerPlayer p = boss.getServer().getPlayerList().getPlayer(id);
            if (p != null && p.level() == boss.level() && now - time <= Balance.BOSS_MEMORY) out.add(p);
        });
        FIGHTS.remove(boss);
        return out;
    }

    /** target -> player or pet -> game time of the last hit */
    private static final Map<LivingEntity, Map<UUID, Long>> HITS = new WeakHashMap<>();

    static void rememberHit(LivingEntity target, LivingEntity attacker) {
        rememberFight(target, attacker);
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
        // the slime keeps what is too much
        float more = amount - (p.getMaxHealth() - p.getHealth() + ok);
        if (more > 0 && Perks.sum(p, d, "jelly") > p.getAbsorptionAmount()) Vanilla.bank(p, d, d.takeHeal(more, p.level().getGameTime()));
        return ok;
    }

    static boolean inDaylight(Player p) {
        Level level = p.level();
        return level.isDay() && level.canSeeSky(p.blockPosition());
    }

    public static void tick(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        Souls.tickWatching(p, d);
        Perks.tick(p, d);
        Combos.tick(p, d);
        Resonances.tick(p, d);
        Passives.tick(p, d);
        tickFuse(p, d);
        tickClimbing(p, d);
        Shot.tick(p, d);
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

    static void discover(ServerPlayer p, SoulData d, Combo c) {
        if (!d.combos.add(c)) return;
        Souls.sync(p);
        Net.send(p, FanfarePacket.combo(c));
        if (SoulCards.ANNOUNCE_COMBO.get()) {
            p.server.getPlayerList().broadcastSystemMessage(Component.translatable("message.soulcards.combo_all", p.getDisplayName(), c.title()).withStyle(ChatFormatting.GOLD), false);
        }
    }
}
