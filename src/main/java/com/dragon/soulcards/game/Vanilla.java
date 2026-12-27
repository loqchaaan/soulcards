package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.SuspiciousEffectHolder;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingGetProjectileEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** What the cards of the vanilla mobs can do beyond the common things in {@link Perks} and {@link Acts}. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
public final class Vanilla {
    private Vanilla() {}

    private static ServerPlayer real(Object o) {
        return Events.real(o);
    }

    private static boolean is(SoulData d, String mob) {
        for (Card c : d.slots) if (c != null && c.id.equals("minecraft:" + mob)) return true;
        return false;
    }

    private static void tell(ServerPlayer p, String key, ChatFormatting color, Object... args) {
        Souls.tell(p, Component.translatable("message.soulcards." + key, args).withStyle(color));
    }

    private static void sound(ServerPlayer p, SoundEvent s, float pitch) {
        p.level().playSound(null, p, s, SoundSource.PLAYERS, 0.8F, pitch);
    }

    // ---- conditions (Conds)

    static boolean check(String name, Card card, Player p, SoulData d, long now) {
        Live v = d.live;
        long time = p.level().getDayTime() % 24000;
        return switch (name) {
            case "grass" -> p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ())).is(Blocks.GRASS_BLOCK);
            case "sniffing" -> v.sneak >= 100 && v.still >= 80 && p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ())).is(BlockTags.DIRT);
            case "humped" -> d.hump > 0;
            case "clawed" -> v.claws > 0;
            case "puffed" -> v.puff >= 20;
            case "fed" -> p.getFoodData().getFoodLevel() >= 20;
            case "warm" -> v.warm > 0;
            case "killed2" -> now - v.killed <= 40;
            case "justhit" -> now - v.hurt <= 5;
            case "squeezed" -> p.getPose() == Pose.SWIMMING && !p.isInWater();
            case "angry" -> mood(p) == 0;
            case "worried" -> mood(p) == 1;
            case "playful" -> mood(p) == 2;
            case "lazy" -> mood(p) == 3;
            case "growing" -> d.grownTo == 0;
            case "coldfrog" -> d.grownTo == 1;
            case "mildfrog" -> d.grownTo == 2;
            case "hotfrog" -> d.grownTo == 3;
            case "backshield" -> p.getOffhandItem().canPerformAction(ToolActions.SHIELD_BLOCK) && !p.isBlocking();
            case "samedye" -> sameDye(p);
            case "leathers" -> java.util.stream.StreamSupport.stream(p.getArmorSlots().spliterator(), false).allMatch(s -> s.getItem() instanceof ArmorItem a && a.getMaterial() == ArmorMaterials.LEATHER);
            case "lonefoe" -> Conds.meet(p, d, now).foes == 1;
            case "treasure" -> chestNear(p, v, now);
            case "morning" -> time < 5000;
            case "noon" -> time >= 5000 && time < 10000;
            case "evening" -> time >= 10000 && time < 13000;
            case "latenight" -> time >= 13000;
            default -> throw new IllegalArgumentException("no condition " + name + " (" + card.id + ")");
        };
    }

    private static final int[] MOODS = {0, 1, 2, 3, 1, 0, 3, 2, 0, 2, 1, 3};

    /** A new one every morning, never the same twice in a row, for everybody a different one. */
    static int mood(Player p) {
        return MOODS[(int) Math.floorMod(p.level().getDayTime() / 24000 + Math.abs(p.getUUID().hashCode() % 1000), 12L)];
    }

    private static boolean sameDye(Player p) {
        Integer color = null;
        for (ItemStack s : p.getArmorSlots()) {
            if (!(s.getItem() instanceof ArmorItem a) || a.getMaterial() != ArmorMaterials.LEATHER || !(s.getItem() instanceof DyeableLeatherItem dye) || !dye.hasCustomColor(s)) return false;
            if (color != null && color != dye.getColor(s)) return false;
            color = dye.getColor(s);
        }
        return color != null;
    }

    private static boolean chestNear(Player p, Live v, long now) {
        if (now - v.chestLooked < 20 && now >= v.chestLooked) return v.chest;
        v.chestLooked = now;
        v.chest = false;
        BlockPos at = p.blockPosition();
        for (int x = at.getX() - 8 >> 4; x <= at.getX() + 8 >> 4; x++) for (int z = at.getZ() - 8 >> 4; z <= at.getZ() + 8 >> 4; z++) {
            if (!p.level().hasChunk(x, z)) continue;
            for (BlockEntity e : p.level().getChunk(x, z).getBlockEntities().values()) if (e.getBlockPos().closerThan(at, 8) && isChest(e)) v.chest = true;
        }
        return v.chest;
    }

    private static boolean isChest(BlockEntity e) {
        if (e instanceof ChestBlockEntity || e instanceof BarrelBlockEntity) return true;
        var id = BlockEntityType.getKey(e.getType());
        return id != null && !id.getPath().contains("ender") && (id.getPath().contains("chest") || id.getPath().contains("barrel"));
    }

    // ---- stronger blows (Perks.attack)

    /** For the values that grow with something: how much of them counts now. */
    static double share(String stat, ServerPlayer p, Live v, long now) {
        return switch (stat) {
            case "packatk" -> {
                int full = 0;
                for (ItemStack s : p.getInventory().items) if (!s.isEmpty()) full++;
                int all = p.getInventory().items.size();
                SoulData d = SoulStore.get(p);
                if (d.has(Combo.TWO_LOADS)) {
                    // the bag counts too, and with both full it is 35% instead of 25%
                    int more = full + Combos.bag(d);
                    yield Math.max(full / (double) all, 1.4 * more / (all + d.bag.getContainerSize()));
                }
                yield full / (double) all;
            }
            case "streamatk" -> v.on("stream", now) ? v.stream / 100 : 0;
            case "hungeratk" -> 1 - p.getFoodData().getFoodLevel() / 20.0;
            case "awakeatk" -> awake(p);
            // in good health a little: half of what one would give
            case "sickatk" -> Math.max(0.5, Math.min(3, p.getActiveEffects().stream().filter(e -> e.getEffect().getCategory() == MobEffectCategory.HARMFUL).count()));
            case "hopatk" -> v.hops;
            default -> throw new IllegalArgumentException(stat);
        };
    }

    private static int awake(ServerPlayer p) {
        return Math.min(3, p.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) / 24000);
    }

    // ---- hits, told by Perks and PerkEvents

    /** A blow or a shot of the player got through. */
    static void hit(ServerPlayer p, SoulData d, LivingEntity t, boolean melee) {
        Live v = d.live;
        long now = p.level().getGameTime();
        if (v.struckBy.size() + v.hitFirst.size() > 100) {
            v.struckBy.clear();
            v.hitFirst.clear();
        }
        if (!v.struckBy.contains(t.getId())) v.hitFirst.add(t.getId());
        double link = Perks.sum(p, d, "link");
        if (link > 0 && Skills.isFoe(p, t)) {
            if (v.linkWith != null && v.linkWith != t && v.linkWith.isAlive() && v.linkWith.level() == t.level() && now - v.linkAt <= 100 && v.linkWith.distanceTo(t) <= 16) {
                Things.each(Link.class, p).forEach(Things::remove);
                Things.add(new Link(p, v.linkWith, t));
                sound(p, SoundEvents.GUARDIAN_AMBIENT, 1.4F);
            }
            v.linkWith = t;
            v.linkAt = now;
        }
        if (!melee) return;
        if (v.claws > 0) v.claws--;
        if (v.hops > 0 && Perks.has(p, d, "hopatk")) {
            t.setSecondsOnFire(2 + v.hops / 2);
            Things.puff(p.serverLevel(), "fire", t.getBoundingBox().getCenter(), 6 * v.hops, 0.4);
            v.hops = 0;
        }
        double shove = Perks.sum(p, d, "shove") / 100;
        if (v.shove > 0 && shove > 0 && now - v.shoveAt <= 200) {
            t.knockback(v.shove * shove, p.getX() - t.getX(), p.getZ() - t.getZ());
            sound(p, SoundEvents.HOGLIN_ATTACK, 0.9F);
            v.shove = 0;
        }
        if (v.avenge.remove(t.getId())) v.avenged.add(t.getId());
    }

    static void struck(ServerPlayer p, SoulData d, LivingEntity by, boolean melee) {
        Live v = d.live;
        if (!v.hitFirst.contains(by.getId())) v.struckBy.add(by.getId());
        if (!melee) Perks.fire(p, d, "shotat", by);
    }

    /** What is left of the damage after the wool, and after a blow at the shot that missed. */
    static double reduce(ServerPlayer p, SoulData d, DamageSource s, LivingEntity by) {
        double out = 1;
        long since = p.level().getGameTime() - d.live.swungAt;
        if (since > PARRY && since <= 30 && s.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) out *= 1 + Perks.sum(p, d, "whiff") / 100;
        double wool = Perks.sum(p, d, "wool");
        if (wool > 0 && d.wool && (by != null || s.is(net.minecraft.tags.DamageTypeTags.IS_FALL) || s.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION))) {
            d.wool = false;
            out *= 1 - Math.min(80, wool) / 100;
            p.spawnAtLocation(Items.WHITE_WOOL);
            sound(p, SoundEvents.SHEEP_SHEAR, 1);
            Combos.shed(p, d);
        }
        return out;
    }

    static void killed(ServerPlayer p, SoulData d, LivingEntity dead) {
        Live v = d.live;
        long now = p.level().getGameTime();
        if (!(dead instanceof Enemy) || !Perks.has(p, d, "spreeloot")) return;
        v.spree = now - v.spreeAt > 400 ? 1 : Math.min(5, v.spree + 1);
        v.spreeAt = now;
    }

    // ---- what the player does with a card (Acts)

    static boolean self(Rule r, Rule.Act a, ServerPlayer p, SoulData d, double power) {
        Live v = d.live;
        ServerLevel level = p.serverLevel();
        double n = a.num() * power;
        switch (a.verb()) {
            case "milk" -> {
                int cost = (int) Math.round(a.num() * Acts.weaker(r, d));
                if (p.getFoodData().getFoodLevel() < cost) {
                    tell(p, "hungry", ChatFormatting.RED);
                    return false;
                }
                ItemStack s = p.getItemInHand(v.hand);
                if (!s.is(Items.BUCKET)) return false;
                p.setItemInHand(v.hand, ItemUtils.createFilledResult(s, p, new ItemStack(Items.MILK_BUCKET)));
                p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel() - cost);
                sound(p, SoundEvents.COW_MILK, 1);
            }
            case "sick" -> Acts.effect(p, p, MobEffects.CONFUSION, n, 0);
            case "regrow" -> {
                BlockPos b = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
                if (d.wool || !level.getBlockState(b).is(Blocks.GRASS_BLOCK) || !p.mayBuild()) return false;
                level.levelEvent(2001, b, Block.getId(level.getBlockState(b)));
                level.setBlockAndUpdate(b, Blocks.DIRT.defaultBlockState());
                d.wool = true;
                sound(p, SoundEvents.SHEEP_AMBIENT, 1.2F);
                tell(p, "wool", ChatFormatting.GREEN);
            }
            case "sidehop" -> {
                double yaw = Math.toRadians(p.getYRot());
                Acts.push(p, new Vec3(Math.cos(yaw) * v.side * 0.85, 0.22, Math.sin(yaw) * v.side * 0.85));
                sound(p, SoundEvents.RABBIT_JUMP, 1);
            }
            case "ramdig" -> {
                return ramDig(p, (float) Acts.weaker(r, d));
            }
            case "callmount" -> {
                return callMount(p, d);
            }
            case "openbag" -> {
                Card card = r.card();
                p.openMenu(new SimpleMenuProvider((id, inv, who) -> new ChestMenu(MenuType.GENERIC_9x1, id, inv, d.bag, 1) {
                    @Override
                    public boolean stillValid(Player q) {
                        return SoulStore.get(p).has(card);
                    }
                }, Component.translatable("screen.soulcards.bag")));
                sound(p, SoundEvents.DONKEY_CHEST, 1);
            }
            case "halve" -> {
                p.setHealth((float) Math.max(1, p.getHealth() * (1 - n / 100)));
                sound(p, SoundEvents.PARROT_DEATH, 1);
            }
            case "sting" -> {
                if (p.getHealth() <= 6) {
                    tell(p, "too_weak", ChatFormatting.RED);
                    return false;
                }
                if (!p.getAbilities().invulnerable) p.setHealth(p.getHealth() - 4);
                v.set(r.card().id + "/ready", level.getGameTime(), a.num());
                sound(p, SoundEvents.BEE_STING, 1);
                tell(p, "sting", ChatFormatting.YELLOW);
            }
            case "shieldwear" -> p.getOffhandItem().hurtAndBreak((int) ((1 + v.incoming) * (1 + (a.num() - 1) * Acts.weaker(r, d))), p, x -> x.broadcastBreakEvent(InteractionHand.OFF_HAND));
            case "puffout" -> {
                int stage = Math.min(3, v.puff / 20);
                if (stage == 0) return false;
                v.puff = 0;
                for (LivingEntity e : Acts.foes(p, p.position(), 2 + stage)) {
                    Skills.freshDamage(p, e, (float) (stage * power));
                    Acts.effect(p, e, MobEffects.POISON, 2 * stage * power, 0);
                    e.knockback(0.4 * stage, p.getX() - e.getX(), p.getZ() - e.getZ());
                }
                Things.puff(level, "poison", p.position().add(0, 1, 0), 20 * stage, 0.6 + stage * 0.4);
                sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 0.8F);
            }
            case "lamp" -> {
                return lamp(p, d);
            }
            case "lampsout" -> {
                if (d.lamps.isEmpty()) return false;
                v.set("lampsout", level.getGameTime(), n);
                lamps(p, d, true);
            }
            case "playdead" -> playDead(p, d, a.num(), power);
            case "phase" -> {
                return phase(p, (int) Math.round(n));
            }
            case "melt" -> {
                if (v.jelly <= 0) return false;
                float lost = (float) (Math.min(v.jelly, p.getAbsorptionAmount()) * Math.min(1, n / 100));
                p.setAbsorptionAmount(p.getAbsorptionAmount() - lost);
                v.jelly -= lost;
                sound(p, SoundEvents.SLIME_SQUISH, 0.6F);
            }
            case "firstaid" -> {
                return firstAid(p, d);
            }
            case "sonic" -> {
                if (v.noise < 100) {
                    tell(p, "not_angry", ChatFormatting.GRAY, (int) v.noise);
                    return false;
                }
                v.noise = 0;
                sonic(p, d, (float) n);
            }
            case "crystal" -> {
                Things.each(Crystal.class, p).forEach(Things::remove);
                Vec3 at = Things.ground(level, p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(3)).add(0, 1, 0)).add(0, 1, 0);
                if (level.clip(new ClipContext(p.getEyePosition(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) at = p.position().add(0, 1, 0);
                Things.add(new Crystal(p, at, (int) (n * 20), power, (float) (4 * Acts.weaker(r, d))));
                sound(p, SoundEvents.AMETHYST_BLOCK_PLACE, 0.7F);
            }
            case "barter" -> {
                InteractionHand h = p.getMainHandItem().is(Items.GOLD_INGOT) || Combos.deal(p, d, p.getMainHandItem()) > 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                int times = Combos.deal(p, d, p.getItemInHand(h));
                if (times == 0 && !p.getItemInHand(h).is(Items.GOLD_INGOT)) {
                    tell(p, "no_gold", ChatFormatting.RED);
                    return false;
                }
                if (!p.getAbilities().instabuild) p.getItemInHand(h).shrink(1);
                for (int i = 0; i < Math.max(1, times); i++) for (ItemStack s : level.getServer().getLootData().getLootTable(BuiltInLootTables.PIGLIN_BARTERING).getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.PIGLIN_BARTER)))
                    if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
                sound(p, SoundEvents.PIGLIN_ADMIRING_ITEM, 1);
                if (times > 0) Combos.dealt(p, d);
            }
            case "shop" -> {
                WanderingTrader t = EntityType.WANDERING_TRADER.create(level);
                if (t == null) return false;
                // never put into the world: it only stands behind the counter
                t.moveTo(p.position());
                double more = a.num() * Acts.weaker(r, d) / 100;
                for (MerchantOffer o : t.getOffers()) o.addToSpecialPriceDiff((int) Math.round(o.getBaseCostA().getCount() * more));
                t.setTradingPlayer(p);
                t.openTradingScreen(p, Component.translatable("screen.soulcards.shop"), 1);
                sound(p, SoundEvents.WANDERING_TRADER_YES, 1);
            }
            default -> throw new IllegalStateException(r.card().id + " can't do me." + a.verb());
        }
        return true;
    }

    /** To an enemy. */
    static void to(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        double n = a.num() * power;
        Live v = d.live;
        switch (a.verb()) {
            case "avenge" -> {
                if (v.avenged.contains(t.getId()) || !v.avenge.add(t.getId())) return;
                p.serverLevel().sendParticles(p, ParticleTypes.ANGRY_VILLAGER, false, t.getX(), t.getY() + t.getBbHeight() + 0.3, t.getZ(), 4, 0.3, 0.2, 0.3, 0);
                sound(p, SoundEvents.POLAR_BEAR_WARNING, 1);
            }
            case "rally" -> {
                for (LivingEntity e : Acts.friends(p)) {
                    if (e instanceof Mob m && !(e instanceof TamableAnimal w && w.isOrderedToSit())) aim(m, t);
                    Acts.effect(p, e, MobEffects.DAMAGE_BOOST, n, 0);
                }
                sound(p, SoundEvents.ZOMBIFIED_PIGLIN_ANGRY, 1);
            }
            case "lift" -> {
                if (Skills.isBoss(t)) return;
                t.setDeltaMovement(t.getDeltaMovement().x, 0.3, t.getDeltaMovement().z);
                t.hurtMarked = true;
                Acts.effect(p, t, MobEffects.LEVITATION, n, 0);
            }
            case "snowroll" -> {
                v.snow = Math.min(5, v.snow + 1);
                Things.puff(p.serverLevel(), "ice", t.getBoundingBox().getCenter(), v.snow * 6, 0.1 + v.snow * 0.08);
                Skills.freshDamage(p, t, (float) (v.snow * n));
            }
            case "stealbuff" -> {
                int got = 0;
                for (MobEffectInstance x : List.copyOf(t.getActiveEffects())) if (x.getEffect().getCategory() == MobEffectCategory.BENEFICIAL) {
                    int most = (int) (n * 20);
                    p.addEffect(new MobEffectInstance(x.getEffect(), x.isInfiniteDuration() ? most : Math.min(most, x.getDuration()), x.getAmplifier()));
                    t.removeEffect(x.getEffect());
                    got++;
                }
                sound(p, SoundEvents.EVOKER_PREPARE_WOLOLO, 1);
                Things.puff(p.serverLevel(), "wart", t.getBoundingBox().getCenter(), 20, 0.4);
                if (got == 0) tell(p, "no_buff", ChatFormatting.GRAY);
            }
            default -> throw new IllegalStateException(r.card().id + " can't do " + a.verb());
        }
    }

    /** Those that look for their enemy themselves. */
    static boolean free(Rule r, Rule.Act a, ServerPlayer p, SoulData d, LivingEntity t, double power) {
        double n = a.num() * power;
        switch (a.verb()) {
            case "heads" -> {
                List<LivingEntity> others = Acts.foes(p, p.position(), 10);
                others.removeIf(e -> e == t);
                others.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
                for (int i = 0; i < Math.min(a.count(), others.size()); i++) Things.add(new Things.Seek(p, p.position().add(i == 0 ? 0.6 : -0.6, 2.2, 0), others.get(i), "skull", (float) n, power));
                if (others.isEmpty()) return false;
                sound(p, SoundEvents.WITHER_SHOOT, 1.4F);
            }
            case "gulp" -> {
                LivingEntity e = Skills.aimed(p, LivingEntity.class, 5, 0.4, x -> Skills.isFoe(p, x));
                if (e == null || Skills.isBoss(e) || e.getHealth() > n || e.getBbWidth() > 1.5F || e.getBbHeight() > 2.2F) {
                    tell(p, e == null ? "no_enemy" : "no_gulp", ChatFormatting.RED);
                    return false;
                }
                Vec3 from = p.getEyePosition().subtract(0, 0.25, 0), to = e.getBoundingBox().getCenter();
                for (double f = 0.1; f <= 1; f += 0.1) Things.puff(p.serverLevel(), "wart", from.lerp(to, f), 1, 0);
                boolean burning = e.isOnFire();
                Skills.freshDamage(p, e, e.getMaxHealth() * 10);
                Combos.gulped(p, d, e, burning);
                p.getFoodData().eat(4, 0.3F);
                sound(p, SoundEvents.FROG_EAT, 0.8F);
            }
            case "turnfoe" -> {
                LivingEntity other = t instanceof Mob && !Skills.isBoss(t) ? Acts.foes(p, t.position(), 12).stream().filter(e -> e != t).min(Comparator.comparingDouble(e -> e.distanceToSqr(t))).orElse(null) : null;
                if (other == null) {
                    tell(p, "no_other", ChatFormatting.RED);
                    return false;
                }
                Mob m = (Mob) t;
                long until = p.level().getGameTime() + Math.round(n * 20);
                FRENZY.put(m, new Frenzy(other, until));
                Things.add(new Things.Often(p, (int) Math.round(n * 20) + 10, 5, () -> {
                    if (!m.isAlive() || !other.isAlive() || p.level().getGameTime() >= until) {
                        FRENZY.remove(m);
                        if (m.getTarget() == other) m.setTarget(null);
                        return false;
                    }
                    if (m.getTarget() != other) aim(m, other);
                    return true;
                }));
                aim(m, other);
                p.serverLevel().sendParticles(ParticleTypes.NOTE, m.getX(), m.getY() + m.getBbHeight() + 0.3, m.getZ(), 6, 0.4, 0.2, 0.4, 1);
                sound(p, SoundEvents.PARROT_IMITATE_ZOMBIE, 1);
            }
            default -> throw new IllegalStateException(r.card().id + " can't do " + a.verb());
        }
        return true;
    }

    /** Sends a mob at someone; the newer mobs keep that in their memory instead. */
    private static void aim(Mob m, LivingEntity at) {
        m.setTarget(at);
        if (m.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) m.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, at);
    }

    // ---- who may go for whom

    private record Frenzy(LivingEntity victim, long until) {}
    private record Lost(UUID player, long until) {}
    private static final Map<LivingEntity, Frenzy> FRENZY = new WeakHashMap<>();
    /** Mobs that have lost sight of a player for a moment. */
    private static final Map<LivingEntity, Lost> LOST = new WeakHashMap<>();

    static void loseSight(ServerPlayer p, LivingEntity e, double seconds) {
        if (!(e instanceof Mob m) || Skills.isBoss(e)) return;
        LOST.put(e, new Lost(p.getUUID(), p.level().getGameTime() + Math.round(seconds * 20)));
        if (m.getTarget() == p) Acts.forget(e);
        if (m.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.VALUE_PRESENT) && m.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == p) m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void target(LivingChangeTargetEvent e) {
        if (e.getEntity().level().isClientSide || e.getNewTarget() == null) return;
        long now = e.getEntity().level().getGameTime();
        Frenzy f = FRENZY.get(e.getEntity());
        if (f != null && now < f.until && f.victim.isAlive() && e.getNewTarget() != f.victim) e.setCanceled(true);
        Lost l = LOST.get(e.getEntity());
        if (l != null && now < l.until && e.getNewTarget().getUUID().equals(l.player)) e.setCanceled(true);
    }

    // ---- every tick

    static void tick(ServerPlayer p, SoulData d, Live v, long now) {
        if (v.run >= 8) v.ranAt = now;
        boolean second = now % 20 == 0;
        if (second) mount(p, d);
        if (!d.lamps.isEmpty() && now % 10 == 0) lamps(p, d, v.on("lampsout", now));

        if (is(d, "camel") && d.hump > 0 && now % 10 == 0 && p.getFoodData().getFoodLevel() < 18) {
            d.hump--;
            p.getFoodData().eat(1, 0.6F);
        }
        double hush = Perks.sum(p, d, "hush");
        if (hush > 0) {
            Creeper c = Skills.aimed(p, Creeper.class, 12, 0.6, x -> x.getSwellDir() > 0 && !x.isIgnited());
            if (c != null) {
                c.setSwellDir(-1);
                loseSight(p, c, hush);
                Acts.scare(p, c, (int) (hush * 20));
                c.playSound(SoundEvents.CAT_HISS, 1, 1);
            }
        }
        if (is(d, "panda") && v.mood != mood(p)) {
            v.mood = mood(p);
            tell(p, "mood" + v.mood, ChatFormatting.GREEN);
        }
        if (is(d, "tadpole") && d.grownTo == 0 && ++d.grown >= GROW) {
            var biome = p.level().getBiome(p.blockPosition());
            d.grownTo = biome.is(BiomeTags.SPAWNS_COLD_VARIANT_FROGS) ? 1 : biome.is(BiomeTags.SPAWNS_WARM_VARIANT_FROGS) ? 3 : 2;
            tell(p, "frog" + d.grownTo, ChatFormatting.GREEN);
            sound(p, SoundEvents.TADPOLE_GROW_UP, 1);
        }
        if (is(d, "sniffer") && v.sneak > 25 && v.still > 5 && now % 20 == 0 && d.cooldown("minecraft:sniffer", now) == 0 && p.level().getBlockState(p.blockPosition().below()).is(BlockTags.DIRT)) {
            sound(p, SoundEvents.SNIFFER_SNIFFING, 1);
            Things.puff(p.serverLevel(), "mud", p.position().add(p.getLookAngle().x * 0.7, 0.1, p.getLookAngle().z * 0.7), 6, 0.15);
        }
        double fetch = Perks.sum(p, d, "fetch");
        if (fetch > 0 && second) {
            if (!p.getOffhandItem().isEmpty()) fetch(p, fetch, p.getOffhandItem());
            else if (!p.getMainHandItem().isEmpty()) fetch(p, fetch / 2, p.getMainHandItem());
        }
        water(p, d, v, now);
        if (p.fishing != null) fish(p, d, v, now);

        boolean puffs = is(d, "pufferfish") && p.isShiftKeyDown();
        v.puff = puffs ? v.puff + 1 : 0;
        if (puffs && v.puff <= 60 && v.puff % 20 == 0) {
            sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F + v.puff * 0.005F);
            Things.puff(p.serverLevel(), "poison", p.position().add(0, 1, 0), v.puff / 4, 0.2 + v.puff * 0.01);
        }
        if (Perks.sum(p, d, "link") <= 0) Things.each(Link.class, p).forEach(Things::remove);

        jelly(p, d, v, now);
        double heat = Perks.sum(p, d, "furnace");
        if (heat > 0) {
            if (++v.bake >= 80 / heat && bake(p)) v.bake = 0;
        } else {
            v.bake = 0;
        }
        if (v.hops > 0 && (v.still >= 40 || !is(d, "magma_cube"))) v.hops = 0;
        if (v.hops > 0 && now % 4 == 0) Things.puff(p.serverLevel(), "fire", p.position().add(0, 0.3, 0), v.hops, 0.25);
        if (is(d, "strider")) v.warm = Conds.check("lava", Card.byId("minecraft:strider"), p, d, null) ? Math.min(600, v.warm + 1) : Math.max(0, v.warm - 1);
        noise(p, d, v, now);
        if (v.spree > 0 && now - v.spreeAt > 400) v.spree = 0;
        if (Perks.has(p, d, "mow") && p.isSprinting()) mow(p, d, v);
        if (Perks.has(p, d, "parry") && now - v.swungAt <= PARRY) for (Projectile o : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(2.5), o -> hostile(p, o))) reflect(p, o, false);
        double endermen = Perks.sum(p, d, "endermen");
        if (endermen > 0 && now % 60 == 0 && p.canBeSeenAsEnemy() && p.getRandom().nextDouble() * 100 < endermen)
            p.level().getEntitiesOfClass(EnderMan.class, p.getBoundingBox().inflate(12), m -> m.getTarget() == null && m.hasLineOfSight(p)).stream().findFirst().ifPresent(m -> m.setTarget(p));

        // the numbers on the cards, and what the client has to know as well
        Map<String, Integer> shown = new java.util.HashMap<>();
        for (Card c : d.slots) if (c != null) {
            int n = shown(p, d, v, c);
            if (n > 0) shown.put(c.id, n);
        }
        shown.put("grown", d.grownTo);
        if (!shown.equals(d.shown)) {
            d.shown.clear();
            d.shown.putAll(shown);
            Souls.syncState(p);
        }
    }

    static final int GROW = 12000;

    private static int shown(ServerPlayer p, SoulData d, Live v, Card c) {
        if (!c.id.startsWith("minecraft:")) return 0;
        return switch (c.id.substring(10)) {
            case "camel" -> d.hump;
            case "sheep" -> d.wool ? 1 : 0;
            case "ocelot" -> v.claws;
            case "tadpole" -> d.grownTo > 0 ? 0 : (GROW - d.grown + 1199) / 1200;
            case "salmon" -> v.on("stream", p.level().getGameTime()) ? (int) (v.stream / 10) : 0;
            case "pufferfish" -> Math.min(3, v.puff / 20);
            case "glow_squid" -> d.lamps.size();
            case "dolphin" -> v.leaps;
            case "phantom" -> awake(p);
            case "strider" -> (v.warm + 19) / 20;
            case "warden" -> (int) (v.noise / 10) * 10;
            case "magma_cube" -> v.hops;
            case "snow_golem" -> v.snow;
            case "pillager" -> v.spree;
            default -> 0;
        };
    }

    /** Cards were changed: what belongs to a card that is no longer there goes with it. */
    static void unequipped(ServerPlayer p, SoulData d) {
        if (!is(d, "camel")) d.hump = 0;
        if (!is(d, "sheep")) d.wool = false;
        if (!is(d, "tadpole")) d.grown = d.grownTo = 0;
        if (!is(d, "glow_squid")) for (SoulData.Lamp l : List.copyOf(d.lamps)) {
            light(p, l, false);
            d.lamps.remove(l);
        }
        if (!is(d, "slime") && d.live.jelly > 0) {
            p.setAbsorptionAmount(Math.max(0, p.getAbsorptionAmount() - d.live.jelly));
            d.live.jelly = 0;
        }
        if (!is(d, "guardian")) Things.each(Link.class, p).forEach(Things::remove);
        if (!is(d, "ender_dragon")) Things.each(Crystal.class, p).forEach(Things::remove);
    }

    // ---- glow squid: lights that stay

    private static boolean lamp(ServerPlayer p, SoulData d) {
        BlockPos at = p.blockPosition();
        ServerLevel level = p.serverLevel();
        if (!free(level.getBlockState(at)) || !p.mayBuild() || !level.mayInteract(p, at) || d.live.on("lampsout", level.getGameTime())) return false;
        while (d.lamps.size() >= 5) light(p, d.lamps.remove(0), false);
        SoulData.Lamp l = new SoulData.Lamp(level.dimension(), at.immutable());
        d.lamps.add(l);
        light(p, l, true);
        sound(p, SoundEvents.GLOW_SQUID_SQUIRT, 1.2F);
        return true;
    }

    private static boolean free(BlockState s) {
        return s.isAir() || s.is(Blocks.WATER) && s.getFluidState().isSource();
    }

    private static void lamps(ServerPlayer p, SoulData d, boolean out) {
        for (SoulData.Lamp l : List.copyOf(d.lamps)) {
            ServerLevel level = p.server.getLevel(l.level());
            if (level == null || !level.isLoaded(l.pos())) continue;
            BlockState s = level.getBlockState(l.pos());
            // someone has built something there
            if (!out && !s.is(Blocks.LIGHT) && !free(s)) {
                d.lamps.remove(l);
                continue;
            }
            if (s.is(Blocks.LIGHT) == out) light(p, l, !out);
            if (!out && level == p.level()) level.sendParticles(ParticleTypes.GLOW, l.pos().getX() + 0.5, l.pos().getY() + 0.5, l.pos().getZ() + 0.5, 1, 0.15, 0.15, 0.15, 0);
        }
    }

    private static void light(ServerPlayer p, SoulData.Lamp l, boolean on) {
        ServerLevel level = p.server.getLevel(l.level());
        if (level == null) return;
        BlockState s = level.getBlockState(l.pos());
        if (on && free(s)) level.setBlockAndUpdate(l.pos(), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13).setValue(LightBlock.WATERLOGGED, s.is(Blocks.WATER)));
        if (!on && s.is(Blocks.LIGHT)) level.setBlockAndUpdate(l.pos(), s.getFluidState().createLegacyBlock());
    }

    // ---- horse: comes when it is called

    private static final TicketType<ChunkPos> CALLED = TicketType.create("soulcards_mount", Comparator.comparingLong(ChunkPos::toLong), 100);

    /** Remembers the last horse, and where it is as long as it can be seen. */
    private static void mount(ServerPlayer p, SoulData d) {
        if (p.getVehicle() instanceof AbstractHorse h) d.mount = h.getUUID();
        if (d.mount == null || !(p.serverLevel().getEntity(d.mount) instanceof LivingEntity h)) return;
        if (!h.isAlive()) {
            d.mount = null;
            return;
        }
        d.mountAt = h.blockPosition();
        d.mountLevel = p.level().dimension();
    }

    private static boolean callMount(ServerPlayer p, SoulData d) {
        mount(p, d);
        ServerLevel level = p.serverLevel();
        if (d.mount == null || d.mountAt == null || d.mountLevel != level.dimension()) {
            tell(p, d.mount == null ? "no_mount" : "mount_far", ChatFormatting.RED);
            return false;
        }
        if (p.isPassenger()) return false;
        UUID id = d.mount;
        sound(p, SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.4F);
        if (level.getEntity(id) instanceof AbstractHorse h) return bring(p, h);
        // far away: its place has to be loaded first
        level.getChunkSource().addRegionTicket(CALLED, new ChunkPos(d.mountAt), 3, new ChunkPos(d.mountAt));
        Things.add(new Things.Often(p, 100, 2, () -> {
            ServerPlayer q = p.server.getPlayerList().getPlayer(p.getUUID());
            return q != null && !(level.getEntity(id) instanceof AbstractHorse h && (bring(q, h) || true));
        }));
        return true;
    }

    private static boolean bring(ServerPlayer p, AbstractHorse h) {
        if (!h.isAlive() || h.isVehicle() || h.getOwnerUUID() != null && !h.getOwnerUUID().equals(p.getUUID())) {
            tell(p, "mount_busy", ChatFormatting.RED);
            return false;
        }
        if (h.isLeashed()) h.dropLeash(true, true);
        Vec3 to = p.position();
        AABB box = h.getBoundingBox().move(h.position().scale(-1));
        for (int i = 0; i < 8; i++) {
            double w = Math.toRadians(p.getYRot() + 60 + i * 45);
            Vec3 v = Things.ground(p.serverLevel(), p.position().add(Math.cos(w) * 2, 0.5, Math.sin(w) * 2));
            if (Math.abs(v.y - p.getY()) > 2 || !p.level().noCollision(h, box.move(v))) continue;
            to = v;
            break;
        }
        h.teleportTo(to.x, to.y, to.z);
        h.resetFallDistance();
        p.level().playSound(null, h, SoundEvents.HORSE_GALLOP, SoundSource.NEUTRAL, 1, 1);
        return true;
    }

    // ---- moving about

    static boolean isStone(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(Tags.Blocks.STONE) || s.is(Tags.Blocks.COBBLESTONE) || s.is(Tags.Blocks.ORES) || s.is(BlockTags.STONE_BRICKS);
    }

    /** As if dug by the player: other mods may forbid it. */
    private static boolean breakBlock(ServerPlayer p, BlockPos pos, ItemStack tool) {
        ServerLevel level = p.serverLevel();
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.getDestroySpeed(level, pos) < 0) return false;
        int xp = ForgeHooks.onBlockBreakEvent(level, p.gameMode.getGameModeForPlayer(), p, pos);
        if (xp < 0) return false;
        BlockEntity e = s.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        if (!level.destroyBlock(pos, false, p)) return false;
        if (p.getAbilities().instabuild) return true;
        Block.dropResources(s, level, pos, e, p, tool);
        if (xp > 0) s.getBlock().popExperience(level, pos, xp);
        return true;
    }

    /** The client tells: ran into a wall. */
    public static void bump(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        if (p.isAlive() && !p.isSpectator() && p.level().getGameTime() - d.live.ranAt <= 12) Perks.fire(p, d, "bump", null);
    }

    /** The client tells: a sideways key was pressed twice. */
    public static void sidestep(ServerPlayer p, int side) {
        SoulData d = SoulStore.get(p);
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isInWater() || side == 0) return;
        d.live.side = Integer.signum(side);
        Combos.beforeHop(p, d);
        Perks.fire(p, d, "sidestep", null);
    }

    private static boolean ramDig(ServerPlayer p, float cost) {
        if (p.getHealth() <= 1.5F) return false;
        Direction dir = p.getDirection();
        if (p.level().noCollision(p, p.getBoundingBox().move(dir.getStepX() * 0.4, 0, dir.getStepZ() * 0.4))) return false;
        for (int up = 1; up >= 0; up--) {
            BlockPos b = p.blockPosition().above(up).relative(dir);
            BlockState s = p.level().getBlockState(b);
            if (s.getCollisionShape(p.level(), b).isEmpty()) continue;
            if (!(isStone(s) || s.is(Tags.Blocks.SANDSTONE)) || !TierSortingRegistry.isCorrectTierForDrops(Tiers.IRON, s)) return false;
            if (!breakBlock(p, b, new ItemStack(Items.IRON_PICKAXE))) return false;
            d(p).ranAt = Live.NEVER;
            Acts.pay(p, cost);
            sound(p, SoundEvents.GOAT_RAM_IMPACT, 1);
            return true;
        }
        return false;
    }

    private static Live d(ServerPlayer p) {
        return SoulStore.get(p).live;
    }

    /** Through at most so many blocks of stone, if there is room behind. */
    private static boolean phase(ServerPlayer p, int thick) {
        if (Math.abs(p.getXRot()) > 35 || !p.onGround() || p.isPassenger()) return false;
        Direction dir = p.getDirection();
        ServerLevel level = p.serverLevel();
        if (level.noCollision(p, p.getBoundingBox().move(dir.getStepX() * 0.45, 0, dir.getStepZ() * 0.45))) return false;
        BlockPos feet = p.blockPosition();
        AABB body = new AABB(-0.3, 0, -0.3, 0.3, 1.8, 0.3);
        for (int i = 1; i <= thick + 1; i++) {
            BlockPos low = feet.relative(dir, i);
            Vec3 to = Vec3.atBottomCenterOf(low);
            boolean lava = level.getFluidState(low).is(FluidTags.LAVA) || level.getFluidState(low.above()).is(FluidTags.LAVA) || level.getFluidState(low.below()).is(FluidTags.LAVA);
            if (level.noCollision(p, body.move(to))) {
                if (i == 1 || lava || !level.getWorldBorder().isWithinBounds(low)) return false;
                Things.puff(level, "stone", p.position().add(0, 1, 0), 30, 0.3);
                p.teleportTo(to.x, to.y, to.z);
                p.resetFallDistance();
                Things.puff(level, "stone", p.position().add(0, 1, 0), 30, 0.3);
                sound(p, SoundEvents.STONE_BREAK, 0.7F);
                return true;
            }
            for (BlockPos b : new BlockPos[]{low, low.above()}) {
                BlockState s = level.getBlockState(b);
                if (!s.getCollisionShape(level, b).isEmpty() && !isStone(s)) return false;
            }
        }
        return false;
    }

    /** Leaves and grass in the way of a running player. The client has to know before it gets there: two blocks ahead. */
    private static void mow(ServerPlayer p, SoulData d, Live v) {
        Vec3 way = new Vec3(v.dx, 0, v.dz);
        way = (way.lengthSqr() < 0.001 ? Vec3.directionFromRotation(0, p.getYRot()) : way.normalize()).scale(2);
        AABB box = p.getBoundingBox().inflate(0.1, 0, 0.1).expandTowards(way).expandTowards(0, 0.3, 0);
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY + 0.05, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState s = p.level().getBlockState(b);
            if (s.is(BlockTags.LEAVES) || s.is(Blocks.GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.DEAD_BUSH) || s.is(Blocks.VINE)) breakBlock(p, b.immutable(), ItemStack.EMPTY);
        }
        double trample = Perks.sum(p, d, "trample");
        BlockPos at = p.blockPosition();
        if (p.level().getBlockState(at).getBlock() instanceof CropBlock && !at.equals(v.trampled)) {
            if (p.getRandom().nextDouble() * 100 < trample) breakBlock(p, at, ItemStack.EMPTY);
        }
        v.trampled = at;
    }

    /** Rises in steps of half a second, the flow of the water and its own way against each other. */
    private static void water(ServerPlayer p, SoulData d, Live v, long now) {
        double moved = Math.sqrt(v.dx * v.dx + v.dz * v.dz);
        if (Perks.has(p, d, "streamatk") && p.isInWater()) {
            var f = p.level().getFluidState(p.blockPosition());
            Vec3 flow = f.getFlow(p.level(), p.blockPosition());
            Vec3 level = new Vec3(flow.x, 0, flow.z);
            boolean fall = f.hasProperty(net.minecraft.world.level.material.FlowingFluid.FALLING) && f.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING) && !f.isSource();
            // half as fast where nothing flows
            boolean calm = level.lengthSqr() <= 0.01 && !fall && moved > 0.03;
            if (calm || level.lengthSqr() > 0.01 && level.normalize().dot(new Vec3(v.dx, 0, v.dz)) < -0.01 || fall && v.dy > 0.03) {
                if (!v.on("stream", now)) v.stream = 0;
                v.stream = Math.min(100, v.stream + (calm ? 0.5 : 1));
                v.set("stream", now, 20);
            }
        }
        double ink = Perks.sum(p, d, "inktrail");
        if (ink > 0 && p.isInWater() && moved > 0.06 && now % 6 == 0) Things.add(new Things.Zone(p, p.position(), "inkcloud", 1.6, 60, ink));
        if (v.leapt && Perks.has(p, d, "leapswim")) {
            v.leaps = Math.min(3, v.leaps + 1);
            v.leapAt = now;
            sound(p, SoundEvents.DOLPHIN_JUMP, 1);
        }
        v.leapt = false;
        if (v.leaps > 0 && now - v.leapAt > 200) v.leaps = 0;
        if (Perks.has(p, d, "searide") && p.getVehicle() instanceof LivingEntity m) {
            if (p.isEyeInFluidType(ForgeMod.WATER_TYPE.get())) p.setAirSupply(p.getMaxAirSupply());
            m.setAirSupply(m.getMaxAirSupply());
        }
    }

    /** Cod: right after a catch the next one bites at once; one that gets away tells the others. */
    private static void fish(ServerPlayer p, SoulData d, Live v, long now) {
        var hook = p.fishing;
        if (hook == null || !Perks.has(p, d, "streakfish")) return;
        if (hook.getId() != v.hookId) {
            v.hookId = hook.getId();
            v.nibbled = false;
            v.quick = now - v.fishedAt <= 200 && !v.on("wary", now);
        }
        if (v.quick) {
            if (hook.timeUntilLured > 21) hook.timeUntilLured = 21;
            if (hook.timeUntilHooked > 20) hook.timeUntilHooked = 20;
        } else if (v.on("wary", now) && hook.timeUntilLured > 21 && now % 2 == 0) {
            hook.timeUntilLured++;
        }
        if (hook.nibble > 0) {
            v.nibbled = true;
        } else if (v.nibbled) {
            v.nibbled = v.quick = false;
            v.set("wary", now, Perks.sum(p, d, "letgo"));
            tell(p, "got_away", ChatFormatting.RED);
        }
    }

    private static void fetch(ServerPlayer p, double range, ItemStack like) {
        int n = 0;
        for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(range), e -> !e.hasPickUpDelay() && e.getItem().is(like.getItem()) && e.distanceTo(p) > 2 && e.distanceTo(p) <= range && Skills.mayLick(p, e))) {
            Vec3 from = e.position(), to = p.position().add(0, 0.2, 0);
            for (double f = 0; f < 1; f += 0.1) p.serverLevel().sendParticles(ParticleTypes.GLOW, from.x + (to.x - from.x) * f, from.y + 0.5 + (to.y - from.y) * f, from.z + (to.z - from.z) * f, 1, 0.05, 0.05, 0.05, 0);
            e.setPos(to);
            e.setDeltaMovement(Vec3.ZERO);
            if (++n == 8) break;
        }
        if (n > 0) sound(p, SoundEvents.ALLAY_ITEM_GIVEN, 1);
    }

    // ---- slime: what is too much is kept

    /** Returns what fitted in. */
    static void bank(ServerPlayer p, SoulData d, float more) {
        double most = Perks.sum(p, d, "jelly");
        if (more <= 0 || p.getAbsorptionAmount() >= most) return;
        float put = (float) Math.min(more, most - p.getAbsorptionAmount());
        p.setAbsorptionAmount(p.getAbsorptionAmount() + put);
        d.live.jelly += put;
    }

    private static void jelly(ServerPlayer p, SoulData d, Live v, long now) {
        v.jelly = Math.min(v.jelly, p.getAbsorptionAmount());
        if (Perks.sum(p, d, "jelly") <= p.getAbsorptionAmount() || p.getHealth() < p.getMaxHealth()) return;
        // the game doesn't even try to heal someone who is well: what a full stomach and the effect would have healed
        if (now % 80 == 0 && p.getFoodData().getFoodLevel() >= 18 && p.level().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION)) {
            bank(p, d, 1);
            p.causeFoodExhaustion(6);
        }
        MobEffectInstance e = p.getEffect(MobEffects.REGENERATION);
        if (e != null && now % Math.max(1, 50 >> e.getAmplifier()) == 0) bank(p, d, 1);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void healed(LivingHealEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || p != e.getEntity()) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        double less = Perks.sum(p, d, "natregen");
        // only what the stomach heals: the event doesn't tell, but the food is who called
        if (less != 0 && StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.limit(24).anyMatch(f -> FoodData.class.isAssignableFrom(f.getDeclaringClass())))) e.setAmount((float) (e.getAmount() * (1 + less / 100)));
        bank(p, d, e.getAmount() - (p.getMaxHealth() - p.getHealth()));
    }

    // ---- blaze, witch, axolotl, warden

    /** One piece of what the player holds, without a fire. */
    private static boolean bake(ServerPlayer p) {
        ItemStack s = p.getMainHandItem();
        if (s.isEmpty()) return false;
        var inv = new SimpleContainer(s.copyWithCount(1));
        var recipe = p.level().getRecipeManager().getRecipeFor(RecipeType.SMELTING, inv, p.level()).orElse(null);
        if (recipe == null) return false;
        ItemStack out = recipe.assemble(inv, p.level().registryAccess());
        if (out.isEmpty() || !(s.isEdible() || out.isEdible() || s.is(Tags.Items.RAW_MATERIALS) || s.is(Tags.Items.ORES))) return false;
        s.shrink(1);
        if (!p.getInventory().add(out) && !out.isEmpty()) p.drop(out, false);
        Things.puff(p.serverLevel(), "fire", p.position().add(p.getLookAngle().x * 0.5, 1, p.getLookAngle().z * 0.5), 5, 0.12);
        sound(p, SoundEvents.FURNACE_FIRE_CRACKLE, 1);
        return true;
    }

    private static boolean firstAid(ServerPlayer p, SoulData d) {
        boolean burning = p.isOnFire() && !p.hasEffect(MobEffects.FIRE_RESISTANCE) && !p.getAbilities().invulnerable;
        boolean drowning = p.isEyeInFluidType(ForgeMod.WATER_TYPE.get()) && p.getAirSupply() < 80 && !p.hasEffect(MobEffects.WATER_BREATHING);
        boolean weak = p.getHealth() <= p.getMaxHealth() * 0.35F && !p.hasEffect(MobEffects.REGENERATION);
        return burning && drink(p, MobEffects.FIRE_RESISTANCE) || drowning && drink(p, MobEffects.WATER_BREATHING)
                || weak && (drink(p, MobEffects.HEAL) || drink(p, MobEffects.REGENERATION));
    }

    private static boolean drink(ServerPlayer p, MobEffect what) {
        int slot = Skills.find(p, s -> s.is(Items.POTION) && PotionUtils.getMobEffects(s).stream().anyMatch(e -> e.getEffect() == what));
        if (slot < 0) return false;
        ItemStack one = p.getInventory().getItem(slot).split(1), copy = one.copy();
        ItemStack rest = ForgeEventFactory.onItemUseFinish(p, copy, 0, one.finishUsingItem(p.level(), p));
        if (!rest.isEmpty() && !p.getInventory().add(rest)) p.drop(rest, false);
        sound(p, SoundEvents.WITCH_DRINK, 1);
        return true;
    }

    private static void playDead(ServerPlayer p, SoulData d, double seconds, double power) {
        d.live.set("playdead", p.level().getGameTime(), seconds);
        Acts.effect(p, p, MobEffects.MOVEMENT_SLOWDOWN, seconds, 6);
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p)) loseSight(p, m, seconds + 2);
        Things.add(new Things.Often(p, (int) (seconds * 20) + 1, 20, () -> {
            ServerPlayer q = p.server.getPlayerList().getPlayer(p.getUUID());
            if (q == null || !q.isAlive()) return false;
            Skills.heal(q, SoulStore.get(q), (float) (1.5 * power));
            Things.puff(q.serverLevel(), "fish", q.position().add(0, 0.4, 0), 10, 0.4);
            return true;
        }));
        Things.add(new Things.Later(p, (int) (seconds * 20), Combos::gotUp));
        sound(p, SoundEvents.AXOLOTL_SPLASH, 0.8F);
        tell(p, "playdead", ChatFormatting.LIGHT_PURPLE);
    }

    private static void noise(ServerPlayer p, SoulData d, Live v, long now) {
        if (v.noise <= 0) return;
        if (!Perks.has(p, d, "noise")) {
            v.noise = 0;
            return;
        }
        if (now - v.noiseAt > 400 && now % 10 == 0) v.noise = Math.max(0, v.noise - 1);
        double dim = Perks.sum(p, d, "dim");
        if (dim <= 0 || v.noise < Math.min(100, 50 / dim)) return;
        Perks.acting++;
        try {
            Perks.quietly(p, MobEffects.DARKNESS, 60, 25);
        } finally {
            Perks.acting--;
        }
    }

    /** Whoever carries the warden hears the fight. */
    @SubscribeEvent
    public static void heard(VanillaGameEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        GameEvent g = e.getVanillaEvent();
        int loud = g == GameEvent.ENTITY_DAMAGE ? 8 : g == GameEvent.ENTITY_DIE ? 12 : g == GameEvent.EXPLODE ? 25 : g == GameEvent.PROJECTILE_SHOOT ? 4 : g == GameEvent.PROJECTILE_LAND ? 2 : 0;
        if (loud == 0) return;
        for (ServerPlayer q : level.players()) {
            if (q.position().distanceToSqr(e.getEventPosition()) > 144 || real(q) != q || !q.isAlive()) continue;
            SoulData d = SoulStore.get(q);
            double ear = Perks.sum(q, d, "noise");
            if (ear <= 0) continue;
            boolean before = d.live.noise >= 100;
            d.live.noise = Math.min(100, d.live.noise + loud * ear);
            d.live.noiseAt = level.getGameTime();
            if (!before && d.live.noise >= 100) {
                sound(q, SoundEvents.WARDEN_ANGRY, 1);
                tell(q, "angry", ChatFormatting.DARK_AQUA);
            }
        }
    }

    private static void sonic(ServerPlayer p, SoulData d, float damage) {
        Vec3 from = p.getEyePosition(), to = from.add(p.getLookAngle().scale(15));
        for (int i = 1; i <= 15; i++) {
            Vec3 v = from.lerp(to, i / 15.0);
            p.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
        p.level().playSound(null, p, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2, 1);
        List<LivingEntity> hit = new java.util.ArrayList<>();
        boolean before = Skills.followUp;
        Skills.followUp = true;
        try {
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1), e -> Skills.isFoe(p, e) && Things.mayHit(p, e))) {
                AABB box = e.getBoundingBox().inflate(0.7);
                if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;
                e.invulnerableTime = 0;
                e.hurt(p.damageSources().sonicBoom(p), damage);
                hit.add(e);
                e.knockback(1, from.x - e.getX(), from.z - e.getZ());
            }
        } finally {
            Skills.followUp = before;
        }
        Combos.echo(p, d, hit, damage);
    }

    // ---- shots of others

    /** A blow counts for a third of a second. */
    static final int PARRY = 7;

    static boolean hostile(ServerPlayer p, Projectile o) {
        Entity by = o.getOwner();
        return o.isAlive() && by != p && !(by instanceof Player) && !(by instanceof LivingEntity l && Conds.isAlly(p, l)) && !(o instanceof AbstractArrow a && a.getDeltaMovement().lengthSqr() < 0.01);
    }

    /** The player struck out, at whatever. */
    static void swung(ServerPlayer p, SoulData d) {
        long now = p.level().getGameTime();
        // hammering away is no timing
        if (now - d.live.swungAt > PARRY + 3) d.live.swungAt = now;
    }

    private static void reflect(ServerPlayer p, Projectile o, boolean mid) {
        Vec3 was = o.getDeltaMovement(), from = o.position();
        double speed = Math.max(0.8, was.length() * 1.1);
        Entity by = o.getOwner();
        Vec3 way = by != null && by.isAlive() ? by.getBoundingBox().getCenter().subtract(from) : was.scale(-1);
        double time = way.length() / speed;
        way = way.normalize().scale(speed);
        // arrows drop on the way
        if (o instanceof AbstractArrow) way = way.add(0, 0.025 * time, 0);
        o.setOwner(p);
        o.setDeltaMovement(way);
        if (o instanceof AbstractHurtingProjectile h) {
            Vec3 pull = way.normalize().scale(0.1);
            h.xPower = pull.x;
            h.yPower = pull.y;
            h.zPower = pull.z;
        }
        Combos.threefold(p, SoulStore.get(p), from, way);
        // an arrow still finishes the step it was on
        if (mid && o instanceof AbstractArrow) o.setPos(from.subtract(was));
        o.hasImpulse = o.hurtMarked = true;
        sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 0.7F);
        Things.puff(p.serverLevel(), "fang", from, 8, 0.2);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void impact(ProjectileImpactEvent e) {
        Projectile o = e.getProjectile();
        if (o.level().isClientSide) return;
        if (e.getRayTraceResult() instanceof EntityHitResult x && x.getEntity() instanceof ServerPlayer p && real(p) == p) {
            SoulData d = SoulStore.get(p);
            if (!Perks.has(p, d, "parry") || p.level().getGameTime() - d.live.swungAt > PARRY || !hostile(p, o)) return;
            reflect(p, o, true);
            e.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            return;
        }
        if (!(e.getRayTraceResult() instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK) return;
        ServerPlayer p = real(o.getOwner());
        if (p == null || p.level() != o.level()) return;
        SoulData d = SoulStore.get(p);
        if (o instanceof Snowball) d.live.snow = 0;
        double ice = Perks.sum(p, d, "icyground");
        if (ice > 0 && o instanceof AbstractArrow) {
            var old = Things.each(Things.Zone.class, p).stream().filter(z -> z.is("frost")).toList();
            if (old.size() >= 5) Things.remove(old.get(0));
            Things.add(new Things.Zone(p, Things.ground(p.serverLevel(), b.getLocation().add(Vec3.atLowerCornerOf(b.getDirection().getNormal()).scale(0.3))), "frost", 2.5, (int) (ice * 20), 1));
        }
    }

    // ---- skeleton: bones for arrows

    private static final String BONE = "SoulBone";

    @SubscribeEvent
    public static void ammunition(LivingGetProjectileEvent e) {
        if (!(e.getEntity() instanceof Player p) || p instanceof FakePlayer || !(e.getProjectileWeaponItemStack().getItem() instanceof ProjectileWeaponItem w)) return;
        SoulData d = Perks.data(p);
        if (d == null) return;
        d.live.boneAt = Live.NEVER;
        if (!e.getProjectileItemStack().isEmpty() || !w.getAllSupportedProjectiles().test(new ItemStack(Items.ARROW)) || !Perks.has(p, d, "bonearrow")) return;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.BONE)) {
            e.setProjectileItemStack(p.getInventory().getItem(i));
            d.live.boneAt = p.level().getGameTime();
            return;
        }
    }

    @SubscribeEvent
    public static void launched(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || e.loadedFromDisk() || !(e.getEntity() instanceof AbstractArrow a) || a.tickCount > 0) return;
        ServerPlayer p = real(a.getOwner());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        ItemStack held = p.getMainHandItem().getItem() instanceof CrossbowItem ? p.getMainHandItem() : p.getOffhandItem();
        boolean bone = held.getItem() instanceof CrossbowItem ? CrossbowItem.containsChargedProjectile(held, Items.BONE) : d.live.boneAt == p.level().getGameTime() && p.getMainHandItem().getItem() instanceof ProjectileWeaponItem | p.getOffhandItem().getItem() instanceof ProjectileWeaponItem;
        if (!bone) return;
        // no arrow to be picked up again
        a.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        a.getPersistentData().putBoolean(BONE, true);
        a.setBaseDamage(a.getBaseDamage() * (1 + Perks.sum(p, d, "boneweak") / 100));
    }

    // ---- using things (both sides, or the hand and the food bar would flicker)

    private static boolean isPlant(ItemStack s) {
        return !s.isEdible() && (s.is(Tags.Items.SEEDS) || s.is(Items.WHEAT) || s.is(ItemTags.FLOWERS) || s.is(ItemTags.SAPLINGS) || s.is(ItemTags.LEAVES) || s.is(Tags.Items.MUSHROOMS)
                || s.is(Items.SUGAR_CANE) || s.is(Items.BAMBOO) || s.is(Items.GRASS) || s.is(Items.FERN) || s.is(Items.TALL_GRASS) || s.is(Items.LARGE_FERN) || s.is(Items.VINE) || s.is(Items.LILY_PAD) || s.is(Items.KELP) || s.is(Items.SEAGRASS) || s.is(Items.NETHER_WART) || s.is(Items.COCOA_BEANS) || s.is(Items.CACTUS));
    }

    @SubscribeEvent
    public static void used(PlayerInteractEvent.RightClickItem e) {
        Player p = e.getEntity();
        if (p instanceof FakePlayer || p.isSpectator()) return;
        SoulData d = Perks.data(p);
        if (d == null || !Perks.any(d)) return;
        ItemStack s = e.getItemStack();
        ServerPlayer q = p instanceof ServerPlayer x ? x : null;
        d.live.hand = e.getHand();
        double plants = Perks.sum(p, d, "eatplants");
        if (plants > 0 && isPlant(s) && p.canEat(false)) {
            if (q != null) {
                q.getFoodData().eat((int) Math.round(plants), 0.3F);
                q.getCooldowns().addCooldown(s.getItem(), 30);
                if (!q.getAbilities().instabuild) s.shrink(1);
                sound(q, SoundEvents.GENERIC_EAT, 1);
            }
            done(e, p);
            return;
        }
        FoodProperties f = s.isEdible() ? s.getFoodProperties(p) : null;
        if (f != null && !f.canAlwaysEat() && !p.canEat(false) && d.hump(p) < Perks.sum(p, d, "hump")) {
            p.startUsingItem(e.getHand());
            e.setCancellationResult(InteractionResult.CONSUME);
            e.setCanceled(true);
            return;
        }
        if (q == null) return;
        if (s.is(Items.IRON_INGOT) && q.getHealth() < q.getMaxHealth() && fireAny(q, d, "ironrepair")) {
            if (!q.getAbilities().instabuild) s.shrink(1);
            sound(q, SoundEvents.IRON_GOLEM_REPAIR, 1);
            done(e, p);
        }
        // a bucket that is held into water or towards an animal is meant for that
        if (s.is(Items.BUCKET) && !(p.pick(5, 1, true) instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && !p.level().getFluidState(h.getBlockPos()).isEmpty()) && fireAny(q, d, "bucket")) done(e, p);
    }

    private static void done(PlayerInteractEvent.RightClickItem e, Player p) {
        if (p instanceof ServerPlayer s) s.swing(e.getHand(), true);
        e.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
        e.setCanceled(true);
    }

    /** Runs the rules of this trigger, says how long to wait if it is too early. */
    private static boolean fireAny(ServerPlayer p, SoulData d, String trigger) {
        boolean any = false;
        long now = p.level().getGameTime();
        for (Rule r : Perks.rules(d)) if (r.trigger().equals(trigger)) {
            int wait = d.cooldown(r.key(), now);
            if (wait > 0) tell(p, "cooldown", ChatFormatting.RED, r.card().title(), (wait + 19) / 20);
            else any |= Perks.once(r, p, d, null);
        }
        return any;
    }

    @SubscribeEvent
    public static void eating(LivingEntityUseItemEvent.Tick e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null) d(p).foodBefore = p.getFoodData().getFoodLevel();
    }

    /** Called when the player has eaten or drunk something. */
    static void eaten(ServerPlayer p, SoulData d, ItemStack s, FoodProperties f) {
        Live v = d.live;
        double most = Perks.sum(p, d, "hump");
        if (f != null && most > 0 && v.foodBefore >= 0) d.hump = (int) Math.min(most, d.hump + Math.max(0, v.foodBefore + f.getNutrition() - 20));
        v.foodBefore = -1;
        if (s.is(Items.PORKCHOP) || s.is(Items.COOKED_PORKCHOP)) Perks.fire(p, d, "eat.pork", null);
        if (s.is(Items.COOKIE)) Perks.fire(p, d, "eat.cookie", null);
        double stew = Perks.sum(p, d, "flowerstew");
        SuspiciousEffectHolder flower = SuspiciousEffectHolder.tryGet(p.getOffhandItem().getItem());
        if (stew <= 0 || !s.is(Items.MUSHROOM_STEW) || flower == null) return;
        MobEffect what = flower.getSuspiciousEffect();
        boolean bad = what.getCategory() == MobEffectCategory.HARMFUL;
        // three times as long as a suspicious stew; the bad ones only as long as that
        int ticks = what.isInstantenous() || what == MobEffects.SATURATION ? flower.getEffectDuration() : (int) (flower.getEffectDuration() * (bad ? 1 : stew));
        p.addEffect(new MobEffectInstance(what, ticks));
        if (!p.getAbilities().instabuild) p.getOffhandItem().shrink(1);
        sound(p, SoundEvents.MOOSHROOM_EAT, 1);
    }

    @SubscribeEvent
    public static void fished(ItemFishedEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null) d(p).fishedAt = p.level().getGameTime();
    }

    @SubscribeEvent
    public static void pearl(EntityTeleportEvent.EnderPearl e) {
        ServerPlayer p = real(e.getPlayer());
        if (p == null) return;
        double back = Perks.sum(p, SoulStore.get(p), "pearl");
        if (back <= 0) return;
        e.setAttackDamage(0);
        if (p.getAbilities().instabuild || p.getRandom().nextDouble() * 100 >= back) return;
        ItemStack s = new ItemStack(Items.ENDER_PEARL);
        if (!p.getInventory().add(s)) p.drop(s, false);
        sound(p, SoundEvents.ENDERMITE_AMBIENT, 1.4F);
    }

    // ---- damage

    @SubscribeEvent
    public static void attacked(LivingAttackEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        if (e.getSource().is(DamageTypes.SWEET_BERRY_BUSH) && Perks.has(p, d, "slip") || e.getSource().is(DamageTypes.STARVE) && Perks.has(p, d, "nostarve")) e.setCanceled(true);
    }

    /** Trader llama: half of what a pet would have to take. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void petHurt(LivingHurtEvent e) {
        LivingEntity t = e.getEntity();
        if (t.level().isClientSide || t instanceof Player || !(t instanceof OwnableEntity o) || o.getOwnerUUID() == null || e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        ServerPlayer p = real(t.getServer().getPlayerList().getPlayer(o.getOwnerUUID()));
        if (p == null || !p.isAlive() || p.level() != t.level() || p.distanceTo(t) > 16 || p.getAbilities().invulnerable || e.getSource().getEntity() == p) return;
        double part = Math.min(75, Perks.sum(p, SoulStore.get(p), "petguard")) / 100;
        if (part <= 0) return;
        float mine = (float) (e.getAmount() * part);
        e.setAmount(e.getAmount() - mine);
        p.invulnerableTime = 0;
        p.hurt(e.getSource(), mine);
    }

    private static boolean linking;

    /** Guardian: whoever is tied to the one that was hurt. */
    static void linked(LivingEntity t, float amount) {
        if (linking) return;
        for (Link l : Things.each(Link.class, null)) {
            LivingEntity other = l.a == t ? l.b : l.b == t ? l.a : null;
            ServerPlayer p = l.player();
            if (other == null || p == null || !other.isAlive()) continue;
            linking = true;
            try {
                Skills.quietDamage(p, other, (float) (amount * Math.min(60, Perks.sum(p, SoulStore.get(p), "link")) / 100));
            } finally {
                linking = false;
            }
        }
    }

    static final class Link extends Things.Thing {
        final LivingEntity a, b;

        Link(ServerPlayer p, LivingEntity a, LivingEntity b) {
            super(p, 200);
            this.a = a;
            this.b = b;
        }

        @Override
        boolean tick(ServerPlayer p) {
            if (!a.isAlive() || !b.isAlive() || a.level() != b.level() || a.distanceTo(b) > 24) return false;
            if (left % 3 == 0) {
                Vec3 x = a.getBoundingBox().getCenter(), y = b.getBoundingBox().getCenter();
                for (double f = 0; f <= 1; f += 0.4 / Math.max(1, x.distanceTo(y))) Things.puff(level, "ban", x.lerp(y, f), 1, 0.02);
            }
            return true;
        }
    }

    /** Ender dragon: heals as long as its light reaches the player; enemies beside it break it. */
    static final class Crystal extends Things.Thing {
        final Vec3 at;
        private final double power;
        private final float pain;
        float strength = 6;

        Crystal(ServerPlayer p, Vec3 at, int ticks, double power, float pain) {
            super(p, ticks);
            this.at = at;
            this.power = power;
            this.pain = pain;
        }

        @Override
        boolean tick(ServerPlayer p) {
            boolean light = p.isAlive() && p.position().distanceTo(at) <= 16 && level.clip(new ClipContext(at, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
            if (left % 3 == 0) {
                Things.puff(level, "monolith", at, 4, 0.2);
                level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.15, 0.2, 0.15, 0.01);
                if (light) for (double f = 0; f < 1; f += 0.08) Things.puff(level, "monolith", at.lerp(p.position().add(0, 1, 0), f), 1, 0.01);
            }
            if (light && left % 40 == 0) Skills.heal(p, SoulStore.get(p), (float) power);
            if (left % 20 == 0) strength -= 1.5F * Acts.foes(p, at, 2.2).size();
            for (Projectile o : level.getEntitiesOfClass(Projectile.class, new AABB(at, at).inflate(0.9), o -> hostile(p, o))) {
                strength -= 3;
                o.discard();
            }
            if (strength > 0) return true;
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5F, 0.6F);
            Acts.pay(p, pain);
            tell(p, "crystal_gone", ChatFormatting.RED);
            return false;
        }
    }

    // ---- loot

    @SubscribeEvent
    public static void looting(LootingLevelEvent e) {
        if (e.getDamageSource() == null) return;
        ServerPlayer p = real(e.getDamageSource().getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (d.live.spree > 1) e.setLootingLevel(e.getLootingLevel() + (int) Math.round(Perks.sum(p, d, "spreeloot") * (d.live.spree - 1)));
    }

    private static Item head(EntityType<?> t) {
        return t == EntityType.SKELETON ? Items.SKELETON_SKULL : t == EntityType.WITHER_SKELETON ? Items.WITHER_SKELETON_SKULL : t == EntityType.ZOMBIE ? Items.ZOMBIE_HEAD
                : t == EntityType.CREEPER ? Items.CREEPER_HEAD : t == EntityType.PIGLIN ? Items.PIGLIN_HEAD : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drops(LivingDropsEvent e) {
        ServerPlayer p = real(e.getSource().getEntity());
        Item head = head(e.getEntity().getType());
        if (p == null || head == null || e.getSource().getDirectEntity() != p || e.getDrops().stream().anyMatch(i -> i.getItem().is(head))) return;
        if (p.getRandom().nextDouble() * 100 >= Perks.sum(p, SoulStore.get(p), "headhunt")) return;
        LivingEntity t = e.getEntity();
        ItemEntity i = new ItemEntity(t.level(), t.getX(), t.getY() + 0.5, t.getZ(), new ItemStack(head));
        i.setDefaultPickUpDelay();
        e.getDrops().add(i);
        sound(p, SoundEvents.WITHER_SKELETON_HURT, 0.7F);
    }

    // ---- body and blocks

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pushed(LivingKnockBackEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || e.isCanceled() || !Perks.has(p, SoulStore.get(p), "shove")) return;
        d(p).shove = Math.min(1.5, Math.max(d(p).shove, e.getStrength()));
        d(p).shoveAt = p.level().getGameTime();
    }

    @SubscribeEvent
    public static void jumped(LivingEvent.LivingJumpEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && Perks.has(p, SoulStore.get(p), "hopatk")) d(p).hops = Math.min(5, d(p).hops + 1);
    }

    @SubscribeEvent
    public static void ranOut(MobEffectEvent.Expired e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && e.getEffectInstance() != null && e.getEffectInstance().getEffect().getCategory() == MobEffectCategory.HARMFUL) Perks.fire(p, SoulStore.get(p), "cured", null);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attack(AttackEntityEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        if (d(p).on("playdead", p.level().getGameTime())) {
            e.setCanceled(true);
            return;
        }
        swung(p, SoulStore.get(p));
        // a ball of fire that is hit flies back to its master, not just straight on
        if (e.getTarget() instanceof Projectile o && Perks.has(p, SoulStore.get(p), "parry") && hostile(p, o)) {
            reflect(p, o, false);
            e.setCanceled(true);
        }
    }

    /** Vex: the client has found someone behind the wall it hit. */
    public static void throughWall(ServerPlayer p, int id) {
        SoulData d = SoulStore.get(p);
        if (!p.isAlive() || p.isSpectator() || !Perks.has(p, d, "wallhit") || !(p.level().getEntity(id) instanceof LivingEntity t) || !Skills.isFoe(p, t) || behindWall(p) != t) return;
        d.live.throughWall = true;
        try {
            p.attack(t);
            p.swing(InteractionHand.MAIN_HAND, true);
        } finally {
            d.live.throughWall = false;
        }
    }

    /** The enemy straight ahead behind at most two blocks of wall, or null. Both sides. */
    public static LivingEntity behindWall(Player p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(4.5));
        LivingEntity best = null;
        double near = 5;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), e -> e != p && e.isAlive() && e instanceof Enemy && !Conds.isAlly(p, e))) {
            double far = e.getBoundingBox().inflate(e.getPickRadius()).clip(eye, end).map(eye::distanceTo).orElse(99.0);
            if (far < near) {
                near = far;
                best = e;
            }
        }
        if (best == null) return null;
        java.util.Set<BlockPos> wall = new java.util.HashSet<>();
        for (double f = 0; f < near; f += 0.05) {
            BlockPos b = BlockPos.containing(eye.add(look.scale(f)));
            if (!p.level().getBlockState(b).getCollisionShape(p.level(), b).isEmpty()) wall.add(b);
        }
        // a slanting look goes through a third one at the corner
        return wall.isEmpty() || wall.size() > 3 || thick(wall) > 2 ? null : best;
    }

    private static int thick(java.util.Set<BlockPos> wall) {
        var x = wall.stream().mapToInt(BlockPos::getX).summaryStatistics();
        var y = wall.stream().mapToInt(BlockPos::getY).summaryStatistics();
        var z = wall.stream().mapToInt(BlockPos::getZ).summaryStatistics();
        return Math.max(x.getMax() - x.getMin(), Math.max(y.getMax() - y.getMin(), z.getMax() - z.getMin())) + 1;
    }

    @SubscribeEvent
    public static void scratch(PlayerInteractEvent.LeftClickBlock e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || e.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        SoulData d = SoulStore.get(p);
        swung(p, d);
        double claws = Perks.sum(p, d, "scratch");
        if (claws <= 0 || !p.level().getBlockState(e.getPos()).is(BlockTags.LOGS)) return;
        Live v = d.live;
        long now = p.level().getGameTime();
        v.scratches = now - v.scratchAt > 100 ? 1 : v.scratches + 1;
        v.scratchAt = now;
        sound(p, SoundEvents.AXE_STRIP, 1.2F);
        if (v.scratches < 3) return;
        v.scratches = 0;
        v.claws = (int) Math.round(claws);
        tell(p, "claws", ChatFormatting.GREEN, v.claws);
    }

    @SubscribeEvent
    public static void speed(PlayerEvent.BreakSpeed e) {
        Player p = e.getEntity();
        if (p instanceof FakePlayer || !p.isInWater()) return;
        SoulData d = Perks.data(p);
        if (d == null || !Perks.has(p, d, "seabed")) return;
        // the game divides by five for the water, and once more for swimming
        float times = 1;
        if (p.isEyeInFluidType(ForgeMod.WATER_TYPE.get()) && !net.minecraft.world.item.enchantment.EnchantmentHelper.hasAquaAffinity(p)) times *= 5;
        if (!p.onGround()) times *= 5;
        e.setNewSpeed(e.getNewSpeed() * times);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dug(BlockEvent.BreakEvent e) {
        ServerPlayer p = real(e.getPlayer());
        if (p == null || p.getAbilities().instabuild) return;
        SoulData d = SoulStore.get(p);
        BlockState s = e.getState();
        if (d.live.claws > 0 && s.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            d.live.claws = 0;
            sound(p, SoundEvents.ITEM_BREAK, 1.4F);
            tell(p, "claws_dull", ChatFormatting.RED);
        }
        if (s.getBlock() instanceof CropBlock c && c.isMaxAge(s) && p.getRandom().nextDouble() * 100 < Perks.sum(p, d, "cropmore")) Block.dropResources(s, p.level(), e.getPos(), null, p, p.getMainHandItem());
    }

    // ---- both sides: bushes and gaps, riding under water

    /** True while the game itself looks after this player: only then a rider falls off because of the water. */
    private static Player inTick;

    @SubscribeEvent
    public static void body(TickEvent.PlayerTickEvent e) {
        Player p = e.player;
        if (p instanceof FakePlayer) return;
        SoulData d = p instanceof ServerPlayer ? real(p) == null ? null : SoulStore.get(real(p)) : Perks.data(p);
        if (d == null) return;
        if (p instanceof ServerPlayer) inTick = e.phase == TickEvent.Phase.START ? p : null;
        if (Perks.has(p, d, "slip")) {
            p.stuckSpeedMultiplier = Vec3.ZERO;
            if (p.getTicksFrozen() > 0 && (p.getFeetBlockState().is(Blocks.POWDER_SNOW) || p.isInPowderSnow || p.wasInPowderSnow)) p.setTicksFrozen(0);
        }
        if (e.phase == TickEvent.Phase.END) squeeze(p, d);
    }

    private static boolean room(Player p, double high, Vec3 move) {
        Vec3 v = p.position().add(move);
        return p.level().noCollision(p, new AABB(v.x - 0.29, v.y + 0.01, v.z - 0.29, v.x + 0.29, v.y + high, v.z + 0.29));
    }

    /** Cave spider: down on the belly in front of a gap, as long as the sneak key is held. */
    static void squeeze(Player p, SoulData d) {
        Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()).scale(0.5);
        boolean want = p.isShiftKeyDown() && !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying && !p.isSleeping() && Perks.has(p, d, "squeeze")
                && (!room(p, 1.49, Vec3.ZERO) || p.onGround() && !room(p, 1.49, ahead) && room(p, 0.59, ahead));
        if (want) {
            p.setForcedPose(Pose.SWIMMING);
            d.live.posed = true;
        } else if (d.live.posed) {
            p.setForcedPose(null);
            d.live.posed = false;
        }
    }

    @SubscribeEvent
    public static void dismount(EntityMountEvent e) {
        ServerPlayer p = real(e.getEntityMounting());
        if (p == null || p != inTick || !e.isDismounting() || p.isShiftKeyDown() || !p.isAlive() || !(e.getEntityBeingMounted() instanceof LivingEntity m) || !m.isAlive() || m.isRemoved()) return;
        if (p.isEyeInFluidType(ForgeMod.WATER_TYPE.get()) && Perks.has(p, SoulStore.get(p), "searide")) e.setCanceled(true);
    }
}
