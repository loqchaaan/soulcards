package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Vanilla;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;

import java.util.List;

/** The mobs of the game itself. Those that depend on the time of day are in SpecSky. */
class SpecVanilla extends Spec {
    SpecVanilla(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, true);
    }

    // ---- helpers

    /** A real right click with this in the hand. */
    private void click(Item i, int n) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i, n));
        click();
    }

    private void click() {
        p.gameMode.useItem(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private void again() {
        Probe.forgetWaitingOnly(p);
    }

    private void sneak(int ticks) {
        p.setShiftKeyDown(true);
        tick(ticks);
    }

    private void running() {
        p.setSprinting(true);
        Probe.run(p, 10, 3);
        tick(1);
    }

    private void wall(int x, Block b) {
        for (int y = 0; y < 3; y++) for (int z = -1; z <= 1; z++) block(x, y, z, b);
    }

    private boolean there(int x, int y, int z, Block b) {
        return level.getBlockState(zero.offset(x, y, z)).is(b);
    }

    private boolean targets(LivingEntity who, LivingEntity whom) {
        return ((Mob) who).getTarget() == whom;
    }

    /** An arrow of an enemy on its way to the player. */
    private Arrow arrowFrom(LivingEntity e, double x, double speed) {
        Arrow a = new Arrow(level, e);
        Vec3 v = at(x, 1, 0);
        a.setPos(v);
        a.setDeltaMovement(-speed, 0, 0);
        a.setNoGravity(true);
        level.addFreshEntity(a);
        return a;
    }

    /** A pool that is deep enough to ride in. */
    private void deep() {
        for (int x = -5; x <= 6; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y < 6; y++) {
            boolean edge = x == -5 || x == 6 || z == -4 || z == 4;
            block(x, y, z, edge ? Blocks.GLASS : y < 5 ? Blocks.WATER : Blocks.AIR);
        }
    }

    private ItemStack potion(Potion what) {
        return PotionUtils.setPotion(new ItemStack(Items.POTION), what);
    }

    private float snowball() {
        t.setHealth(t.getMaxHealth());
        ForgeEventFactory.onProjectileImpact(new Snowball(level, p), new EntityHitResult(t));
        return missing(t);
    }

    private int looting() {
        return ForgeHooks.getLootingLevel(t, p, p.damageSources().playerAttack(p));
    }

    private void armorOn(int color, int other) {
        Item[] parts = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack s = new ItemStack(parts[i]);
            if (color >= 0) ((DyeableLeatherItem) s.getItem()).setColor(s, i == 3 ? other : color);
            p.setItemSlot(slots[i], s);
        }
    }

    private FishingHook cast() {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        if (p.fishing != null) p.fishing.discard();
        FishingHook k = new FishingHook(p, level, 0, 0);
        k.setPos(at(4, 1.8, -2));
        k.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(k);
        return k;
    }

    /** Out of the water and back. */
    private void leap() {
        go(0, 0, 0);
        p.baseTick();
        tick(1);
        go(0, 2.6, 0);
        p.baseTick();
        tick(2);
    }

    private FishingHook hook;
    private AbstractArrow shot;
    private ItemEntity i1, i2, i3;

    @Override
    void cases() {
        // ---- animals
        // 空のバケツを使うと、自分で牛乳をくめる（3分に1回） / くむと満腹度が2減る
        c("minecraft:cow", () -> {
            // held into water a bucket still takes water
            block(1, 0, 0, Blocks.WATER);
            look(0, 60);
            click(Items.BUCKET, 1);
            yes(p.getMainHandItem().is(Items.WATER_BUCKET), "no water with the bucket: " + p.getMainHandItem());
            dry();
            look(0, 0);
            click(Items.BUCKET, 1);
            yes(p.getMainHandItem().is(Items.MILK_BUCKET), "no milk: " + p.getMainHandItem());
            eq(8, p.getFoodData().getFoodLevel(), "food");
            click(Items.BUCKET, 1);
            yes(p.getMainHandItem().is(Items.BUCKET), "again at once");
            eq(8, p.getFoodData().getFoodLevel(), "food after that");
        });
        // キノコシチューを食べる時、左手の花に応じた良い効果がつく / 花を1本使う。毒の花なら悪い効果になる
        c("minecraft:mooshroom", () -> {
            eat(Items.MUSHROOM_STEW);
            yes(p.getActiveEffects().isEmpty(), "an effect without a flower");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ALLIUM, 2));
            eat(Items.BREAD);
            yes(p.getActiveEffects().isEmpty(), "an effect from bread");
            eat(Items.MUSHROOM_STEW);
            yes(p.hasEffect(MobEffects.FIRE_RESISTANCE), "nothing from the allium");
            eq(1, p.getOffhandItem().getCount(), "flowers left");
            p.removeAllEffects();
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WITHER_ROSE));
            eat(Items.MUSHROOM_STEW);
            yes(p.hasEffect(MobEffects.WITHER), "nothing from the wither rose");
        });
        // 種・小麦・花など、食べ物でない植物も食べられる / 豚肉を食べると10秒間気持ち悪くなる
        c("minecraft:pig", () -> {
            for (Item i : new Item[]{Items.WHEAT_SEEDS, Items.WHEAT, Items.POPPY}) {
                p.getFoodData().setFoodLevel(10);
                click(i, 2);
                eq(12, p.getFoodData().getFoodLevel(), "food after " + i);
                eq(1, p.getMainHandItem().getCount(), i + " left");
            }
            p.getFoodData().setFoodLevel(10);
            click(Items.COBBLESTONE, 2);
            eq(10, p.getFoodData().getFoodLevel(), "food after a stone");
            p.getFoodData().setFoodLevel(20);
            click(Items.BEETROOT_SEEDS, 2);
            eq(2, p.getMainHandItem().getCount(), "eats when full, seeds left");
            eat(Items.BEEF);
            hasnt(p, MobEffects.CONFUSION, "after beef the player");
            eat(Items.COOKED_PORKCHOP);
            has(p, MobEffects.CONFUSION, 10, "after pork");
        });
        // 毛が1回だけダメージを半分にして抜け落ちる。草の上でしゃがむと生え直す / 火のダメージ+25%
        c("minecraft:sheep", () -> {
            eq(6, took(by(t), 6), "without wool");
            sneak(60);
            p.setShiftKeyDown(false);
            eq(6, took(by(t), 6), "after crouching on stone");
            block(0, -1, 0, Blocks.GRASS_BLOCK);
            sneak(60);
            p.setShiftKeyDown(false);
            yes(there(0, -1, 0, Blocks.DIRT), "the grass is still there");
            eq(5, took(p.damageSources().inFire(), 4), "fire");
            eq(3, took(by(t), 6), "with wool");
            eq(1, items(Items.WHITE_WOOL), "wool on the ground");
            eq(6, took(by(t), 6), "the wool is gone");
        });
        // 左右の移動キーを2回押すと、横へ素早く跳ぶ（3秒に1回） / 最大体力ハート1個ぶん減少（Lv.3でなくなる）。キーは ClientMoves
        c("minecraft:rabbit", () -> {
            eq(18, health(), "health");
            Vanilla.sidestep(p, 1);
            yes(p.getDeltaMovement().z < -0.5 && Math.abs(p.getDeltaMovement().x) < 0.1, "to the left: " + p.getDeltaMovement());
            p.setDeltaMovement(Vec3.ZERO);
            Vanilla.sidestep(p, -1);
            eq(0, push(p), "again at once");
        }).then(61, () -> {
            p.setDeltaMovement(Vec3.ZERO);
            Vanilla.sidestep(p, -1);
            yes(p.getDeltaMovement().z > 0.5, "to the right after 3 s: " + p.getDeltaMovement());
        });
        // 走って石や鉱石にぶつかると、目の前の1個を砕いて掘れる / 砕くたびにハート半分のダメージ
        c("minecraft:goat", () -> {
            block(1, 0, 0, Blocks.IRON_ORE);
            block(1, 1, 0, Blocks.STONE);
            Vanilla.bump(p);
            yes(there(1, 1, 0, Blocks.STONE), "without running");
            running();
            Vanilla.bump(p);
            yes(there(1, 1, 0, Blocks.AIR) && there(1, 0, 0, Blocks.IRON_ORE), "not exactly one block");
            eq(1, items(Items.COBBLESTONE), "stone");
            eq(19, p.getHealth(), "health");
            Vanilla.bump(p);
            yes(there(1, 0, 0, Blocks.IRON_ORE), "twice in one run");
            again();
            running();
            Vanilla.bump(p);
            eq(1, items(Items.RAW_IRON), "ore");
            block(1, 1, 0, Blocks.OAK_PLANKS);
            again();
            running();
            Vanilla.bump(p);
            yes(there(1, 1, 0, Blocks.OAK_PLANKS), "through wood");
        });
        // 技キーで、最後に乗った馬やロバを手元へ呼び戻す（30秒に1回） / 別の世界にいる馬は来ない
        c("minecraft:horse", () -> {
            Probe.forgetMount(p);
            a = foe(EntityType.HORSE, 1, 3);
            b = foe(EntityType.DONKEY, 12, -4);
            ((Mob) a).setTarget(null);
            use();
            yes(a.distanceTo(p) > 2.5, "comes without having been ridden");
            p.startRiding(a, true);
        }).then(25, () -> {
            p.stopRiding();
            go(0, 0, 0);
            a.setPos(at(20, 0, 5));
            use();
            yes(a.distanceTo(p) < 4, "is still " + a.distanceTo(p) + " away");
            yes(b.distanceTo(p) > 10, "another one came");
            a.setPos(at(20, 0, 5));
            use();
            yes(a.distanceTo(p) > 10, "twice at once");
            again();
            nether(() -> use());
            yes(a.distanceTo(p) > 10 && a.level() == level, "from another world");
        });
        // 技キーで開ける、9マスの追加の持ち物 / 入っている物が多いほど、少し足が遅くなる（Lv.3でなくなる）
        c("minecraft:donkey", () -> {
            Probe.emptyBag(p);
            eq(1, speed(), "speed, empty");
            use();
            yes(p.containerMenu instanceof ChestMenu m && m.getContainer().getContainerSize() == 9, "no bag: " + p.containerMenu);
            p.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND, 3));
            p.closeContainer();
            tick(1);
            n = speed();
            yes(n < 1, "speed with something in it");
            use();
            eq(3, p.containerMenu.getSlot(0).getItem().getCount(), "diamonds still in it");
            for (int i = 1; i < 9; i++) p.containerMenu.getSlot(i).set(new ItemStack(Items.DIRT));
            p.closeContainer();
            tick(1);
            yes(speed() < n - 0.05 && speed() >= 0.9, "speed with a full bag " + speed());
            // it is part of the player's data
            var copy = new com.dragon.soulcards.game.SoulData();
            copy.load(SoulStore.get(p).save());
            eq(9, Probe.inBag(copy), "saved");
            Probe.emptyBag(p);
        });
        // 持ち物が埋まっているほど攻撃力が上がる（最大+25%） / 持ち物が少ないほど、上がり方も小さい
        c("minecraft:mule", () -> {
            eq(5, hit(5), "empty");
            for (int i = 0; i < 17; i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT));
            between(5.5, 5.7, hit(5), "17 of 36");
            for (int i = 17; i < 27; i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT));
            between(5.5, 6.2, hit(5), "27 of 36");
            for (int i = 27; i < 36; i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT));
            eq(6.25, hit(5), "full");
        });
        // 満腹でも食べられ、その分をこぶにためる。おなかが減ると自動で使う / ためている間、足の速さ-3%（Lv.3でなくなる）
        c("minecraft:camel", () -> {
            eq(1, speed(), "speed");
            p.getFoodData().setFoodLevel(20);
            click(Items.BREAD, 2);
            yes(p.isUsingItem(), "doesn't eat when full");
        }).then(40, () -> {
            eq(1, p.getMainHandItem().getCount(), "bread left");
            p.getInventory().clearContent();
            eq(0.97, speed(), "speed with a hump");
            p.getFoodData().setFoodLevel(10);
        }).then(80, () -> {
            eq(15, p.getFoodData().getFoodLevel(), "food out of the hump");
            eq(1, speed(), "speed when it is used up");
        });
        // 矢や魔法を撃ってきた敵に、離れていてもつばを吐き返す / 近くで殴ってきた敵には吐かない
        c("minecraft:llama", () -> {
            t.setPos(at(12, 0, 0));
            lost(by(t), 1);
        }).then(30, () -> {
            eq(0, missing(t), "after a blow");
            lost(shotBy(t), 1);
        }).then(30, () -> yes(missing(t) >= 2, "after a shot the enemy lost " + missing(t)));
        // ペットが受けるダメージの半分を、自分が代わりに受ける / 自分の体力が3割を切ると止まる
        c("minecraft:trader_llama", () -> {
            a = friend(1, 2);
            p.setHealth(5);
            a.hurt(by(t), 6);
            n = missing(a);
            yes(n > 3, "the pet of a weak player lost " + n);
            eq(5, p.getHealth(), "the weak player");
            a.setHealth(20);
            a.invulnerableTime = 0;
            p.setHealth(20);
            a.hurt(by(t), 6);
            eq(n / 2, missing(a), "the pet, " + n + " alone");
            eq(n / 2, missing(p), "the player");
        });
        // 爆発しそうなクリーパーを見つめると、火が消えて逃げ出す / 目をそらすと効かない
        c("minecraft:cat", () -> {
            Creeper x = (Creeper) instead(EntityType.CREEPER);
            look(180, 0);
            x.setSwellDir(1);
            tick(5);
            eq(1, x.getSwellDir(), "looking away");
            look(0, 0);
            tick(1);
            eq(-1, x.getSwellDir(), "looking at it");
            x.setTarget(p);
            yes(x.getTarget() == null, "comes back at once");
        }).then(5, () -> v = t.position()).then(24, () -> yes(t.distanceTo(p) > 3.5, "doesn't run away, " + t.distanceTo(p) + " from " + v.subtract(at(0, 0, 0)) + " to " + t.position().subtract(at(0, 0, 0)) + ", way " + ((Mob) t).getNavigation().getPath() + ", goals "
                + ((Mob) t).goalSelector.getAvailableGoals().stream().map(g -> g.getGoal().getClass().getName() + (g.isRunning() ? "*" : "")).toList()));
        // 丸太を3回殴ると、次の5回の攻撃+30% / 石や鉱石を掘ると爪が欠けて効果が切れる
        c("minecraft:ocelot", () -> {
            block(1, 0, 2, Blocks.OAK_LOG);
            block(1, 0, 3, Blocks.STONE);
            scratch(2, 2);
            eq(5, hit(5), "after two");
            scratch(1, 2);
            for (int i = 0; i < 5; i++) eq(6.5, hit(5), "hit " + i);
            eq(5, hit(5), "the sixth");
            scratch(3, 3);
            eq(5, hit(5), "on stone");
            scratch(3, 2);
            ForgeHooks.onBlockBreakEvent(level, GameType.SURVIVAL, p, zero.offset(1, 0, 3));
            eq(5, hit(5), "after digging stone");
        });
        // ペットか味方を傷つけた敵への、最初の一撃+50% / 味方がいない時は、自分を傷つけた敵への+25%になる
        c("minecraft:polar_bear", () -> {
            eq(5, hit(5), "alone");
            a = friend(1, 2);
            b = foe(EntityType.VINDICATOR, 3, 2);
            a.hurt(by(t), 1);
            eq(5, hit(b, 5), "someone else");
            eq(7.5, hit(5), "the one who did it");
            eq(5, hit(5), "the second blow");
        });
        // 技キーで、見ている敵に近くの別の敵を8秒間襲わせる / ボスには効かない。クッキーを食べると体力が半分になる
        c("minecraft:parrot", () -> {
            use();
            yes(targets(t, p), "with nobody else around");
            a = foe(EntityType.HUSK, 5, 3);
            use();
            yes(targets(t, a), "doesn't go for the other");
            ((Mob) t).setTarget(p);
            yes(targets(t, a), "changes its mind");
            p.setHealth(20);
            eat(Items.COOKIE);
            eq(10, p.getHealth(), "health after a cookie");
        }).then(165, () -> {
            no(targets(t, a), "still after 8 s");
            again();
            instead(EntityType.RAVAGER);
            use();
            yes(targets(t, p), "works on a boss");
        });
        // 技キーでハート2個を払うと、次の一撃に大きなダメージと毒が乗る / ハート3個以下では使えない
        c("minecraft:bee", () -> {
            eq(5, hit(5), "before");
            use();
            eq(16, p.getHealth(), "health");
            yes(hit(5) >= 12, "the sting");
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            t.removeAllEffects();
            eq(5, hit(5), "the next one");
            hasnt(t, MobEffects.POISON, "the enemy");
            again();
            p.setHealth(6);
            use();
            eq(6, p.getHealth(), "with three hearts");
            eq(5, hit(5), "with three hearts");
        });
        // 左手に盾があると、構えていなくても背中への攻撃を盾が防ぐ（5秒に1回） / 防ぐたびに盾の耐久が2倍減る
        c("minecraft:turtle", () -> {
            eq(5, took(by(t), 5), "without a shield");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            eq(5, took(by(t), 5), "from the front");
            t.setPos(at(-3, 0, 0));
            eq(0, took(by(t), 5), "from behind");
            eq(12, p.getOffhandItem().getDamageValue(), "wear (6 when held up)");
            eq(5, took(by(t), 5), "again at once");
        }).then(101, () -> eq(0, took(shotBy(t), 5), "a shot from behind after 5 s"));
        // 技キーで、残り体力がハート3個以下の敵をのみこみ、満腹度が回復（10秒に1回） / 大きな敵とボスはのめない
        c("minecraft:frog", () -> {
            t.setHealth(8);
            use();
            yes(t.isAlive(), "swallows someone with four hearts");
            t.setHealth(6);
            use();
            no(t.isAlive(), "doesn't swallow");
            yes(p.getFoodData().getFoodLevel() > 10, "food " + p.getFoodData().getFoodLevel());
            again();
            instead(EntityType.RAVAGER).setHealth(5);
            use();
            yes(t.isAlive(), "swallows a ravager");
        });
        // つけて10分たつと、その時いた気候で能力が決まり、外すまで続く（寒い＝跳躍、ふつう＝泳ぎ、暑い＝足の速さ） / 育つまでは最大体力ハート半分減少（Lv.3でなくなる）
        c("minecraft:tadpole", () -> {
            eq(19, health(), "health while growing");
            Probe.grow(p, 11000);
            tick(1);
            eq(19, health(), "after nine minutes");
            Probe.grow(p, 11999);
            tick(2);
            eq(20, health(), "health when grown up");
            eq(1.5, swim(), "swimming, mild");
            biome("desert");
            eq(1.5, swim(), "stays what it is");
            eq(1, speed(), "speed, mild");
            wear("minecraft:tadpole");
            Probe.grow(p, 11999);
            tick(2);
            eq(1.2, speed(), "speed, hot");
            biome("snowy_plains");
            Probe.grow(p, 11999);
            tick(2);
            eq(40, Probe.sum(p, "jump"), "jump, cold");
            eq(1, speed(), "speed, cold");
        });
        // 土の上でしゃがみ続けると、珍しい植物の種を掘り出す（1日1回） / 嗅いでいる間は動けない
        c("minecraft:sniffer", () -> {
            sneak(150);
            eq(0, allItems(), "on stone");
            p.setShiftKeyDown(false);
            tick(1);
            block(0, -1, 0, Blocks.DIRT);
            sneak(60);
            p.setPos(p.getX() + 0.1, p.getY(), p.getZ());
            tick(60);
            eq(0, allItems(), "after moving");
            tick(60);
            eq(1, allItems(), "found");
            tick(200);
            eq(1, allItems(), "twice a day");
        });
        // 左手の物と同じ物が16マス以内に落ちていると、手元まで運ばれてくる / 左手が空だと、右手の物と同じ物を8マス以内から運ぶ
        c("minecraft:allay", () -> i1 = drop(Items.STICK, 9, 2)).then(25, () -> {
            yes(i1.isAlive() && i1.distanceTo(p) > 8, "with an empty hand");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
            i2 = drop(Items.BONE, 9, 3);
            i3 = drop(Items.STICK, 22, 2);
        }).then(45, () -> {
            eq(2, p.getInventory().countItem(Items.STICK), "sticks");
            yes(i2.isAlive() && i2.distanceTo(p) > 8, "something else came");
            yes(i3.isAlive() && i3.distanceTo(p) > 16, "from too far away");
        });

        // ---- fish and the like
        // 魚を釣ってから10秒以内に投げ直すと、すぐ次がかかる / 1匹でも逃がすと、1分間かかりにくくなる
        c("minecraft:cod", () -> {
            water();
            hook = cast();
        }).then(30, () -> {
            yes(hook.timeUntilLured > 40, "without a catch: " + hook.timeUntilLured);
            MinecraftForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(Items.COD)), 1, hook));
            hook = cast();
        }).then(12, () -> yes(hook.timeUntilLured > 0 && hook.timeUntilLured <= 21 || hook.timeUntilHooked > 0 || hook.nibble > 0, "right after a catch: " + hook.timeUntilLured)).then(150, () -> {
            // it has bitten and nobody pulled
            yes(Probe.on(p, "wary"), "nobody is warned");
            MinecraftForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(Items.COD)), 1, hook));
            hook = cast();
        }).then(12, () -> {
            yes(hook.timeUntilLured > 40, "after one got away: " + hook.timeUntilLured);
            hook.discard();
        });
        // 流れに逆らって進むほど力がたまり、20秒間攻撃力が上がる（最大+30%） / 流れのない水では、たまる速さが半分
        c("minecraft:salmon", () -> {
            water();
            walk(0.05, 60);
            eq(5.45, hit(5), "three seconds in still water");
            Probe.reset(p);
            dry();
            for (int x = -6; x <= 5; x++) for (int z = -1; z <= 1; z += 2) block(x, 0, z, Blocks.GLASS);
            block(5, 0, 0, Blocks.GLASS);
            t.setPos(at(3, 0, 3));
            block(4, 0, 0, Blocks.WATER);
        }).then(60, () -> {
            go(1, 0, 0);
            p.baseTick();
            yes(p.isInWater(), "no water here");
            walk(-0.05, 20);
            eq(5, hit(5), "with the stream");
            go(0, 0, 0);
            walk(0.05, 30);
            between(5.2, 5.8, hit(5), "against it for a while");
            walk(0.015, 90);
            eq(6.5, hit(5), "against it for long");
            dry();
        }).then(390, () -> eq(6.5, hit(5), "19 s later")).then(20, () -> eq(5, hit(5), "after 20 s"));
        // 革の防具を4つとも同じ色に染めると、防御力が鉄の防具と同じになる / 革でも色がそろっていないと、効果が半分
        c("minecraft:tropical_fish", () -> armorOn(-1, 0)).then(2, () -> {
            eq(11, armor(), "not dyed");
            armorOn(0xFF0000, 0x00FF00);
        }).then(2, () -> {
            eq(11, armor(), "one of them different");
            armorOn(0xFF0000, 0xFF0000);
        }).then(2, () -> eq(15, armor(), "all red"));
        // しゃがむほど3段階に膨らみ、その間に殴られると破裂して、周りの敵を毒にして押し返す / 膨らんでいる間は足がとても遅い
        c("minecraft:pufferfish", () -> {
            lost(by(t), 1);
            hasnt(t, MobEffects.POISON, "without puffing up the enemy");
            sneak(21);
            yes(speed() < 0.5, "speed " + speed());
            lost(by(t), 1);
            n = left(t, MobEffects.POISON);
            yes(n > 0, "no poison at the first stage");
            t.removeAllEffects();
            t.setDeltaMovement(Vec3.ZERO);
            tick(1);
            eq(1, speed(), "speed after bursting");
            tick(62);
            lost(by(t), 1);
            yes(left(t, MobEffects.POISON) > n * 2, "no more poison at the third stage");
            yes(push(t) > 0.2, "isn't pushed back");
        });
        // 泳ぐと後ろに墨が残り、入った敵は自分を見失う / 陸では、殴られた時に薄い墨が残るだけになる（8秒に1回）
        c("minecraft:squid", () -> {
            for (int i = 0; i < 12; i++) walk(0.1, 1);
        }).then(1, () -> {
            water();
            go(-2, 0, 0);
            p.baseTick();
        });
        c2("minecraft:squid", 24, 0, () -> walk(0.12, 1), () -> {
            yes(targets(t, p), "lost sight without ink");
            t.setPos(at(-1, 0, 0));
        }).then(12, () -> {
            no(targets(t, p), "still sees the player");
            ((Mob) t).setTarget(p);
            no(targets(t, p), "finds the player at once");
        });
        // 水面から跳び出すたびに泳ぎが速くなる（3回まで重なる） / 10秒もぐったままだと元に戻る
        c("minecraft:dolphin", () -> {
            water();
            eq(1, swim(), "before");
            leap();
            eq(1.2, swim(), "one leap");
            leap();
            leap();
            eq(1.6, swim(), "three leaps");
            leap();
            eq(1.6, swim(), "four leaps");
            go(0, 0, 0);
            p.baseTick();
        }).then(203, () -> eq(1, swim(), "after ten seconds"));
        // 殴られて体力が3割を切ると3秒間倒れたふりをし、敵に忘れられて回復する（1分に1回） / その間は動けず、攻撃もできない
        c("minecraft:axolotl", () -> {
            p.setHealth(7);
            tick(1);
            p.setHealth(5);
            tick(1);
            yes(targets(t, p), "without being hit");
            p.setHealth(20);
            tick(1);
            lost(by(t), 15);
            tick(1);
            no(targets(t, p), "isn't forgotten");
            yes(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "can walk");
            eq(0, attack(), "attack");
        }).then(65, () -> {
            between(7.5, 10, p.getHealth(), "health after it");
            hasnt(p, MobEffects.MOVEMENT_SLOWDOWN, "afterwards the player");
            yes(attack() > 0, "can't attack afterwards");
            ((Mob) t).setTarget(p);
            p.setHealth(20);
            tick(1);
        }).then(40, () -> {
            ((Mob) t).setTarget(p);
            lost(by(t), 15);
            tick(1);
            yes(targets(t, p), "twice in a minute");
        });
        // 続けて殴った2体の敵が光でつながり、片方へのダメージの3割がもう片方にも入る（10秒） / 敵が1体だけだと、攻撃力+10%だけになる
        c("minecraft:guardian", () -> {
            a = foe(EntityType.VINDICATOR, 3, 3);
            hit(t, 5);
            hit(t, 5);
            eq(0, missing(a), "before it was hit");
            hit(a, 5);
            a.setHealth(a.getMaxHealth());
            hit(t, 10);
            eq(3, missing(a), "the other one");
            t.setHealth(t.getMaxHealth());
            hit(a, 10);
            eq(3, missing(t), "the other way round");
        }).then(210, () -> {
            a.setHealth(a.getMaxHealth());
            Probe.unlink(p);
            hit(t, 10);
            eq(0, missing(a), "after 10 s");
        });
        // 技キーで10秒間の縄張りを作り、中に入った敵の矢や魔法の弾を落とす（40秒に1回） / 縄張りは動かせず、外に出ると守られない
        c("minecraft:elder_guardian", () -> {
            use();
            shot = arrowFrom(t, 3, 0.2);
        }).then(2, () -> {
            no(shot.isAlive(), "an arrow inside");
            shot = arrowFrom(p, 3, 0.2);
            a = foe(EntityType.SKELETON, 12, 0);
            go(12, 0, 3);
            Arrow o = arrowFrom(a, 12, 0.2);
            i1 = null;
            v = o.position();
        }).then(2, () -> {
            yes(shot.isAlive(), "the player's own arrow");
            yes(!level.getEntitiesOfClass(Arrow.class, new AABB(v, v).inflate(1)).isEmpty(), "an arrow outside is gone too");
            go(0, 0, 0);
        }).then(200, () -> shot = arrowFrom(t, 3, 0.2)).then(2, () -> yes(shot.isAlive(), "after 10 s"));

        // ---- the undead
        // 悪い効果が自然に切れるたび、ハート1個ぶん回復する / 牛乳などで消した時は回復しない
        c("minecraft:zombie_villager", () -> {
            p.setHealth(10);
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 4));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 4));
        }).then(8, () -> {
            eq(12, p.getHealth(), "health");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
            p.removeAllEffects();
        }).then(4, () -> eq(12, p.getHealth(), "after milk"));
        // 満腹度が低いほど攻撃力が上がり（最大+35%）、空腹で体力が減らない / 満腹の間は攻撃力-5%（Lv.3でなくなる）
        c("minecraft:husk", () -> {
            p.getFoodData().setFoodLevel(20);
            eq(4.75, hit(5), "full");
            p.getFoodData().setFoodLevel(10);
            eq(5.875, hit(5), "half full");
            p.getFoodData().setFoodLevel(0);
            eq(6.75, hit(5), "starving");
            eq(0, took(p.damageSources().starve(), 1), "starving hurts");
        });
        // 水底を地上と同じ速さで歩け、水中でも掘る速さが落ちない / 上へ泳ぐのが少し遅くなる（Lv.3でなくなる）。歩く速さは ClientMoves
        c("minecraft:drowned", () -> {
            eq(1, dig(Blocks.STONE), "on land");
            water();
            p.setOnGround(true);
            eq(5, dig(Blocks.STONE), "under water (makes up for a fifth)");
            yes(Probe.sum(p, "slowrise") > 0 && Probe.sum(p, "seabed") > 0, "nothing for the client");
        });
        // 矢がなくても、骨を矢のかわりに撃てる / 骨の矢は威力-20%
        c("minecraft:skeleton", () -> {
            look(180, 0);
            yes(shoot() == null, "shoots with nothing");
            p.getInventory().add(new ItemStack(Items.BONE, 3));
            AbstractArrow x = shoot();
            yes(x != null, "no shot with a bone");
            eq(2, p.getInventory().countItem(Items.BONE), "bones left");
            if (x == null) return;
            eq(1.6, x.getBaseDamage(), "damage of a bone");
            yes(x.pickup != AbstractArrow.Pickup.ALLOWED, "a bone becomes an arrow");
            p.getInventory().add(new ItemStack(Items.ARROW, 3));
            x = shoot();
            eq(2, x.getBaseDamage(), "damage of an arrow");
            eq(2, p.getInventory().countItem(Items.BONE), "bones left with arrows");
            eq(2, p.getInventory().countItem(Items.ARROW), "arrows left");
        });
        // 地面に刺さった矢の周りが10秒間凍り、通った敵の足が遅くなる / 敵に直接当てた矢では凍らない
        c("minecraft:stray", () -> {
            arrow(t, 2, false);
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "hit directly the enemy");
            shot = new Arrow(level, p);
            shot.setPos(at(3, 1, 3));
            shot.setDeltaMovement(0, -1, 0);
            level.addFreshEntity(shot);
        }).then(15, () -> {
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "beside it the enemy");
            t.setPos(at(3, 0, 2));
        }).then(12, () -> {
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "not slowed on the ice");
        }).then(180, () -> t.removeAllEffects()).then(15, () -> hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "after 10 s the enemy"));
        // 剣で倒した敵が、まれに自分の頭を落とす（頭のあるモブだけ） / 剣以外で倒すと、落とす確率が半分
        c("minecraft:wither_skeleton", () -> {
            for (int i = 0; i < 300; i++) kill(EntityType.SKELETON);
            between(1, 19, items(Items.SKELETON_SKULL), "2.5% of 300 with bare hands");
            p.getInventory().clearContent();
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(zero).inflate(20))) e.discard();
            hold(Items.IRON_SWORD);
            for (int i = 0; i < 200; i++) kill(EntityType.SKELETON);
            between(1, 26, items(Items.SKELETON_SKULL), "skulls of 200");
            for (int i = 0; i < 40; i++) kill(EntityType.SPIDER);
            eq(0, items(Items.ZOMBIE_HEAD) + items(Items.CREEPER_HEAD), "other heads");
        });
        // 乗り物に乗ったまま水中を走れ、息も減らない / 降りている間は、息が2倍続くだけになる。速さは ClientMoves
        c("minecraft:skeleton_horse", () -> {
            t.setPos(at(5, 0, 6));
            deep();
            a = foe(EntityType.HORSE, 0, 0);
            ((Mob) a).setTarget(null);
            p.startRiding(a, true);
            p.setAirSupply(200);
        }).then(12, () -> {
            yes(p.getVehicle() == a, "fell off");
            eq(p.getMaxAirSupply(), p.getAirSupply(), "air");
            eq(a.getMaxAirSupply(), a.getAirSupply(), "air of the horse");
            p.setShiftKeyDown(true);
            p.rideTick();
            yes(p.getVehicle() == null, "can't get off");
            p.setShiftKeyDown(false);
            p.setAirSupply(200);
        }).then(4, () -> {
            yes(p.getAirSupply() < 200, "breathes on foot");
            p.stopRiding();
            Probe.takeOff(p);
            p.startRiding(a, true);
        }).then(5, () -> yes(p.getVehicle() == null, "stays on without the card"));
        // 眠っていない日数だけ攻撃力が上がる（1日+8%、3日まで） / ベッドで眠ると最初から
        c("minecraft:phantom", () -> {
            double[][] want = {{0, 5}, {1, 5.4}, {2, 5.8}, {3, 6.2}, {9, 6.2}};
            for (double[] w : want) {
                p.getStats().setValue(p, Stats.CUSTOM.get(Stats.TIME_SINCE_REST), (int) w[0] * 24000 + 10);
                eq(w[1], hit(5), w[0] + " days awake");
            }
            p.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
            eq(5, hit(5), "after sleeping");
        });
        // 殴られると、ペットと味方がその敵へ一斉に向かい、5秒間攻撃力が上がる / 自分から先に殴った敵には、続く時間が半分
        c("minecraft:zombified_piglin", () -> {
            a = friend(1, 2);
            lost(by(t), 1);
            yes(targets(a, t), "the pet stays calm");
            has(a, MobEffects.DAMAGE_BOOST, 5, "the pet");
            wear("minecraft:zombified_piglin");
            a.removeAllEffects();
            ((Mob) a).setTarget(null);
            hit(5);
            lost(by(t), 1);
            has(a, MobEffects.DAMAGE_BOOST, 2.5, "after the player started it the pet");
        });
        // 自分についている悪い効果の数だけ攻撃力が上がる（1つ+12%、3つまで） / 悪い効果がない時は、攻撃力+6%だけになる
        c("minecraft:zoglin", () -> {
            eq(5.3, hit(5), "well");
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 200));
            eq(5.3, hit(5), "with a good effect");
            p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 200));
            eq(5.6, hit(5), "one");
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200));
            p.addEffect(new MobEffectInstance(MobEffects.UNLUCK, 200));
            eq(6.8, hit(5), "three");
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 200));
            eq(6.8, hit(5), "four");
        });
        // 敵を殴ると、近くにいる別の2体へ黒い頭骨が飛ぶ（4秒に1回） / 敵が1体だけの時は攻撃力-5%（Lv.3でなくなる）
        c("minecraft:wither", () -> {
            eq(4.75, hit(5), "only one enemy");
            a = foe(EntityType.VINDICATOR, 1, 5);
            b = foe(EntityType.VINDICATOR, 1, -5);
            tick(1);
            eq(5, hit(5), "three enemies");
            t.setHealth(t.getMaxHealth());
        }).then(25, () -> {
            yes(missing(a) > 0 && missing(b) > 0, "the others lost " + missing(a) + " and " + missing(b));
            eq(0, missing(t), "the one that was hit got one as well");
        });

        // ---- monsters
        // しゃがむと、高さ1マスのすきまを通れる / すきまの中では攻撃力-20%。通りぬけるのは ClientMoves
        c("minecraft:cave_spider", () -> p.setShiftKeyDown(true)).then(4, () -> {
            no(p.getPose() == Pose.SWIMMING, "lies down in the open");
            for (int z = -1; z <= 1; z++) for (int x = 1; x <= 3; x++) block(x, 1, z, Blocks.STONE);
            t.setPos(at(3, 0, 3));
        }).then(4, () -> {
            yes(p.getPose() == Pose.SWIMMING, "pose " + p.getPose());
            yes(p.getBbHeight() < 0.7, "height " + p.getBbHeight());
            go(2, 0, 0);
        }).then(4, () -> {
            yes(p.getPose() == Pose.SWIMMING, "pose in the gap " + p.getPose());
            eq(4, hit(5), "in the gap");
            go(0, 0, 0);
            p.setShiftKeyDown(false);
        }).then(4, () -> {
            no(p.getPose() == Pose.SWIMMING, "doesn't get up");
            eq(5, hit(5), "outside");
        });
        // 石の壁に向かってしゃがむと、厚さ3マスまで通り抜ける（10秒に1回） / 石の仲間だけ。抜けた先が空いていないと使えない
        c("minecraft:silverfish", () -> {
            t.setPos(at(12, 0, 5));
            for (int x = 1; x <= 3; x++) wall(x, Blocks.STONE);
            tick(40);
            between(0, 0.01, Math.abs(p.getX() - at(0, 0, 0).x), "without crouching");
            sneak(40);
            eq(at(4, 0, 0).x, p.getX(), "behind three blocks");
            go(0, 0, 0);
            tick(40);
            eq(at(0, 0, 0).x, p.getX(), "twice at once");
            again();
            wall(4, Blocks.STONE);
            tick(40);
            eq(at(0, 0, 0).x, p.getX(), "four blocks");
            wall(3, Blocks.AIR);
            wall(4, Blocks.AIR);
            wall(2, Blocks.OAK_PLANKS);
            tick(40);
            eq(at(0, 0, 0).x, p.getX(), "through wood");
            wall(2, Blocks.LAVA);
            tick(40);
            eq(at(0, 0, 0).x, p.getX(), "into lava");
            wall(2, Blocks.AIR);
        });
        // エンダーパールで傷つかず、投げた真珠がときどき戻る / エンダーマンに狙われやすくなる
        c("minecraft:endermite", () -> {
            for (int i = 0; i < 200; i++) {
                var e = new EntityTeleportEvent.EnderPearl(p, p.getX(), p.getY(), p.getZ(), new ThrownEnderpearl(level, p), 5, BlockHitResult.miss(p.position(), Direction.UP, p.blockPosition()));
                MinecraftForge.EVENT_BUS.post(e);
                if (e.getAttackDamage() > 0) bad("a pearl hurts");
            }
            between(35, 90, items(Items.ENDER_PEARL), "pearls back of 200");
            a = foe(EntityType.ENDERMAN, 5, 3);
            ((Mob) a).setTarget(null);
        });
        c2("minecraft:endermite", 62, 0, () -> {
            // many chances at the one moment every three seconds
            if (level.getGameTime() % 60 == 0) tick(40);
        }, () -> yes(targets(a, p), "endermen don't care"));
        // 体力が満タンの時の回復が、追加の体力としてたまる（ハート3個まで） / 火のダメージを受けると全部溶ける
        long[] since = new long[1];
        c("minecraft:slime", () -> {
            p.setHealth(18);
            p.heal(1);
            eq(0, p.getAbsorptionAmount(), "while hurt");
            p.setHealth(20);
            p.heal(4);
            eq(4, p.getAbsorptionAmount(), "extra health");
            p.heal(4);
            eq(6, p.getAbsorptionAmount(), "at most");
            took(p.damageSources().inFire(), 1);
            eq(0, p.getAbsorptionAmount(), "after fire");
            p.setHealth(20);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 110));
            since[0] = level.getGameTime();
        }).then(105, () -> {
            // one each time the clock passes a multiple of 50: two or three, depending on when it began
            long now = level.getGameTime(), least = (now - 1) / 50 - since[0] / 50, most = now / 50 - (since[0] - 1) / 50;
            float got = p.getAbsorptionAmount();
            yes(got >= least && got <= most && got >= 2, "from regeneration: wanted " + least + " to " + most + ", got " + got);
            Probe.takeOff(p);
            eq(0, p.getAbsorptionAmount(), "without the card");
        });
        // 燃えた時・おぼれた時・体力が減った時に、持っている薬から合う物を自動で飲む（20秒に1回） / 薬を実際に使う。持っていないと能力なし
        c("minecraft:witch", () -> p.setHealth(5)).then(25, () -> {
            eq(5, p.getHealth(), "without potions");
            p.setHealth(20);
            p.getInventory().add(potion(Potions.FIRE_RESISTANCE));
            p.getInventory().add(potion(Potions.HEALING));
            p.getInventory().add(potion(Potions.WATER_BREATHING));
        }).then(25, () -> {
            eq(3, p.getInventory().countItem(Items.POTION), "potions while well");
            p.setSecondsOnFire(4);
        }).then(25, () -> {
            yes(p.hasEffect(MobEffects.FIRE_RESISTANCE), "burns on");
            eq(2, p.getInventory().countItem(Items.POTION), "potions after the fire");
            eq(1, p.getInventory().countItem(Items.GLASS_BOTTLE), "bottles");
            p.clearFire();
            p.setHealth(5);
        }).then(25, () -> {
            eq(5, p.getHealth(), "twice in 20 s");
            again();
        }).then(25, () -> {
            eq(9, p.getHealth(), "health");
            p.setHealth(20);
            again();
            deep();
        }).then(2, () -> p.setAirSupply(60)).then(25, () -> yes(p.hasEffect(MobEffects.WATER_BREATHING), "drowns"));
        // 矢が当たった敵を少し浮かせ、浮いている敵への矢のダメージ+25% / 近くで殴る攻撃力-5%（Lv.3でなくなる）
        c("minecraft:shulker", () -> {
            t.setOnGround(true);
            eq(4, arrow(t, 4, false), "on the ground");
            yes(t.hasEffect(MobEffects.LEVITATION), "isn't lifted");
            t.setOnGround(false);
            eq(5, arrow(t, 4, false), "in the air");
            eq(4.75, hit(5), "a blow");
        });
        // 近くで戦いの音がするほど怒りがたまり、満タンで技キーを押すと、壁も防具も通す衝撃波を撃つ / 怒りがたまるほど視界が暗くなる
        c("minecraft:warden", () -> {
            use();
            eq(0, missing(t), "without rage");
            for (int i = 0; i < 3; i++) hit(1);
            tick(1);
            hasnt(p, MobEffects.DARKNESS, "with little rage the player");
            for (int i = 0; i < 12; i++) hit(1);
            tick(1);
            yes(p.hasEffect(MobEffects.DARKNESS), "sees as well as ever");
            for (int x = 1; x < 3; x++) wall(x, Blocks.STONE);
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.LEGS}) t.setItemSlot(s, new ItemStack(s == EquipmentSlot.CHEST ? Items.IRON_CHESTPLATE : Items.IRON_LEGGINGS));
            t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(11);
            t.setHealth(t.getMaxHealth());
            use();
            eq(14, missing(t), "through wall and armor");
            t.setHealth(t.getMaxHealth());
            again();
            use();
            eq(0, missing(t), "twice");
        });
        // 技キーで結晶を置き、光が届く間は体力が少しずつ回復する（1分に1回） / 結晶を壊されるとハート2個のダメージ
        c("minecraft:ender_dragon", () -> {
            t.setPos(at(20, 0, 5));
            p.setHealth(5);
            use();
        }).then(125, () -> {
            between(7, 9, p.getHealth(), "in the light");
            n = p.getHealth();
            for (int y = 0; y < 4; y++) for (int z = -3; z <= 3; z++) block(1, y, z, Blocks.STONE);
        }).then(90, () -> {
            eq(n, p.getHealth(), "behind a wall");
            t.setPos(at(3, 0, 1));
            p.setHealth(20);
        }).then(100, () -> eq(16, p.getHealth(), "after it broke"));

        // ---- nether
        // しゃがんでいる間、手に持った生の食べ物や原石が1つずつ焼ける / 水や雨にぬれている間は、焼ける速さが半分
        c("minecraft:blaze", () -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 3))).then(60, () -> {
            eq(0, items(Items.COOKED_BEEF), "standing");
            p.setShiftKeyDown(true);
        }).then(85, () -> {
            eq(2, items(Items.COOKED_BEEF), "crouching for four seconds");
            eq(1, items(Items.BEEF), "raw ones left");
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 1));
        }).then(45, () -> {
            eq(1, items(Items.IRON_INGOT), "iron");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 2));
        }).then(45, () -> {
            eq(2, items(Items.OAK_LOG), "neither food nor ore");
            p.setShiftKeyDown(false);
            tick(1);
            p.setShiftKeyDown(true);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHICKEN, 2));
            water();
        }).then(60, () -> eq(2, items(Items.CHICKEN), "in the water after 3 s")).then(25, () -> eq(1, items(Items.CHICKEN), "in the water after 4 s"));
        // ジャンプするたびに熱がたまり（5回まで）、次の一撃で敵を燃やしながら放つ / 2秒立ち止まると冷める
        c("minecraft:magma_cube", () -> {
            eq(5, hit(5), "cold");
            for (int i = 0; i < 2; i++) ForgeHooks.onLivingJump(p);
            eq(6.2, hit(5), "two jumps");
            yes(t.isOnFire(), "doesn't burn");
            eq(5, hit(5), "used up");
            for (int i = 0; i < 9; i++) ForgeHooks.onLivingJump(p);
            eq(8, hit(5), "nine jumps");
            for (int i = 0; i < 5; i++) ForgeHooks.onLivingJump(p);
            tick(45);
            eq(5, hit(5), "after standing still");
        });
        // 飛んできた矢や火の玉をタイミングよく殴ると、撃った相手へはね返す / 空振りすると、その弾のダメージ+20%
        c("minecraft:ghast", () -> {
            t.setPos(at(8, 0, 0));
            arrowFrom(t, 5, 1);
        }).then(10, () -> {
            yes(missing(p) > 0, "the arrow doesn't even hit");
            p.setHealth(20);
            p.invulnerableTime = 0;
            arrowFrom(t, 5, 1);
        }).then(2, () -> swing()).then(20, () -> {
            eq(0, missing(p), "the player");
            yes(missing(t) > 0, "didn't fly back");
        }).then(40, () -> {
            eq(5, took(shotBy(t), 5), "long after a blow");
            swing();
        }).then(14, () -> {
            eq(6, took(shotBy(t), 5), "right after a miss");
            eq(5, took(by(t), 5), "a blow after a miss");
        });
        // 溶岩のそばで体を温めると、離れてからも同じ時間だけ足が速い（30秒まで） / 寒い場所では足の速さ-5%（Lv.3でなくなる）
        c("minecraft:strider", () -> {
            eq(1, speed(), "cold");
            block(2, -1, 2, Blocks.LAVA);
        }).then(80, () -> {
            eq(1.2, speed(), "warm");
            block(2, -1, 2, Blocks.STONE);
            for (int y = -14; y < -1; y++) for (int x = -3; x < 6; x++) for (int z = -3; z < 6; z++) block(x, y, z, Blocks.AIR);
        }).then(40, () -> eq(1.2, speed(), "two seconds later")).then(80, () -> {
            eq(1, speed(), "later still");
            biome("snowy_plains");
            eq(0.95, speed(), "in the snow");
        });
        // 殴られて吹き飛ばされた勢いをため、次の一撃で敵をその分だけ吹き飛ばす / 10秒使わないと勢いが消える
        c("minecraft:hoglin", () -> {
            n = shove();
            p.knockback(0.8, 1, 0);
            m = shove();
            yes(m > n + 0.3, "pushed by " + m + " instead of " + n);
            eq(n, shove(), "the next one");
            p.knockback(0.8, 1, 0);
        }).then(205, () -> eq(n, shove(), "after 10 s"));
        // 金インゴットを持って技キーを押すと、ピグリンの品物に変わる（30秒に1回） / 何が出るか選べない
        c("minecraft:piglin", () -> {
            use();
            eq(0, allItems(), "without gold");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 3));
            use();
            eq(2, p.getInventory().countItem(Items.GOLD_INGOT), "gold left");
            yes(allItems() > 2, "nothing for it");
            use();
            eq(2, p.getInventory().countItem(Items.GOLD_INGOT), "twice at once");
        });
        // チェストや樽の近くで戦うと攻撃力+20% / 離れると効果が半分
        c("minecraft:piglin_brute", () -> {
            eq(5.5, hit(5), "nothing to guard");
            block(5, 0, 3, Blocks.BARREL);
        }).then(22, () -> {
            eq(6, hit(5), "by a barrel");
            go(20, 0, 0);
        }).then(22, () -> eq(5.5, hit(5), "far away"));

        // ---- people
        // 技キーで、行商人の店をどこでも開ける（1日1回） / 値段が2割高い
        c("minecraft:wandering_trader", () -> {
            use();
            yes(p.containerMenu instanceof MerchantMenu, "no shop: " + p.containerMenu);
            if (!(p.containerMenu instanceof MerchantMenu x)) return;
            yes(x.getOffers().size() >= 5, x.getOffers().size() + " offers");
            int more = 0;
            for (var o : x.getOffers()) {
                int base = o.getBaseCostA().getCount();
                eq(base + Math.round(base * 0.2), o.getCostA().getCount(), "price of " + o.getResult());
                more += o.getCostA().getCount() - base;
            }
            // buying something works
            var o = x.getOffers().get(0);
            p.getInventory().add(new ItemStack(Items.EMERALD, 64));
            x.getSlot(0).set(new ItemStack(Items.EMERALD, 64));
            x.setSelectionHint(0);
            ItemStack got = x.getSlot(2).getItem();
            yes(got.is(o.getResult().getItem()), "sells " + got + " instead of " + o.getResult());
            x.getSlot(2).onTake(p, got.copy());
            eq(64 - o.getCostA().getCount(), x.getSlot(0).getItem().getCount(), "emeralds left");
            p.closeContainer();
            use();
            no(p.containerMenu instanceof MerchantMenu, "twice a day");
        });
        // 鉄インゴットを使うと、ハート2個ぶん回復する（5秒に1回） / 満腹による自然回復が4分の1減る（Lv.3でなくなる）
        c("minecraft:iron_golem", () -> {
            click(Items.IRON_INGOT, 3);
            eq(3, p.getMainHandItem().getCount(), "ingots while well");
            p.setHealth(10);
            click();
            eq(14, p.getHealth(), "health");
            click();
            eq(14, p.getHealth(), "twice at once");
            eq(2, p.getMainHandItem().getCount(), "ingots left");
            p.setHealth(10);
            p.heal(1);
            eq(11, p.getHealth(), "healing of another kind");
            var rule = level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION);
            rule.set(true, level.getServer());
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(6);
            for (int i = 0; i < 10 && p.getHealth() == 11; i++) p.getFoodData().tick(p);
            rule.set(false, level.getServer());
            eq(11.75, p.getHealth(), "from a full stomach (1 without the card)");
        }).then(101, () -> {
            p.setHealth(10);
            click();
            eq(14, p.getHealth(), "after 5 s");
        });
        // 雪玉を続けて当てるほど、次の雪玉が強くなる（5回まで） / 外すと最初から
        c("minecraft:snow_golem", () -> {
            float last = 0;
            for (int i = 1; i <= 5; i++) {
                float now = snowball();
                yes(now > last, "snowball " + i + " does " + now + " after " + last);
                last = now;
            }
            eq(last, snowball(), "the sixth");
            ForgeEventFactory.onProjectileImpact(new Snowball(level, p), new BlockHitResult(p.position(), Direction.UP, zero.below(), false));
            yes(snowball() < last / 3, "after a miss");
        });
        // 20秒以内に続けて敵を倒すほど、落とし物が増えやすくなる（5体まで） / 20秒あくと最初から
        c("minecraft:pillager", () -> {
            kill();
            eq(0, looting(), "after one");
            kill();
            n = looting();
            yes(n > 0, "after two");
            for (int i = 0; i < 3; i++) kill();
            m = looting();
            yes(m > n, "after five " + m);
            for (int i = 0; i < 5; i++) kill();
            eq(m, looting(), "after ten");
        }).then(390, () -> eq(m, looting(), "19 s later")).then(20, () -> eq(0, looting(), "after 20 s"));
        // 敵を倒してから2秒以内に別の敵を殴ると、その一撃+50% / 倒した後の2秒間、受けるダメージ+15%
        c("minecraft:vindicator", () -> {
            eq(5, hit(5), "before");
            eq(5, took(by(t), 5), "taken before");
            kill();
            eq(7.5, hit(5), "right after");
            eq(5, hit(5), "the second one");
            eq(5.75, took(by(t), 5), "taken after");
            kill();
        }).then(42, () -> {
            eq(5, hit(5), "after two seconds");
            eq(5, took(by(t), 5), "taken after two seconds");
        });
        // 技キーで、見ている敵の良い効果をはがして自分のものにする（15秒に1回） / 良い効果のない敵には空振りになる
        c("minecraft:evoker", () -> {
            t.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 400, 1));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400));
            use();
            has(p, MobEffects.DAMAGE_BOOST, 20, "the player");
            hasnt(p, MobEffects.WEAKNESS, "the player");
            hasnt(t, MobEffects.DAMAGE_BOOST, "the enemy");
            yes(t.hasEffect(MobEffects.WEAKNESS), "takes the bad ones away too");
            p.removeAllEffects();
            again();
            use();
            yes(p.getActiveEffects().isEmpty(), "something out of nothing");
            t.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 400));
            use();
            hasnt(p, MobEffects.DAMAGE_BOOST, "right after a miss the player");
        });
        // 厚さ2マスまでの壁のむこうにいる敵も殴れる / 壁ごしの一撃は威力-30%
        c("minecraft:vex", () -> {
            hold(Items.IRON_SWORD);
            look(0, 8);
        }).then(20, () -> n = attack()).then(20, () -> {
            wall(1, Blocks.STONE);
            wall(2, Blocks.STONE);
            t.setPos(at(3, 0, 0));
            t.setHealth(t.getMaxHealth());
            t.invulnerableTime = 0;
            Vanilla.throughWall(p, t.getId());
            eq(n * 0.7, missing(t), "through two blocks, " + n + " without a wall");
        }).then(20, () -> {
            t.setHealth(t.getMaxHealth());
            t.invulnerableTime = 0;
            wall(3, Blocks.STONE);
            t.setPos(at(4, 0, 0));
            Vanilla.throughWall(p, t.getId());
            eq(0, missing(t), "through three blocks");
            for (int x = 1; x < 4; x++) wall(x, Blocks.AIR);
            t.setPos(at(3, 0, 0));
            Vanilla.throughWall(p, t.getId());
            eq(0, missing(t), "without a wall this way");
        });
        // 走っている間、葉や草を突き破って進める / 畑の作物も踏み荒らす
        c("minecraft:ravager", () -> {
            wall(1, Blocks.OAK_LEAVES);
            block(2, 0, 2, Blocks.OAK_LEAVES);
            tick(1);
            yes(there(1, 0, 0, Blocks.OAK_LEAVES), "without running");
            running();
            yes(there(1, 0, 0, Blocks.AIR) && there(1, 1, 0, Blocks.AIR), "leaves in the way");
            yes(there(2, 0, 2, Blocks.OAK_LEAVES), "leaves beside the way");
            wall(1, Blocks.STONE);
            running();
            yes(there(1, 0, 0, Blocks.STONE), "breaks stone");
            block(0, -1, 0, Blocks.FARMLAND);
            block(0, 0, 0, Blocks.WHEAT);
            p.setSprinting(false);
            tick(1);
            yes(there(0, 0, 0, Blocks.WHEAT), "tramples while walking");
            Probe.untrampled(p);
            running();
            no(there(0, 0, 0, Blocks.WHEAT), "leaves the field alone");
        });
    }

    private void scratch(int times, int z) {
        for (int i = 0; i < times; i++) ForgeHooks.onLeftClickBlock(p, zero.offset(1, 0, z), Direction.WEST, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
    }

    /** Lets go of a bow drawn all the way. */
    private AbstractArrow shoot() {
        ItemStack bow = new ItemStack(Items.BOW);
        p.setItemInHand(InteractionHand.MAIN_HAND, bow);
        for (AbstractArrow x : level.getEntitiesOfClass(AbstractArrow.class, new AABB(zero).inflate(40))) x.discard();
        bow.getItem().releaseUsing(bow, level, p, 72000 - 25);
        var got = level.getEntitiesOfClass(AbstractArrow.class, new AABB(zero).inflate(40));
        return got.isEmpty() ? null : got.get(0);
    }

    private double shove() {
        t.setDeltaMovement(Vec3.ZERO);
        t.setOnGround(true);
        hit(1);
        return push(t);
    }
}
