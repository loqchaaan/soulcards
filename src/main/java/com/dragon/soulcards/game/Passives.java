package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Cards that work without the skill key. Server side only. */
final class Passives {
    private Passives() {}

    static void tick(ServerPlayer p, SoulData d) {
        swimming(p, d);
        gaze(p, d);
        attributes(p, d);
        slide(p, d);
        fishing(p, d);
        echo(p, d);
        brood(p, d);
        treasure(p, d);
        if (d.has(Card.ICY_SPIDER) && p.getTicksFrozen() > 0) p.setTicksFrozen(0);
        if (d.horn != null && (d.hornHits <= 0 || p.level().getGameTime() > d.hornDry || !d.has(Card.RHINO))) d.horn = null;
        d.lastX = p.getX();
        d.lastZ = p.getZ();
    }

    // ---- health and speed

    private static final UUID HEALTH = UUID.fromString("5b0c1b5e-6e1c-4b53-9d0a-8a8a3f1c0001");
    private static final UUID SPEED = UUID.fromString("5b0c1b5e-6e1c-4b53-9d0a-8a8a3f1c0002");
    private static final UUID STARE = UUID.fromString("5b0c1b5e-6e1c-4b53-9d0a-8a8a3f1c0004");
    private static final UUID SWIM = UUID.fromString("5b0c1b5e-6e1c-4b53-9d0a-8a8a3f1c0003");

    static void attributes(ServerPlayer p, SoulData d) {
        double health = (d.suffers(Card.MINNOW) ? Balance.MINNOW_HEALTH : 0) + (d.suffers(Card.BLUEJAY) ? Balance.BLUEJAY_HEALTH : 0);
        set(p, Attributes.MAX_HEALTH, HEALTH, health, AttributeModifier.Operation.ADDITION);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        boolean land = d.suffers(Card.HIPPOCAMPUS) && !p.isInWater();
        set(p, Attributes.MOVEMENT_SPEED, SPEED, land ? Balance.HIPPO_LAND : 0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        // gorgon: no running while staring
        set(p, Attributes.MOVEMENT_SPEED, STARE, d.gaze >= Balance.GAZE_START && p.isSprinting() ? Balance.GAZE_SPEED : 0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        double swim = 0;
        if (d.has(Card.HIPPOCAMPUS)) swim += d.at(Card.HIPPOCAMPUS, Balance.HIPPO_SWIM);
        if (d.has(Card.TUNA)) swim += d.tired > 0 ? Balance.TUNA_TIRED_SWIM
                // in ten steps: every change is sent to the client
                : d.at(Card.TUNA, Balance.TUNA_SWIM) * (d.swim * 10 / Balance.TUNA_FULL) / 10;
        set(p, ForgeMod.SWIM_SPEED.get(), SWIM, Math.min(swim, Balance.SWIM_CAP), AttributeModifier.Operation.MULTIPLY_BASE);
    }

    private static void set(ServerPlayer p, Attribute what, UUID id, double amount, AttributeModifier.Operation how) {
        AttributeInstance a = p.getAttribute(what);
        if (a == null) return;
        AttributeModifier now = a.getModifier(id);
        if (now == null ? amount == 0 : now.getAmount() == amount) return;
        if (now != null) a.removeModifier(id);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(id, "Soul card", amount, how));
    }

    /** Tuna: faster and faster while moving, tired after stopping. Hippocampus: no air used. */
    private static void swimming(ServerPlayer p, SoulData d) {
        if (d.has(Card.HIPPOCAMPUS) && p.isEyeInFluidType(ForgeMod.WATER_TYPE.get())) p.setAirSupply(p.getMaxAirSupply());
        if (d.tired > 0) d.tired--;
        if (!d.has(Card.TUNA)) {
            d.swim = 0;
            return;
        }
        double dx = p.getX() - d.lastX, dz = p.getZ() - d.lastZ;
        if (!p.isInWater()) {
            d.swim = Math.max(0, d.swim - 2);
            d.still = 0;
        } else if (dx * dx + dz * dz > 0.003) {
            d.still = 0;
            if (d.tired == 0) d.swim = Math.min(Balance.TUNA_FULL, d.swim + 1);
        } else if (++d.still >= 10) {
            if (d.swim >= 30) {
                d.tired = Balance.TUNA_TIRED;
                Souls.tell(p, Component.translatable("message.soulcards.tuna_tired").withStyle(ChatFormatting.RED));
            }
            d.swim = 0;
        }
    }

    // ---- terrapin

    static void blocked(ServerPlayer p, SoulData d) {
        if (!d.has(Card.TERRAPIN) || d.slide > 0) return;
        if (d.shellReady == 0) p.playNotifySound(SoundEvents.SHULKER_CLOSE, SoundSource.PLAYERS, 0.8F, 1.4F);
        d.shellReady = Balance.SHELL_READY;
        Souls.tell(p, Component.translatable("message.soulcards.shell_ready").withStyle(ChatFormatting.GREEN));
    }

    private static void slide(ServerPlayer p, SoulData d) {
        boolean started = p.isSprinting() && !d.wasSprinting;
        d.wasSprinting = p.isSprinting();
        if (!d.has(Card.TERRAPIN)) {
            d.shellReady = d.slide = 0;
            return;
        }
        if (d.shellReady > 0) {
            d.shellReady--;
            if (started && !p.isInWater() && !p.isPassenger()) {
                Vec3 look = p.getLookAngle();
                double len = Math.sqrt(look.x * look.x + look.z * look.z);
                if (len < 0.01) return;
                d.slideX = look.x / len;
                d.slideZ = look.z / len;
                d.shellReady = 0;
                d.slide = d.hasB(Card.TERRAPIN) ? Balance.SLIDE_LONG : Balance.SLIDE;
                d.slideHit.clear();
                p.level().playSound(null, p, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 0.6F);
            }
        }
        if (d.slide <= 0) return;
        if (d.slide % 2 == 0) {
            p.setDeltaMovement(d.slideX * Balance.SLIDE_SPEED, Math.min(p.getDeltaMovement().y, 0), d.slideZ * Balance.SLIDE_SPEED);
            p.hurtMarked = true;
        }
        d.slide--;
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 2, 0.2, 0, 0.2, 0.02);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(0.7, 0.2, 0.7), e -> Skills.isFoe(p, e) && !d.slideHit.contains(e.getId()))) {
            d.slideHit.add(e.getId());
            Skills.cardDamage(p, e, d.at(Card.TERRAPIN, Balance.SLIDE_DAMAGE));
            Combos.slideHit(p, d, e);
            e.knockback(1.3, -d.slideX, -d.slideZ);
        }
    }

    // ---- lyrebird

    static void drank(ServerPlayer p, SoulData d, ItemStack potion) {
        if (!d.has(Card.LYREBIRD)) return;
        for (MobEffectInstance e : PotionUtils.getMobEffects(potion)) {
            if (canEcho(d, e.getEffect())) d.drunk.put(e.getEffect(), e.getAmplifier());
        }
    }

    private static boolean canEcho(SoulData d, MobEffect e) {
        return e == MobEffects.REGENERATION || e == MobEffects.MOVEMENT_SPEED
                || d.hasA(Card.LYREBIRD) && (e == MobEffects.DAMAGE_BOOST || e == MobEffects.JUMP);
    }

    /** The effect ran out: play it back once. Not right here, the game is still going through the effects. */
    static void ranOut(SoulData d, MobEffect e) {
        Integer amplifier = d.drunk.remove(e);
        if (amplifier != null && d.has(Card.LYREBIRD)) d.echo.put(e, amplifier);
    }

    private static void echo(ServerPlayer p, SoulData d) {
        if (d.echo.isEmpty()) return;
        int time = d.hasB(Card.LYREBIRD) ? Balance.ECHO_LONG : d.at(Card.LYREBIRD, Balance.ECHO);
        d.echo.forEach((e, amplifier) -> p.addEffect(new MobEffectInstance(e, time, amplifier)));
        d.echo.clear();
        p.serverLevel().sendParticles(ParticleTypes.NOTE, p.getX(), p.getY() + 2.1, p.getZ(), 5, 0.4, 0.2, 0.4, 1);
        p.level().playSound(null, p, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    // ---- fishing

    private static void fishing(ServerPlayer p, SoulData d) {
        FishingHook hook = p.fishing;
        if (hook == null) {
            d.floatHook = -1;
            return;
        }
        if (d.has(Card.MINNOW) && hook.timeUntilLured > 21 && p.tickCount % d.at(Card.MINNOW, Balance.MINNOW_TICK) == 0) hook.timeUntilLured--;
        if (d.floatHook == hook.getId() && hook.nibble > 0) {
            d.floatHook = -1;
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.4F);
            p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, hook.getX(), hook.getY() + 0.6, hook.getZ(), 20, 0.2, 0.4, 0.2, 0.05);
            Souls.tell(p, Component.translatable("message.soulcards.bite").withStyle(ChatFormatting.YELLOW));
        }
    }

    // ---- kiwi

    private static final ResourceLocation DIG = new ResourceLocation(SoulCards.MODID, "gameplay/kiwi_dig"), TREASURE = new ResourceLocation(SoulCards.MODID, "gameplay/kiwi_treasure");

    static void dug(ServerPlayer p, BlockState state, BlockPos pos) {
        SoulData d = SoulStore.get(p);
        if (!d.has(Card.KIWI) || p.getAbilities().instabuild) return;
        if (pos.equals(d.treasure) && p.level().dimension() == d.treasureLevel) {
            d.treasure = null;
            find(p, pos, TREASURE, false);
            return;
        }
        if (!state.is(BlockTags.DIRT) && !state.is(Blocks.GRASS) && !state.is(Blocks.TALL_GRASS) && !state.is(Blocks.FERN)) return;
        if (p.getRandom().nextDouble() >= d.at(Card.KIWI, Balance.KIWI_CHANCE)) return;
        find(p, pos, DIG, true);
    }

    private static void find(ServerPlayer p, BlockPos pos, ResourceLocation loot, boolean mark) {
        ServerLevel level = p.serverLevel();
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        for (ItemStack s : level.getServer().getLootData().getLootTable(loot).getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY))) {
            ItemEntity e = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, s, 0, 0.1, 0);
            e.setDefaultPickUpDelay();
            if (mark) e.getPersistentData().putUUID(Skills.DUG, p.getUUID());
            level.addFreshEntity(e);
        }
        level.playSound(null, pos, mark ? SoundEvents.CHICKEN_EGG : SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.5F);
    }

    /** Toad + kiwi: the next find is somewhere in the ground nearby. Returns false if there is no ground. */
    static boolean hideTreasure(ServerPlayer p, SoulData d) {
        int r = Balance.TREASURE_RANGE;
        List<BlockPos> places = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(p.blockPosition().offset(-r, -r, -r), p.blockPosition().offset(r, r, r))) {
            if (p.level().getBlockState(b).is(BlockTags.DIRT) && openSide(p, b) != null) places.add(b.immutable());
        }
        if (places.isEmpty()) return false;
        d.treasure = places.get(p.getRandom().nextInt(places.size()));
        d.treasureSide = openSide(p, d.treasure);
        d.treasureLevel = p.level().dimension();
        d.treasureUntil = p.level().getGameTime() + Balance.TREASURE_TIME;
        Souls.tell(p, Component.translatable("message.soulcards.treasure").withStyle(ChatFormatting.YELLOW));
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.3F);
        return true;
    }

    /** The side the sparkles are seen on, best the top; null if the block is buried. */
    private static Direction openSide(ServerPlayer p, BlockPos b) {
        for (Direction s : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            if (p.level().getBlockState(b.relative(s)).getCollisionShape(p.level(), b.relative(s)).isEmpty()) return s;
        }
        return null;
    }

    /** Only this player sees the sparkles. */
    private static void treasure(ServerPlayer p, SoulData d) {
        if (d.treasure == null || p.tickCount % 5 != 0) return;
        if (p.level().getGameTime() > d.treasureUntil || p.level().dimension() != d.treasureLevel || !d.has(Combo.TREASURE_TONGUE)
                || !p.level().isLoaded(d.treasure) || !p.level().getBlockState(d.treasure).is(BlockTags.DIRT)) {
            d.treasure = null;
            return;
        }
        Vec3 v = Vec3.atCenterOf(d.treasure).relative(d.treasureSide, 0.65);
        p.serverLevel().sendParticles(p, ParticleTypes.WAX_ON, true, v.x, v.y, v.z, 3, 0.2, 0.2, 0.2, 0.5);
        p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, v.x, v.y, v.z, 1, 0.1, 0.1, 0.1, 0.02);
    }

    // ---- spider queen

    /** Hit by someone: an egg, if there is none yet. */
    static void layEgg(ServerPlayer p, SoulData d, LivingEntity attacker) {
        if (!d.has(Card.QUEEN)) return;
        d.eggRest = Balance.EGG_REST;
        d.back = 0;
        d.eggTarget = attacker.getId();
        long now = p.level().getGameTime();
        if (d.egg || d.cooldown(Card.QUEEN.id, now) > 0 || !p.isAlive()) return;
        d.egg = true;
        d.startCooldown(Card.QUEEN.id, now, Balance.EGG_COOLDOWN);
        Souls.syncState(p);
        Souls.tell(p, Component.translatable("message.soulcards.egg").withStyle(ChatFormatting.LIGHT_PURPLE));
        p.level().playSound(null, p, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    /** Walking backwards hatches the egg. The server only sees where the player went, not the keys. */
    private static void brood(ServerPlayer p, SoulData d) {
        if (!d.egg || !d.has(Card.QUEEN)) return;
        if (d.eggRest > 0) {
            d.eggRest--;
            return;
        }
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        double along = -Mth.sin(yaw) * (p.getX() - d.lastX) + Mth.cos(yaw) * (p.getZ() - d.lastZ);
        if (along < -0.04 && !p.isPassenger()) d.back++;
        else if (along > 0.02) d.back = 0;
        if (d.back < Balance.EGG_BACK) return;
        d.back = 0;
        LivingEntity target = p.level().getEntity(d.eggTarget) instanceof LivingEntity e && Skills.isFoe(p, e) && e.distanceTo(p) <= Balance.BROOD_RANGE ? e
                : Skills.nearestFoe(p, p.position(), Balance.BROOD_RANGE);
        if (target == null) return;
        d.egg = false;
        Shot.spiderling(p, d, target, 1);
        Souls.syncState(p);
    }

    // ---- gorgon

    private static final Map<LivingEntity, Long> STUNNED = new WeakHashMap<>(), STUN_OVER = new WeakHashMap<>();

    private static final Map<LivingEntity, Vec3> STONE_AT = new WeakHashMap<>();

    /** Some mobs of other mods teleport in code of their own that still runs: back to where they turned to stone. */
    static void holdStill(LivingEntity e) {
        Vec3 at = STONE_AT.get(e);
        if (at != null && e.position().distanceToSqr(at) > 0.01) e.teleportTo(at.x, at.y, at.z);
    }

    static boolean isStunned(LivingEntity e) {
        if (STUNNED.isEmpty()) return false;
        Long until = STUNNED.get(e);
        if (until == null) return false;
        if (e.level().getGameTime() < until) return true;
        STUNNED.remove(e);
        return false;
    }

    /** Stops a mob, unless that happened only a short while ago. Bosses only get slower. */
    static boolean stun(ServerPlayer p, LivingEntity e, int ticks) {
        long now = e.level().getGameTime();
        if (!canStun(e, now)) return false;
        boolean boss = Skills.isBoss(e);
        STUN_OVER.put(e, now + (boss ? Balance.GAZE_BOSS_SLOW : ticks) + Balance.STUN_IMMUNE);
        if (boss) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.GAZE_BOSS_SLOW, 1), p);
        else {
            STUNNED.put(e, now + ticks);
            STONE_AT.put(e, e.position());
        }
        return true;
    }

    private static boolean canStun(LivingEntity e, long now) {
        return now >= STUN_OVER.getOrDefault(e, Long.MIN_VALUE);
    }

    private static void gaze(ServerPlayer p, SoulData d) {
        long now = p.level().getGameTime();
        LivingEntity e = !d.has(Card.GORGON) ? null : Skills.aimed(p, LivingEntity.class, Balance.GAZE_RANGE, 0.3, t -> Skills.isFoe(p, t) && canStun(t, now));
        if (e == null || e.getId() != d.gazeId) {
            d.gazeId = e == null ? -1 : e.getId();
            d.gaze = 0;
            if (e == null) return;
        }
        int need = d.at(Card.GORGON, Balance.GAZE);
        d.gaze++;
        if (d.gaze < need) {
            if (d.gaze < Balance.GAZE_START || d.gaze % 3 != 0) return;
            int done = d.gaze * 10 / need;
            Souls.tell(p, Component.translatable("message.soulcards.gaze", e.getDisplayName(), "■".repeat(done) + "□".repeat(10 - done)));
            p.serverLevel().sendParticles(STONE, e.getX(), e.getY(0.5), e.getZ(), done, e.getBbWidth() / 3, e.getBbHeight() / 4, e.getBbWidth() / 3, 0);
            return;
        }
        d.gaze = 0;
        int ticks = d.hasB(Card.GORGON) ? Balance.STUN_LONG : Balance.STUN;
        if (!stun(p, e, ticks)) return;
        Combos.statue(p, d, e, ticks);
        p.serverLevel().sendParticles(STONE, e.getX(), e.getY(0.5), e.getZ(), 40, e.getBbWidth() / 2, e.getBbHeight() / 3, e.getBbWidth() / 2, 0.05);
        p.level().playSound(null, e, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.5F, 0.6F);
    }

    private static final BlockParticleOption STONE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());

    // ---- bluejay

    static void targeted(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        long now = p.level().getGameTime();
        if (!d.has(Card.BLUEJAY) || d.cooldown(Card.BLUEJAY.id, now) > 0) return;
        d.startCooldown(Card.BLUEJAY.id, now, Balance.BLUEJAY_COOLDOWN);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, d.at(Card.BLUEJAY, Balance.BLUEJAY_SPEED), 1, false, false, true));
        p.playNotifySound(SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 1, 1.4F);
    }

    // ---- crypt slime: everyone hurts the marked one more

    private static final Map<LivingEntity, Long> SLIMED = new WeakHashMap<>();

    static void mark(LivingEntity e, int ticks) {
        SLIMED.put(e, e.level().getGameTime() + ticks);
    }

    static boolean isSlimed(LivingEntity e) {
        Long until = SLIMED.get(e);
        return until != null && e.level().getGameTime() < until;
    }

    // ---- melee hits that got through

    static void meleeHit(ServerPlayer p, SoulData d, LivingEntity target, float amount) {
        long now = p.level().getGameTime();
        if (d.has(Card.BAT) && p.getHealth() < p.getMaxHealth() && d.cooldown(Card.BAT.id, now) == 0
                && Skills.heal(p, d, Math.min(Balance.BAT_MAX, amount * Balance.BAT_SHARE) * (Skills.inDaylight(p) ? Balance.PART : 1)) > 0) {
            d.startCooldown(Card.BAT.id, now, d.at(Card.BAT, Balance.BAT_COOLDOWN));
        }
        if (d.has(Card.MOSQUITO) && d.blood < d.bloodMax()) {
            d.blood++;
            boolean full = d.bloodFull();
            Souls.tell(p, Component.translatable(full ? "message.soulcards.blood_full" : "message.soulcards.blood", d.blood, d.bloodMax()).withStyle(ChatFormatting.RED));
            if (full) p.playNotifySound(SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 1, 0.7F);
            Souls.syncState(p);
        }
        if (!target.isAlive()) return;
        if (d.has(Card.ICY_SPIDER)) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, d.at(Card.ICY_SPIDER, Balance.ICY_SLOW)), p);
        if (d.has(Card.CRYPT_SLIME)) {
            SLIMED.put(target, now + d.at(Card.CRYPT_SLIME, Balance.SLIME_MARK));
            p.serverLevel().sendParticles(ParticleTypes.ITEM_SLIME, target.getX(), target.getY(0.6), target.getZ(), 6, 0.3, 0.3, 0.3, 0);
        }
        if (d.horn != null && d.hornHits > 0 && d.has(Card.RHINO)) {
            int time = d.hasB(Card.RHINO) ? Balance.HORN_EFFECT_LONG : Balance.HORN_EFFECT;
            target.addEffect(new MobEffectInstance(d.horn.getEffect(), time, d.horn.getAmplifier()), p);
            Souls.tell(p, Component.translatable("message.soulcards.horn", d.horn.getEffect().getDisplayName(), --d.hornHits).withStyle(ChatFormatting.LIGHT_PURPLE));
            Combos.hornUsed(p, d);
        }
    }

    /** Rattled: an arrow of the player makes the enemy stumble. */
    static void arrowHit(ServerPlayer p, SoulData d, LivingEntity target) {
        if (!d.has(Card.RATTLED) || !target.isAlive() || target instanceof ServerPlayer) return;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, d.at(Card.RATTLED, Balance.RATTLE), 1), p);
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        target.knockback(0.5, Math.cos(a), Math.sin(a));
        p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.6), target.getZ(), 12, 0.3, 0.4, 0.3, 0.1);
    }

    /** Lobster: hit back at whoever hits from close by. */
    static void struck(ServerPlayer p, SoulData d, LivingEntity attacker) {
        if (!d.has(Card.LOBSTER) || !p.isAlive() || attacker instanceof ServerPlayer || attacker.distanceTo(p) > 4) return;
        if (p.getRandom().nextDouble() >= d.at(Card.LOBSTER, Balance.LOBSTER_CHANCE) * (p.isSprinting() ? Balance.PART : 1)) return;
        Skills.cardDamage(p, attacker, Balance.LOBSTER_DAMAGE);
        p.level().playSound(null, p, SoundEvents.TURTLE_EGG_CRACK, SoundSource.PLAYERS, 1, 1.5F);
    }
}
