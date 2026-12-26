package com.dragon.soulcards.test;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import com.dragon.soulcards.network.CardActionPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.dragon.soulcards.test.SoulTests.*;

/** The four cards and two combos of 0.3.0, and all cards against each other. */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class WildTests {
    private static void ticks(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) Skills.tick(p);
    }

    /** Moves the player without looking elsewhere, a tick each step. */
    private static void walk(ServerPlayer p, double x, int steps) {
        for (int i = 0; i < steps; i++) {
            p.setPos(p.getX() + x, p.getY(), p.getZ());
            Skills.tick(p);
        }
    }

    /** An enemy that moves by itself only if pushed. */
    private static Husk husk(GameTestHelper h, double x, double z) {
        Husk m = h.spawn(EntityType.HUSK, new Vec3(x, 2, z));
        m.setBaby(false);
        m.goalSelector.removeAllGoals(g -> true);
        m.targetSelector.removeAllGoals(g -> true);
        m.setSilent(true);
        return m;
    }

    private static ItemEntity item(GameTestHelper h, ItemStack s, double x, double y, double z) {
        Vec3 v = h.absoluteVec(new Vec3(x, y, z));
        ItemEntity e = new ItemEntity(h.getLevel(), v.x, v.y, v.z, s, 0, 0, 0);
        e.setDefaultPickUpDelay();
        h.getLevel().addFreshEntity(e);
        return e;
    }

    private static void ready(GameTestHelper h, ServerPlayer p, Card c) {
        SoulStore.get(p).startCooldown(c.id, h.getLevel().getGameTime(), 0);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bloodShot(GameTestHelper h) {
        ServerPlayer p = player(h, Card.MOSQUITO);
        SoulData d = SoulStore.get(p);
        var sources = h.getLevel().damageSources();
        Husk z = husk(h, 5.5, 3.5);
        z.setNoAi(true);
        h.runAfterDelay(VULNERABLE, () -> {
            for (int i = 0; i < 2; i++) {
                fresh(z, 20);
                z.hurt(sources.playerAttack(p), 1);
            }
            fresh(z, 20);
            Skills.use(p, Card.MOSQUITO);
            ticks(p, 20);
            check(h, d.blood == 2 && z.getHealth() == 20, "shot with too little blood: " + d.blood + ", husk " + z.getHealth() + " " + z.getActiveEffects() + " by " + z.getLastDamageSource());
            p.hurt(sources.generic(), 5);
            near(h, 15, p.getHealth(), "hurt while not full");
            z.hurt(sources.playerAttack(p), 1);
            check(h, d.blood == 3, "blood " + d.blood);
            fresh(p, 20);
            p.hurt(sources.generic(), 5);
            near(h, 14, p.getHealth(), "hurt while full");
            z.hurt(sources.playerAttack(p), 1);
            check(h, d.blood == 3, "too much blood");
            z.setHealth(20);
            Skills.use(p, Card.MOSQUITO);
            check(h, d.blood == 0, "blood not used");
            ticks(p, 10);
            // straight after a hit: the shot has to do its full damage (a husk has 2 armor)
            check(h, z.getHealth() > 9.5 && z.getHealth() < 11.5, "shot left " + z.getHealth());
            check(h, d.blood == 0, "the shot itself gave blood");

            // B: two shots; A: healing; a wall stops it; pets and players are not hit
            max(p, Card.MOSQUITO, true);
            for (int i = 0; i < 8; i++) {
                fresh(z, 20);
                z.hurt(sources.playerAttack(p), 1);
            }
            check(h, d.blood == 6, "two shots: " + d.blood);
            Souls.act(p, Card.MOSQUITO, CardActionPacket.Action.CHOOSE_A);
            check(h, d.blood == 3, "blood above the limit: " + d.blood);
            fresh(z, 20);
            p.setHealth(10);
            ready(h, p, Card.MOSQUITO);
            Skills.use(p, Card.MOSQUITO);
            ticks(p, 10);
            near(h, 12, p.getHealth(), "healing");
            check(h, z.getHealth() < 9, "level 2 shot left " + z.getHealth());
            for (int y = 2; y < 6; y++) for (int i = 0; i < 7; i++) h.setBlock(3, y, i, Blocks.GLASS);
            fresh(z, 20);
            ready(h, p, Card.MOSQUITO);
            Skills.use(p, Card.MOSQUITO);
            ticks(p, 20);
            near(h, 20, z.getHealth(), "went through a wall");
            for (int y = 2; y < 6; y++) for (int i = 0; i < 7; i++) h.setBlock(3, y, i, Blocks.AIR);
            Wolf w = mob(h, EntityType.WOLF, 3, 3.5);
            w.tame(p);
            w.setHealth(20);
            d.blood = 3;
            ready(h, p, Card.MOSQUITO);
            p.setXRot(15);
            Skills.use(p, Card.MOSQUITO);
            ticks(p, 20);
            check(h, w.getHealth() == w.getMaxHealth(), "hit the own wolf");
            d.blood = 3;
            Souls.equip(p, 0, null);
            check(h, d.blood == 0, "blood kept without the card");
            z.discard();
            w.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void tongueAndItems(GameTestHelper h) {
        ServerPlayer p = player(h, Card.TOAD);
        SoulData d = SoulStore.get(p);
        p.setXRot(16); // meets the floor some 5.6 blocks away
        ItemEntity gold = item(h, new ItemStack(Items.GOLD_INGOT, 3), 6.5, 2, 3.5), side = item(h, new ItemStack(Items.IRON_INGOT), 6.5, 2, 4.6);
        ItemEntity show = item(h, new ItemStack(Items.DIAMOND), 4.5, 2.6, 3.5);
        show.setNeverPickUp();
        show.setNoGravity(true);
        ItemStack card = SoulCards.stack(Card.BAT);
        card.getOrCreateTag().putUUID("SoulOwner", java.util.UUID.randomUUID());
        ItemEntity foreign = item(h, card, 5.5, 2.3, 3.5);
        foreign.setNoGravity(true);
        h.runAfterDelay(3, () -> {
            Skills.use(p, Card.TOAD);
            check(h, gold.distanceTo(p) < 1 && !gold.hasPickUpDelay(), "gold is still " + gold.distanceTo(p) + " away");
            check(h, side.distanceTo(p) > 3 && show.distanceTo(p) > 2 && foreign.distanceTo(p) > 3, "took more than one item");
            check(h, !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "stuck although it hit");
            gold.playerTouch(p);
            check(h, p.getInventory().countItem(Items.GOLD_INGOT) == 3, "gold not picked up");

            // a miss: feet stuck, and the cooldown runs
            show.discard();
            foreign.discard();
            p.setXRot(-60);
            ready(h, p, Card.TOAD);
            Skills.use(p, Card.TOAD);
            check(h, p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no penalty for a miss");
            check(h, p.getAttributeValue(Attributes.MOVEMENT_SPEED) < 0.001, "feet not stuck");
            check(h, d.cooldown("toad", h.getLevel().getGameTime()) == Balance.TONGUE_COOLDOWN, "no cooldown");
            p.removeAllEffects();

            // A: everything around; from 8 blocks
            max(p, Card.TOAD, false);
            p.setXRot(16);
            ItemEntity one = item(h, new ItemStack(Items.EMERALD), 6.5, 2, 3.5);
            ready(h, p, Card.TOAD);
            Skills.use(p, Card.TOAD);
            check(h, one.distanceTo(p) < 1 && side.distanceTo(p) < 1, "one lick left something");
            one.discard();
            side.discard();
            done(h, p);
        });
    }

    /** Real physics: the husk is thrown to the player; big ones and pets stay. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void tongueAndEnemies(GameTestHelper h) {
        ServerPlayer p = player(h, Card.TOAD);
        Husk z = husk(h, 6.5, 3.5);
        h.runAfterDelay(5, () -> {
            check(h, z.distanceTo(p) > 4.8, "moved before");
            Skills.use(p, Card.TOAD);
        });
        h.runAfterDelay(30, () -> {
            check(h, z.distanceTo(p) > 0.6 && z.distanceTo(p) < 2.6, "pulled to " + z.distanceTo(p));
            z.discard();
            Mob golem = h.spawn(EntityType.RAVAGER, new Vec3(5.5, 2, 3.5));
            golem.setNoAi(true);
            ready(h, p, Card.TOAD);
            Skills.use(p, Card.TOAD);
            check(h, golem.getDeltaMovement().horizontalDistance() < 0.01 && p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "pulled a ravager");
            golem.discard();
            p.removeAllEffects();
            Wolf w = mob(h, EntityType.WOLF, 5.5, 3.5);
            w.tame(p);
            p.setXRot(12);
            ready(h, p, Card.TOAD);
            Skills.use(p, Card.TOAD);
            check(h, w.getDeltaMovement().horizontalDistance() < 0.01, "pulled the own wolf");
            w.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void treasureTongue(GameTestHelper h) {
        ServerPlayer p = player(h, Card.TOAD, Card.KIWI);
        SoulData d = SoulStore.get(p);
        max(p, Card.KIWI, false);
        // solid soil, so a find lies in a hole
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) for (int y = 0; y < 2; y++) h.setBlock(x, y, z, Blocks.DIRT);
        // an item nobody dug up is no treasure hunt
        p.setXRot(30);
        ItemEntity plain = item(h, new ItemStack(Items.FLINT), 4.3, 2, 3.5);
        Skills.use(p, Card.TOAD);
        check(h, plain.distanceTo(p) < 1 && d.combos.isEmpty(), "a plain item counted");
        plain.discard();

        BlockPos dig = h.absolutePos(new BlockPos(4, 1, 3));
        ItemEntity find = null;
        for (int i = 0; i < 300 && find == null; i++) {
            h.getLevel().setBlockAndUpdate(dig, Blocks.DIRT.defaultBlockState());
            p.gameMode.destroyBlock(dig);
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8))) {
                if (e.getPersistentData().hasUUID("SoulDug")) find = e;
                else e.discard();
            }
        }
        check(h, find != null, "nothing found in 300 blocks");
        ItemEntity found = find;
        found.setDeltaMovement(Vec3.ZERO);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, found.getBoundingBox().getCenter());
        ready(h, p, Card.TOAD);
        Skills.use(p, Card.TOAD);
        check(h, found.distanceTo(p) < 1, "the find is still in its hole");
        check(h, d.combos.contains(Combo.TREASURE_TONGUE), "combo not recorded");
        found.discard();
        ticks(p, 20);
        // the treasure is one of the soil blocks: dig them all, exactly one more find, and without a mark
        BlockPos there = com.dragon.soulcards.game.Probe.treasure(p);
        check(h, there != null, "no treasure");
        List<ItemEntity> finds = new ArrayList<>();
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(there).inflate(3)).forEach(ItemEntity::discard);
        int before = 0;
        for (int i = 0; i < 1; i++) {
            h.getLevel().destroyBlock(there.above(), false);
            p.gameMode.destroyBlock(there);
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(there).inflate(3))) {
                if (!e.getItem().is(Items.DIRT) && !e.getPersistentData().hasUUID("SoulDug")) finds.add(e);
                else before++;
                e.discard();
            }
        }
        check(h, finds.size() == 1, finds.size() + " treasures in " + before + " other drops");
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 250)
    public static void broodEgg(GameTestHelper h) {
        ServerPlayer p = player(h, Card.QUEEN);
        SoulData d = SoulStore.get(p);
        var sources = h.getLevel().damageSources();
        Husk z = husk(h, 5.5, 3.5);
        z.setNoAi(true);
        h.runAfterDelay(VULNERABLE, () -> {
            ticks(p, 1);
            p.hurt(sources.fall(), 1);
            check(h, !d.egg, "a fall laid an egg");
            fresh(p, 20);
            p.hurt(sources.mobAttack(z), 1);
            check(h, d.egg, "no egg");
            // knocked back: not on purpose, so the egg stays
            walk(p, -0.15, 8);
            check(h, d.egg, "hatched by the knockback");
            ticks(p, Balance.EGG_REST);
            walk(p, 0.2, 10);
            check(h, d.egg, "hatched while walking forward");
            walk(p, -0.15, Balance.EGG_BACK);
            check(h, !d.egg, "didn't hatch");
            near(h, 20, z.getHealth(), "hit before it arrived");
            ticks(p, 15);
            check(h, z.getHealth() < 17 && z.getHealth() > 13, "spiderling left " + z.getHealth());
            float after = z.getHealth();
            ticks(p, 20);
            near(h, after, z.getHealth(), "hit twice");
            fresh(p, 20);
            p.hurt(sources.mobAttack(z), 1);
            check(h, !d.egg, "a second egg within 5 seconds");
        });
        h.runAfterDelay(VULNERABLE + Balance.EGG_COOLDOWN + 2, () -> {
            max(p, Card.QUEEN, false);
            fresh(p, 20);
            fresh(z, 20);
            p.hurt(sources.mobAttack(z), 1);
            check(h, d.egg, "no egg after 5 seconds");
            ticks(p, Balance.EGG_REST);
            walk(p, -0.15, Balance.EGG_BACK);
            ticks(p, 15);
            check(h, z.getHealth() < 15 && z.hasEffect(MobEffects.POISON) == z.canBeAffected(new MobEffectInstance(MobEffects.POISON)), "venom");
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bloodCradle(GameTestHelper h) {
        ServerPlayer p = player(h, Card.MOSQUITO, Card.QUEEN);
        SoulData d = SoulStore.get(p);
        Mob iron = h.spawn(EntityType.VINDICATOR, new Vec3(5.5, 2, 3.5));
        iron.setNoAi(true);
        d.blood = 3;
        Skills.use(p, Card.MOSQUITO);
        ticks(p, 30);
        float one = iron.getHealth();
        check(h, one < 24 && d.combos.isEmpty(), "combo without an egg");
        fresh(iron, 24);
        d.blood = 3;
        d.egg = true;
        ready(h, p, Card.MOSQUITO);
        Skills.use(p, Card.MOSQUITO);
        ticks(p, 30);
        check(h, d.combos.contains(Combo.BLOOD_CRADLE) && !d.egg, "no combo");
        check(h, iron.getHealth() < one - 6, "spiderling: " + one + " and " + iron.getHealth());
        iron.discard();
        done(h, p);
    }

    /** Every tick for real: the husk is pushed all the time, but stands still while it is stone. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void gorgonStare(GameTestHelper h) {
        ServerPlayer p = player(h, Card.GORGON);
        Husk z = husk(h, 5.5, 3.5);
        int[] n = new int[4]; // ticks so far, ticks standing still, first and last of them
        double[] last = {z.getZ()};
        h.onEachTick(() -> {
            if (p.isRemoved() || z.isRemoved()) return;
            n[0]++;
            if (n[0] > 5 && z.getZ() == last[0]) {
                if (n[1]++ == 0) n[2] = n[0];
                n[3] = n[0];
            }
            last[0] = z.getZ();
            z.setDeltaMovement(0, z.getDeltaMovement().y, n[0] % 2 == 0 ? 0.08 : -0.08);
            Skills.tick(p);
        });
        h.runAfterDelay(Balance.GAZE[0] + Balance.STUN + 40, () -> {
            check(h, Math.abs(n[1] - Balance.STUN) <= 1, "stone for " + n[1] + " ticks");
            check(h, n[3] - n[2] == n[1] - 1, "stone with breaks");
            check(h, n[2] >= Balance.GAZE[0] - 2 && n[2] <= Balance.GAZE[0] + 4, "stone after " + n[2]);
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void gorgonRules(GameTestHelper h) {
        ServerPlayer p = player(h, Card.GORGON);
        SoulData d = SoulStore.get(p);
        var sources = h.getLevel().damageSources();
        max(p, Card.GORGON, false);
        Mob v = h.spawn(EntityType.VINDICATOR, new Vec3(5.5, 2, 3.5));
        v.setNoAi(true);
        // no running while staring
        p.setSprinting(true);
        ticks(p, 1);
        float run = (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ticks(p, 10);
        near(h, 0.13F, run, "running");
        check(h, Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.1) < 0.001, "ran while staring");
        p.setYRot(90);
        ticks(p, 1);
        near(h, 0.13F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "running after looking away");
        p.setSprinting(false);
        p.setYRot(-90);
        v.hurt(sources.playerAttack(p), 5);
        near(h, 19, v.getHealth(), "hit before");
        ticks(p, Balance.GAZE[2]);
        fresh(v, 24);
        v.hurt(sources.playerAttack(p), 5);
        near(h, 17.5F, v.getHealth(), "hit on stone");
        // someone looking through a wall
        Mob w = h.spawn(EntityType.WARDEN, new Vec3(5.5, 2, 5.5));
        w.setNoAi(true);
        v.discard();
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.getBoundingBox().getCenter());
        ticks(p, Balance.GAZE[2] + 1);
        check(h, w.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "boss not slowed");
        fresh(w, 100);
        w.hurt(sources.playerAttack(p), 5);
        near(h, 95, w.getHealth(), "a boss turned to stone");
        w.discard();
        done(h, p);
    }

    /** Helpers of enemies have an owner too, but are no pets. */
    @GameTest(template = "empty")
    public static void ownersOfMobs(GameTestHelper h) {
        ServerPlayer p = player(h, Card.CREEPER, Card.MOSQUITO);
        Husk boss = husk(h, 5.5, 6.2);
        boss.setNoAi(true);
        Wolf helper = mob(h, EntityType.WOLF, 3.5, 2.5), pet = mob(h, EntityType.WOLF, 3.5, 4.5);
        helper.setOwnerUUID(boss.getUUID());
        pet.tame(p);
        pet.setHealth(20);
        Skills.use(p, Card.CREEPER);
        ticks(p, Balance.CREEPER_FUSE);
        check(h, helper.getHealth() < helper.getMaxHealth(), "the enemy's helper was spared");
        check(h, pet.getHealth() == pet.getMaxHealth(), "hurt the own pet");
        boss.discard();
        helper.discard();
        pet.discard();
        done(h, p);
    }

    /** Everyone who hit the boss or was hit by it gets a card of their own, bystanders don't. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bossCards(GameTestHelper h) {
        if (!Card.QUEEN.isAvailable()) {
            h.succeed();
            return;
        }
        ServerPlayer a = player(h), b = player(h), c = player(h);
        Mob q = (Mob) h.spawn((EntityType<?>) Card.QUEEN.mob(), new Vec3(5.5, 2, 5.5));
        q.setNoAi(true);
        h.runAfterDelay(VULNERABLE, () -> {
            var sources = h.getLevel().damageSources();
            for (ServerPlayer p : List.of(a, b, c)) SoulStore.get(p).enemyStarter = true;
            b.hurt(sources.mobAttack(q), 1);
            q.hurt(sources.playerAttack(a), 2);
            q.invulnerableTime = 0;
            q.hurt(sources.playerAttack(a), 10000);
            check(h, q.isDeadOrDying(), "the queen lives");
            List<ItemEntity> drops = cards(h, a, Card.QUEEN);
            check(h, drops.size() == 2, drops.size() + " cards for two fighters");
            for (ItemEntity i : drops) {
                i.setNoPickUpDelay();
                for (ServerPlayer p : List.of(c, a, b)) if (i.isAlive()) i.playerTouch(p);
            }
            check(h, SoulStore.get(a).owns(Card.QUEEN) && SoulStore.get(b).owns(Card.QUEEN) && !SoulStore.get(c).owns(Card.QUEEN), "wrong owners");
            q.discard();
            done(h, a, b, c);
        });
    }

    /** One sweep over many enemies must not use more horn hits than there are; milk takes the encore away. */
    @GameTest(template = "empty")
    public static void sweepAndMilk(GameTestHelper h) {
        ServerPlayer p = player(h, Card.RHINO, Card.LYREBIRD);
        p.getInventory().setItem(5, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WEAKNESS));
        Skills.use(p, Card.RHINO);
        int weak = 0;
        for (int i = 0; i < 6; i++) {
            Cow cow = mob(h, EntityType.COW, 4.5, 3.5);
            cow.hurt(h.getLevel().damageSources().playerAttack(p), 1);
            if (cow.hasEffect(MobEffects.WEAKNESS)) weak++;
            cow.discard();
        }
        // three from the horn, and the last drop of the lyrebird
        check(h, weak == 4, weak + " cows of one sweep");
        ItemStack potion = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS);
        ForgeEventFactory.onItemUseFinish(p, potion, 0, ItemStack.EMPTY);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 0));
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2, 0)); // a beacon, say
        for (int i = 0; i < 8; i++) p.doTick();
        check(h, !p.hasEffect(MobEffects.MOVEMENT_SPEED), "an encore after milk");
        done(h, p);
    }

    /** What is stored doesn't survive death, but cards do; a flying shot of someone dead or gone does no harm. */
    @GameTest(template = "empty")
    public static void storedThingsAndDeath(GameTestHelper h) {
        ServerPlayer p = player(h, Card.MOSQUITO, Card.QUEEN);
        SoulData d = SoulStore.get(p);
        d.blood = 3;
        d.egg = true;
        SoulData client = new SoulData();
        client.load(d.save());
        client.loadState(d.state(h.getLevel().getGameTime()));
        check(h, client.blood == 3 && client.egg && client.bloodFull(), "the client doesn't know");
        SoulData saved = new SoulData();
        saved.load(d.save());
        check(h, saved.blood == 0 && !saved.egg && saved.has(Card.QUEEN), "saved too much");
        Skills.use(p, Card.MOSQUITO);
        p.setHealth(0);
        ServerPlayer q = h.getLevel().getServer().getPlayerList().respawn(p, false);
        Skills.tick(q);
        check(h, SoulStore.get(q).blood == 0 && !SoulStore.get(q).egg && SoulStore.get(q).has(Card.MOSQUITO), "after death");
        done(h, q);
    }

    /** The body of a dead player is removed after a second. What they hit before may die while they look at the death screen. */
    @GameTest(template = "empty")
    public static void killAfterDeath(GameTestHelper h) {
        ServerPlayer p = player(h, Card.GORGON, Card.QUEEN);
        SoulStore.get(p).enemyStarter = true;
        SoulStore.get(p).kills.put(Card.ZOMBIE, 5);
        var sources = h.getLevel().damageSources();
        Mob a = mob(h, EntityType.ZOMBIE, 4.5, 3.5), b = mob(h, EntityType.ZOMBIE, 4.5, 4.5);
        a.hurt(sources.playerAttack(p), 1);
        p.setHealth(0);
        p.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        a.invulnerableTime = 0;
        a.hurt(sources.onFire(), 100);
        a.setTarget(p);
        p.removeAllEffects();
        Souls.equip(p, 2, null);
        Skills.use(p, Card.CREEPER);
        cards(h, p, Card.ZOMBIE).forEach(ItemEntity::discard);
        ServerPlayer q = h.getLevel().getServer().getPlayerList().respawn(p, false);
        check(h, a.isDeadOrDying() && SoulStore.get(q).kills.getOrDefault(Card.ZOMBIE, 0) == 6, "the kill of a dead player: " + SoulStore.get(q).kills);
        // TNT still knows the old body
        StringBuilder log = new StringBuilder();
        java.util.function.Consumer<net.minecraftforge.event.entity.living.LivingDeathEvent> spy = e -> { if (e.getEntity() == b) log.append("death canceled=").append(e.isCanceled()).append(" by ").append(e.getSource().getEntity()); };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, true, net.minecraftforge.event.entity.living.LivingDeathEvent.class, spy);
        b.hurt(sources.explosion(null, p), 1000);
        check(h, b.isDeadOrDying() && SoulStore.get(q).kills.getOrDefault(Card.ZOMBIE, 0) == 7, "the kill of the old body: " + SoulStore.get(q).kills + " " + log + " old " + p.getId() + " " + p.isRemoved() + " new " + q.getId() + " " + q.isRemoved() + " listed " + h.getLevel().getServer().getPlayerList().getPlayer(p.getUUID()));
        MinecraftForge.EVENT_BUS.unregister(spy);
        cards(h, q, Card.ZOMBIE).forEach(ItemEntity::discard);
        check(h, SoulStore.get(q).has(Card.GORGON) && SoulStore.get(q).has(Card.QUEEN), "cards lost");
        done(h, q);
        // logged out for good: nobody to give it to
        Mob c = mob(h, EntityType.ZOMBIE, 4.5, 4.5);
        c.hurt(sources.explosion(null, q), 1000);
        check(h, c.isDeadOrDying(), "after logging out");
    }

/** The horse card reaches a horse that is so far away that its place isn't loaded any more. */
@GameTest(template = "empty", timeoutTicks = 900)
public static void callsAHorseFromAfar(GameTestHelper h) {
    ServerPlayer p = player(h, Card.byId("minecraft:horse"));
    var level = h.getLevel();
    net.minecraft.core.BlockPos far = h.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4)).offset(0, 0, -640);
    net.minecraft.world.level.ChunkPos c = new net.minecraft.world.level.ChunkPos(far);
    level.setChunkForced(c.x, c.z, true);
    var horse = new net.minecraft.world.entity.animal.horse.Horse[1];
    java.util.UUID[] id = new java.util.UUID[1];
    h.runAfterDelay(40, () -> {
        horse[0] = EntityType.HORSE.create(level);
        horse[0].setNoAi(true);
        horse[0].setNoGravity(true);
        horse[0].setPersistenceRequired();
        horse[0].moveTo(far.getX() + 0.5, far.getY() + 30, far.getZ() + 0.5);
        level.addFreshEntity(horse[0]);
        id[0] = horse[0].getUUID();
        com.dragon.soulcards.game.Probe.mount(p, horse[0]);
    });
    h.runAfterDelay(60, () -> level.setChunkForced(c.x, c.z, false));
    boolean[] called = new boolean[1];
    h.onEachTick(() -> {
        if (called[0] || h.getTick() < 100 || level.getEntity(id[0]) != null) return;
        called[0] = true;
        Skills.use(p, Card.byId("minecraft:horse"));
    });
    h.succeedWhen(() -> {
        check(h, called[0], "the horse is never unloaded");
        check(h, level.getEntity(id[0]) != null && level.getEntity(id[0]).distanceTo(p) < 5, "it doesn't come");
        level.getEntity(id[0]).discard();
        done(h, p);
    });
}

/** Whoever fought the dragon gets its card at their own feet: below it there may be nothing. */
@GameTest(template = "empty", timeoutTicks = 300)
public static void dragonCard(GameTestHelper h) {
    ServerPlayer p = player(h);
    SoulStore.get(p).enemyStarter = true;
    h.runAfterDelay(5, () -> {
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        dragon.moveTo(p.getX(), p.getY() + 40, p.getZ() + 30);
        h.getLevel().addFreshEntity(dragon);
        dragon.hurt(p.damageSources().playerAttack(p), 10);
        check(h, dragon.getHealth() < 200, "can't be hurt");
        dragon.setHealth(1);
        dragon.invulnerableTime = 0;
        dragon.hurt(p.damageSources().playerAttack(p), 1000);
        check(h, cards(h, p, Card.byId("minecraft:ender_dragon")).size() == 1, cards(h, p, Card.byId("minecraft:ender_dragon")).size() + " cards");
        check(h, cards(h, p, Card.byId("minecraft:ender_dragon")).get(0).distanceTo(p) < 3, "too far away");
        dragon.discard();
        done(h, p);
    });
}

/** The mobs of the cards with their own AI, turned to stone and pulled about: their code has to cope with that. */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void stoneMobsOfOtherMods(GameTestHelper h) {
        ServerPlayer p = player(h, Card.GORGON, Card.TOAD, Card.QUEEN);
        p.setInvulnerable(true);
        SoulStore.get(p).enemyStarter = true;
        for (int a = 0; a < 9; a++) for (int y = 1; y < 8; y++) for (int[] w : new int[][]{{0, a}, {8, a}, {a, 0}, {a, 8}}) h.setBlock(w[0], y, w[1], Blocks.STONE);
        for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) h.setBlock(a, 8, b, Blocks.STONE);
        List<Card> list = Card.available().stream().filter(c -> (c.source == Card.Source.KILL || c.source == Card.Source.BOSS) && (c.byHand() || c.ordinal() % 7 == 0)
                // the dragon takes no effects at all, whoever they come from
                && !c.id.equals("minecraft:ender_dragon")).toList();
        for (int i = 0; i < list.size(); i++) {
            Card c = list.get(i);
            LivingEntity[] m = new LivingEntity[1];
            h.runAfterDelay(5 + i * 40, () -> {
                m[0] = (LivingEntity) h.spawn(c.mob(), new Vec3(5, 2, 3.5));
                if (m[0] instanceof Mob mob) mob.setTarget(p);
            });
            h.runAfterDelay(8 + i * 40, () -> {
                p.setPos(h.absoluteVec(new Vec3(1.5, 2, 3.5)));
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, m[0].getBoundingBox().getCenter());
                ticks(p, Balance.GAZE[0]);
                double before = m[0].position().distanceTo(p.position());
                ready(h, p, Card.TOAD);
                Skills.use(p, Card.TOAD);
                if (c.source == Card.Source.BOSS) check(h, m[0].hasEffect(MobEffects.MOVEMENT_SLOWDOWN), c.id + " ignored the stare");
                SoulCards.stack(c);
                m[0].getPersistentData().putDouble("before", before);
            });
            h.runAfterDelay(20 + i * 40, () -> {
                // (the soul of an ender mutant may jump once more in the very tick we look)
                if (c.source == Card.Source.KILL && !c.id.equals("mutantmonsters:endersoul_clone")) check(h, m[0].position().distanceTo(p.position()) > m[0].getPersistentData().getDouble("before") - 0.3, c.id + " moved as a stone");
            });
            h.runAfterDelay(42 + i * 40, () -> {
                m[0].discard();
                clear(h, Mob.class);
            });
        }
        h.runAfterDelay(50 + list.size() * 40, () -> done(h, p));
    }

    /** A spiderling must not start a fight with those who are peaceful so far. */
    @GameTest(template = "empty")
    public static void spiderlingLeavesNeutralsAlone(GameTestHelper h) {
        ServerPlayer p = player(h, Card.QUEEN);
        SoulData d = SoulStore.get(p);
        Mob piglin = mob(h, EntityType.ZOMBIFIED_PIGLIN, 3.5, 3.5);
        d.egg = true;
        ticks(p, Balance.EGG_REST + 1);
        walk(p, -0.15, 10);
        ticks(p, 20);
        check(h, d.egg && piglin.getHealth() == piglin.getMaxHealth(), "attacked a peaceful piglin");
        piglin.setTarget(p);
        walk(p, -0.15, 10);
        ticks(p, 20);
        check(h, !d.egg && piglin.getHealth() < piglin.getMaxHealth(), "spared an angry piglin");
        piglin.discard();
        done(h, p);
    }

    /** The soul of an ender mutant jumps about by itself, even while it is stone: it has to be back in its place at once, every time. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void stoneSoulStaysPut(GameTestHelper h) {
        Card c = Card.byId("mutantmonsters:endersoul_clone");
        if (!c.isAvailable()) {
            h.succeed();
            return;
        }
        ServerPlayer p = player(h, Card.GORGON);
        p.setInvulnerable(true);
        for (int a = 0; a < 9; a++) for (int y = 1; y < 8; y++) for (int[] w : new int[][]{{0, a}, {8, a}, {a, 0}, {a, 8}}) h.setBlock(w[0], y, w[1], Blocks.STONE);
        for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) h.setBlock(a, 8, b, Blocks.STONE);
        Mob[] m = new Mob[1];
        Vec3[] stone = new Vec3[1];
        int[] n = new int[4]; // ticks as stone, of those away from the place, at most in a row, now in a row
        h.onEachTick(() -> {
            if (p.isRemoved()) return;
            if (m[0] == null || m[0].isRemoved()) {
                m[0] = (Mob) h.spawn(c.mob(), new Vec3(5, 2, 3.5));
                stone[0] = null;
            }
            m[0].setTarget(p);
            boolean is = com.dragon.soulcards.game.Probe.stunned(m[0]);
            if (!is) {
                stone[0] = null;
                // it vanishes by itself too soon to be stared at for long, so the stone comes at once
                if (com.dragon.soulcards.game.Probe.stun(p, m[0], 20)) stone[0] = m[0].position();
                return;
            }
            if (stone[0] == null) return;
            n[0]++;
            if (m[0].position().distanceTo(stone[0]) > 0.5) {
                n[1]++;
                n[2] = Math.max(n[2], ++n[3]);
            } else {
                n[3] = 0;
            }
        });
        h.runAfterDelay(800, () -> {
            System.out.println("SPEC endersoul clone: " + n[0] + " ticks as stone, " + n[1] + " of them out of place, at most " + n[2] + " in a row");
            check(h, n[0] >= 60, "only " + n[0] + " ticks as stone");
            check(h, n[2] <= 1, "out of its place for " + n[2] + " ticks");
            m[0].discard();
            done(h, p);
        });
    }

    /** All 2024 sets of three cards at level 1 and at level 3 with A and B: do a bit of everything and look for anything odd. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void everyCombination(GameTestHelper h) {
        ServerPlayer p = player(h);
        SoulData d = SoulStore.get(p);
        var sources = h.getLevel().damageSources();
        Card[] all = java.util.Arrays.stream(Card.values()).filter(Card::byHand).toArray(Card[]::new);
        List<Card[]> sets = new ArrayList<>();
        for (int i = 0; i < all.length; i++) for (int j = i + 1; j < all.length; j++) for (int k = j + 1; k < all.length; k++) sets.add(new Card[]{all[i], all[j], all[k]});
        check(h, sets.size() == 2024, sets.size() + " sets");
        for (Card c : all) Souls.grant(p, c, false);
        d.enemyStarter = d.animalStarter = d.fishStarter = true;
        // walls: warps and blasts must not reach the tests next door
        for (int a = 0; a < 9; a++) for (int y = 1; y < 8; y++) for (int[] w : new int[][]{{0, a}, {8, a}, {a, 0}, {a, 8}}) h.setBlock(w[0], y, w[1], Blocks.STONE);
        for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) {
            h.setBlock(a, 1, b, Blocks.STONE);
            h.setBlock(a, 7, b, Blocks.STONE);
        }
        Vec3 home = p.position().add(1.5, 0, 0);
        int per = sets.size() / 60 + 1;
        for (int step = 0; step < 180; step++) {
            int round = step / 60, from = step % 60 * per;
            if (step % 60 == 0) h.runAfterDelay(VULNERABLE + step, () -> {
                if (round == 1) for (Card c : all) max(p, c, false);
                if (round == 2) for (Card c : all) d.choose(c, true);
            });
            h.runAfterDelay(VULNERABLE + 1 + step, () -> {
                for (int i = from; i < Math.min(from + per, sets.size()); i++) set(h, p, d, sources, sets.get(i), home, round);
            });
        }
        h.runAfterDelay(VULNERABLE + 185, () -> done(h, p));
    }

    private static void set(GameTestHelper h, ServerPlayer p, SoulData d, net.minecraft.world.damagesource.DamageSources sources, Card[] set, Vec3 home, int round) {
        String name = set[0].id + "+" + set[1].id + "+" + set[2].id + " round " + round;
        try {
            for (int i = 0; i < 3; i++) Souls.equip(p, i, set[i]);
            check(h, d.has(set[0]) && d.has(set[1]) && d.has(set[2]), name + ": not equipped");
            p.setPos(home);
            p.removeAllEffects();
            p.getInventory().clearContent();
            p.getInventory().setItem(4, new ItemStack(Items.REDSTONE, 2));
            p.getInventory().setItem(5, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WEAKNESS));
            fresh(p, p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            for (Card c : set) ready(h, p, c);
            Husk z = husk(h, 5, 3.5);
            z.setNoAi(true);
            ticks(p, 2);
            fresh(p, p.getMaxHealth());
            float full = p.getHealth();
            p.hurt(sources.mobAttack(z), 2);
            check(h, p.getHealth() < full && p.getHealth() > full - 4, name + ": a hit of 2 took " + (full - p.getHealth()));
            for (int i = 0; i < 3; i++) {
                fresh(z, 20);
                z.hurt(sources.playerAttack(p), 4);
                // armor 2 takes a little off; the cap is x1.5
                float took = 20 - z.getHealth();
                check(h, took > 2.8F && took <= 6.01F, name + ": a hit of 4 did " + took);
            }
            Arrow arrow = new Arrow(h.getLevel(), p);
            z.invulnerableTime = 0;
            z.hurt(sources.arrow(arrow, p), 1);
            MinecraftForge.EVENT_BUS.post(new ShieldBlockEvent(p, sources.mobAttack(z), 2));
            p.setSprinting(true);
            ticks(p, 2);
            p.setSprinting(false);
            for (Card c : set) Skills.use(p, c);
            fresh(z, 20);
            for (int i = 0; i < 34; i++) {
                p.setPos(p.getX() - (i > 15 && i < 22 ? 0.1 : 0), p.getY(), p.getZ());
                Skills.tick(p);
            }
            check(h, p.isAlive() && p.getHealth() <= p.getMaxHealth() && p.getMaxHealth() >= 17 && p.getMaxHealth() <= 20, name + ": health " + p.getHealth() + "/" + p.getMaxHealth());
            check(h, d.blood >= 0 && d.blood <= d.bloodMax(), name + ": blood " + d.blood);
            check(h, Double.isFinite(p.getX()) && p.position().distanceTo(home) < 20, name + ": position " + p.position());
            // taking everything off leaves nothing behind
            for (int i = 0; i < 3; i++) Souls.equip(p, i, null);
            p.removeAllEffects();
            ticks(p, 1);
            near(h, 20, p.getMaxHealth(), name + ": max health left behind");
            near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), name + ": speed left behind");
            near(h, 1, (float) p.getAttributeValue(ForgeMod.SWIM_SPEED.get()), name + ": swimming left behind");
            float before = 20;
            fresh(z, before);
            z.removeAllEffects();
            z.discard();
        } catch (RuntimeException e) {
            if (e instanceof net.minecraft.gametest.framework.GameTestAssertException) throw e;
            throw new RuntimeException(name, e);
        }
    }
}
