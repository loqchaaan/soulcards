package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.Resonance;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import com.dragon.soulcards.game.Vanilla;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Every hidden combo from 0.10.0 on and every resonance, measured against the agreed list (mob-traits, コンボ・ごほうび・共鳴の案). */
final class SpecCombos extends Spec {
    static final Set<Combo> COMBOS = EnumSet.noneOf(Combo.class);
    static final Set<Resonance> RESONANCES = EnumSet.noneOf(Resonance.class);

    SpecCombos(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, false);
    }

    private SoulData d() {
        return SoulStore.get(p);
    }

    private void wearAll(Card... cards) {
        for (int i = 0; i < SoulData.SLOTS; i++) Souls.equip(p, i, null);
        for (int i = 0; i < cards.length; i++) {
            if (!d().owns(cards[i])) Souls.grant(p, cards[i], false);
            Souls.equip(p, i, cards[i]);
        }
        Probe.reset(p);
        p.setHealth(20);
        p.getFoodData().setFoodLevel(10);
        tick(1);
        p.setHealth(p.getMaxHealth());
    }

    private Case combo(Combo k, Runnable what) {
        COMBOS.add(k);
        return c(k.a.id, () -> {
            wearAll(k.a, k.b);
            d().combos.remove(k);
            Probe.ready(p, k.id);
            what.run();
        });
    }

    private Case res(Resonance r, Runnable what, String... ids) {
        RESONANCES.add(r);
        return c(ids[0], () -> {
            Card[] cards = java.util.Arrays.stream(ids).map(Card::byId).toArray(Card[]::new);
            // two of them are not enough
            wearAll(cards[0], cards[1]);
            yes(Resonance.of(d()) == null && r.cards(d()) == 2, r + " with two cards");
            wearAll(cards);
            yes(Resonance.of(d()) == r, "these make " + Resonance.of(d()) + ", not " + r);
            Probe.ready(p, r.id);
            what.run();
        });
    }

    private void found(Combo k, boolean yet) {
        yes(d().combos.contains(k) == yet, k + (yet ? " isn't found" : " is found without having done anything"));
    }

    private Arrow arrowFrom(double x) {
        Arrow a = new Arrow(level, t);
        a.setPos(at(x, 1, 0));
        a.setDeltaMovement(-1, 0, 0);
        a.setNoGravity(true);
        level.addFreshEntity(a);
        return a;
    }

    private void snowball() {
        ForgeEventFactory.onProjectileImpact(new Snowball(level, p), new EntityHitResult(t));
    }

    private FishingHook hook;
    private ItemStack fish;

    private void cast() {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        if (p.fishing != null) p.fishing.discard();
        hook = new FishingHook(p, level, 0, 0);
        hook.setPos(at(4, 1.8, -2));
        hook.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(hook);
    }

    private void caught() {
        fish = new ItemStack(Items.COD);
        MinecraftForge.EVENT_BUS.post(new ItemFishedEvent(List.of(fish), 1, hook));
    }

    private int froglights() {
        return items(Items.OCHRE_FROGLIGHT) + items(Items.PEARLESCENT_FROGLIGHT) + items(Items.VERDANT_FROGLIGHT);
    }

    private void again() {
        Probe.forgetWaitingOnly(p);
    }

    private void drinkMilk() {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MILK_BUCKET));
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600));
        p.startUsingItem(InteractionHand.MAIN_HAND);
        p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        p.stopUsingItem();
    }

    /** How many of so many blows come to nothing. */
    private int missedBlows(int n, String skill) {
        int none = 0;
        for (int i = 0; i < n; i++) {
            Probe.ready(p, skill);
            if (took(by(t), 2) == 0) none++;
        }
        return none;
    }

    @Override
    void cases() {
        combos();
        otherMods();
        resonances();
    }

    private void combos() {
        // ワープすると、元いた場所が1秒後に爆発する（半径3マス、敵だけ、地形は無傷）
        combo(Combo.LEFT_BEHIND, () -> {
            t.setPos(at(1.6, 0, 0));
            a = foe(EntityType.VINDICATOR, -4.5, 0);
            use();
            yes(p.position().distanceTo(at(0, 0, 0)) > 5, "didn't warp: " + p.position().distanceTo(at(0, 0, 0)));
            eq(0, missing(t), "at once");
        }).then(26, () -> {
            yes(missing(t) >= 3, "no blast: " + missing(t));
            eq(0, missing(a), "four and a half blocks away");
            eq(0, missing(p), "the player");
            yes(level.getBlockState(zero.below()).is(Blocks.STONE), "a hole");
            found(Combo.LEFT_BEHIND, true);
        });
        // 毛の鎧が抜け落ちてから3秒以内の一撃が2倍
        combo(Combo.WOLF_IN_WOOL, () -> {
            Probe.wool(p);
            eq(5, hit(5), "with the wool on");
            eq(2, took(by(t), 4), "the wool");
            found(Combo.WOLF_IN_WOOL, false);
            eq(10, hit(5), "right after");
            eq(5.5, hit(5), "the second hit: only what the wolf does alone");
            found(Combo.WOLF_IN_WOOL, true);
            Probe.wool(p);
            took(by(t), 4);
        }).then(64, () -> eq(5.5, hit(5), "after three seconds"));
        // 5秒休むと、次の10秒は横っ飛びに待ち時間がなくなる
        combo(Combo.HARE_AND_TORTOISE, () -> {
            Vanilla.sidestep(p, 1);
            yes(push(p) > 0.5, "no hop at all");
            p.setDeltaMovement(Vec3.ZERO);
            Vanilla.sidestep(p, 1);
            yes(push(p) < 0.1, "hops again without a rest");
            Probe.still(p, 100);
            tick(1);
            for (int i = 0; i < 4; i++) {
                p.setDeltaMovement(Vec3.ZERO);
                Vanilla.sidestep(p, 1);
                yes(push(p) > 0.5, "hop " + i + " after a rest");
            }
            found(Combo.HARE_AND_TORTOISE, true);
            n = 1;
        });
        // never still, so there is no new rest
        c2(Combo.HARE_AND_TORTOISE.a.id, 206, 0, () -> walk((n = -n) * 0.1, 1), () -> {
            Vanilla.sidestep(p, 1);
            p.setDeltaMovement(Vec3.ZERO);
            Vanilla.sidestep(p, 1);
            yes(push(p) < 0.1, "hops without waiting after more than ten seconds");
        });
        // 牛乳を飲んでも、良い効果は消えずに残る（悪い効果だけ消える）
        combo(Combo.WITCH_MILK, () -> {
            drinkMilk();
            yes(p.hasEffect(MobEffects.REGENERATION) && p.hasEffect(MobEffects.MOVEMENT_SPEED), "the good ones are gone");
            hasnt(p, MobEffects.WEAKNESS, "the player");
        }).then(3, () -> {
            found(Combo.WITCH_MILK, true);
            wearAll(Combo.WITCH_MILK.a);
            drinkMilk();
            yes(p.getActiveEffects().isEmpty(), "milk without the witch");
        });
        // 金ブロックを持って物々交換すると、12回分の品物がまとめて出る
        combo(Combo.BLACK_MARKET, () -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 2));
            use();
            eq(1, p.getMainHandItem().is(Items.GOLD_INGOT) ? p.getMainHandItem().getCount() : 0, "an ingot as before");
            found(Combo.BLACK_MARKET, false);
            p.getInventory().clearContent();
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(zero).inflate(20))) e.discard();
            again();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_BLOCK, 1));
            use();
            eq(0, items(Items.GOLD_BLOCK), "the block");
            yes(allItems() >= 12, "only " + allItems() + " things");
            found(Combo.BLACK_MARKET, true);
            wearAll(Combo.BLACK_MARKET.a);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_BLOCK, 1));
            use();
            eq(1, items(Items.GOLD_BLOCK), "without the trader the block");
        });
        // 墨に入って自分を見失った敵が、8秒間光って見える
        combo(Combo.GLOWING_INK, () -> {
            water();
            go(-3, 0, 0);
            p.baseTick();
            t.setPos(at(-2, 0, 1));
        });
        c2(Combo.GLOWING_INK.a.id, 24, 0, () -> walk(0.12, 1), () -> {
            yes(t.hasEffect(MobEffects.GLOWING), "doesn't glow");
            between(6, 8.1, left(t, MobEffects.GLOWING), "for how long");
            no(((Mob) t).getTarget() == p, "hasn't lost the player");
            found(Combo.GLOWING_INK, true);
        });
        // 燃えている敵を丸のみすると、カエルあかりが1個手に入る（色は場所の気候で変わる）
        combo(Combo.FROGLIGHT, () -> {
            t.setHealth(6);
            use();
            eq(0, froglights(), "one that doesn't burn");
            for (String b : new String[]{"plains", "desert", "snowy_plains"}) {
                biome(b);
                instead(EntityType.VINDICATOR).setHealth(6);
                t.setSecondsOnFire(5);
                again();
                use();
                no(t.isAlive(), "not swallowed in " + b);
            }
            eq(1, items(Items.OCHRE_FROGLIGHT), "temperate");
            eq(1, items(Items.PEARLESCENT_FROGLIGHT), "warm");
            eq(1, items(Items.VERDANT_FROGLIGHT), "cold");
            found(Combo.FROGLIGHT, true);
        });
        // 燃えている敵に雪玉を当てると、火が消えて湯気がはじける（半径3マス、ハート3個分、敵が自分を見失う）
        combo(Combo.STEAM, () -> {
            a = foe(EntityType.VINDICATOR, 3, 2.5);
            b = foe(EntityType.VINDICATOR, 8, 0);
            snowball();
            eq(1, missing(t), "one that doesn't burn");
            eq(0, missing(a), "the one beside it");
            t.setHealth(24);
            t.setSecondsOnFire(5);
            snowball();
            no(t.isOnFire(), "still burns");
            yes(missing(t) >= 6, "the one hit: " + missing(t));
            eq(6, missing(a), "the one beside it, with steam");
            eq(0, missing(b), "five blocks away");
            no(((Mob) t).getTarget() == p || ((Mob) a).getTarget() == p, "still see the player");
            found(Combo.STEAM, true);
        });
        // 衝撃波が当たると、2本目が近くの別の敵へ跳ね返る（威力は半分）
        combo(Combo.ECHO, () -> {
            a = foe(EntityType.VINDICATOR, 4, 4);
            Probe.noise(p, 100);
            use();
            eq(14, missing(t), "the first");
        }).then(10, () -> {
            eq(7, missing(a), "the second");
            eq(14, missing(t), "the first was hit once more");
            found(Combo.ECHO, true);
        });
        // 結晶を置いている間、しゃがんでワープすると、64マス以内ならどこからでも結晶のそばへ戻る
        combo(Combo.HOMECOMING, () -> {
            t.setPos(at(3, 0, 6));
            Skills.use(p, Combo.HOMECOMING.a);
            go(22, 0, 0);
            Skills.use(p, Combo.HOMECOMING.b);
            // standing: as far as the player looks
            yes(p.position().distanceTo(at(3, 0, 0)) > 8, "came home without crouching");
            found(Combo.HOMECOMING, false);
            go(22, 0, 0);
            again();
            Probe.ready(p, "enderman");
            p.setShiftKeyDown(true);
            Skills.use(p, Combo.HOMECOMING.b);
            yes(p.position().distanceTo(at(3, 0, 0)) < 4, "didn't come home: " + p.position().subtract(at(0, 0, 0)));
            yes(level.noCollision(p), "stuck");
            found(Combo.HOMECOMING, true);
        });
        // 矢や火の玉を打ち返すと、火の玉が2発追加で飛ぶ
        combo(Combo.THREEFOLD, () -> {
            t.setPos(at(8, 0, 0));
            arrowFrom(5);
        }).then(2, () -> swing()).then(20, () -> {
            eq(0, missing(p), "the player");
            yes(missing(t) >= 5 && t.isOnFire(), "no balls of fire: " + missing(t) + " " + t.isOnFire());
            found(Combo.THREEFOLD, true);
        });
        // 悪い効果が自然に切れると、5分間、村人の取引が安くなる（20分に1回）
        combo(Combo.THANKS, () -> {
            MinecraftForge.EVENT_BUS.post(new MobEffectEvent.Expired(p, new MobEffectInstance(MobEffects.REGENERATION, 0)));
        }).then(3, () -> {
            hasnt(p, MobEffects.HERO_OF_THE_VILLAGE, "after a good effect the player");
            MinecraftForge.EVENT_BUS.post(new MobEffectEvent.Expired(p, new MobEffectInstance(MobEffects.POISON, 0)));
        }).then(3, () -> {
            has(p, MobEffects.HERO_OF_THE_VILLAGE, 300, "the player");
            found(Combo.THANKS, true);
            eq(24000, SoulStore.get(p).cooldown(Combo.THANKS.id, level.getGameTime()) + 2, "waits");
            p.removeAllEffects();
            MinecraftForge.EVENT_BUS.post(new MobEffectEvent.Expired(p, new MobEffectInstance(MobEffects.POISON, 0)));
        }).then(3, () -> hasnt(p, MobEffects.HERO_OF_THE_VILLAGE, "twice in 20 minutes the player"));
        // 荷袋の中身も「荷の重み」に数えて、攻撃力の上限が+25%→+35%になる
        combo(Combo.TWO_LOADS, () -> {
            eq(5, hit(5), "with nothing");
            for (int i = 0; i < 36; i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT));
            yes(hit(5) >= 6.25, "all pockets full, the bag empty");
            found(Combo.TWO_LOADS, false);
            Probe.fillBag(p, 9);
            eq(6.75, hit(5), "everything full");
            found(Combo.TWO_LOADS, true);
            for (int i = 10; i < 36; i++) p.getInventory().items.set(i, ItemStack.EMPTY);
            yes(hit(5) > 5, "10 of 36 and a full bag");
            for (int i = 0; i < 36; i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT));
            wearAll(Combo.TWO_LOADS.b);
            eq(6.25, hit(5), "the mule alone");
            Probe.emptyBag(p);
        });
        // 死んだふりから起き上がると、周り8マスの敵が驚いて4秒逃げる
        combo(Combo.GETTING_UP, () -> {
            tick(1);
            lost(by(t), 15);
            tick(1);
            n = dist();
        }).then(56, () -> {
            yes(dist() < n + 0.6, "runs before the player gets up: " + dist());
            n = dist();
        }).then(50, () -> {
            yes(dist() > n + 1.2, "doesn't run away: " + n + " -> " + dist());
            found(Combo.GETTING_UP, true);
        });
        // 「入れ食い」で続けて3匹釣ると、3匹目が必ず宝になる
        combo(Combo.DRIVE, () -> {
            water();
            cast();
        }).then(3, () -> {
            caught();
            eq(1, fish.getCount(), "the first");
            cast();
        }).then(3, () -> {
            caught();
            eq(1, fish.getCount(), "the second");
            found(Combo.DRIVE, false);
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(zero).inflate(20))) e.discard();
            p.getInventory().clearContent();
            cast();
        }).then(3, () -> {
            caught();
            eq(0, fish.getCount(), "the third is a fish");
            found(Combo.DRIVE, true);
            p.getInventory().clearContent();
            eq(1, allItems(), "treasure");
            cast();
        }).then(3, () -> {
            caught();
            eq(1, fish.getCount(), "the fourth");
            hook.discard();
        });
    }

    private void otherMods() {
        // 滑って敵にぶつかると、ハサミがもう一度挟む（追加でハート2個分、1回の滑りで3体まで）
        combo(Combo.SHELL_AND_CLAWS, () -> {
            t.setPos(at(0.8, 0, 0));
            for (int i = 0; i < 3; i++) foe(EntityType.VINDICATOR, 0.8, i * 0.1);
            MinecraftForge.EVENT_BUS.post(new ShieldBlockEvent(p, by(t), 5));
            p.setSprinting(true);
            tick(1);
        }).then(8, () -> {
            float each = Balance.SLIDE_DAMAGE[0];
            int plain = 0, more = 0;
            for (Mob e : level.getEntitiesOfClass(Mob.class, new AABB(zero).inflate(12))) {
                if (Math.abs(missing(e) - each) < 0.1) plain++;
                if (Math.abs(missing(e) - each - 4) < 0.1) more++;
            }
            yes(more == 3 && plain == 1, more + " pinched, " + plain + " only hit");
            found(Combo.SHELL_AND_CLAWS, true);
        });
        // にらんで止めた敵が凍りつく。次の一撃で砕けて、周り3マスの敵にも同じダメージの半分が入る
        combo(Combo.FROST_STATUE, () -> {
            a = foe(EntityType.VINDICATOR, 3, 2.5);
            hit(1);
            eq(0, missing(a), "before the look");
            tick(Balance.GAZE[0] + 2);
            yes(stone(t), "isn't stopped");
            yes(t.getTicksFrozen() > 0, "isn't frozen");
            eq(5, hit(5), "the statue");
            eq(2.5, missing(a), "the one beside it");
            found(Combo.FROST_STATUE, true);
            hit(5);
            eq(2.5, missing(a), "a second time");
        });
        // 4マス以上の高さからゆっくり落ちて敵の真上に来ると、一気に急降下して踏みつける（高さに応じてハート3〜8個分、10秒に1回）
        combo(Combo.AMBUSH, () -> {
            t.setPos(at(0, 0, 0));
            falling(8, 4);
            yes(Probe.on(p, "dive"), "doesn't dive");
            go(0, 2.4, 0);
        }).then(3, () -> {
            between(7.8, 9.5, missing(t), "from six blocks above");
            eq(0, missing(p), "the player");
            found(Combo.AMBUSH, true);
            t.setHealth(24);
            falling(8, 4);
            no(Probe.on(p, "dive"), "twice in ten seconds");
            Probe.reset(p);
            Probe.ready(p, Combo.AMBUSH.id);
            falling(5, 4);
            no(Probe.on(p, "dive"), "from three blocks above");
        });
        // ハチミツを飲むと、怒ったハチの影が3匹出て、近くの敵を追って刺す（20秒に1回）
        combo(Combo.HONEY_THIEF, () -> {
            eat(Items.HONEY_BOTTLE);
            eq(3, Probe.pals(p, "bee"), "bees");
            eat(Items.HONEY_BOTTLE);
            eq(3, Probe.pals(p, "bee"), "bees after a second bottle");
            found(Combo.HONEY_THIEF, true);
        }).then(60, () -> yes(missing(t) >= 2, "nobody is stung"));
        // 柱が立っている間、矢を当てた敵に柱から雷の筋が飛ぶ（ハート2個分、近くの1体にも移る）
        combo(Combo.LIGHTNING_ROD, () -> {
            a = foe(EntityType.VINDICATOR, 5, 2);
            b = foe(EntityType.VINDICATOR, 5, 5);
            eq(3, arrow(t, 3, false), "without the pillar");
            found(Combo.LIGHTNING_ROD, false);
            use();
            eq(7, arrow(t, 3, false), "with it");
            eq(4, missing(a) + missing(b), "one more");
            found(Combo.LIGHTNING_ROD, true);
        });
        // 角の薬を使い切ると、声まねで1回分だけ塗り直される（1回の薬につき1度）
        combo(Combo.LAST_DROP, () -> {
            p.getInventory().add(PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WEAKNESS));
            use();
            int n = 0;
            for (int i = 0; i < 7; i++) {
                t.removeAllEffects();
                hit(1);
                if (t.hasEffect(MobEffects.WEAKNESS)) n++;
                tick(1);
            }
            eq(Balance.HORN_HITS[0] + 1, n, "hits from one potion");
            found(Combo.LAST_DROP, true);
        });
        // アンデッドを倒すと、血が満タンになる
        combo(Combo.HELL_HATCH, () -> {
            kill(EntityType.VINDICATOR);
            yes(d().blood < d().bloodMax(), "full after someone living");
            d().blood = 0;
            kill(EntityType.HUSK);
            eq(d().bloodMax(), d().blood, "blood");
            found(Combo.HELL_HATCH, true);
        });
        // 腹がいっぱいになると、中身が自宅のチェストへ送られる（5分に1回）
        combo(Combo.BOTTOMLESS_MAIL, () -> {
            block(4, 0, -4, Blocks.BARREL);
            p.setRespawnPosition(level.dimension(), zero.offset(2, 0, -2), 0, true, false);
            List<Item> all = BuiltInRegistries.ITEM.stream().skip(1).limit(27).toList();
            for (Item i : all.subList(0, 26)) d().belly.add(new ItemStack(i, 2));
        }).then(25, () -> {
            eq(26, d().belly.size(), "sent before it was full");
            d().belly.add(new ItemStack(Items.DIAMOND, 2));
        }).then(25, () -> {
            eq(0, d().belly.size(), "still in the belly");
            int n = 0;
            if (level.getBlockEntity(zero.offset(4, 0, -4)) instanceof BarrelBlockEntity c) for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
            eq(54, n, "in the barrel");
            found(Combo.BOTTOMLESS_MAIL, true);
            p.setRespawnPosition(level.dimension(), null, 0, false, false);
        });
        // 狩り印の付いた敵には、噛みつく幻が24マス先まで届き、待ち時間が半分になる
        combo(Combo.WOLF_MAW, () -> {
            t.setPos(at(20, 0, 0));
            look(0, 1);
            swing();
        }).then(40, () -> {
            eq(0, missing(t), "one without the mark, 20 blocks away");
            t.setPos(at(3, 0, 0));
            hit(1);
            t.setPos(at(20, 0, 0));
            t.setHealth(24);
            Probe.forgetWaitingOnly(p);
            swing();
            between(75, 80, Probe.waiting(p, Combo.WOLF_MAW.b), "waits");
        }).then(45, () -> {
            yes(missing(t) >= 6, "no bite: " + missing(t));
            found(Combo.WOLF_MAW, true);
        });
        // 着地の爆発のあと、小さな爆発が周りに3つ散る（近くの敵を優先）
        combo(Combo.PARENT_AND_CHILD, () -> {
            t.setPos(at(6.3, 0, 0));
            land(6);
            eq(0, missing(t), "the big one reaches that far");
            p.setHealth(p.getMaxHealth());
        }).then(26, () -> {
            yes(missing(t) >= 5, "no small ones: " + missing(t));
            eq(0, missing(p), "the player");
            found(Combo.PARENT_AND_CHILD, true);
        });
        // 炎と氷の息を続けて当てると、敵にひびが入り、5秒間受けるダメージ+30%（ボスは+15%）
        combo(Combo.CRACKED, () -> {
            eq(5, hit(5), "before");
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            p.setShiftKeyDown(false);
            found(Combo.CRACKED, true);
            eq(6.5, hit(5), "cracked");
            eq(6.5, arrow(t, 5, false), "an arrow");
            t.setHealth(24);
            t.invulnerableTime = 0;
            t.hurt(p.damageSources().generic(), 5);
            eq(6.5, missing(t), "from someone else");
        }).then(130, () -> eq(5, hit(5), "after five seconds"));
    }

    private void resonances() {
        // 後ろ8マス以内に敵が来ると、音と印で分かる。その敵への最初の一撃+30%
        res(Resonance.WILD_SENSE, () -> {
            a = foe(EntityType.VINDICATOR, -4, 0);
            b = foe(EntityType.VINDICATOR, -11, 0);
        }, "minecraft:cow", "minecraft:goat", "minecraft:pig").then(8, () -> {
            eq(5, hit(t, 5), "one in front");
            eq(6.5, hit(a, 5), "one behind");
            eq(5, hit(a, 5), "the same again");
            eq(5, hit(b, 5), "eleven blocks behind");
        });
        // 空の下で走りながら跳ぶたびに足が速くなる（5回まで、最大+25%）。止まると消える
        res(Resonance.TAILWIND, () -> {
            ForgeHooks.onLivingJump(p);
            tick(1);
            eq(1, speed(), "a jump without running");
            p.setSprinting(true);
            for (int i = 0; i < 3; i++) ForgeHooks.onLivingJump(p);
            p.setSprinting(false);
            tick(1);
            eq(1.15, speed(), "three jumps");
            p.setSprinting(true);
            for (int i = 0; i < 6; i++) ForgeHooks.onLivingJump(p);
            p.setSprinting(false);
            tick(1);
            eq(1.25, speed(), "nine jumps");
            tick(14);
            eq(1, speed(), "after standing still");
        }, "exoticbirds:pigeon", "alexsmobs:crow", "exoticbirds:woodpecker");
        // 水中で攻撃を受けた時、4回に1回、魚の影が代わりに受ける（3秒に1回まで）
        res(Resonance.SHOAL, () -> {
            eq(0, missedBlows(60, Resonance.SHOAL.id), "on land");
            water();
            between(28, 75, missedBlows(200, Resonance.SHOAL.id), "of 200 in water");
            Probe.ready(p, Resonance.SHOAL.id);
            for (int i = 0; i < 200 && took(by(t), 2) > 0; i++) ;
            int none = 0;
            for (int i = 0; i < 50; i++) if (took(by(t), 2) == 0) none++;
            eq(0, none, "again within three seconds");
        }, "minecraft:cod", "minecraft:tropical_fish", "minecraft:salmon");
        // 水から出た後も15秒間、「水の中だけ」の技が陸で効く
        res(Resonance.HIGH_TIDE, () -> {
            eq(1.2, attackSpeed(), "dry");
            water();
            eq(1.4, attackSpeed(), "in water");
            dry();
            no(p.isInWater(), "is still in water");
            eq(1.4, attackSpeed(), "just out of it");
        }, "alexsmobs:orca", "minecraft:squid", "minecraft:glow_squid").then(280, () -> eq(1.4, attackSpeed(), "after 14 seconds")).then(30, () -> eq(1.2, attackSpeed(), "after 15 seconds"));
        // 殴るたびに羽虫が1匹たまり、5匹になると一斉に刺す（ハート3個分と短い毒）
        res(Resonance.SWARM, () -> {}, "minecraft:silverfish", "minecraft:cave_spider", "minecraft:bee");
        c2("minecraft:silverfish", 4, 2, () -> {
            eq(1, hit(1), "one of the first four");
            hasnt(t, MobEffects.POISON, "too early the enemy");
        }, () -> {
            eq(7, hit(1), "the fifth");
            yes(t.hasEffect(MobEffects.POISON), "no poison");
        }).then(2, () -> eq(1, hit(1), "the sixth"));
        // 昼の空の下か暑い場所で5秒じっとすると体が温まり、60秒間、攻撃力と足の速さ+10%
        res(Resonance.BASKING, () -> {
            Probe.still(p, 90);
            tick(1);
            eq(5, hit(5), "not long enough");
            Probe.still(p, 100);
            tick(2);
            eq(5.5, hit(5), "warm");
            eq(1.1, speed(), "speed");
            Probe.reset(p);
            night();
            Probe.still(p, 100);
            tick(2);
            eq(5, hit(5), "at night");
            biome("desert");
            Probe.still(p, 100);
            tick(2);
            eq(5.5, hit(5), "at night in the desert");
            day();
        }, "minecraft:turtle", "minecraft:frog", "minecraft:axolotl");
        // 倒した敵の影が起き上がり、近くの別の敵を1回だけ殴る（ハート2個半分、6秒に1回）
        res(Resonance.RISING_SHADOW, () -> kill(), "minecraft:skeleton", "minecraft:stray", "minecraft:zombie_villager").then(30, () -> {
            eq(5, missing(t), "the shadow");
            kill();
        }).then(30, () -> eq(5, missing(t), "again within six seconds"));
        // 夜か暗い場所で、近接攻撃が5回に1回すり抜ける（3秒に1回まで）
        res(Resonance.TRANSLUCENT, () -> {
            eq(0, missedBlows(60, Resonance.TRANSLUCENT.id), "in the light of day");
            night();
            between(18, 65, missedBlows(200, Resonance.TRANSLUCENT.id), "of 200 at night");
            int none = 0;
            for (int i = 0; i < 60; i++) {
                Probe.ready(p, Resonance.TRANSLUCENT.id);
                if (took(shotBy(t), 2) == 0) none++;
            }
            eq(0, none, "arrows");
            day();
        }, "alexsmobs:soul_vulture", "goety:necromancer_servant", "goety:reaper_servant");
        // 自分が殴った敵に、味方とペットの攻撃が5秒間+20%
        res(Resonance.FOCUS, () -> {
            a = friend(2, 2);
            t.hurt(by(a), 5);
            eq(5, missing(t), "before");
            hit(1);
            t.setHealth(24);
            t.invulnerableTime = 0;
            t.hurt(by(a), 5);
            eq(6, missing(t), "after");
        }, "minecraft:villager", "minecraft:witch", "minecraft:wandering_trader").then(104, () -> {
            t.setHealth(24);
            t.invulnerableTime = 0;
            t.hurt(by(a), 5);
            eq(5, missing(t), "after five seconds");
        });
        // ワープした後3秒以内に受ける最初のダメージが半分（真珠でもよい、8秒に1回）
        res(Resonance.WAVERING, () -> {
            eq(4, took(by(t), 4), "without a warp");
            use();
            eq(2, took(by(t), 4), "after one");
            eq(4, took(by(t), 4), "the second hit");
            Probe.ready(p, "enderman");
            use();
            eq(4, took(by(t), 4), "another warp within eight seconds");
            Probe.ready(p, Resonance.WAVERING.id);
            ForgeEventFactory.onEnderPearlLand(p, p.getX(), p.getY(), p.getZ(), new net.minecraft.world.entity.projectile.ThrownEnderpearl(level, p), 5, new EntityHitResult(t));
        }, "enderman", "minecraft:endermite", "minecraft:shulker").then(4, () -> {
            eq(2, took(by(t), 4), "after a pearl");
            Probe.ready(p, "enderman");
            Probe.ready(p, Resonance.WAVERING.id);
            use();
        }).then(64, () -> eq(4, took(by(t), 4), "more than three seconds later"));
        // 燃えている敵を倒すと、近くの敵2体に火が移る
        res(Resonance.LEAPING_FLAME, () -> {
            a = foe(EntityType.VINDICATOR, 4, 2);
            b = foe(EntityType.VINDICATOR, 5, -3);
            kill();
            no(t.isOnFire() || a.isOnFire() || b.isOnFire(), "from one that didn't burn");
            Mob z = foe(EntityType.HUSK, 4, 1);
            z.setSecondsOnFire(5);
            z.hurt(p.damageSources().playerAttack(p), 1000);
            z.discard();
            eq(2, (t.isOnFire() ? 1 : 0) + (a.isOnFire() ? 1 : 0) + (b.isOnFire() ? 1 : 0), "burning");
        }, "minecraft:strider", "minecraft:piglin", "minecraft:piglin_brute");
        // 技キーの技を使うと、ほかのカードの待ち時間が20%縮む
        res(Resonance.FLOW, () -> {
            Card wall = Card.byId("goety:totemic_wall"), bomb = Card.byId("goety:totemic_bomb");
            Skills.use(p, wall);
            eq(400, Probe.waiting(p, wall), "the first");
            Skills.use(p, bomb);
            eq(320, Probe.waiting(p, wall), "the first after the second");
            eq(240, Probe.waiting(p, bomb), "the second");
        }, "goety:totemic_wall", "goety:totemic_bomb", "goety:doppelganger");
        // 2秒止まっていると、吹き飛ばされず、受けるダメージ-15%
        res(Resonance.UNMOVED, () -> {
            Probe.still(p, 0);
            eq(10, took(by(t), 10), "just stopped");
            no(ForgeHooks.onLivingKnockBack(p, 1, 1, 0).isCanceled(), "can't be pushed");
            Probe.still(p, 40);
            eq(8.5, took(by(t), 10), "after two seconds");
            yes(ForgeHooks.onLivingKnockBack(p, 1, 1, 0).isCanceled(), "can be pushed");
        }, "minecraft:iron_golem", "minecraft:snow_golem", "goety:redstone_cube");
        // 体力が半分を切ると吠えて、周り8マスの敵が3秒すくむ（1分に1回、ボスには効かない）
        res(Resonance.ROAR, () -> {
            a = foe(EntityType.VINDICATOR, 12, 0);
            b = foe(EntityType.RAVAGER, 5, 3);
            tick(1);
            lost(by(t), 6);
            tick(1);
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "with more than half the enemy");
            lost(by(t), 6);
            tick(1);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 3, "the enemy");
            hasnt(a, MobEffects.MOVEMENT_SLOWDOWN, "twelve blocks away one");
            t.removeAllEffects();
            p.setHealth(20);
            tick(1);
            lost(by(t), 12);
            tick(1);
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "twice in a minute the enemy");
        }, "creeper", "minecraft:slime", "minecraft:magma_cube");
        // the last one: is everything here?
        c("spider", () -> {
            Set<Combo> left = EnumSet.allOf(Combo.class);
            left.removeAll(COMBOS);
            left.removeAll(List.of(Combo.BOMB_EGG, Combo.ELECTRIC_FLOAT, Combo.TREASURE_TONGUE, Combo.BLOOD_CRADLE));
            yes(left.isEmpty() && Combo.values().length == 30, "no test for " + left);
            yes(RESONANCES.size() == 14 && Resonance.values().length == 14, "resonances tested: " + RESONANCES);
        });
    }
}
