package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Probe;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Cards of all mods for which day, night, rain, the sky or the depth of a cave matter. Under the open sky, one after the other. */
class SpecSky extends Spec {
    SpecSky(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, false);
    }

    /** Something solid above the player and the enemy. */
    private void shelter() {
        for (int x = -4; x <= 6; x++) for (int z = -4; z <= 4; z++) block(x, 5, z, Blocks.STONE);
        tick(1);
    }

    /** Down in the rock. */
    private void cave() {
        for (int x = -3; x <= 6; x++) for (int z = -3; z <= 3; z++) block(x, -13, z, Blocks.STONE);
        go(0, -12, 0);
        t.setPos(at(3, -12, 0));
        tick(1);
    }

    private void fair() {
        weather(false, false);
        day();
    }

    @Override
    void cases() {
        // ---- vanilla
        // 甘い実の茂み・クモの巣・粉雪に足を取られず、傷つかない / 昼は足の速さ-3%（Lv.3でなくなる）
        c("minecraft:fox", () -> {
            fair();
            eq(0.97, speed(), "speed by day");
            night();
            eq(1, speed(), "speed by night");
            eq(0, took(p.damageSources().sweetBerryBush(), 1), "thorns");
            block(0, 0, 0, Blocks.COBWEB);
            p.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new net.minecraft.world.phys.Vec3(0.25, 0.05, 0.25));
        }).then(2, () -> {
            eq(0, p.stuckSpeedMultiplier.length(), "held back by the web");
            block(0, 0, 0, Blocks.AIR);
            block(0, 0, 0, Blocks.POWDER_SNOW);
            p.setTicksFrozen(100);
        }).then(3, () -> eq(0, p.getTicksFrozen(), "frozen"));
        // 朝になるたび性格が変わる（怒りん坊＝攻撃、心配性＝足の速さ、遊び好き＝跳躍、のんき＝防御） / どの性格になるか選べない
        c("minecraft:panda", () -> {
            int last = -1;
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (int day = 40; day < 52; day++) {
                level.setDayTime(day * 24000L + 100);
                tick(1);
                int is = Probe.mood(p);
                yes(is != last, "the same as yesterday");
                seen.add(last = is);
                eq(is == 0 ? 6.25 : 5, hit(5), "attack in mood " + is);
                eq(is == 1 ? 1.15 : 1, speed(), "speed in mood " + is);
                eq(is == 2 ? 30 : 0, Probe.sum(p, "jump"), "jump in mood " + is);
                eq(is == 3 ? 4 : 0, armor(), "armor in mood " + is);
                level.setDayTime(day * 24000L + 23000);
                yes(Probe.mood(p) == is, "changes at night");
            }
            eq(4, seen.size(), "moods in 12 days");
            day();
        });
        // 時間で効果が変わる（朝＝掘る速さ、昼＝作物の収穫、夕方＝経験値） / 夜は攻撃力-5%（Lv.3でなくなる）
        c("minecraft:villager", () -> {
            double[][] want = {{1000, 1.3, 0, 0, 5}, {7000, 1, 50, 0, 5}, {11500, 1, 0, 50, 5}, {18000, 1, 0, 0, 4.75}};
            for (double[] w : want) {
                level.setDayTime((long) w[0]);
                tick(1);
                eq(w[1], dig(Blocks.STONE), "digging at " + w[0]);
                eq(w[2], Probe.sum(p, "cropmore"), "crops at " + w[0]);
                eq(w[3], Probe.sum(p, "xp"), "experience at " + w[0]);
                eq(w[4], hit(5), "attack at " + w[0]);
            }
            level.setDayTime(7000);
            block(1, 0, 2, Blocks.WHEAT);
            level.setBlock(zero.offset(1, 0, 2), ((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(7), 2 | 16);
            for (int i = 0; i < 40; i++) net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(level, net.minecraft.world.level.GameType.SURVIVAL, p, zero.offset(1, 0, 2));
            between(8, 32, items(Items.WHEAT), "more wheat from 40 plants");
            day();
        });
        // 暗い場所でしゃがむと、その場に明かりを残せる（5個まで） / 殴られると、明かりが10秒間全部消える
        c("minecraft:glow_squid", () -> {
            fair();
            p.setShiftKeyDown(true);
            tick(40);
            eq(0, Probe.lamps(p), "lamps in the light");
            night();
            tick(40);
            eq(1, Probe.lamps(p), "lamps");
            yes(level.getBlockState(zero).is(Blocks.LIGHT), "no light");
        }).then(5, () -> {
            Probe.forgetWaitingOnly(p);
            tick(40);
            eq(1, Probe.lamps(p), "lamps where it is light now");
            go(8, 0, 0);
            tick(40);
            eq(2, Probe.lamps(p), "lamps further on");
        }).then(5, () -> {
            p.setShiftKeyDown(false);
            lost(by(t), 1);
            no(level.getBlockState(zero).is(Blocks.LIGHT) || level.getBlockState(zero.offset(8, 0, 0)).is(Blocks.LIGHT), "still light after a blow");
        }).then(180, () -> no(level.getBlockState(zero).is(Blocks.LIGHT), "light again too early")).then(35, () -> {
            yes(level.getBlockState(zero).is(Blocks.LIGHT) && level.getBlockState(zero.offset(8, 0, 0)).is(Blocks.LIGHT), "still dark after 10 s");
            p.setShiftKeyDown(true);
        }).then(5, () -> {
            Probe.forgetWaitingOnly(p);
            go(16, 0, 0);
            tick(40);
        }).then(5, () -> {
            Probe.forgetWaitingOnly(p);
            go(24, 0, 0);
            tick(40);
        }).then(5, () -> {
            Probe.forgetWaitingOnly(p);
            go(16, 0, 7);
            tick(40);
        }).then(5, () -> {
            Probe.forgetWaitingOnly(p);
            go(4, 0, 7);
            tick(40);
            eq(5, Probe.lamps(p), "at most");
            Probe.takeOff(p);
            no(level.getBlockState(zero.offset(8, 0, 0)).is(Blocks.LIGHT), "light without the card");
            p.setShiftKeyDown(false);
            day();
        });
        // ---- Alex's Mobs
        // 壁を登れて、暗い場所で攻撃に毒が付く / 明るい場所では攻撃力-5%（Lv.3でなくなる）
        c("alexsmobs:centipede_head", () -> {
            fair();
            yes(Probe.sum(p, "climb") > 0, "can't climb"); // ClientSmoke
            yes(hit(5) < 4.9, "in the light");
            hasnt(t, MobEffects.POISON, "in the light the enemy");
            night();
            eq(5, hit(5), "in the dark");
            yes(t.hasEffect(MobEffects.POISON), "no poison in the dark");
        });
        // 致死ダメージを体力1で耐える（5分に1回）。爆発ダメージ減 / 明るい場所では防御力-1（Lv.3でなくなる）
        c("alexsmobs:cockroach", () -> {
            fair();
            yes(armorChange() < 0, "armor in the light");
            night();
            eq(0, armorChange(), "armor in the dark");
            yes(took(p.damageSources().explosion(null, t), 5) < 4, "blast");
            yes(die() && p.getHealth() == 1, "survived with " + p.getHealth());
            no(die(), "survives twice");
        }).then(5900, () -> no(die(), "survives again too early")).then(120, () -> yes(die(), "not after five minutes"));
        // 攻撃で体力を回復。5回当てるまでためて一気に使える / 日光の下では回復量が半分
        c("alexsmobs:soul_vulture", () -> {
            night();
            p.setHealth(10);
            for (int i = 0; i < 4; i++) hit(1);
            eq(10, p.getHealth(), "after 4 hits");
            hit(1);
            n = p.getHealth() - 10;
            yes(n > 0, "nothing after 5 hits");
        }).then(110, () -> {
            day();
            p.setHealth(10);
            for (int i = 0; i < 5; i++) hit(1);
            eq(n / 2, p.getHealth() - 10, "in daylight");
        });
        // 見つめた敵へワシの幻が飛んで攻撃する / 空の見えない場所では威力が半分
        c("alexsmobs:bald_eagle", () -> {
            fair();
            cave();
        }).then(60, () -> {
            eq(3, missing(t), "in a cave");
            Probe.forgetWaitingOnly(p);
            t.setHealth(t.getMaxHealth());
            go(0, 0, 0);
            t.setPos(at(3, 0, 0));
        }).then(60, () -> yes(missing(t) >= 4, "the eagle did " + missing(t)));
        // 攻撃で短い出血を与える / 明るい場所では発動率が半分
        c("alexsmobs:frilled_shark", () -> {
            night();
            hit(1);
        }).then(70, () -> between(1, 6, missing(t), "one hit in all")).then(1, () -> {
            n = Probe.chance(p, "hit", t);
            fair();
            m = Probe.chance(p, "hit", t);
            eq(n / 2, m, "chance in the light, in the dark it is " + n);
        });
        // 見つめた壁の奥の鉱石が光って見える / 地下でない場所では、光る回数が半分
        c("alexsmobs:underminer", () -> {
            fair();
            cave();
        }).then(70, () -> {
            no(did("every"), "sees ore where there is none");
            for (int y = -13; y < -9; y++) block(4, y, 0, Blocks.STONE);
            block(5, -11, 0, Blocks.IRON_ORE);
        }).then(70, () -> yes(did("every"), "doesn't see the ore"));
        // ニンジンを食べると再生と攻撃力アップ / 昼間は移動速度-3%（Lv.3でなくなる）
        c("alexsmobs:bunfungus", () -> {
            fair();
            yes(speed() < 0.99, "by day");
            night();
            eq(1, speed(), "at night");
            eat(Items.CARROT);
            yes(p.hasEffect(MobEffects.REGENERATION) && p.hasEffect(MobEffects.DAMAGE_BOOST), "the carrot does nothing");
        });
        // しゃがみ続けると小雨を呼ぶ（1日1回） / 跳躍力がほんの少し下がる（Lv.3でなくなる）
        c("alexsmobs:rain_frog", () -> {
            fair();
            yes(Probe.sum(p, "jump") < 0, "jumps as high as ever"); // ClientSmoke
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            yes(level.getLevelData().isRaining(), "no rain");
            yes(com.dragon.soulcards.game.SoulStore.get(p).cooldown("alexsmobs:rain_frog", level.getGameTime()) > 23000, "ready again before the next day");
            fair();
        });

        // ---- Exotic Birds
        // 昼の間、運が少し上がる / 最大体力ハート半分減少（Lv.3でなくなる）
        c("exoticbirds:gouldianfinch", () -> {
            fair();
            eq(19, health(), "health");
            yes(luck() > 0, "by day");
            night();
            eq(0, luck(), "at night");
        });
        // 夜や暗い場所で、近くの敵の輪郭が見える / 明るい場所では、見える距離が半分
        c("exoticbirds:owl", () -> {
            fair();
            a = foe(EntityType.VINDICATOR, 18, 0);
        }).then(10, () -> a.removeAllEffects()).then(130, () -> {
            yes(t.hasEffect(MobEffects.GLOWING), "nobody close by by day");
            hasnt(a, MobEffects.GLOWING, "by day the one far away");
            night();
        }).then(130, () -> yes(t.hasEffect(MobEffects.GLOWING) && a.hasEffect(MobEffects.GLOWING), "not at night"));
        // 倒れる時に1回だけよみがえり、10秒間姿が消える / 10分に1回。昼は体力1割でのよみがえりになる
        c("exoticbirds:twilight_phoenix", () -> {
            night();
            yes(die(), "no second life");
            eq(6, p.getHealth(), "at night");
            has(p, MobEffects.INVISIBILITY, 10, "the player");
            Probe.reset(p);
            day();
            yes(die(), "no second life by day");
            eq(2, p.getHealth(), "by day");
        }).then(11900, () -> no(die(), "again before ten minutes")).then(110, () -> yes(die(), "not after ten minutes"));
        // 倒れる時に1回だけよみがえり、砂嵐で周りの敵の目をくらます / 10分に1回。雨の中では効果が半分
        c("exoticbirds:desert_phoenix", () -> {
            fair();
            yes(die() && p.getHealth() >= 4, "no second life");
            yes(t.hasEffect(MobEffects.BLINDNESS) && ((Mob) t).getTarget() == null, "the enemy sees");
            Probe.reset(p);
            weather(true, false);
            yes(die(), "no second life in the rain");
            eq(3, p.getHealth(), "back in the rain with");
            fair();
        });

        // ---- Aquaculture
        // 暗い水中でも見通せる / 日中の砂漠で空腹が少し減りやすい（Lv.3でなくなる）
        c("aquaculture:bayad", () -> {
            fair();
            hasnt(p, MobEffects.NIGHT_VISION, "on land the player");
            eq(1, hunger(), "hunger in the plains");
            biome("desert");
            yes(hunger() > 1.1, "hunger in the desert " + hunger());
            night();
            eq(1, hunger(), "hunger in the desert at night");
            water();
            yes(p.hasEffect(MobEffects.NIGHT_VISION), "blind in water");
        });
        // 夜の水中で敵に見つかりにくい / 昼は効果が半分
        c("aquaculture:blackfish", () -> {
            night();
            eq(1, seen(), "at night on land");
            water();
            yes(seen() < 0.7, "at night in water " + seen());
            day();
            eq(0.75, seen(), "by day in water");
        });
        // 雨や嵐の間、水中で攻撃力が上がる / 雨でない時は効果が半分
        c("aquaculture:pollock", () -> {
            fair();
            water();
            eq(5.5, hit(5), "fair weather");
            weather(true, false);
            yes(hit(5) > 5.3, "rain");
            dry();
            eq(5, hit(5), "rain on land");
            fair();
        });
        // 夜、受けるダメージ-10%。体がほのかに光る / 昼は効果が半分
        c("aquaculture:starshell_turtle", () -> {
            fair();
            eq(9.5, took(by(t), 10), "by day");
            hasnt(p, MobEffects.GLOWING, "by day the player");
            night();
            eq(9, took(by(t), 10), "at night");
            yes(p.hasEffect(MobEffects.GLOWING), "doesn't glow");
        });
        // 頭上がふさがった場所で移動速度が上がる / 開けた場所では効果が半分
        c("aquaculture:synodontis", () -> {
            fair();
            eq(1.1, speed(), "in the open");
            shelter();
        }).then(10, () -> yes(speed() > 1.1, "under a roof " + speed()));

        // ---- Goblin Traders
        // 地下で敵を倒すと、まれに思わぬ品を落とす。リンゴを食べた時の回復が増える / 殴られると、ごく短い間動きが止まることがある
        c("goblintraders:goblin_trader", () -> {
            fair();
            yes(extraFood(Items.APPLE) >= 1, "apple");
            eq(0, extraFood(Items.BREAD), "bread");
            for (int i = 0; i < 100; i++) kill(EntityType.SILVERFISH);
            eq(0, allItems(), "finds above ground");
            cave();
            for (int i = 0; i < 200; i++) {
                Mob z = foe(EntityType.SILVERFISH, 2, 2);
                z.hurt(p.damageSources().playerAttack(p), 100);
                z.discard();
            }
            between(3, 120, allItems(), "finds of 200 kills in a cave");
            boolean stuck = false;
            for (int i = 0; i < 80 && !stuck; i++) {
                lost(by(t), 0.1F);
                stuck = speed() < 0.05;
            }
            yes(stuck, "never stops when hit");
        }).then(15, () -> eq(1, speed(), "half a second later"));

        // ---- Goety
        // 敵を殴ってから3秒間、空中でもう一度ジャンプできる / 昼の空の下で殴った時は、跳べる時間が半分  (the jump itself: ClientSmoke)
        c("goety:vampire_bat", () -> {
            night();
            no(Probe.bitten(p), "wings without a bite");
            hit(1);
            yes(Probe.bitten(p), "no wings after a bite");
        }).then(55, () -> yes(Probe.bitten(p), "gone before 3 s")).then(8, () -> {
            no(Probe.bitten(p), "still there after 3 s");
            day();
            hit(1);
            yes(Probe.bitten(p), "no wings by day");
        }).then(25, () -> yes(Probe.bitten(p), "gone before 1.5 s by day")).then(8, () -> no(Probe.bitten(p), "still there after 1.5 s by day"));
        // 狙った敵を追う間は姿が薄くなり、最初の一撃で呪いを与える / 光の強い場所では姿が消えない
        c("goety:hostile_black_wolf", this::night).then(10, () -> {
            yes(p.hasEffect(MobEffects.INVISIBILITY), "seen while hunting");
            hit(1);
            yes(t.hasEffect(MobEffects.WITHER) || t.hasEffect(MobEffects.WEAKNESS), "no curse");
            t.removeAllEffects();
            Probe.forgetWaiting(p);
            hit(1);
            yes(t.getActiveEffects().isEmpty(), "a curse with the second hit");
            p.removeAllEffects();
            fair();
            Probe.attackedLongAgo(p);
        }).then(10, () -> hasnt(p, MobEffects.INVISIBILITY, "in the light the player"));
        // 攻撃で敵がときどきけいれんする。雷雨の間は足が速い / 晴れの日は発動しにくい
        c("goety:stormhound", () -> {
            fair();
            eq(1, speed(), "in fair weather");
            n = Probe.chance(p, "hit", t);
            weather(true, true);
            yes(speed() > 1.1, "in a storm " + speed());
            m = Probe.chance(p, "hit", t);
            yes(n > 0 && m > n && m < 1, "chance in fair weather " + n + ", in a storm " + m);
            boolean twitched = false;
            for (int i = 0; i < 30 && !twitched; i++) {
                Probe.forgetWaiting(p);
                hit(1);
                twitched = stone(t);
            }
            yes(twitched, "never twitches");
            fair();
        });
        // 弓を引ききると、矢が近くの敵へ小さく放電する / 雨が降っていない日は放電の範囲が狭い
        c("goety:rattled_servant", () -> {
            fair();
            a = foe(EntityType.VINDICATOR, 3, 2);
            b = foe(EntityType.VINDICATOR, 3, -5);
            arrow(t, 2, false);
            eq(0, missing(a), "a weak shot");
            arrow(t, 2, true);
            yes(missing(a) > 0, "no spark");
            eq(0, missing(b), "far away in fair weather");
            Probe.forgetWaiting(p);
            weather(true, false);
            arrow(t, 2, true);
            yes(missing(b) > 0, "far away in the rain");
            fair();
        });
        // クロスボウの装填が速くなる / 昼の空の下では効果が半分
        c("goety:hostile_skeleton_pillager", () -> {
            night();
            eq(0, Probe.sum(p, "draw"), "without a crossbow");
            hold(Items.CROSSBOW);
            yes(Probe.sum(p, "draw") > 0, "at night"); // the drawing itself: CardTests.eatingEnds
            day();
            eq(20, Probe.sum(p, "draw"), "by day");
        });
        // 屋根のある場所で、氷の息が強くなる / 屋外では威力が下がる
        c("goety:border_wraith_servant", this::fair).then(10, () -> {
            n = missing(t);
            t.setHealth(24);
            shelter();
        }).then(10, () -> Probe.reset(p)).then(10, () -> yes(n > 0 && missing(t) > n, "outside " + n + ", under a roof " + missing(t)));
        // 攻撃した敵のまわりに酸の霧が残る / 雨の間は効果が半分
        c("goety:muck_wraith", () -> {
            fair();
            hit(1);
        }).then(90, () -> {
            n = missing(t);
            yes(n >= 4, "acid did " + n + ", the enemy is " + t.position().subtract(at(3, 0, 0)) + " off");
            Probe.reset(p);
            weather(true, false);
            hit(1);
        }).then(90, () -> {
            yes(missing(t) < n / 2, "in the rain " + missing(t) + ", else " + n);
            fair();
        });
        // 暗い場所でダッシュ攻撃の距離が伸びる / 明るい場所では効果が半分
        c("goety:spider_servant", () -> {
            night();
            eq(0, reach(), "standing in the dark");
            p.setSprinting(true);
            tick(1);
            yes(reach() > 0.4, "running in the dark");
            day();
            eq(0.75, reach(), "running in the light");
        });
        // ゾンビ系の敵が仲間だと思い、こちらから殴るまで襲ってこない / 昼の空の下では、8マスまで近づくと気づかれる。村人の取引が少し高くなる（Lv.3でなくなる）
        c("goety:zombie_servant", () -> {
            night();
            yes(Probe.sum(p, "price") < 0, "the villagers don't mind the smell");
            for (EntityType<? extends Mob> k : java.util.List.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.ZOMBIFIED_PIGLIN)) {
                Mob z = foe(k, 2, 2);
                z.setTarget(null);
                z.setTarget(p);
                yes(z.getTarget() != p, k.toShortString() + " attacks");
                z.discard();
            }
            Mob s = foe(EntityType.SKELETON, 2, 2);
            s.setTarget(null);
            s.setTarget(p);
            yes(s.getTarget() == p, "skeletons are fooled as well");
            s.discard();
            // two of them, one gets hit
            a = foe(EntityType.ZOMBIE, 2, 2);
            b = foe(EntityType.ZOMBIE, 2, -2);
            hit(a, 1);
            ((Mob) a).setTarget(p);
            ((Mob) b).setTarget(p);
            yes(((Mob) a).getTarget() == p, "forgives being hit");
            yes(((Mob) b).getTarget() != p, "the other one is angry too");
            day();
            ((Mob) b).setTarget(p);
            yes(((Mob) b).getTarget() == p, "fooled in the sun");
            night();
        }).then(15, () -> {
            yes(((Mob) b).getTarget() == null, "goes on hunting after dark");
            yes(((Mob) a).getTarget() == p, "the one that was hit gives up");
        });
        // 空中から落ちながら殴ると、高さに応じてダメージが増える / 昼の空の下では効果が半分
        c("goety:phantom_servant", () -> {
            night();
            eq(5, hit(5), "on the ground");
            p.fallDistance = 3;
            n = hit(5);
            p.fallDistance = 8;
            yes(n > 5.3 && hit(5) > n + 1, "from 3 blocks " + n + ", from 8 " + hit(5));
            day();
            eq(6.6, hit(5), "by day");
            p.fallDistance = 0;
        });
        // 雷雨の間、攻撃のたびに小さな雷が落ちる / 雷雨でない時は、弱い雷が4秒に1回だけになる
        c("goety:storm_caster_servant", () -> {
            fair();
            eq(3, hit(1), "in fair weather");
            eq(1, hit(1), "right after that");
            weather(true, true);
            yes(hit(1) > 3, "in a storm " + missing(t));
            yes(!level.getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class, t.getBoundingBox().inflate(4)).isEmpty(), "no lightning");
            eq(20, p.getHealth(), "the player");
            fair();
        }).then(5, () -> no(p.isOnFire(), "the lightning set the player on fire"));
        // 空の下（風の通る場所）で攻撃力と防御力が上がる / 屋根の下では効果が半分
        c("goety:squall_golem", () -> {
            fair();
            yes(hit(5) > 5.3 && armorChange() > 1, "in the open " + hit(5) + ", armor " + armorChange());
            shelter();
        }).then(10, () -> {
            eq(5.5, hit(5), "under a roof");
            eq(2.5, armorChange(), "armor under a roof");
        });
        // 最後に掘った鉱石が近くにあると、画面のふちが光る / 地上では、光る回数が半分
        c("goety:redstone_cube", () -> {
            fair();
            block(2, 0, 2, Blocks.COAL_ORE);
            p.gameMode.destroyBlock(zero.offset(2, 0, 2));
            block(2, 0, 2, Blocks.COAL_ORE);
        }).then(50, () -> {
            yes(did("every"), "doesn't notice it above ground");
            DID.clear();
            cave();
            block(2, -12, 2, Blocks.IRON_ORE);
        }).then(50, () -> {
            no(did("every"), "another kind of ore");
            block(2, -12, 3, Blocks.COAL_ORE);
        }).then(50, () -> yes(did("every"), "doesn't notice the coal"));
        // 攻撃した敵の周りが暗くなり、自分の幻が現れて惑わす / 明るい場所では幻が出ない
        c("goety:wight", () -> {
            night();
            a = foe(EntityType.VINDICATOR, 4, 1);
            hit(1);
            yes(a.hasEffect(MobEffects.BLINDNESS), "nobody is blinded");
            eq(1, Probe.pals(p, "ghost"), "phantoms at night");
            Probe.reset(p);
            fair();
            hit(1);
            eq(0, Probe.pals(p, "ghost"), "phantoms by day");
        });
        // 防御力が上がり、悪い効果の時間が半分になる / 昼の空の下では効果が半分。移動速度-5%（Lv.3でなくなる）
        c("goety:zombie_ravager", () -> {
            night();
            eq(0.95, speed(), "speed");
            yes(armorChange() > 1, "armor at night");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400));
            has(p, MobEffects.WEAKNESS, 10, "20 s of weakness");
            p.removeAllEffects();
            day();
            eq(2, armorChange(), "armor by day");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400));
            has(p, MobEffects.WEAKNESS, 15, "by day 20 s of weakness");
        });

        // ---- Ice and Fire
        // しゃがみ長押しで遠くまで届く雷を放ち、当たった敵から近くの敵へ飛び移る。落雷を受けない / 昼は威力が3割落ちる
        c("iceandfire:lightning_dragon", () -> {
            night();
            eq(0, took(p.damageSources().lightningBolt(), 5), "lightning");
            t.setPos(at(12, 0, 0));
            a = foe(EntityType.VINDICATOR, 12, 2);
            look(0, 2);
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            n = missing(t);
            yes(n > 0 && missing(a) > 0, "the first " + n + ", the second " + missing(a));
            p.setShiftKeyDown(false);
            t.setHealth(24);
            day();
            Probe.reset(p);
        }).then(3, () -> p.setShiftKeyDown(true)).then(40, () -> between(n * 0.6, n * 0.8, missing(t), "by day, at night it was " + n));
        // 矢を弾き、じわじわ体力が回復する。吹き飛ばされにくい / 昼の空の下では回復が半分になり、移動速度-12%（Lv.3でなくなる）
        c("iceandfire:troll", () -> {
            night();
            yes(took(shotBy(t), 6) < 4, "arrows");
            p.setDeltaMovement(0, 0, 0);
            p.knockback(1, 1, 0);
            between(0.05, 0.6, push(p), "knockback (1 = normal)");
            p.setDeltaMovement(0, 0, 0);
            eq(1, speed(), "at night");
            p.setHealth(10);
        }).then(200, () -> {
            yes(p.getHealth() > 11.5, "healed to " + p.getHealth());
            day();
            eq(0.88, speed(), "speed by day");
            p.setHealth(10);
        }).then(200, () -> eq(11, p.getHealth(), "heals by day"));
        // 矢と落下のダメージを受けない。ダッシュで敵の体をすり抜ける / 昼の空の下では、矢のダメージを半分しか防げない。銀の武器に弱い
        c("iceandfire:ghost", () -> {
            night();
            eq(0, took(shotBy(t), 6), "arrows");
            p.setHealth(20);
            land(12);
            eq(20, p.getHealth(), "a fall");
            p.setSprinting(true);
            yes(Probe.sum(p, "nopush") > 0, "bumps into others"); // ClientSmoke
            p.setSprinting(false);
            eq(5, took(by(t), 5), "a hit");
            var silver = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("iceandfire", "silver_sword"));
            if (silver != null && silver != Items.AIR) {
                t.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(silver));
                yes(took(by(t), 5) > 5.5, "a silver sword");
            }
            day();
            eq(3, took(shotBy(t), 6), "arrows by day");
        });
    }
}
