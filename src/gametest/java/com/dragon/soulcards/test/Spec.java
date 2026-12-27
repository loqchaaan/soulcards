package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * A place high up in the air where one card after the other is really used and measured. The expected numbers come from
 * the list of mobs (effect and weakness), not from tools/rules.txt.
 */
abstract class Spec {
    final GameTestHelper h;
    final ServerLevel level;
    final ServerPlayer p;
    final BlockPos zero;
    final boolean roof;
    /** The enemy three blocks in front of the player. */
    LivingEntity t;
    private String now = "";
    private final StringBuilder wrong = new StringBuilder();
    private int failures, checks;

    private record Stage(String id, int pause, Runnable what, boolean first) {}
    private final List<Stage> stages = new ArrayList<>();
    final List<String> covered = new ArrayList<>();
    private int at, wait;

    Spec(GameTestHelper h, ServerPlayer p, int place, boolean roof) {
        this.h = h;
        this.p = p;
        this.roof = roof;
        level = h.getLevel();
        // far from each other and from the tests on the ground; the newest high above whatever sea is there
        zero = new BlockPos(1000 + place * 96, place > 5 ? 160 : 60, 1000);
        for (int x = -2; x < 4; x++) for (int z = -2; z < 3; z++) level.setChunkForced((zero.getX() >> 4) + x, (zero.getZ() >> 4) + z, true);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = d.animalStarter = d.fishStarter = true;
        // whatever an earlier run has left here, a good bit around it as well
        for (BlockPos b : BlockPos.betweenClosed(zero.offset(-16, -24, -16), zero.offset(34, 12, 16))) if (!level.getBlockState(b).isAir()) level.setBlock(b, Blocks.AIR.defaultBlockState(), 2 | 16);
        floor();
        cases();
    }

    abstract void cases();

    // ---- the list of cases

    final class Case {
        private final String id;

        Case(String id) {
            this.id = id;
        }

        /** Goes on after so many ticks. */
        Case then(int ticks, Runnable what) {
            stages.add(new Stage(id, ticks, what, false));
            return this;
        }
    }

    Case c(String id, Runnable what) {
        if (Card.byId(id) == null) throw new IllegalArgumentException("no card " + id);
        covered.add(id);
        stages.add(new Stage(id, 0, what, true));
        return new Case(id);
    }

    /** More of the last case: the same thing several times, some ticks apart, then the verdict. */
    Case c2(String id, int times, int pause, Runnable what, Runnable then) {
        for (int i = 0; i < times; i++) stages.add(new Stage(id, pause, what, false));
        stages.add(new Stage(id, pause, then, false));
        return new Case(id);
    }

    Case c2(String id, int times, Runnable what, Runnable then) {
        return c2(id, times, 5, what, then);
    }

    /** The next stages expect the player to fall. */
    boolean mayDie;

    /** Runs what is due. Returns true when all is done. */
    boolean tick() {
        if (p.isRemoved() || !p.isAlive() && !mayDie) {
            bad("the player died (" + p.getLastDamageSource() + ") at " + p.position().subtract(Vec3.atLowerCornerOf(zero)) + ", water " + find(Blocks.WATER) + ", air " + p.getAirSupply() + ", ticks " + p.tickCount + ", block " + level.getBlockState(p.blockPosition().above()) + " loaded " + level.isLoaded(p.blockPosition()));
            return true;
        }
        // on its own the server lets a player without a client drift: cards may teleport, knockback may not move
        Vec3 before = p.position();
        if (p.isAlive()) p.doTick();
        if (p.position().distanceTo(before) < 1.5) {
            p.setPos(before);
            // just enough weight to notice the ground
            if (p.getDeltaMovement().y < 0) p.setDeltaMovement(p.getDeltaMovement().x, -0.1, p.getDeltaMovement().z);
        }
        if (wait-- > 0) return false;
        if (at >= stages.size()) return true;
        Stage s = stages.get(at++);
        now = s.id;
        try {
            if (s.first) prepare(s.id);
            s.what.run();
        } catch (RuntimeException e) {
            bad("threw " + e);
            e.printStackTrace();
        }
        wait = at < stages.size() ? stages.get(at).pause : 0;
        return false;
    }

    String result() {
        return failures == 0 ? "" : failures + " of " + checks + " checks: " + wrong;
    }

    int checks() {
        return checks;
    }

    // ---- a fresh start for every card

    private void floor() {
        for (int x = -6; x <= 24; x++) for (int z = -7; z <= 7; z++) for (int y = -14; y <= 9; y++) {
            BlockPos b = zero.offset(x, y, z);
            Block want = y == -1 ? Blocks.STONE : y == 9 && roof ? Blocks.STONE : Blocks.AIR;
            if (!level.getBlockState(b).is(want)) level.setBlock(b, want.defaultBlockState(), 2 | 16);
        }
    }

    Vec3 at(double x, double y, double z) {
        return Vec3.atLowerCornerOf(zero).add(x + 0.5, y, z + 0.5);
    }

    private boolean dirty;
    /** Not known at first: the world may have any here. */
    private String biome = "";

    private void prepare(String id) {
        DID.removeIf(s -> s.startsWith(id + " "));
        if (dirty) floor();
        dirty = false;
        if (!biome.equals("plains")) biome("plains");
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(zero).inflate(40), e -> !(e instanceof ServerPlayer))) e.discard();
        if (!p.isAlive()) p.setHealth(20);
        p.stopRiding();
        p.removeAllEffects();
        p.clearFire();
        p.getInventory().clearContent();
        p.setAirSupply(p.getMaxAirSupply());
        p.setTicksFrozen(0);
        p.setAbsorptionAmount(0);
        p.experienceLevel = 0;
        p.setSprinting(false);
        p.setShiftKeyDown(false);
        p.setDeltaMovement(Vec3.ZERO);
        go(0, 0, 0);
        look(0, 0);
        p.setOnGround(true);
        p.fallDistance = 0;
        p.baseTick();
        SoulData d = SoulStore.get(p);
        for (int i = 0; i < SoulData.SLOTS; i++) d.equip(i, null);
        Probe.reset(p);
        Skills.tick(p);
        t = foe(EntityType.VINDICATOR, 3, 0);
        wear(id);
    }

    void wear(String id) {
        Card c = Card.byId(id);
        if (!SoulStore.get(p).owns(c)) Souls.grant(p, c, false);
        Souls.equip(p, 0, c);
        Probe.reset(p);
        p.setHealth(20);
        p.getFoodData().setFoodLevel(10);
        tick(1);
        p.setHealth(p.getMaxHealth());
    }

    /** Some ticks at once, for everything that doesn't depend on the clock. */
    void tick(int n) {
        for (int i = 0; i < n; i++) {
            Probe.lookAgain(p);
            Skills.tick(p);
        }
    }

    // ---- doing things

    void go(double x, double y, double z) {
        Vec3 v = at(x, y, z);
        p.setPos(v.x, v.y, v.z);
    }

    /** yaw 0 = towards the enemy. */
    void look(float yaw, float pitch) {
        p.setYRot(yaw - 90);
        p.setYHeadRot(yaw - 90);
        p.setXRot(pitch);
    }

    /** Moves in steps like a walking player, forward is 0.2 a tick. */
    void walk(double step, int ticks) {
        for (int i = 0; i < ticks; i++) {
            p.setPos(p.getX() + step, p.getY(), p.getZ());
            tick(1);
        }
    }

    <T extends Mob> T foe(EntityType<T> type, double x, double z) {
        T m = type.create(level);
        Vec3 v = at(x, 0, z);
        m.moveTo(v.x, v.y, v.z, 90, 0);
        m.setYHeadRot(90);
        m.goalSelector.removeAllGoals(g -> true);
        m.targetSelector.removeAllGoals(g -> true);
        for (EquipmentSlot s : EquipmentSlot.values()) m.setItemSlot(s, ItemStack.EMPTY);
        if (m instanceof net.minecraft.world.entity.monster.Zombie q) q.setBaby(false);
        m.setSilent(true);
        m.setPersistenceRequired();
        m.setTarget(p);
        level.addFreshEntity(m);
        return m;
    }

    LivingEntity instead(EntityType<? extends Mob> type) {
        t.discard();
        t = foe(type, 3, 0);
        return t;
    }

    Wolf friend(double x, double z) {
        Wolf w = foe(EntityType.WOLF, x, z);
        w.setTarget(null);
        w.tame(p);
        w.setHealth(20);
        return w;
    }

    void turn(LivingEntity e, float yaw) {
        e.setYRot(yaw + 90);
        e.setYHeadRot(yaw + 90);
    }

    /** Damage a melee hit of the player does. */
    float hit(LivingEntity e, float amount) {
        e.setHealth(e.getMaxHealth());
        return more(e, amount);
    }

    /** The same without healing the enemy before. */
    float more(LivingEntity e, float amount) {
        if (e.isRemoved()) yes(false, "the enemy is gone: " + e.getRemovalReason() + ", last hurt by " + e.getLastDamageSource() + ", " + e.getCombatTracker().getDeathMessage().getString() + ", " + e.tickCount + " ticks old, at " + e.position().subtract(p.position()));
        e.invulnerableTime = 0;
        float before = e.getHealth();
        e.hurt(p.damageSources().playerAttack(p), amount);
        return before - e.getHealth();
    }

    float hit(float amount) {
        return hit(t, amount);
    }

    /** An arrow of the player arrives; crit = the bow was drawn all the way. */
    float arrow(LivingEntity e, float amount, boolean crit) {
        e.setHealth(e.getMaxHealth());
        e.invulnerableTime = 0;
        Arrow a = new Arrow(level, p);
        a.setCritArrow(crit);
        e.hurt(p.damageSources().arrow(a, p), amount);
        return e.getMaxHealth() - e.getHealth();
    }

    /** Damage the player takes, starting with full health. */
    float took(DamageSource s, float amount) {
        p.setHealth(p.getMaxHealth());
        return lost(s, amount);
    }

    float lost(DamageSource s, float amount) {
        p.invulnerableTime = 0;
        float before = p.getHealth();
        p.hurt(s, amount);
        return before - p.getHealth();
    }

    DamageSource by(LivingEntity e) {
        return p.damageSources().mobAttack(e);
    }

    DamageSource shotBy(LivingEntity e) {
        return p.damageSources().arrow(new Arrow(level, e), e);
    }

    /** Someone else dies by the player's hand. */
    void kill() {
        kill(EntityType.HUSK);
    }

    void kill(EntityType<? extends Mob> type) {
        Mob z = foe(type, 5, 3);
        z.hurt(p.damageSources().playerAttack(p), 1000);
        z.discard();
    }

    void use() {
        Skills.use(p, SoulStore.get(p).slots[0]);
    }

    void swing() {
        try {
            var f = LivingEntity.class.getDeclaredField("attackStrengthTicker");
            f.setAccessible(true);
            f.setInt(p, 100);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        com.dragon.soulcards.game.PerkEvents.swing(p);
    }

    void eat(Item i) {
        ForgeEventFactory.onItemUseFinish(p, new ItemStack(i), 0, ItemStack.EMPTY);
    }

    void hold(Item i) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
        tick(1);
    }

    void block(double x, double y, double z, Block b) {
        dirty = true;
        level.setBlockAndUpdate(zero.offset((int) x, (int) y, (int) z), b.defaultBlockState());
    }

    void fill(Block b, int y) {
        dirty = true;
        for (int x = -4; x <= 5; x++) for (int z = -3; z <= 3; z++) level.setBlock(zero.offset(x, y, z), b.defaultBlockState(), 2 | 16);
    }

    /** Knee-deep water with walls, the player and the enemy in it. */
    void water() {
        dirty = true;
        for (int x = -5; x <= 6; x++) for (int z = -4; z <= 4; z++) {
            boolean edge = x == -5 || x == 6 || z == -4 || z == 4;
            for (int y = 0; y < 3; y++) level.setBlock(zero.offset(x, y, z), (edge ? Blocks.GLASS : y < 2 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2 | 16);
        }
        p.baseTick();
        t.baseTick();
        tick(1);
    }

    void biome(String id) {
        biome = id;
        BlockPos a = zero.offset(-8, -4, -8), b = zero.offset(26, 12, 10);
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput().withLevel(level),
                "fillbiome %d %d %d %d %d %d minecraft:%s".formatted(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), id));
        tick(1);
    }

    void day() {
        level.setDayTime(6000);
        level.updateSkyBrightness();
        tick(1);
    }

    void night() {
        level.setDayTime(18000);
        level.updateSkyBrightness();
        tick(1);
    }

    void weather(boolean rain, boolean storm) {
        level.setWeatherParameters(0, rain ? 60000 : 0, rain, storm);
        level.setRainLevel(rain ? 1 : 0);
        level.setThunderLevel(storm ? 1 : 0);
        level.updateSkyBrightness();
        tick(1);
    }

    int items(Item i) {
        int n = p.getInventory().countItem(i);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(zero).inflate(20))) if (e.getItem().is(i)) n += e.getItem().getCount();
        return n;
    }

    int allItems() {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) n += p.getInventory().getItem(i).getCount();
        // (the cards of the fallen don't count)
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(zero).inflate(20))) if (!(e.getItem().getItem() instanceof com.dragon.soulcards.game.SoulCardItem)) n += e.getItem().getCount();
        return n;
    }

    // ---- what is measured, 1 = as without cards

    double speed() { return p.getAttributeValue(Attributes.MOVEMENT_SPEED) / 0.1; }
    double swim() { return p.getAttributeValue(ForgeMod.SWIM_SPEED.get()); }
    double attackSpeed() { return p.getAttributeValue(Attributes.ATTACK_SPEED) / 4; }
    double armor() { return p.getAttributeValue(Attributes.ARMOR); }
    double reach() { return p.getAttributeValue(ForgeMod.ENTITY_REACH.get()) - 3; }
    double luck() { return p.getAttributeValue(Attributes.LUCK); }
    double health() { return p.getMaxHealth(); }
    float missing(LivingEntity e) { return e.getMaxHealth() - e.getHealth(); }
    double push(LivingEntity e) { return e.getDeltaMovement().horizontalDistance(); }

    /** How much the food bar is used compared to normal. */
    double hunger() {
        p.getFoodData().setExhaustion(0);
        tick(1);
        p.getFoodData().setExhaustion(1);
        tick(1);
        return p.getFoodData().getExhaustionLevel();
    }

    /** How visible the player is for mobs, 1 = normal. */
    double seen() {
        return ForgeEventFactoryVisibility.of(p, t);
    }

    static final class ForgeEventFactoryVisibility {
        static double of(ServerPlayer p, LivingEntity by) {
            var e = new net.minecraftforge.event.entity.living.LivingEvent.LivingVisibilityEvent(p, by, 1);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
            return e.getVisibilityModifier();
        }
    }

    /** What armour the card adds or takes away, with some armour on so that there is something to take. */
    double armorChange() {
        p.getAttribute(Attributes.ARMOR).setBaseValue(12);
        tick(1);
        double out = armor() - 12;
        p.getAttribute(Attributes.ARMOR).setBaseValue(0);
        return out;
    }

    /** Seconds the effect still lasts, 0 = doesn't have it. */
    double left(LivingEntity e, MobEffect what) {
        MobEffectInstance i = e.getEffect(what);
        return i == null ? 0 : i.getDuration() / 20.0;
    }

    /** What eating it gives on top of (or takes from) the food itself. */
    int extraFood(Item i) {
        p.getFoodData().setFoodLevel(10);
        eat(i);
        return p.getFoodData().getFoodLevel() - 10;
    }

    /** How fast a block is dug, 1 = normal. */
    double dig(Block b) {
        return ForgeEventFactory.getBreakSpeed(p, b.defaultBlockState(), 1, zero);
    }

    /** An undead slayer's sword hits this much harder. */
    void smite(double times) {
        enchanted(net.minecraft.world.item.enchantment.Enchantments.SMITE, times);
    }

    void enchanted(net.minecraft.world.item.enchantment.Enchantment what, double times) {
        eq(4, took(by(t), 4), "a bare hand");
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        s.enchant(what, 3);
        t.setItemInHand(InteractionHand.MAIN_HAND, s);
        eq(4 * times, took(by(t), 4), "a blade with " + what.getDescriptionId());
        t.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** A real attack of the player, as from a click. */
    float attack() {
        t.setHealth(t.getMaxHealth());
        t.invulnerableTime = 0;
        p.attack(t);
        return missing(t);
    }

    /** For a moment in the nether. */
    void nether(Runnable what) {
        ServerLevel n = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (n == null) {
            bad("there is no nether here");
            return;
        }
        Vec3 back = p.position();
        p.setServerLevel(n);
        Probe.lookAgain(p);
        try {
            what.run();
        } finally {
            p.setServerLevel(level);
            p.setPos(back);
            Probe.lookAgain(p);
        }
    }

    /** As if dying, without really doing it. Returns true if the player gets up again. */
    boolean die() {
        return die(p.damageSources().generic());
    }

    boolean die(DamageSource s) {
        p.setHealth(0);
        var e = new net.minecraftforge.event.entity.living.LivingDeathEvent(p, s);
        boolean saved = net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
        if (!saved) p.setHealth(20);
        return saved;
    }

    /** Comes down from above, a few blocks at a time. */
    void falling(double from, int steps) {
        p.setOnGround(false);
        go(0, from, 0);
        tick(1);
        for (int i = 0; i < steps; i++) {
            p.setPos(p.getX(), p.getY() - 0.4, p.getZ());
            tick(1);
        }
    }

    void land(float height) {
        p.causeFallDamage(height, 1, p.damageSources().fall());
    }

    /** Dries up and tidies everything around the player. */
    void dry() {
        floor();
        p.baseTick();
        t.baseTick();
        tick(1);
    }

    void puddle(Block b) {
        block(0, 0, 0, b);
        p.baseTick();
        tick(1);
    }

    /** Takes the water away without a tick in between: the player has just left it. */
    void floorless() {
        floor();
    }

    /** Where the nearest of these blocks is, for messages. */
    String find(Block what) {
        for (BlockPos b : BlockPos.withinManhattan(p.blockPosition(), 6, 6, 6)) if (level.getBlockState(b).is(what)) return b.subtract(zero).toShortString();
        return "nowhere" + (p.isInWater() ? ", but the player is in water" : "");
    }

    double dist() {
        return p.distanceTo(t);
    }

    ItemEntity drop(Item i, double x, double z) {
        Vec3 v = at(x, 0.1, z);
        ItemEntity e = new ItemEntity(level, v.x, v.y, v.z, new ItemStack(i), 0, 0, 0);
        level.addFreshEntity(e);
        return e;
    }

    /** The mob stands still like a stone. */
    boolean stone(LivingEntity e) {
        return Probe.stunned(e);
    }

    /** Something this card reacts to has happened since the card was put on (for what only makes a sound or a light). */
    boolean did(String trigger) {
        return DID.contains(now + " " + trigger);
    }

    static final java.util.Set<String> DID = new java.util.HashSet<>();

    LivingEntity a, b;
    double n, m;
    Vec3 v;

    // ---- judging

    void bad(String what) {
        failures++;
        if (wrong.length() < 12000) wrong.append("\n  ").append(now).append(": ").append(what);
    }

    void yes(boolean ok, String what) {
        checks++;
        if (!ok) bad(what);
    }

    void no(boolean not, String what) {
        yes(!not, what);
    }

    void eq(double want, double got, String what) {
        yes(Math.abs(want - got) <= Math.max(0.011, Math.abs(want) * 0.01), what + ": wanted " + want + ", got " + Math.round(got * 1000) / 1000.0);
    }

    void between(double from, double to, double got, String what) {
        yes(got >= from && got <= to, what + ": wanted " + from + " to " + to + ", got " + Math.round(got * 1000) / 1000.0);
    }

    /** Has the effect, for about this long. */
    void has(LivingEntity e, MobEffect what, double seconds, String who) {
        MobEffectInstance i = e.getEffect(what);
        yes(i != null && Math.abs(i.getDuration() - seconds * 20) <= Math.max(6, seconds * 2), who + ": " + what.getDescriptionId() + " for " + seconds + " s, got " + i);
    }

    void hasnt(LivingEntity e, MobEffect what, String who) {
        no(e.hasEffect(what), who + " has " + what.getDescriptionId());
    }
}
