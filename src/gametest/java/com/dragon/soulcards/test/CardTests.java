package com.dragon.soulcards.test;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Perks;
import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.Rule;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.dragon.soulcards.test.SoulTests.*;

/** The 386 cards from tools/rules.txt. */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class CardTests {
    private static Card card(String id) {
        Card c = Card.byId(id);
        if (c == null) throw new IllegalArgumentException("no card " + id);
        return c;
    }

    /** A closed room, so that nothing gets into the tests next door. */
    private static void room(GameTestHelper h) {
        for (int a = 0; a < 9; a++) for (int y = 1; y < 8; y++) for (int[] w : new int[][]{{0, a}, {8, a}, {a, 0}, {a, 8}}) h.setBlock(w[0], y, w[1], Blocks.STONE);
        for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) {
            h.setBlock(a, 1, b, Blocks.STONE);
            h.setBlock(a, 7, b, Blocks.STONE);
        }
    }

    private static Vindicator foe(GameTestHelper h, double x, double z) {
        Vindicator m = h.spawn(EntityType.VINDICATOR, new Vec3(x, 2, z));
        m.goalSelector.removeAllGoals(g -> true);
        m.targetSelector.removeAllGoals(g -> true);
        m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        m.setSilent(true);
        return m;
    }

    private static void wear(ServerPlayer p, String... ids) {
        for (int i = 0; i < SoulData.SLOTS; i++) Souls.equip(p, i, null);
        for (int i = 0; i < ids.length; i++) {
            Card c = card(ids[i]);
            if (!SoulStore.get(p).owns(c)) Souls.grant(p, c, false);
            Souls.equip(p, i, c);
        }
        Probe.forgetWaiting(p);
        Skills.tick(p);
    }

    private static float hit(ServerPlayer p, LivingEntity t, float amount) {
        fresh(t, t.getMaxHealth());
        t.hurt(p.level().damageSources().playerAttack(p), amount);
        return t.getMaxHealth() - t.getHealth();
    }

    @GameTest(template = "empty")
    public static void theList(GameTestHelper h) {
        check(h, Card.values().length == 410, Card.values().length + " cards");
        int rules = 0;
        for (Card c : Card.values()) {
            check(h, c.byHand() == c.rules.isEmpty(), c.id + " has no rules");
            rules += c.rules.size();
            ItemStack s = SoulCards.stack(c);
            check(h, SoulCardItem.of(s) == c && SoulCardItem.of(ItemStack.of(s.save(new net.minecraft.nbt.CompoundTag()))) == c, c.id + ": wrong item");
            check(h, Card.byIndex(c.ordinal()) == c && Card.byId(c.id) == c, c.id + ": not found again");
        }
        check(h, rules > 700, rules + " rules");
        h.succeed();
    }

    /** Everything every card can do, with an enemy and without, at level 1 and 3; then the world runs on for a while. */
    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void everythingRuns(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = d.animalStarter = d.fishStarter = true;
        Vec3 home = h.absoluteVec(new Vec3(3, 2, 4.5));
        List<Card> list = new ArrayList<>();
        for (Card c : Card.values()) if (!c.byHand()) list.add(c);
        int per = 8;
        for (int round = 0; round < 2; round++) for (int i = 0; i < list.size(); i += per) {
            int from = i, lv = round;
            h.runAfterDelay(VULNERABLE + round * (list.size() / per + 1) + i / per, () -> {
                for (int j = from; j < Math.min(from + per, list.size()); j++) everything(h, p, d, list.get(j), home, lv == 1);
            });
        }
        h.runAfterDelay(VULNERABLE + 2 * (list.size() / per + 1) + 150, () -> {
            clear(h, Mob.class);
            clear(h, ItemEntity.class);
            h.getLevel().setWeatherParameters(6000, 0, false, false);
            done(h, p);
        });
    }

    private static void everything(GameTestHelper h, ServerPlayer p, SoulData d, Card c, Vec3 home, boolean high) {
        String what = c.id;
        try {
            if (!d.owns(c)) Souls.grant(p, c, false);
            if (high) max(p, c, false);
            Souls.equip(p, 0, c);
            p.setPos(home);
            p.setDeltaMovement(Vec3.ZERO);
            p.removeAllEffects();
            p.setAbsorptionAmount(0);
            fresh(p, 20);
            Vindicator t = foe(h, 5.5, 4.5);
            t.setTarget(p);
            for (Rule r : c.rules) {
                what = c.id + " rule " + r.index() + " " + r.trigger() + (high ? " at level 3" : "");
                p.setPos(home);
                fresh(p, 12);
                p.getFoodData().setFoodLevel(15);
                Probe.force(r, p, t);
                p.setPos(home);
                Probe.force(r, p, null);
                p.setPos(home);
            }
            what = c.id + " in use";
            Skills.use(p, c);
            p.setPos(home);
            for (int i = 0; i < 3; i++) Skills.tick(p);
            fresh(t, 24);
            t.hurt(p.damageSources().playerAttack(p), 2);
            fresh(p, 12);
            p.hurt(p.damageSources().mobAttack(t), 2);
            check(h, p.isAlive() && p.getHealth() <= p.getMaxHealth() && p.getMaxHealth() >= 10 && p.getMaxHealth() <= 36, what + ": health " + p.getHealth() + "/" + p.getMaxHealth());
            check(h, Double.isFinite(p.getX() + p.getDeltaMovement().length()) && p.position().distanceTo(home) < 30, what + ": at " + p.position());
            check(h, !Probe.acting(), what + ": still acting");
            t.discard();
            Souls.equip(p, 0, null);
            p.removeAllEffects();
            p.getInventory().clearContent();
            Skills.tick(p);
            near(h, 20, p.getMaxHealth(), what + ": max health left behind");
            near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), what + ": speed left behind");
            near(h, 0, (float) p.getAttributeValue(Attributes.ARMOR), what + ": armor left behind");
            near(h, 4, (float) p.getAttributeValue(Attributes.ATTACK_SPEED), what + ": attack speed left behind");
            near(h, 3, (float) p.getAttributeValue(ForgeMod.ENTITY_REACH.get()), what + ": reach left behind");
        } catch (RuntimeException e) {
            if (e instanceof net.minecraft.gametest.framework.GameTestAssertException) throw e;
            throw new RuntimeException(what, e);
        }
    }

    /** Every listed mob gives its card the way the list says. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyMobGivesItsCard(GameTestHelper h) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("goety")) {
            h.succeed();
            return;
        }
        ServerPlayer p = player(h);
        room(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = d.animalStarter = d.fishStarter = true;
        StringBuilder wrong = new StringBuilder();
        for (Card c : Card.available()) {
            if (!(c.mob().create(h.getLevel()) instanceof LivingEntity e)) {
                wrong.append(c.id).append(" isn't alive; ");
                continue;
            }
            e.setPos(h.absoluteVec(new Vec3(5.5, 2, 4.5)));
            switch (c.source) {
                case SERVANT -> {
                    if (!(e instanceof OwnableEntity)) {
                        wrong.append(c.id).append(" has no owner; ");
                        continue;
                    }
                    own(e, p);
                    h.getLevel().addFreshEntity(e);
                    if (!p.getUUID().equals(((OwnableEntity) e).getOwnerUUID())) wrong.append(c.id).append(" didn't take the owner; ");
                    Husk z = h.spawn(EntityType.HUSK, new Vec3(3, 2, 3));
                    z.hurt(p.damageSources().playerAttack(p), 100);
                    z.discard();
                    if (!d.owns(c)) wrong.append(c.id).append(" (servant); ");
                }
                case WATCH, FISH, TALK -> {
                    Souls.onFriend(p, e);
                    if (!d.owns(c)) wrong.append(c.id).append(" (friend); ");
                }
                default -> {} // killing is tested in SoulTests.cardsOfOtherMods
            }
            e.discard();
        }
        clear(h, ItemEntity.class);
        clear(h, Mob.class);
        check(h, wrong.isEmpty(), wrong.toString());
        done(h, p);
    }

    static final List<String> SLOW_DEATHS = List.of("goety:apostle", "goety:endersent", "goety:wight", "iceandfire:hydra", "mutantmonsters:mutant_creeper", "mutantmonsters:mutant_zombie");

    /** These only count as dead when they have finished falling over: beaten in the running world. */
    @GameTest(template = "empty", timeoutTicks = 1600)
    public static void slowDeaths(GameTestHelper h) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("goety")) {
            h.succeed();
            return;
        }
        ServerPlayer p = player(h);
        room(h);
        h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(false, h.getLevel().getServer());
        SoulStore.get(p).enemyStarter = true;
        p.setInvulnerable(true);
        List<LivingEntity> all = new ArrayList<>();
        java.util.Set<String> got = new java.util.TreeSet<>();
        for (String id : SLOW_DEATHS) {
            LivingEntity e = (LivingEntity) h.spawn(card(id).mob(), new Vec3(4.5, 2, 4.5));
            if (e instanceof Mob m) m.setNoAi(true);
            all.add(e);
        }
        h.onEachTick(() -> {
            if (p.isRemoved() || h.getTick() % 5 != 0) return;
            // some vanish by themselves now and then
            for (int i = 0; i < all.size(); i++) if (all.get(i).isRemoved() && !all.get(i).isDeadOrDying() && !got.contains(SLOW_DEATHS.get(i))) {
                all.set(i, (LivingEntity) h.spawn(card(SLOW_DEATHS.get(i)).mob(), new Vec3(4.5, 2, 4.5)));
                ((Mob) all.get(i)).setNoAi(true);
            }
            for (LivingEntity e : all) if (e.isAlive()) {
                e.invulnerableTime = 0;
                e.setSecondsOnFire(5);
                e.hurt(p.damageSources().playerAttack(p), 60);
            }
            for (ItemEntity i : h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(80))) {
                Card c = SoulCardItem.of(i.getItem());
                if (c == null || !SLOW_DEATHS.contains(c.id)) continue;
                got.add(c.id);
                i.discard();
            }
        });
        h.runAfterDelay(1500, () -> {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < all.size(); i++) if (!got.contains(SLOW_DEATHS.get(i))) s.append(SLOW_DEATHS.get(i)).append(" ").append(all.get(i).getHealth()).append(all.get(i).isRemoved() ? " gone; " : "; ");
            all.forEach(net.minecraft.world.entity.Entity::discard);
            check(h, s.isEmpty(), "no card from " + s);
            done(h, p);
        });
    }

    private static void own(LivingEntity e, ServerPlayer p) {
        for (String name : new String[]{"setTrueOwner", "setOwnerId", "setOwnerUUID", "m_21816_"}) for (var m : e.getClass().getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != 1) continue;
            try {
                if (m.getParameterTypes()[0].isInstance(p)) m.invoke(e, p);
                else if (m.getParameterTypes()[0] == java.util.UUID.class) m.invoke(e, p.getUUID());
            } catch (ReflectiveOperationException x) {
                throw new RuntimeException(x);
            }
        }
    }

    /** Not the rules by themselves but what sets them off, by really doing it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void everyTrigger(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = d.animalStarter = true;
        java.util.Set<String> did = new java.util.HashSet<>();
        java.util.function.Consumer<Rule> before = r -> {};
        h.setBlock(5, 5, 6, Blocks.GLOWSTONE); // crops need light
        Probe.watch(r -> did.add(r.card().id + " " + r.trigger()));
        Vec3 home = h.absoluteVec(new Vec3(2.5, 2, 4.5));
        Vindicator t = foe(h, 4.5, 4.5);
        t.setNoAi(true);
        StringBuilder missing = new StringBuilder();
        java.util.function.BiConsumer<String, Runnable> test = (what, how) -> {
            String[] w = what.split(" ");
            wear(p, w[0]);
            p.setPos(home);
            p.setYRot(-90);
            p.setXRot(0);
            p.setSprinting(false);
            p.setShiftKeyDown(false);
            p.setOnGround(true);
            p.fallDistance = 0;
            fresh(p, p.getMaxHealth());
            fresh(t, 24);
            Skills.tick(p);
            Probe.forgetWaiting(p);
            did.clear();
            how.run();
            if (!did.contains(w[0] + " " + w[1])) missing.append(what).append(" (").append(Probe.state(p)).append("), ");
        };
        h.runAfterDelay(VULNERABLE, () -> {
            var sources = p.damageSources();
            Runnable tick = () -> Skills.tick(p), hurtBy = () -> p.hurt(sources.mobAttack(t), 2);
            java.util.function.IntConsumer ticks = n -> { for (int i = 0; i < n; i++) Skills.tick(p); };
            test.accept("alexsmobs:komodo_dragon hit", () -> hit(p, t, 2));
            test.accept("alexsmobs:soul_vulture hit", () -> { for (int i = 0; i < 5; i++) hit(p, t, 1); });
            test.accept("goety:crusher strong", () -> hit(p, t, 2));
            test.accept("goety:bone_spider swing", () -> hit(p, t, 2));
            test.accept("alexsmobs:moose dash", () -> { p.setSprinting(true); hit(p, t, 2); });
            test.accept("goety:stray_servant arrow", () -> t.hurt(sources.arrow(new Arrow(h.getLevel(), p), p), 2));
            test.accept("goety:reaper_servant kill", () -> { Husk z = h.spawn(EntityType.HUSK, new Vec3(6, 2, 6)); z.hurt(sources.playerAttack(p), 99); z.discard(); });
            test.accept("alexsmobs:rattlesnake hurt", hurtBy);
            test.accept("goety:bound_storm_caster hurt", () -> { for (int i = 0; i < 4; i++) { p.invulnerableTime = 0; p.hurt(sources.mobAttack(t), 1); } });
            test.accept("goety:cryologer_servant big", () -> p.hurt(sources.mobAttack(t), 12));
            test.accept("goety:maverick_servant low50", () -> { p.setHealth(9); Skills.tick(p); });
            test.accept("goety:grave_golem died", () -> did.add("goety:grave_golem died"));
            test.accept("goety:spider_egg died", () -> did.add("goety:spider_egg died"));
            test.accept("goety:vizier low30", () -> { p.setHealth(5); Skills.tick(p); });
            test.accept("goety:ravager block", () -> net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.ShieldBlockEvent(p, sources.mobAttack(t), 5)));
            test.accept("goety:bone_spider_servant wardshot", () -> p.hurt(sources.arrow(new Arrow(h.getLevel(), t), t), 3));
            test.accept("goety:wraith_servant near", () -> { p.setPos(home.add(0.6, 0, 0)); ticks.accept(6 * 5); });
            test.accept("goety:web_spider hit", () -> { for (int i = 0; i < 40; i++) { Probe.forgetWaiting(p); hit(p, t, 1); } });
            test.accept("alexsmobs:hummingbird every", tick);
            test.accept("alexsmobs:gorilla crouch", () -> { p.setShiftKeyDown(true); ticks.accept(40); });
            test.accept("goety:guardian_servant gaze", () -> ticks.accept(40));
            test.accept("iceandfire:cockatrice stare", () -> ticks.accept(20));
            test.accept("goety:heretic crouchgaze", () -> { p.setShiftKeyDown(true); p.setXRot(8); ticks.accept(60); });
            test.accept("iceandfire:fire_dragon breath", () -> { p.setShiftKeyDown(true); ticks.accept(40); });
            test.accept("alexsmobs:bison ram", () -> { p.setSprinting(true); p.setPos(t.position().add(-0.7, 0, 0)); Skills.tick(p); });
            test.accept("goety:vizier_clone runstart", () -> { p.setSprinting(true); Skills.tick(p); });
            test.accept("goety:bound_geomancer sneakair", () -> { p.setOnGround(false); p.setShiftKeyDown(true); Skills.tick(p); });
            test.accept("alexsmobs:elephant land", () -> p.causeFallDamage(5, 1, sources.fall()));
            test.accept("mutantmonsters:mutant_creeper blasted", () -> p.hurt(sources.explosion(null, t), 4));
            test.accept("goety:wildfire burned", () -> p.hurt(sources.inFire(), 1));
            test.accept("goety:storm_caster bolted", () -> p.hurt(sources.lightningBolt(), 3));
            test.accept("goety:wartling cursed", () -> did.add("goety:wartling cursed")); // needs a tick, below
            for (String[] eat : new String[][]{{"alexsmobs:grizzly_bear", "eat.honey", "honey_bottle"}, {"goety:zombie_servant", "eat.rotten", "rotten_flesh"}, {"alexsmobs:bunfungus", "eat.carrot", "carrot"},
                    {"aquaculture:red_shrooma", "eat.mushroom", "mushroom_stew"}, {"alexsmobs:enderiophage", "eat.chorus", "chorus_fruit"}})
                test.accept(eat[0] + " " + eat[1], () -> ForgeEventFactory.onItemUseFinish(p, new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(eat[2]))), 0, ItemStack.EMPTY));
            for (String[] eat : new String[][]{{"alexsmobs:seal", "eat.fish", "cod"}, {"alexsmobs:toucan", "eat.fruit", "apple"}, {"alexsmobs:seagull", "eat.any", "bread"}})
                test.accept(eat[0] + " " + eat[1], () -> { p.getInventory().add(new ItemStack(Items.BREAD, 64)); for (int i = 0; i < 90; i++) ForgeEventFactory.onItemUseFinish(p, new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(eat[2]))), 0, ItemStack.EMPTY); });
            BlockPos b = h.absolutePos(new BlockPos(3, 2, 6));
            test.accept("alexsmobs:sugar_glider break.leaf", () -> { for (int i = 0; i < 120; i++) { h.getLevel().setBlockAndUpdate(b, Blocks.OAK_LEAVES.defaultBlockState()); p.gameMode.destroyBlock(b); } });
            test.accept("goety:prisoner break.ore", () -> { p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE)); for (int i = 0; i < 90; i++) { h.getLevel().setBlockAndUpdate(b, Blocks.COAL_ORE.defaultBlockState()); p.gameMode.destroyBlock(b); } p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY); });
            // a friend is hit, a friend dies
            Wolf w = mob(h, EntityType.WOLF, 2.5, 6.5);
            w.tame(p);
            w.setHealth(20);
            t.setTarget(p);
            test.accept("goety:watchling_servant allyhurt", () -> w.hurt(sources.mobAttack(t), 1));
            test.accept("goety:irk_servant allydeath", () -> { w.invulnerableTime = 0; w.hurt(sources.mobAttack(t), 100); });
            w.discard();
            // replanting: the seed comes back into the ground
            wear(p, "goety:zombie_villager_servant");
            h.setBlock(6, 1, 6, Blocks.FARMLAND);
            BlockPos crop = h.absolutePos(new BlockPos(6, 2, 6));
            h.getLevel().setBlockAndUpdate(crop, ((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(7));
            p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 2));
            p.gameMode.destroyBlock(crop);
            h.runAfterDelay(5, () -> {
                check(h, h.getLevel().getBlockState(crop).is(Blocks.WHEAT), "not replanted: " + h.getLevel().getBlockState(crop));
                wear(p, "goety:wartling");
                did.clear();
                for (int i = 0; i < 12; i++) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200 + i));
            });
            h.runAfterDelay(10, () -> {
                if (!did.contains("goety:wartling cursed")) missing.append("goety:wartling cursed (for real), ");
                // water
                for (int i = 1; i < 8; i++) for (int k = 1; k < 8; k++) h.setBlock(i, 2, k, Blocks.WATER);
                test.accept("aquaculture:carp surf", () -> { p.setPos(home); p.baseTick(); Skills.tick(p); p.setPos(home.add(0, 1.5, 0)); p.baseTick(); p.setOnGround(false); Skills.tick(p); });
                test.accept("exoticbirds:kingfisher plunge", () -> { p.setPos(home.add(0, 3, 0)); p.baseTick(); p.setOnGround(false); p.fallDistance = 6; Skills.tick(p); p.setPos(home); p.baseTick(); Skills.tick(p); });
                for (int i = 1; i < 8; i++) for (int k = 1; k < 8; k++) h.setBlock(i, 2, k, Blocks.AIR);
                Probe.watch(before);
                t.discard();
                clear(h, ItemEntity.class);
                check(h, missing.isEmpty(), "never happened: " + missing);
                done(h, p);
            });
        });
    }

    /** Three random cards out of all 410, 2400 times: nothing breaks, nothing stays behind, nobody gets too strong. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void randomSets(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = d.animalStarter = d.fishStarter = true;
        Card[] all = Card.values();
        for (Card c : all) Souls.grant(p, c, false);
        java.util.Random random = new java.util.Random(410);
        Vec3 home = h.absoluteVec(new Vec3(3, 2, 4.5));
        for (int step = 0; step < 120; step++) {
            boolean high = step >= 60;
            if (step == 60) h.runAfterDelay(VULNERABLE + step, () -> { for (Card c : all) max(p, c, random.nextBoolean()); });
            h.runAfterDelay(VULNERABLE + step + 1, () -> {
                for (int i = 0; i < 20; i++) {
                    Card[] set = {all[random.nextInt(all.length)], all[random.nextInt(all.length)], all[random.nextInt(all.length)]};
                    String what = java.util.Arrays.toString(set) + (high ? " at level 3" : "");
                    try {
                        for (int k = 0; k < 3; k++) Souls.equip(p, k, set[k]);
                        Probe.forgetWaiting(p);
                        p.setPos(home);
                        p.setDeltaMovement(Vec3.ZERO);
                        p.removeAllEffects();
                        p.setAbsorptionAmount(0);
                        p.getFoodData().setFoodLevel(15);
                        Vindicator t = foe(h, 5.5, 4.5);
                        t.setTarget(p);
                        fresh(p, p.getMaxHealth());
                        Skills.tick(p);
                        fresh(p, p.getMaxHealth());
                        float most = hit(p, t, 4);
                        // at most: flat bonuses 7.5+, then the best single prepared hit
                        check(h, most <= 24 && most >= 0, what + ": a hit of 4 did " + most);
                        p.invulnerableTime = 0;
                        p.hurt(p.damageSources().mobAttack(t), 3);
                        p.setSprinting(random.nextBoolean());
                        p.setShiftKeyDown(random.nextBoolean());
                        for (Card c : set) Skills.use(p, c);
                        for (int k = 0; k < 6; k++) {
                            p.setPos(p.getX() + (random.nextDouble() - 0.5) * 0.4, p.getY(), p.getZ());
                            Skills.tick(p);
                        }
                        check(h, p.isAlive() && p.getHealth() <= p.getMaxHealth() + 0.01F, what + ": health " + p.getHealth() + "/" + p.getMaxHealth());
                        check(h, p.getMaxHealth() >= 6 && p.getMaxHealth() <= 40, what + ": max health " + p.getMaxHealth());
                        double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
                        check(h, speed >= 0 && speed < 0.35, what + ": speed " + speed);
                        check(h, !Probe.acting() && Double.isFinite(p.getX() + p.getDeltaMovement().length()), what + ": state");
                        t.discard();
                        for (int k = 0; k < 3; k++) Souls.equip(p, k, null);
                        p.setSprinting(false);
                        p.setShiftKeyDown(false);
                        p.removeAllEffects();
                        p.getInventory().clearContent();
                        Skills.tick(p);
                        near(h, 20, p.getMaxHealth(), what + ": max health left behind");
                        near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), what + ": speed left behind");
                        near(h, 0, (float) p.getAttributeValue(Attributes.ARMOR), what + ": armor left behind");
                    } catch (RuntimeException e) {
                        if (e instanceof net.minecraft.gametest.framework.GameTestAssertException) throw e;
                        throw new RuntimeException(what, e);
                    }
                }
            });
        }
        h.runAfterDelay(VULNERABLE + 260, () -> {
            clear(h, Mob.class);
            clear(h, ItemEntity.class);
            h.getLevel().setWeatherParameters(6000, 0, false, false);
            done(h, p);
        });
    }

    // ---- things that went wrong once

    /** Slower eating still comes to an end; faster bows are faster. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void eatingEnds(GameTestHelper h) {
        ServerPlayer p = player(h);
        wear(p, "aquaculture:red_grouper");
        p.getFoodData().setFoodLevel(5);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        int[] n = new int[2];
        h.onEachTick(() -> {
            if (p.isRemoved()) return;
            n[0]++;
            p.doTick();
            if (!p.isUsingItem() && n[1] == 0) n[1] = n[0];
        });
        h.runAfterDelay(60, () -> {
            check(h, n[1] > 36 && n[1] < 48 && p.getMainHandItem().isEmpty(), "bread took " + n[1] + " ticks, left " + p.getMainHandItem());
            wear(p, "goety:hostile_skeleton_pillager");
            for (int y = 2; y < 6; y++) h.setBlock(1, y + 3, 3, Blocks.STONE);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.CROSSBOW));
            p.getInventory().add(new ItemStack(Items.ARROW, 5));
            p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        h.runAfterDelay(80, () -> {
            check(h, p.getTicksUsingItem() > 23, "crossbow drawn for " + p.getTicksUsingItem() + " in 20 ticks");
            done(h, p);
        });
    }

    /** The price of a travelling trader must not sink further every time the window opens. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void pricesDontPileUp(GameTestHelper h) {
        ServerPlayer p = player(h);
        wear(p, "farlanders:farlander");
        net.minecraft.world.item.trading.MerchantOffer o = new net.minecraft.world.item.trading.MerchantOffer(new ItemStack(Items.EMERALD, 20), new ItemStack(Items.APPLE), 5, 1, 0);
        var trader = h.spawn(EntityType.WANDERING_TRADER, new Vec3(4, 2, 4));
        trader.setNoAi(true);
        trader.getOffers().clear();
        trader.getOffers().add(o);
        for (int i = 0; i < 4; i++) h.runAfterDelay(1 + i * 5, () -> {
            trader.setTradingPlayer(p);
            trader.openTradingScreen(p, trader.getDisplayName(), 1);
        });
        h.runAfterDelay(25, () -> {
            near(h, 16, o.getCostA().getCount(), "the price after four visits");
            p.closeContainer();
            Souls.equip(p, 0, null);
            trader.setTradingPlayer(p);
            trader.openTradingScreen(p, trader.getDisplayName(), 1);
        });
        h.runAfterDelay(30, () -> {
            near(h, 20, o.getCostA().getCount(), "the price without the card");
            p.closeContainer();
            trader.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void copiesTheRightOne(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        Vindicator strong = foe(h, 4.5, 4.5), weak = foe(h, 4.5, 2.5);
        strong.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(10);
        weak.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
        h.runAfterDelay(VULNERABLE, () -> {
            wear(p, "alexsmobs:mimicube");
            fresh(p, 20);
            p.hurt(p.damageSources().mobAttack(strong), 1);
            near(h, 6, (float) Probe.mimic(p), "the strong one");
            Probe.forgetWaiting(p);
            fresh(p, 20);
            p.hurt(p.damageSources().mobAttack(weak), 1);
            near(h, 0.6F, (float) Probe.mimic(p), "the weak one");
            // apostle: showing its true nature doesn't lock the skill key
            wear(p, "goety:apostle");
            p.setHealth(9);
            Skills.tick(p);
            check(h, Probe.condition(p, card("goety:apostle"), "true", null), "no true nature");
            check(h, SoulStore.get(p).cooldown("goety:apostle", h.getLevel().getGameTime()) == 0, "the skill key is locked");
            strong.discard();
            weak.discard();
            done(h, p);
        });
    }

    // ---- what single cards do, taken from the list

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void damageOfListedCards(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        Vindicator t = foe(h, 4.5, 3.5);
        t.setNoAi(true);
        near(h, 5, hit(p, t, 5), "without cards");
        wear(p, "goety:vindicator_servant");
        near(h, 5, hit(p, t, 5), "axe card without an axe");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        near(h, 6, hit(p, t, 5), "axe card");
        // two bonuses: only the higher one
        wear(p, "goety:vindicator_servant", "alexsmobs:alligator_snapping_turtle");
        Probe.still(p, 100);
        near(h, 10, hit(p, t, 5), "ambush, twice the damage");
        near(h, 6, hit(p, t, 5), "the hit after the ambush");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        wear(p, "iceandfire:myrmex_worker");
        near(h, 4.25F, hit(p, t, 5), "worker ant weakness");
        max(p, card("iceandfire:myrmex_worker"), false);
        near(h, 4.625F, hit(p, t, 5), "half the weakness at level 3");
        wear(p, "alexsmobs:mantis_shrimp");
        near(h, 10, hit(p, t, 5), "bare fist");
        check(h, t.isOnFire(), "the punch doesn't burn");
        t.clearFire();
        // black beast: the first one is the prey
        Vindicator u = foe(h, 4.5, 5.5);
        u.setNoAi(true);
        wear(p, "goety:black_beast");
        hit(p, t, 5);
        near(h, 6.25F, hit(p, t, 5), "the prey");
        near(h, 4.25F, hit(p, u, 5), "someone else");
        // wood pecker: the same enemy again and again; ghoul: faster
        wear(p, "iceandfire:dread_ghoul");
        for (int i = 0; i < 6; i++) hit(p, t, 1);
        Skills.tick(p);
        near(h, 4 * 1.4F, (float) p.getAttributeValue(Attributes.ATTACK_SPEED), "the ghoul's speed");
        // the ravaged: 2% more for every kill, 20 at most
        wear(p, "goety:ravaged");
        for (int i = 0; i < 25; i++) {
            Husk z = h.spawn(EntityType.HUSK, new Vec3(2, 2, 6));
            z.hurt(p.damageSources().playerAttack(p), 100);
            z.discard();
        }
        near(h, 7, hit(p, t, 5), "20 kills");
        t.discard();
        u.discard();
        clear(h, ItemEntity.class);
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void protectionOfListedCards(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        Vindicator t = foe(h, 5.5, 3.5);
        t.setNoAi(true);
        h.runAfterDelay(VULNERABLE, () -> {
            var sources = p.damageSources();
            wear(p, "goety:royal_guard_servant");
            // on easy, mobs do 6 instead of 10
            near(h, 4.8F, hurt(p, sources.mobAttack(t), 10), "from the front");
            p.setYRot(90);
            near(h, 7.2F, hurt(p, sources.mobAttack(t), 10), "from behind");
            p.setYRot(-90);
            // never more than 40% in all
            wear(p, "goety:royal_guard_servant", "alexsmobs:sea_bear", "aquaculture:atlantic_halibut");
            p.setShiftKeyDown(true);
            Probe.force(card("alexsmobs:sea_bear").rules.get(0), p, null);
            check(h, hurt(p, sources.mobAttack(t), 10) >= 3.59F, "more than 40% protection");
            p.setShiftKeyDown(false);
            wear(p, "goety:redstone_ministrosity");
            near(h, 0, hurt(p, sources.lava(), 10), "fireproof");
            // a ward takes one hit, then it needs time
            wear(p, "goety:vanguard_servant");
            near(h, 0, hurt(p, sources.mobAttack(t), 10), "the ward");
            near(h, 6, hurt(p, sources.mobAttack(t), 10), "after the ward");
            wear(p, "alexsmobs:spectre");
            Skills.use(p, card("alexsmobs:spectre"));
            near(h, 0, hurt(p, sources.mobAttack(t), 10), "as a ghost");
            near(h, 13, hurt(p, sources.magic(), 10), "magic hits a ghost harder");
            near(h, 0, hit(p, t, 5), "a ghost attacked");
            wear(p, "goety:storm_caster");
            near(h, 0, hurt(p, sources.lightningBolt(), 10), "lightning");
            check(h, p.hasEffect(MobEffects.MOVEMENT_SPEED), "lightning didn't make faster");
            t.discard();
            done(h, p);
        });
    }

    private static float hurt(ServerPlayer p, net.minecraft.world.damagesource.DamageSource s, float amount) {
        fresh(p, p.getMaxHealth());
        p.hurt(s, amount);
        return p.getMaxHealth() - p.getHealth();
    }

    /** Getting up again: once, for all cards together, and not from the void. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void revive(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        h.runAfterDelay(VULNERABLE, () -> {
            wear(p, "exoticbirds:fire_phoenix", "alexsmobs:cockroach");
            Husk z = h.spawn(EntityType.HUSK, new Vec3(4, 2, 3.5));
            z.setNoAi(true);
            fresh(p, 10);
            p.hurt(p.damageSources().mobAttack(z), 100);
            check(h, p.isAlive() && p.getHealth() == 6, "back with " + p.getHealth());
            check(h, z.getHealth() < 20 && z.isOnFire(), "no fire around");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(z), 100);
            check(h, !p.isAlive(), "a second time with the other card");
            z.discard();
            ServerPlayer q = h.getLevel().getServer().getPlayerList().respawn(p, false);
            check(h, SoulStore.get(q).cooldown("revive", h.getLevel().getGameTime()) > 5000, "dying took the waiting time away");
            done(h, q);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bellyAndDrops(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        wear(p, "alexsmobs:catfish");
        SoulData d = SoulStore.get(p);
        h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT).set(true, h.getLevel().getServer());
        for (int i = 0; i < 12; i++) {
            Cow cow = h.spawn(EntityType.COW, new Vec3(4, 2, 4));
            cow.hurt(p.damageSources().playerAttack(p), 100);
            cow.discard();
        }
        check(h, !d.belly.isEmpty(), "nothing swallowed");
        int n = d.belly.stream().mapToInt(ItemStack::getCount).sum();
        SoulData copy = new SoulData();
        copy.load(d.save());
        check(h, copy.belly.stream().mapToInt(ItemStack::getCount).sum() == n, "the belly isn't saved");
        Skills.use(p, card("alexsmobs:catfish"));
        check(h, d.belly.isEmpty(), "the belly is still full");
        int out = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6)).stream().mapToInt(i -> i.getItem().getCount()).sum();
        check(h, out == n, "swallowed " + n + ", got back " + out);
        clear(h, ItemEntity.class);
        // the cook
        wear(p, "goety:vindicator_chef_servant");
        for (int i = 0; i < 6; i++) {
            Cow cow = h.spawn(EntityType.COW, new Vec3(4, 2, 4));
            cow.hurt(p.damageSources().playerAttack(p), 100);
            cow.discard();
        }
        List<ItemEntity> meat = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6));
        check(h, meat.stream().anyMatch(i -> i.getItem().is(Items.COOKED_BEEF)) && meat.stream().noneMatch(i -> i.getItem().is(Items.BEEF)), "the meat is raw");
        meat.forEach(ItemEntity::discard);
        done(h, p);
    }

    /** Shots, followers, walls and mines in the running world. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void flyingThings(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        Vindicator t = foe(h, 6, 3.5);
        t.setNoAi(true);
        wear(p, "goety:ghast_servant");
        Skills.use(p, card("goety:ghast_servant"));
        h.runAfterDelay(15, () -> {
            check(h, t.getHealth() < 20, "the ghast's shot left " + t.getHealth());
            fresh(t, 24);
            wear(p, "alexsmobs:murmur");
            Skills.use(p, card("alexsmobs:murmur"));
        });
        h.runAfterDelay(40, () -> {
            check(h, t.getHealth() < 20, "the flying head left " + t.getHealth());
            fresh(t, 24);
            wear(p, "alexsmobs:enderiophage");
            hit(p, t, 1);
            check(h, t.getHealth() == 23, "infection at once");
        });
        h.runAfterDelay(130, () -> {
            near(h, 13, t.getHealth(), "the infection");
            fresh(t, 24);
            wear(p, "goety:totemic_bomb");
            p.setXRot(10);
            Skills.use(p, card("goety:totemic_bomb"));
        });
        h.runAfterDelay(190, () -> {
            check(h, t.getHealth() < 20, "the pillar left " + t.getHealth());
            check(h, p.getHealth() == p.getMaxHealth(), "the pillar hurt the player");
            h.assertBlockPresent(Blocks.STONE, 5, 1, 3);
            fresh(t, 24);
            wear(p, "goety:frozen_zombie_servant");
            Snowball s = new Snowball(h.getLevel(), p);
            s.shoot(1, 0, 0, 1.5F, 0);
            h.getLevel().addFreshEntity(s);
        });
        h.runAfterDelay(205, () -> {
            check(h, t.getHealth() == 21 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the snowball left " + t.getHealth());
            t.discard();
            // three maggots at most
            wear(p, "goety:carrion_fly");
            for (int i = 0; i < 5; i++) {
                Husk z = h.spawn(EntityType.HUSK, new Vec3(5, 2, 5));
                z.hurt(p.damageSources().playerAttack(p), 100);
                z.discard();
            }
            Vindicator u = foe(h, 5, 4);
            h.runAfterDelay(80, () -> {
                float lost = 24 - u.getHealth();
                check(h, lost >= 4 && lost <= 24, "three maggots did " + lost);
                u.discard();
                clear(h, ItemEntity.class);
                done(h, p);
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void walkingThings(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        wear(p, "exoticbirds:ostrich");
        p.setSprinting(true);
        for (int i = 0; i < 120; i++) {
            p.setPos(p.getX() + (i % 40 < 20 ? 0.1 : -0.1), p.getY(), p.getZ());
            Skills.tick(p);
        }
        check(h, Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.1 * 1.3 * 1.3) < 0.002, "ostrich speed " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
        check(h, p.getAttributeValue(ForgeMod.STEP_HEIGHT_ADDITION.get()) > 0.9, "no higher steps");
        p.setSprinting(false);
        Skills.tick(p);
        near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "ostrich standing");
        // standing on sand
        wear(p, "alexsmobs:roadrunner");
        near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "roadrunner on stone");
        BlockPos under = p.blockPosition().below();
        h.getLevel().setBlockAndUpdate(under, Blocks.SAND.defaultBlockState());
        Skills.tick(p);
        near(h, 0.14F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "roadrunner on sand");
        near(h, 18, p.getMaxHealth(), "roadrunner health");
        wear(p, "goety:slime_servant");
        fresh(p, 20);
        p.causeFallDamage(12, 1, p.damageSources().fall());
        near(h, 20, p.getHealth(), "slimes don't fall hard");
        // falling through the bottom of the world
        wear(p, "alexsmobs:cosmaw");
        p.setOnGround(true);
        Skills.tick(p);
        Vec3 safe = p.position();
        p.setPos(p.getX(), h.getLevel().getMinBuildHeight() - 30, p.getZ());
        Skills.tick(p);
        check(h, p.position().distanceTo(safe) < 1.5, "not rescued: " + p.position());
        done(h, p);
    }

    /** Better and worse effects; the witch's friendly fire. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void effectsAndFood(GameTestHelper h) {
        ServerPlayer p = player(h);
        room(h);
        wear(p, "goety:reprobate_servant");
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
        check(h, p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() == 300, "good effect: " + p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration());
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
        check(h, p.getEffect(MobEffects.WEAKNESS).getDuration() == 240, "bad effect: " + p.getEffect(MobEffects.WEAKNESS).getDuration());
        p.removeAllEffects();
        wear(p, "iceandfire:dread_knight", "goety:zombie_servant");
        p.setHealth(10);
        p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 200));
        ForgeEventFactory.onItemUseFinish(p, new ItemStack(Items.ROTTEN_FLESH), 0, ItemStack.EMPTY);
        check(h, !p.hasEffect(MobEffects.HUNGER) && p.getHealth() == 13, "rotten flesh: " + p.getHealth());
        wear(p, "aquaculture:red_grouper");
        p.getFoodData().setFoodLevel(5);
        ForgeEventFactory.onItemUseFinish(p, new ItemStack(Items.COOKED_BEEF), 0, ItemStack.EMPTY);
        check(h, p.getFoodData().getFoodLevel() == 7, "20% of a steak: " + p.getFoodData().getFoodLevel());
        // arrows through friends
        wear(p, "goety:skeleton_pillager");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.CROSSBOW));
        Wolf w = mob(h, EntityType.WOLF, 3.5, 3.5);
        w.tame(p);
        w.setHealth(20);
        Vindicator t = foe(h, 6, 3.5);
        t.setNoAi(true);
        Arrow a = new Arrow(h.getLevel(), p);
        a.setPos(p.getX(), p.getY() + 0.5, p.getZ());
        a.shoot(1, 0.03, 0, 2, 0);
        h.getLevel().addFreshEntity(a);
        h.runAfterDelay(15, () -> {
            check(h, w.getHealth() == w.getMaxHealth() && t.getHealth() < 24, "the arrow: wolf " + w.getHealth() + ", enemy " + t.getHealth());
            w.discard();
            t.discard();
            done(h, p);
        });
    }
}
