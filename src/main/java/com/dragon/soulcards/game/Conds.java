package com.dragon.soulcards.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.SpellcasterIllager;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** The conditions of {@link Rule}: is it raining, does the player stand still, is the enemy hurt, ... */
final class Conds {
    private Conds() {}

    /** Zombies of all kinds, also those of other mods, but no bosses. */
    static boolean isZombie(LivingEntity e) {
        if (Skills.isBoss(e)) return false;
        if (e instanceof net.minecraft.world.entity.monster.Zombie) return true;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id != null && e.getMobType() == MobType.UNDEAD && (id.getPath().contains("zombie") || id.getPath().contains("husk") || id.getPath().contains("drowned") || id.getPath().contains("frayed") || id.getPath().contains("zpiglin"));
    }

    /** Everything a rule asks for; t is the enemy in question or null. */
    static boolean all(Rule r, Player p, SoulData d, LivingEntity t) {
        for (Rule.Cond c : r.conds()) if (check(c.name(), r.card(), p, d, t) == c.not() || c.name().startsWith("t.") && t == null) return false;
        return true;
    }

    /** Only what it asks about the player, or only what it asks about the enemy. */
    static boolean some(Rule r, Player p, SoulData d, LivingEntity t, boolean enemy) {
        for (Rule.Cond c : r.conds()) if (c.name().startsWith("t.") == enemy && check(c.name(), r.card(), p, d, t) == c.not()) return false;
        return true;
    }

    /** How much of the rule there is: its level, and half of it if it has to do without something it likes. */
    static double scale(Rule r, Player p, SoulData d, LivingEntity t) {
        double all = r.scale(d.level(r.card()));
        for (Rule.Cond c : r.softs()) if (c.name().startsWith("t.") && t == null || check(c.name(), r.card(), p, d, t) == c.not()) return all * Balance.PART;
        return all;
    }

    private static boolean since(long time, long now, int ticks) {
        return now - time <= ticks;
    }

    static boolean check(String name, Card card, Player p, SoulData d, LivingEntity t) {
        Live v = d.live;
        Level level = p.level();
        long now = level.getGameTime();
        if (name.startsWith("t.")) return t != null && enemy(name.substring(2), p, d, t, now);
        if (name.startsWith("off.")) return offhand(name.substring(4), p.getOffhandItem());
        return switch (name) {
            case "day" -> level.isDay();
            case "night" -> level.dimensionType().hasSkyLight() && !level.isDay();
            case "sky" -> level.canSeeSky(p.blockPosition());
            case "roof" -> !level.canSeeSky(p.blockPosition());
            case "sunlit" -> Skills.inDaylight(p);
            case "under" -> !level.canSeeSky(p.blockPosition()) && p.getY() < level.getSeaLevel() - 5;
            case "dark" -> level.getMaxLocalRawBrightness(p.blockPosition()) < 8;
            case "light" -> level.getMaxLocalRawBrightness(p.blockPosition()) >= 8;
            case "rain" -> level.isRaining() && biome(p).hasPrecipitation();
            case "clear" -> !level.isRaining();
            case "storm" -> level.isThundering();
            case "wet" -> p.isInWaterOrRain();
            case "water" -> p.isInWater() || Resonances.tide(d, now);
            case "dry" -> !p.isInWater();
            case "deep" -> p.isInWater() && level.getFluidState(p.blockPosition().above(5)).is(FluidTags.WATER);
            case "float" -> p.isInWater() && !p.isUnderWater() || v.inWater && level.getFluidState(p.blockPosition().below()).is(FluidTags.WATER);
            case "nearwater" -> look(p, v, now).water || p.isInWater();
            case "wetplace" -> look(p, v, now).water || p.isInWaterOrRain();
            case "lava" -> look(p, v, now).lava || p.isInLava();
            case "lavaout" -> since(v.lavaOut, now, 60);
            case "cold" -> biome(p).getBaseTemperature() < 0.3F;
            case "hot", "arid" -> biome(p).getBaseTemperature() >= 1.5F;
            case "snow" -> under(p).is(BlockTags.SNOW) || level.getBlockState(p.blockPosition()).is(BlockTags.SNOW);
            case "ice" -> under(p).is(BlockTags.ICE) || under(p).is(BlockTags.SNOW) || level.getBlockState(p.blockPosition()).is(BlockTags.SNOW);
            case "nether" -> level.dimension() == Level.NETHER;
            case "sea" -> in(p, BiomeTags.IS_OCEAN) || in(p, BiomeTags.IS_BEACH);
            case "river" -> in(p, BiomeTags.IS_RIVER) || p.isInWater();
            case "swamp" -> level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().getPath().contains("swamp")).orElse(false);
            case "shroomland" -> level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().getPath().contains("mushroom")).orElse(false);
            case "sand" -> under(p).is(BlockTags.SAND);
            case "soil" -> under(p).is(BlockTags.SAND) || under(p).is(BlockTags.DIRT) || under(p).is(Blocks.GRAVEL);
            case "leaves" -> look(p, v, now).leaves;
            case "green" -> look(p, v, now).leaves || under(p).is(Blocks.GRASS_BLOCK) || look(p, v, now).green;
            case "flower" -> look(p, v, now).flowers || holds(p, ItemTags.FLOWERS);
            case "holdflower" -> holds(p, ItemTags.FLOWERS);
            case "holdfood" -> p.getMainHandItem().isEdible() || p.getOffhandItem().isEdible();
            case "village" -> look(p, v, now).village;
            case "cat" -> look(p, v, now).cat;
            case "open" -> level.noCollision(p, p.getBoundingBox().inflate(1.5, 0, 1.5).move(0, 0.6, 0));
            case "ally" -> meet(p, d, now).allies > 0;
            case "creature" -> meet(p, d, now).creature;
            case "crowd" -> meet(p, d, now).crowd >= 3;
            case "foenear" -> meet(p, d, now).foe;
            case "nearundead" -> meet(p, d, now).undead;
            case "stuckfoe" -> meet(p, d, now).stuckFoe;
            case "weakfoe" -> meet(p, d, now).weakFoe;
            case "sneakup" -> meet(p, d, now).sneakUp;
            case "low" -> p.getHealth() <= p.getMaxHealth() * 0.3F;
            case "half" -> p.getHealth() <= p.getMaxHealth() * 0.5F;
            case "hurt" -> p.getHealth() < p.getMaxHealth();
            case "full" -> p.getHealth() >= p.getMaxHealth();
            case "still", "ambush" -> v.still >= 60;
            case "still5" -> v.still >= 100;
            case "stand" -> v.still >= 5;
            case "sneak" -> p.isShiftKeyDown();
            case "longsneak" -> v.sneak >= 20;
            case "run" -> p.isSprinting();
            case "walk" -> !p.isSprinting() && v.still < 2;
            case "starting" -> v.run > 0 && v.run <= 20;
            case "ranfar" -> v.ran >= 8;
            case "back" -> along(p, v) < -0.04;
            case "air" -> !p.onGround() && !p.isInWater();
            case "ground" -> p.onGround();
            case "fire" -> p.isOnFire();
            case "ride" -> p.getVehicle() instanceof LivingEntity;
            case "calm" -> !since(Math.max(v.hurt, v.attacked), now, 100);
            case "calm30" -> !since(v.hurt, now, 600);
            case "longfight" -> since(Math.max(v.hurt, v.attacked), now, 100) && !since(Math.max(v.killed, v.fightStart), now, 400);
            case "longdry" -> !since(v.wet, now, 2400);
            case "quiet" -> since(v.unaware, now, 40);
            case "pure" -> !v.on("sin", now);
            case "rise" -> since(v.stoodUp, now, 30);
            case "bitten" -> now < d.biteUntil;
            case "swap" -> since(v.swapped, now, 60);
            case "surfed" -> since(v.surfed, now, 60);
            case "dashed" -> since(v.dashed, now, 60);
            case "spared" -> since(v.spared, now, 160);
            case "shieldlost" -> since(v.shieldLost, now, 200);
            case "swords" -> d.swords > 0;
            case "wearing" -> v.worn > 0 && v.on(card.id + "/worn", now);
            case "beat" -> v.beats == 3 && inRhythm(v, now);
            case "loaded" -> v.loaded > 0;
            case "drawn" -> v.drawn;
            case "blinded" -> p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS);
            case "ghosting" -> v.on("ghost", now);
            case "ready", "true" -> v.on(card.id + "/" + name, now);
            case "after" -> v.on(card.id + "/after", now) && !v.on(card.id + "/after", now + 200);
            case "spent" -> d.cooldown(card.id, now) > 0;
            case "sword" -> p.getMainHandItem().getItem() instanceof SwordItem || p.getMainHandItem().is(ItemTags.SWORDS);
            case "axe" -> p.getMainHandItem().getItem() instanceof AxeItem || p.getMainHandItem().is(ItemTags.AXES);
            case "xbow" -> p.getMainHandItem().getItem() instanceof CrossbowItem || p.getOffhandItem().getItem() instanceof CrossbowItem;
            case "trident" -> p.getMainHandItem().getItem() instanceof TridentItem;
            case "fist" -> p.getMainHandItem().isEmpty();
            case "gold" -> isGold(p.getMainHandItem());
            case "goldarmor" -> armor(p, false, true);
            case "armored" -> armor(p, true, false);
            case "heavy" -> p.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem a && a.getDefense() >= 6;
            case "pumpkin" -> p.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN);
            case "eye" -> p.getInventory().hasAnyMatching(s -> s.is(Items.ENDER_EYE));
            case "lv10" -> p.experienceLevel >= 10;
            case "lv15" -> p.experienceLevel >= 15;
            case "home" -> home(p);
            case "mimicking" -> v.on("mimic", now);
            default -> Vanilla.check(name, card, p, d, now);
        };
    }

    private static boolean enemy(String name, Player p, SoulData d, LivingEntity t, long now) {
        Live v = d.live;
        double facing = facing(t, p);
        return switch (name) {
            case "undead" -> t.getMobType() == MobType.UNDEAD;
            case "bug" -> t.getMobType() == MobType.ARTHROPOD;
            case "full" -> t.getHealth() >= t.getMaxHealth();
            case "half" -> t.getHealth() <= t.getMaxHealth() * 0.5F;
            case "slowed" -> t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || Passives.isStunned(t);
            case "poisoned" -> t.hasEffect(MobEffects.POISON);
            case "frozen" -> t.getTicksFrozen() > 0;
            case "strong" -> t.getMaxHealth() > p.getMaxHealth();
            case "weak" -> t.getMaxHealth() < p.getMaxHealth();
            case "near" -> t.distanceTo(p) < 5;
            case "close" -> t.distanceTo(p) < 2;
            case "away", "behind" -> facing < 0;
            case "facing" -> facing > 0.3;
            case "fleeing" -> moving(t, p) < -0.03;
            case "coming" -> moving(t, p) > 0.03;
            case "unaware" -> t instanceof Mob m && m.getTarget() != p && (v.streakId != t.getId() || v.streak <= 1);
            case "first" -> v.streakId == t.getId() && v.streak == 1;
            case "same" -> v.streakId == t.getId() && v.streak >= 2;
            case "circled" -> v.circledId == t.getId();
            case "wall" -> wallBehind(t, p);
            case "prey" -> v.preyId == t.getId();
            case "friend" -> p instanceof ServerPlayer s && Skills.friendHit(t, s);
            case "caster" -> caster(t);
            case "avenged" -> v.avenge.contains(t.getId());
            case "hitfirst" -> v.hitFirst.contains(t.getId());
            case "floating" -> !t.onGround() && !t.isInWater();
            default -> throw new IllegalArgumentException("no condition t." + name);
        };
    }

    private static boolean caster(LivingEntity t) {
        if (t instanceof SpellcasterIllager || t instanceof Witch || t instanceof Vex || t instanceof Blaze) return true;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(t.getType());
        if (id == null) return false;
        for (String s : List.of("mancer", "caster", "loger", "caller", "sorcer", "evoker", "envioker", "warlock", "witch", "crone", "heretic", "lich", "minister", "vizier", "preacher", "mystic", "apostle", "wraith"))
            if (id.getPath().contains(s)) return true;
        return false;
    }

    // ---- small things

    /** About a second since the last hit, and about as long as the pause before that. */
    static boolean inRhythm(Live v, long now) {
        long pause = now - v.beatAt;
        return pause >= 14 && pause <= 27 && (v.beats < 2 || Math.abs(pause - v.pause) <= 5);
    }

    /** Something solid right behind the enemy, seen from the player. */
    private static boolean wallBehind(LivingEntity t, Player p) {
        Vec3 way = t.position().subtract(p.position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.0001) return false;
        way = way.normalize();
        // chest height: a step on the ground is no wall
        var box = t.getBoundingBox().contract(0.1, 0, 0.1);
        box = new net.minecraft.world.phys.AABB(box.minX, box.minY + box.getYsize() * 0.6, box.minZ, box.maxX, box.maxY, box.maxZ);
        for (double far = 0.3; far <= 1.3; far += 0.25) if (t.level().getBlockCollisions(t, box.move(way.scale(far))).iterator().hasNext()) return true;
        return false;
    }

    private static BlockState under(Player p) {
        return p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()));
    }

    private static Biome biome(Player p) {
        return p.level().getBiome(p.blockPosition()).value();
    }

    private static boolean in(Player p, net.minecraft.tags.TagKey<Biome> tag) {
        return p.level().getBiome(p.blockPosition()).is(tag);
    }

    private static boolean holds(Player p, net.minecraft.tags.TagKey<Item> tag) {
        return p.getMainHandItem().is(tag) || p.getOffhandItem().is(tag);
    }

    static boolean isGold(ItemStack s) {
        return s.getItem() instanceof TieredItem i && i.getTier() == Tiers.GOLD;
    }

    /** All four pieces worn, or any golden one. */
    private static boolean armor(Player p, boolean all, boolean gold) {
        int n = 0;
        for (ItemStack s : p.getArmorSlots()) if (s.getItem() instanceof ArmorItem a && (!gold || a.getMaterial() == ArmorMaterials.GOLD)) n++;
        return all ? n == 4 : n > 0;
    }

    private static boolean offhand(String name, ItemStack s) {
        return switch (name) {
            case "goldapple" -> s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE);
            case "blaze" -> s.is(Items.BLAZE_ROD) || s.is(Items.BLAZE_POWDER);
            case "sugar" -> s.is(Items.SUGAR);
            case "rabbit" -> s.is(Items.RABBIT_FOOT);
            case "magma" -> s.is(Items.MAGMA_CREAM);
            case "glow" -> s.is(Items.GLOWSTONE_DUST) || s.is(Items.GLOWSTONE) || s.is(Items.GLOW_BERRIES);
            case "iron" -> s.is(Items.IRON_INGOT);
            case "else" -> java.util.stream.Stream.of("goldapple", "blaze", "sugar", "rabbit", "magma", "glow", "iron").noneMatch(n -> offhand(n, s));
            default -> throw new IllegalArgumentException("no condition off." + name);
        };
    }

    /** 1 = a looks straight at b, -1 = away from it (only the direction on the ground counts). */
    static double facing(LivingEntity a, LivingEntity b) {
        Vec3 look = Vec3.directionFromRotation(0, a instanceof Player ? a.getYRot() : a.getYHeadRot()), to = b.position().subtract(a.position()).multiply(1, 0, 1);
        return to.lengthSqr() < 0.0001 ? 1 : look.dot(to.normalize());
    }

    /** How fast t comes closer to p. */
    private static double moving(LivingEntity t, Player p) {
        Vec3 to = p.position().subtract(t.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.0001) return 0;
        Vec3 step = new Vec3(t.getX() - t.xo, 0, t.getZ() - t.zo);
        return step.dot(to.normalize());
    }

    /** How fast the player goes forward, less than 0 = backwards. */
    static double along(Player p, Live v) {
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        return look.x * v.dx + look.z * v.dz;
    }

    private static boolean home(Player p) {
        if (!(p instanceof ServerPlayer s) || s.getRespawnPosition() == null || s.getRespawnDimension() != p.level().dimension()) return false;
        Vec3 to = Vec3.atCenterOf(s.getRespawnPosition()).subtract(p.position()).multiply(1, 0, 1);
        return to.length() > 16 && Vec3.directionFromRotation(0, p.getYRot()).dot(to.normalize()) > 0.7;
    }

    // ---- what is around

    private static Live look(Player p, Live v, long now) {
        if (now - v.looked < 20 && now >= v.looked) return v;
        v.looked = now;
        v.leaves = v.flowers = v.water = v.lava = v.village = v.cat = v.green = false;
        BlockPos at = p.blockPosition();
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 4, 4))) {
            BlockState s = p.level().getBlockState(b);
            if (s.isAir()) continue;
            if (s.is(BlockTags.LEAVES) || s.is(Blocks.VINE)) v.leaves = true;
            if (s.is(BlockTags.FLOWERS)) v.flowers = true;
            if (s.is(Blocks.GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.MOSS_BLOCK)) v.green = true;
            if (s.getFluidState().is(FluidTags.WATER)) v.water = true;
            if (s.getFluidState().is(FluidTags.LAVA)) v.lava = true;
            if (s.hasBlockEntity() && p.level().getBlockEntity(b) instanceof ChestBlockEntity) v.village = true;
        }
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(10))) {
            if (e instanceof AbstractVillager) v.village = true;
            if (e instanceof Cat || e instanceof Ocelot) v.cat = true;
        }
        return v;
    }

    static boolean isAlly(Player p, LivingEntity e) {
        return e != p && e.isAlive() && (e instanceof Player o && !o.isSpectator() || e instanceof OwnableEntity w && p.getUUID().equals(w.getOwnerUUID()));
    }

    static Live meet(Player p, SoulData d, long now) {
        Live v = d.live;
        if (!(p instanceof ServerPlayer s) || now - v.met < 5 && now >= v.met) return v;
        v.met = now;
        v.allies = v.crowd = v.foes = 0;
        v.sneakUpFar = 99;
        v.creature = v.foe = v.undead = v.stuckFoe = v.weakFoe = v.sneakUp = false;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16), e -> e != p && e.isAlive())) {
            double far = e.distanceTo(p);
            if (far < 10 && isAlly(p, e)) v.allies++;
            if (far < 8 && e instanceof Mob) v.creature = true;
            if (!Skills.isFoe(s, e)) continue;
            v.foe = true;
            if (far < 6) v.crowd++;
            if (far < 10) v.foes++;
            if (far < 5 && e.getMobType() == MobType.UNDEAD) v.undead = true;
            // the ones the player heads for
            if (facing(p, e) < 0.8) continue;
            if (e.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) v.stuckFoe = true;
            if (e.getHealth() <= e.getMaxHealth() * 0.5F) v.weakFoe = true;
            if (facing(e, p) < 0) {
                v.sneakUp = true;
                v.sneakUpFar = Math.min(v.sneakUpFar, far);
            }
        }
        return v;
    }
}
