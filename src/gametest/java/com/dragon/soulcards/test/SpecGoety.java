package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.SoulStore;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;

/** Goety, everything that doesn't depend on day and weather (those are in SpecSky). */
class SpecGoety extends Spec {
    SpecGoety(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, true);
    }

    private void fire(double times) {
        eq(5 * times, took(p.damageSources().inFire(), 5), "fire");
    }

    private void frost(double times) {
        eq(5 * times, took(p.damageSources().freeze(), 5), "frost");
    }

    /** Life goes down to this through a hit. */
    private void wounded(float health) {
        p.setHealth(Math.min(p.getMaxHealth(), health + 6));
        tick(1);
        p.setHealth(health);
        tick(1);
    }

    /** Waterproof cards of the enderlings: 6 seconds in water. */
    private void rain() {
        go(0, 0, 0);
        water();
        p.setHealth(20);
    }

    private void hurtByWater() {
        between(1, 4, 20 - p.getHealth(), "damage in water for 5 s");
    }

    private Set<MobEffect> bad(LivingEntity e) {
        Set<MobEffect> s = new HashSet<>();
        for (MobEffectInstance i : e.getActiveEffects()) s.add(i.getEffect());
        return s;
    }

    private void again() {
        Probe.forgetWaitingOnly(p);
    }

    @Override
    void cases() {
        // 体力が半分を切ると一度だけ回復し、30秒間は矢が強くなって当たるたび回復する。炎の竜巻も呼べる / 本性を現している間、アンデッド特効と水のダメージ+30%
        c("goety:apostle", () -> {
            eq(5, arrow(t, 5, false), "arrows before");
            eq(4, took(by(t), 4), "a hit");
            use();
            no(did("key"), "calls fire before");
            wounded(9);
            yes(p.getHealth() > 11, "healed to " + p.getHealth());
            yes(arrow(t, 5, false) > 5.5, "arrows");
            use();
        }).then(110, () -> {
            p.setHealth(10);
            arrow(t, 5, false);
            yes(p.getHealth() > 10, "arrows don't heal");
        }).then(1, () -> {
            yes(did("key") && t.isOnFire() && missing(t) > 0, "no fire");
            smite(1.3);
        }).then(500, () -> eq(5, arrow(t, 5, false), "arrows after 30 s"));
        // 使うと柱が立ち、近くにいる間は受けるダメージ-40% / 柱が壊されると5秒間防御力ダウン
        c("goety:obsidian_monolith", () -> {
            use();
            eq(3, took(by(t), 5), "beside it");
            go(-6, 0, 0);
            eq(5, took(by(t), 5), "far away");
            go(0, 0, 0);
            took(by(t), 8);
            yes(took(by(t), 5) > 5.5, "after it broke");
        }).then(105, () -> eq(5, took(by(t), 5), "5 s later"));
        // ときどき小さなウォートリングが飛び出して戦い、戻ってくると自分が回復する / 近くで殴る攻撃力-8%（Lv.3でなくなる）
        c("goety:warlock", () -> {
            eq(4.6, hit(5), "attack");
            t.setHealth(24);
            p.setHealth(10);
        }).then(40, () -> yes(missing(t) > 0 && p.getHealth() > 10, "wartling did " + missing(t) + ", healed to " + p.getHealth()));
        // 悪い効果を受けた時、ときどきその効果を近くの敵へ移す / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:wartling", () -> {
            eq(19, health(), "health");
            n = 0;
        });
        for (int i = 0; i < 1; i++) c2("goety:wartling", 14, () -> {
            if (t.hasEffect(MobEffects.WEAKNESS) && !p.hasEffect(MobEffects.WEAKNESS)) n++;
            t.removeAllEffects();
            p.removeAllEffects();
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400));
        }, () -> between(1, 13, n, "passed on in 14 tries"));
        // 敵を見つめてしゃがみ続けると、足もとから炎が噴き出す / 詠唱中は動けない
        c("goety:heretic", () -> look(0, 5)).then(60, () -> {
            eq(0, missing(t), "without crouching");
            p.setShiftKeyDown(true);
        }).then(45, () -> yes(t.isOnFire() && missing(t) >= 4, "no fire: " + missing(t)));
        // 攻撃のたびに鈍足・毒・弱体のどれかが順番につく / 攻撃直後の2秒は防御力ダウン
        c("goety:maverick", () -> {
            Set<MobEffect> all = new HashSet<>();
            for (int i = 0; i < 3; i++) {
                t.removeAllEffects();
                hit(1);
                eq(1, bad(t).size(), "effects of hit " + (i + 1));
                all.addAll(bad(t));
            }
            yes(all.equals(Set.of(MobEffects.MOVEMENT_SLOWDOWN, MobEffects.POISON, MobEffects.WEAKNESS)), "three hits gave " + all);
            yes(took(by(t), 5) > 5.5, "right after attacking");
        }).then(45, () -> eq(5, took(by(t), 5), "2 s after"));
        // 使うと樽を投げ、落ちた場所が酸の池になる / 使った後10秒は攻撃力-20%
        c("goety:reprobate", () -> {
            eq(5, hit(5), "before");
            t.setHealth(24);
            use();
            eq(4, hit(5), "after");
            t.setHealth(24);
        }).then(60, () -> yes(missing(t) >= 2, "acid did " + missing(t))).then(145, () -> eq(5, hit(5), "after 10 s"));
        // 敵を殴ると、ランダムな悪い効果がつく。まれに自分に良い効果がつく / どの効果が出るか選べない
        c("goety:crone", () -> {
            Set<MobEffect> all = new HashSet<>(), mine = new HashSet<>();
            int with = 0;
            for (int i = 0; i < 80; i++) {
                t.removeAllEffects();
                p.removeAllEffects();
                hit(1);
                all.addAll(bad(t));
                mine.addAll(bad(p));
                if (!bad(p).isEmpty()) with++;
            }
            yes(all.size() >= 4, "kinds for the enemy " + all.size());
            yes(!mine.isEmpty() && mine.stream().allMatch(MobEffect::isBeneficial), "for the player " + mine);
            between(1, 25, with, "good ones in 80 hits");
        });
        // 使うと20秒間、自分と味方の攻撃力と足の速さが大きく上がる / 効果中は体力が少しずつ減る
        c("goety:heresiarch", () -> {
            a = friend(1, 2);
            use();
            for (LivingEntity e : new LivingEntity[]{p, a}) {
                has(e, MobEffects.DAMAGE_BOOST, 20, e == p ? "the player" : "the friend");
                has(e, MobEffects.MOVEMENT_SPEED, 20, e == p ? "the player" : "the friend");
            }
        }).then(410, () -> {
            between(10, 18, p.getHealth(), "life left");
            n = p.getHealth();
        }).then(100, () -> eq(n, p.getHealth(), "still losing life afterwards"));
        // 攻撃を溜めて振ると、火に強い敵も燃やす炎の弾が飛ぶ / 打ち返された弾のダメージ2倍
        c("goety:malghast", () -> {
            instead(EntityType.BLAZE);
            hit(1);
        }).then(90, () -> {
            yes(missing(t) >= 7, "a blaze lost " + missing(t));
            var ball = new net.minecraft.world.entity.projectile.LargeFireball(level, t, 0, 0, 0, 1);
            eq(10, took(p.damageSources().fireball(ball, t), 5), "a fireball");
        });
        // 自分がつけた火は水では消えず、火に強い敵にも効く / 受ける凍結ダメージ+30%
        c("goety:inferno", () -> {
            frost(1.3);
            instead(EntityType.BLAZE);
            hit(1);
        }).then(90, () -> {
            yes(missing(t) >= 4, "a blaze lost " + missing(t));
            instead(EntityType.VINDICATOR);
            water();
            hit(1);
        }).then(90, () -> yes(missing(t) >= 4, "in water it lost " + missing(t)));
        // ダッシュで敵にぶつかると炎がはじける / 自分にも小さなダメージ
        c("goety:damned", () -> {
            go(2.2, 0, 0);
            tick(1);
            eq(0, missing(t), "standing");
            p.setSprinting(true);
            tick(1);
            yes(missing(t) >= 3, "blast " + missing(t));
            between(17, 19.5, p.getHealth(), "life left");
        });
        // 攻撃した敵を黒い犬の影が追いかけて一緒に噛む / 同じ敵を狙い続けないと影が消える
        c("goety:black_wolf", () -> hit(1)).then(30, () -> {
            eq(1, missing(t), "after one hit");
            more(t, 1);
        }).then(30, () -> yes(missing(t) > 3, "no shadow: " + missing(t)));
        // 使うと、自分と近くの味方の攻撃力が5秒上がる / アンデッド特効のダメージ+20%
        c("goety:skeleton_wolf", () -> {
            a = friend(1, 2);
            smite(1.2);
            use();
            has(p, MobEffects.DAMAGE_BOOST, 5, "the player");
            has(a, MobEffects.DAMAGE_BOOST, 5, "the friend");
        });
        // 攻撃で敵が凍えていき、凍った敵へのダメージ+20% / 火のダメージ+25%
        c("goety:winter_wolf", () -> {
            fire(1.25);
            eq(5, hit(5), "first hit");
            yes(t.getTicksFrozen() > 0, "not cold");
            eq(6, hit(5), "a frozen enemy");
        });
        // 攻撃で火とウィザーを短く与える / 水の中では効果が半分
        c("goety:hellhound", () -> {
            hit(1);
            yes(t.isOnFire() && t.hasEffect(MobEffects.WITHER), "no fire or wither");
            instead(EntityType.VINDICATOR);
            water();
            hit(1);
            has(t, MobEffects.WITHER, 1, "in water");
        });
        // 殴った敵がけいれんする。雷のダメージ-50% / 水の中で受けるダメージ+20%
        c("goety:frayed", () -> {
            hit(1);
            yes(stone(t), "no cramp");
            eq(2.5, took(p.damageSources().lightningBolt(), 5), "lightning");
            eq(5, took(by(t), 5), "on land");
            water();
            eq(6, took(by(t), 5), "in water");
        });
        // 自分を殴った敵がけいれんする / 水の中では自分も少ししびれる
        c("goety:frayed_servant", () -> {
            lost(by(t), 1);
            yes(stone(t), "no cramp");
            eq(1, speed(), "on land");
            again();
            water();
            lost(by(t), 1);
            yes(speed() < 0.95, "in water the player is fine");
        });
        // 斧を持って致命傷を受けると、3秒だけ倒れずに動ける。その間に敵を倒せばハート2個で助かる / 倒せなければそのまま倒れる。10分に1回
        c("goety:hostile_zombie_vindicator", () -> {
            no(die(), "without an axe");
            hold(Items.IRON_AXE);
            yes(die() && p.isAlive(), "falls at once");
            eq(0, lost(by(t), 50), "a hit while standing dead");
            yes(p.isAlive(), "a second hit was too much");
            Mob cow = foe(EntityType.COW, 2, 2);
            cow.setTarget(null);
            cow.hurt(p.damageSources().playerAttack(p), 100);
            yes(Probe.standing(p) > 0, "a cow is not an enemy");
        }).then(40, () -> {
            yes(p.isAlive() && Probe.standing(p) > 0, "over before 3 s");
            kill();
            eq(4, p.getHealth(), "saved with");
            eq(0, Probe.standing(p), "still dying");
        }).then(60, () -> {
            yes(p.isAlive() && p.getHealth() == 4, "dies in spite of it");
            no(die(), "again before ten minutes");
        }).then(11870, () -> no(die(), "still before ten minutes")).then(60, () -> {
            yes(die(), "not after ten minutes");
            // taking the card off or logging out and in again is no way out
            com.dragon.soulcards.game.Souls.equip(p, 0, null);
            yes(Probe.standing(p) > 0, "saved by taking the card off");
            var copy = new com.dragon.soulcards.game.SoulData();
            copy.load(SoulStore.get(p).save());
            yes(copy.save().getInt("standing") > 0, "saved by logging out");
            p.setHealth(20);
            mayDie = true;
        }).then(45, () -> yes(p.isAlive() && Probe.standing(p) > 0, "over too soon")).then(17, () -> {
            no(p.isAlive(), "never falls, health " + p.getHealth());
            p.setHealth(20);
            p.deathTime = 0;
            mayDie = false;
        });
        // 体力が減っているほど斧の威力が上がる / 斧以外の武器では効果が半分
        c("goety:zombie_vindicator", () -> {
            hold(Items.IRON_AXE);
            eq(5, hit(5), "in good health");
            p.setHealth(12);
            n = hit(5);
            p.setHealth(4);
            yes(n > 5.3 && hit(5) > n + 0.3, "at 12 life " + n + ", at 4 " + hit(5));
            hold(Items.IRON_SWORD);
            p.setHealth(4);
            eq(6, hit(5), "sword");
        });
        // クロスボウの矢が味方をすり抜け、敵にだけ当たる / 弓では、すり抜けるのは2本に1本くらい  (the arrow itself: CardTests.effectsAndFood)
        c("goety:skeleton_pillager", () -> {
            eq(0, Probe.sum(p, "phasearrow"), "without a crossbow");
            hold(Items.BOW);
            eq(0, Probe.sum(p, "phasearrow"), "with a bow");
            hold(Items.CROSSBOW);
            yes(Probe.sum(p, "phasearrow") > 0, "with a crossbow");
        });
        // 体力が2割を切った敵（ボスを除く）を一撃で倒すことがある / 体力満タンの敵へのダメージ-5%（Lv.3でなくなる）
        c("goety:reaper", () -> {
            eq(4.75, hit(5), "full health");
            int slain = 0;
            for (int i = 0; i < 60; i++) {
                Mob z = foe(EntityType.VINDICATOR, 5, 3);
                z.setHealth(4);
                more(z, 0.5F);
                if (!z.isAlive()) slain++;
                z.discard();
            }
            between(5, 35, slain, "slain of 60");
            Mob w = foe(EntityType.WARDEN, 5, 3);
            for (int i = 0; i < 40; i++) {
                w.setHealth(60);
                more(w, 0.5F);
            }
            yes(w.isAlive(), "slew a boss");
            for (int i = 0; i < 30; i++) {
                t.setHealth(10);
                more(t, 0.5F);
            }
            yes(t.isAlive(), "slew one with 40% health");
        });
        // 敵を倒すと、減っている体力が少し戻る / 倒せないまま長引くと攻撃力が下がる
        c("goety:reaper_servant", () -> {
            p.setHealth(10);
            kill();
            between(11, 14, p.getHealth(), "life after a kill");
            Probe.reset(p);
            eq(5, hit(5), "a fresh fight");
        });
        c2("goety:reaper_servant", 9, 50, () -> more(t, 0.1F), () -> {
            yes(hit(5) < 4.8, "after 22 s without a kill " + hit(5));
            kill();
            eq(5, hit(5), "after a kill");
        });
        // 攻撃した敵の足もとに冷たい炎が咲く / 火のダメージ+25%
        c("goety:wraith", () -> {
            fire(1.25);
            a = foe(EntityType.VINDICATOR, 3, 1.5);
            hit(1);
        }).then(25, () -> yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && a.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no cold flames"));
        // 敵に近づかれると、足もとに冷たい炎の輪が広がる / 15秒に1回。火に弱い
        c("goety:wraith_servant", () -> {
            yes(took(p.damageSources().inFire(), 5) > 5.4, "fire");
            t.setPos(at(6, 0, 0));
        }).then(30, () -> {
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "far away the enemy");
            t.setPos(at(2, 0, 0));
        }).then(30, () -> yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no circle"));
        // 近くの敵へ短く冷たい炎を吐く / 遠くの敵には効果なし
        c("goety:border_wraith", () -> t.setPos(at(9, 0, 0))).then(20, () -> {
            eq(0, missing(t), "far away");
            t.setPos(at(3, 0, 0));
        }).then(20, () -> yes(missing(t) > 0 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no breath"));
        // 沼地で酸と毒が効かなくなり、攻撃に酸がつく / 沼地以外では短くなる
        c("goety:muck_wraith_servant", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
            yes(p.hasEffect(MobEffects.POISON), "no poison outside of the swamp");
            p.removeAllEffects();
            hit(1);
        }).then(120, () -> {
            n = missing(t);
            yes(n > 1.5, "acid outside " + n);
            biome("swamp");
            p.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
            hasnt(p, MobEffects.POISON, "in the swamp the player");
            hit(1);
        }).then(120, () -> yes(missing(t) > n + 1, "acid in the swamp " + missing(t) + ", outside " + n));
        // 倒した敵が骨を多く落とし、骨を使うと少し回復する / アンデッド特効のダメージ+20%
        c("goety:crypt_slime_servant", () -> {
            smite(1.2);
            for (int i = 0; i < 40; i++) kill(EntityType.SILVERFISH);
            between(10, 60, items(Items.BONE) + items(Items.BONE_MEAL) + items(Items.SKELETON_SKULL), "bones of 40 kills");
            p.getInventory().clearContent();
            p.setHealth(10);
            use();
            eq(10, p.getHealth(), "without a bone");
            hold(Items.BONE);
            p.setHealth(10);
            use();
            yes(p.getHealth() > 11 && items(Items.BONE) == 0, "with a bone " + p.getHealth());
        });
        // 攻撃のあと、ときどき糸玉が飛んで敵を足止めする / 足止めしていない敵へのダメージ-5%（Lv.3でなくなる）
        c("goety:web_spider", () -> {
            eq(4.75, hit(5), "a free enemy");
            for (int i = 0; i < 12; i++) {
                again();
                hit(1);
            }
        }).then(25, () -> {
            yes(stuck(t), "not held");
            eq(5, hit(5), "a held one");
        });
        // 動けない敵へ向かう時に速くなり、ダメージ+25% / 動ける敵には、ダメージ+10%だけになる
        c("goety:web_spider_servant", () -> {
            eq(1, speed(), "towards a free enemy");
            eq(5.5, hit(5), "a free enemy");
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 4));
            tick(1);
            yes(speed() > 1.1, "towards a held one");
            eq(6.25, hit(5), "a held one");
        });
        // 鈍足中の敵を殴ると凍らせる / 鈍足でない敵には、まず2秒の鈍足だけが付く
        c("goety:icy_spider_servant", () -> {
            hit(1);
            eq(0, t.getTicksFrozen(), "a quick enemy");
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200));
            hit(1);
            yes(t.getTicksFrozen() > 0, "a slow one doesn't freeze");
        });
        // 攻撃を振ると骨のかけらが飛ぶ / 近くの敵へのダメージ-5%（Lv.3でなくなる）
        c("goety:bone_spider", () -> {
            eq(4.75, hit(5), "a near enemy");
            Probe.reset(p);
            t.setPos(at(7, 0, 0));
            t.setHealth(24);
            look(0, 4);
            swing();
        }).then(12, () -> yes(missing(t) > 0, "the splinter missed"));
        // 一定時間ごとに、飛び道具のダメージを1回防ぐ / 殴られると防ぐまでの時間が伸びる
        c("goety:bone_spider_servant", () -> {
            eq(0, took(shotBy(t), 5), "first arrow");
            eq(5, took(shotBy(t), 5), "second arrow");
        }).then(250, () -> {
            eq(0, took(shotBy(t), 5), "after 12 s");
            for (int i = 0; i < 3; i++) lost(by(t), 0.1F);
        }).then(250, () -> eq(5, took(shotBy(t), 5), "12 s later, but hit three times"));
        // 攻撃で毒を与える / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:cave_spider_servant", () -> {
            eq(19, health(), "health");
            hit(1);
            yes(t.hasEffect(MobEffects.POISON), "no poison");
        });
        // 壁を登れるようになり、殴った敵に強い毒を与える / 虫特効のダメージ+30%
        c("goety:brood_mother_servant", () -> {
            yes(Probe.sum(p, "climb") > 0, "can't climb"); // ClientSmoke
            enchanted(Enchantments.BANE_OF_ARTHROPODS, 1.3);
            hit(1);
            yes(t.hasEffect(MobEffects.POISON) && (t.getEffect(MobEffects.POISON).getAmplifier() > 0 || t.getEffect(MobEffects.POISON).getDuration() >= 120), "no strong poison");
        });
        // 倒れる時、子グモが3匹飛び出して敵を襲う / 倒れるまでは、体力が3割を切った時に1匹出るだけ（2分に1回）
        c("goety:spider_egg", () -> {
            hit(1);
            lost(by(t), 1);
            t.setHealth(24);
            no(die(), "doesn't die");
            eq(3, Probe.pals(p, "spider"), "spiderlings");
        }).then(80, () -> yes(missing(t) >= 4, "they did " + missing(t)));
        // ときどき、倒した敵の場所から従者のゾンビか骸骨が起き上がる / 自分で殴る攻撃力-8%（Lv.3でなくなる）
        c("goety:necromancer", () -> {
            eq(4.6, hit(5), "attack");
            t.setHealth(24);
            for (int i = 0; i < 40 && Probe.pals(p, "bone") == 0; i++) kill();
            eq(1, Probe.pals(p, "bone"), "risen");
        }).then(120, () -> yes(missing(t) >= 2, "it did " + missing(t)));
        // 味方とペットの攻撃力と体力が上がる / 味方がいないと、自分の攻撃力+5%だけになる
        c("goety:necromancer_servant", () -> a = friend(1, 2)).then(105, () -> {
            yes(a.hasEffect(MobEffects.DAMAGE_BOOST), "no stronger");
            yes(a.getAbsorptionAmount() > 0 || a.getMaxHealth() > 20, "no more life");
            hasnt(p, MobEffects.DAMAGE_BOOST, "the player");
        });
        // 攻撃のあと、氷のとげが飛んで敵を鈍らせる / 火のダメージ+25%
        c("goety:cairn_necromancer", () -> {
            fire(1.25);
            hit(1);
        }).then(20, () -> yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && missing(t) > 1, "no icicle"));
        // しゃがむと周りが凍え、近づく敵が遅くなる / 使っている間は動けない
        c("goety:cairn_necromancer_servant", () -> p.setShiftKeyDown(true)).then(32, () -> yes(speed() < 0.05, "can walk")).then(25, () -> {
            t.setPos(at(2, 0, 0));
        }).then(15, () -> yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no cold"));
        // 攻撃のあと毒の弾が飛ぶ。毒の敵へのダメージ+15% / 乾いた場所では弾が弱い
        c("goety:mossy_necromancer", () -> {
            eq(5, hit(5), "a healthy enemy");
            t.setHealth(24);
        }).then(12, () -> {
            n = missing(t);
            yes(n > 0 && t.hasEffect(MobEffects.POISON), "no poison shot: " + n);
            Probe.reset(p);
            eq(5.75, hit(5), "a poisoned one");
            biome("desert");
            t.removeAllEffects();
            Probe.reset(p);
            hit(1);
            t.setHealth(24);
        }).then(12, () -> yes(missing(t) > 0 && missing(t) < n, "in the desert " + missing(t) + ", else " + n));
        // 草や葉の近くで傷がゆっくり治る / 砂漠とネザーでは、回復の速さが半分
        c("goety:mossy_necromancer_servant", () -> p.setHealth(10)).then(150, () -> {
            eq(10, p.getHealth(), "on bare stone");
            fill(Blocks.GRASS_BLOCK, -1);
        }).then(150, () -> {
            yes(p.getHealth() > 11, "on grass " + p.getHealth());
            biome("desert");
            p.setHealth(10);
        }).then(150, () -> eq(11, p.getHealth(), "in the desert"));
        // 使うと、周りにトライデントが降りそそぐ / 水や雨のない場所では本数が半分
        c("goety:drowned_necromancer_servant", () -> {
            for (int i = 0; i < 6; i++) foe(EntityType.VINDICATOR, 1 + i, i % 2 == 0 ? 1.5 : -1.5);
            use();
        }).then(40, () -> {
            // one time in 80 all four fall beside them: three tries
            Probe.reset(p);
            use();
        }).then(40, () -> {
            Probe.reset(p);
            use();
        }).then(80, () -> {
            n = total();
            yes(n >= 6, "tridents did " + n);
            yes(Probe.rainCount(p) > 0, "nothing counted");
            m = Probe.rainCount(p);
            Probe.reset(p);
            block(-2, -1, 2, Blocks.WATER);
            tick(1);
            use();
        }).then(3, () -> eq(m * 2, Probe.rainCount(p), "tridents at the water, on dry land " + m));
        // 使うと炎の柱が並んで立ち、触れた敵に火とウィザーを与える / 使った後10秒は防御力ダウン
        c("goety:wither_necromancer", () -> {
            a = foe(EntityType.VINDICATOR, 6, 0);
            use();
            for (LivingEntity e : new LivingEntity[]{t, a}) yes(e.isOnFire() && e.hasEffect(MobEffects.WITHER), "missed one");
            yes(took(by(t), 5) > 5.5, "right after");
        }).then(205, () -> eq(5, took(by(t), 5), "10 s after"));
        // ウィザーと火のダメージを受けず、その分だけ攻撃力が上がる / ネザーの外では攻撃力アップが半分
        c("goety:wither_necromancer_servant", () -> {
            eq(5, hit(5), "before");
            eq(0, took(p.damageSources().inFire(), 5), "fire");
            eq(0, took(p.damageSources().wither(), 5), "wither");
            n = hit(5) - 5;
            yes(n > 0.3, "after fire " + n);
            nether(() -> eq(n * 2, hit(5) - 5, "bonus in the nether"));
        });
        // ほとんどの悪い効果を受けない。攻撃でときどき敵の防御力を下げる / アンデッド特効のダメージ+30%、溶岩に弱い
        c("goety:haunted_armor", () -> {
            int got = 0;
            for (int i = 0; i < 100; i++) {
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
                if (p.hasEffect(MobEffects.WEAKNESS)) got++;
            }
            between(3, 40, got, "bad effects of 100");
            yes(took(p.damageSources().lava(), 4) > 4.4, "lava");
            smite(1.3);
            t.getAttribute(Attributes.ARMOR).setBaseValue(18);
            t.setHealth(24);
            n = more(t, 6);
            for (int i = 0; i < 30; i++) hit(0.1F);
            yes(hit(6) > n * 1.2, "with armor " + n + ", later " + hit(6));
        });
        // 防具がそろっていると、受けるダメージ-15% / 防具が1つでも欠けると効果が半分
        c("goety:haunted_armor_servant", () -> {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            Item[] leather = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
            for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(leather[i]));
            // magic doesn't care about the armor itself
            eq(8.5, took(p.damageSources().magic(), 10), "all four");
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            eq(9.25, took(p.damageSources().magic(), 10), "one missing");
        });
        // ときどき壁を抜けるどくろが飛び、敵に当たって爆発する / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:haunted_skull", () -> {
            eq(19, health(), "health");
            a = foe(EntityType.VINDICATOR, 3, 1);
        }).then(40, () -> yes(missing(t) > 0 && missing(a) > 0, "no blast: " + missing(t) + ", " + missing(a)));
        // 近くの敵の足をときどき引っぱって遅くする / 移動速度-3%（Lv.3でなくなる）
        c("goety:haunt", () -> eq(0.97, speed(), "speed")).then(12, () -> yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "not slower"));
        // ダッシュ攻撃の時、敵の目の前にワープする / 水の中に入るとダメージ
        c("goety:watchling", () -> {
            t.setPos(at(8, 0, 0));
            look(0, 3);
            swing();
            yes(dist() > 7, "warps without running");
            p.setSprinting(true);
            swing();
            yes(dist() < 2.5, "still " + dist() + " away");
            rain();
        }).then(100, this::hurtByWater);
        // 味方が殴られると、その敵のそばへワープできる / 水の中に入るとダメージ
        c("goety:watchling_servant", () -> {
            a = friend(7, 0);
            t.setPos(at(8.5, 0, 0));
            a.hurt(by(t), 1);
            yes(dist() < 3, "still " + dist() + " away");
            rain();
        }).then(100, this::hurtByWater);
        // 攻撃を振ると、熱い粘液が3発飛ぶ / 5マス以内の敵へのダメージ-10%（Lv.3でなくなる）。水が苦手
        c("goety:blastling", () -> {
            eq(4.5, hit(5), "a near enemy");
            Probe.reset(p);
            t.setPos(at(4, 0, 0));
            t.setHealth(24);
            t.clearFire();
            look(0, 5);
            swing();
        }).then(12, () -> {
            yes(missing(t) >= 3 && t.isOnFire(), "slime did " + missing(t));
            rain();
        }).then(100, this::hurtByWater);
        // 敵から離れているほど、飛び道具の威力が上がる / 近くの敵には、威力+10%だけになる。水が苦手
        c("goety:blastling_servant", () -> {
            eq(5.5, arrow(t, 5, false), "near");
            t.setPos(at(10, 0, 0));
            n = arrow(t, 5, false);
            t.setPos(at(18, 0, 0));
            yes(n > 5.2 && arrow(t, 5, false) > n + 0.3, "10 blocks " + n + ", 18 blocks " + arrow(t, 5, false));
            rain();
        }).then(100, this::hurtByWater);
        // 殴った敵と粘液でつながり、4秒間、敵は4マス以上離れられない / つながっている間は自分も離れられない。水が苦手
        c("goety:snareling", () -> {
            t.setPos(at(3, 0, 0));
            hit(0.1F);
        }).then(1, () -> n = 0);
        // the enemy runs for its life (one step takes two ticks: 3 of the 4 seconds)
        c2("goety:snareling", 30, 1, () -> {
            t.setDeltaMovement(0.5, t.getDeltaMovement().y, 0);
            n = Math.max(n, dist());
        }, () -> {
            yes(n < 4.8, "the enemy got " + n + " away");
            t.teleportTo(t.getX() + 9, t.getY(), t.getZ());
        }).then(3, () -> yes(dist() < 5.6, "a warp breaks it: " + dist()));
        c2("goety:snareling", 25, 1, () -> {}, () -> m = 0);
        c2("goety:snareling", 30, 1, () -> {
            t.setDeltaMovement(0.5, t.getDeltaMovement().y, 0);
            m = Math.max(m, dist());
        }, () -> {
            yes(m > 6, "still bound after 4 s: " + m);
            // now the player tries to leave
            t.setDeltaMovement(0, 0, 0);
            t.setPos(at(3, 0, 0));
            hit(0.1F);
            t.setDeltaMovement(0, 0, 0);
            go(-0.8, 0, 0);
            p.setDeltaMovement(-0.4, 0, 0);
        }).then(2, () -> yes(p.getDeltaMovement().x > 0, "the player walks off with " + p.getDeltaMovement().x)).then(1, () -> {
            t.setPos(at(3, 0, 0));
            p.teleportTo(p.getX() - 5, p.getY(), p.getZ());
        }).then(3, () -> {
            yes(dist() < 5.8, "the player warps away: " + dist());
            // someone else takes its place, bosses are too strong
            a = foe(EntityType.WARDEN, 3, 3);
            Probe.reset(p);
            hit(a, 0.1F);
            a.teleportTo(a.getX() + 9, a.getY(), a.getZ());
        }).then(3, () -> {
            yes(a.distanceTo(p) > 8, "holds a boss");
            a.discard();
            rain();
        }).then(100, this::hurtByWater);
        // 逃げる敵を殴ると、足が止まる / 逃げていない敵には、1秒の鈍足だけになる。水が苦手
        c("goety:snareling_servant", () -> {
            step(t, -0.2);
            hit(1);
            no(stone(t), "one that comes closer");
            step(t, 0.2);
            hit(1);
            yes(stone(t), "one that runs away");
            rain();
        }).then(100, this::hurtByWater);
        // エンダーの瞳を持っていると、飛び道具と魔法のダメージ-30% / 瞳を持っていないと効果が半分。水が苦手
        c("goety:endersent", () -> {
            eq(8.5, took(shotBy(t), 10), "without the eye");
            p.getInventory().setItem(20, new ItemStack(Items.ENDER_EYE));
            eq(7, took(shotBy(t), 10), "arrow");
            eq(7, took(p.damageSources().magic(), 10), "magic");
            eq(10, took(by(t), 10), "a hit");
            rain();
        }).then(100, this::hurtByWater);
        // 使うと周りの敵を引き寄せて体力を吸い、虚空の爆発を起こす / 遠くから受けるダメージ+25%。水が苦手
        c("goety:ender_keeper", () -> {
            p.setHealth(10);
            use();
            yes(t.getDeltaMovement().x < -0.05, "not pulled");
            yes(p.getHealth() > 11, "no life drained");
        }).then(25, () -> {
            yes(missing(t) >= 6, "blast " + missing(t));
            t.setPos(at(12, 0, 0));
            eq(5, took(shotBy(t), 4), "from afar");
            t.setPos(at(3, 0, 0));
            eq(4, took(by(t), 4), "from near");
            rain();
        }).then(100, this::hurtByWater);
        // 攻撃すると、ときどき小さなヴェックスが一緒に突っ込む / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:vex_servant", () -> {
            eq(19, health(), "health");
            for (int i = 0; i < 12; i++) {
                again();
                hit(0.1F);
            }
        }).then(30, () -> yes(missing(t) >= 3, "the vex did " + missing(t)));
        // ときどき、壁を抜ける弾が敵を追いかける / 体力が3割を切ると威力が半分
        c("goety:irk", () -> {
            Probe.forgetWaitingOnly(p);
        }).then(40, () -> {
            yes(missing(t) >= 3, "the shot did " + missing(t));
            p.setHealth(5);
            Probe.forgetWaitingOnly(p);
            t.setHealth(24);
        }).then(60, () -> eq(2, missing(t), "badly hurt"));
        // ペットか味方が倒れると、自分が大きく回復する / 味方がいないと、敵を倒した時にハート半分回復するだけになる（10秒に1回）
        c("goety:irk_servant", () -> {
            p.setHealth(4);
            kill();
            eq(5, p.getHealth(), "when an enemy dies");
            a = friend(1, 2);
            a.hurt(by(t), 100);
            n = p.getHealth();
        }).then(200, () -> yes(p.getHealth() >= 9, "healed to " + n + ", then " + p.getHealth()));
        // 作物を収穫すると、自動で植え直す / 戦いの能力はなし
        c("goety:zombie_villager_servant", () -> {
            block(2, 3, 2, Blocks.GLOWSTONE);
            block(2, -1, 2, Blocks.FARMLAND);
        }).then(10, () -> {
            level.setBlockAndUpdate(zero.offset(2, 0, 2), ((CropBlock) Blocks.CARROTS).getStateForAge(7));
            p.gameMode.destroyBlock(zero.offset(2, 0, 2));
        }).then(5, () -> {
            yes(level.getBlockState(zero.offset(2, 0, 2)).is(Blocks.CARROTS), "not planted again");
            yes(items(Items.CARROT) > 0, "no harvest");
            eq(5, hit(5), "attack");
        });
        // 殴った敵を弱らせ（空腹）、日光のダメージを受けない / 水の中では効果が半分
        c("goety:husk_servant", () -> {
            hit(1);
            yes(t.hasEffect(MobEffects.WEAKNESS), "not weaker");
            t.removeAllEffects();
            water();
            hit(1);
            has(t, MobEffects.WEAKNESS, 2.5, "in water the enemy");
        });
        // 水中で息が続き、トライデントの威力が上がる / 陸では攻撃力-3%（Lv.3でなくなる）
        c("goety:drowned_servant", () -> {
            eq(4.85, hit(5), "on land");
            water();
            eq(5, hit(5), "in water, bare hand");
            hold(Items.TRIDENT);
            yes(hit(5) > 5.5, "trident in water");
            p.setAirSupply(100);
            p.setPos(p.getX(), p.getY() - 0.2, p.getZ());
            p.baseTick();
            tick(1);
            eq(p.getMaxAirSupply(), p.getAirSupply(), "air");
        });
        // 雪玉が当たるとダメージと鈍足を与える / 火のダメージ+25%
        c("goety:frozen_zombie_servant", () -> {
            fire(1.25);
            Snowball s = new Snowball(level, p);
            s.setPos(at(1, 1, 0));
            s.shoot(1, 0, 0, 1.5F, 0);
            level.addFreshEntity(s);
        }).then(8, () -> yes(missing(t) > 0 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the snowball did " + missing(t)));
        // 殴った敵に毒を与える / 雪の中では効果が半分
        c("goety:jungle_zombie_servant", () -> {
            hit(1);
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            t.removeAllEffects();
            biome("snowy_plains");
            hit(1);
            has(t, MobEffects.POISON, 1.5, "in the snow the enemy");
        });
        // 吹き飛ばされず、強い攻撃で敵を押し返す。盾の耐久が減りにくい / 移動速度-5%（Lv.3でなくなる）
        c("goety:blackguard_servant", () -> {
            eq(0.95, speed(), "speed");
            p.knockback(1, 1, 0);
            eq(0, push(p), "knockback");
            t.setDeltaMovement(0, 0, 0);
            hit(1);
            yes(push(t) > 0.7, "push " + push(t));
            int spared = 0;
            for (int i = 0; i < 100; i++) {
                var e = new net.minecraftforge.event.entity.living.ShieldBlockEvent(p, by(t), 5);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
                if (!e.shieldTakesDamage()) spared++;
            }
            between(30, 75, spared, "shield spared of 100");
        });
        // 防御力が上がり、体力が減るほど硬くなる / 移動速度-8%（Lv.3でなくなる）
        c("goety:blackguard_variant_servant", () -> {
            eq(0.92, speed(), "speed");
            yes(armorChange() > 1, "armor");
            p.setHealth(20);
            n = lost(by(t), 4);
            p.setHealth(8);
            yes(lost(by(t), 4) < n - 0.2, "badly hurt it takes " + (8 - p.getHealth()) + ", healthy " + n);
        });
        // 弓を引く速さが上がる / アンデッド特効のダメージ+15%
        c("goety:skeleton_servant", () -> {
            smite(1.15);
            yes(Probe.sum(p, "draw") > 0, "draws as slowly as ever"); // the drawing itself: CardTests.eatingEnds
        });
        // 矢に鈍足がつく / 火のダメージ+20%
        c("goety:stray_servant", () -> {
            fire(1.2);
            arrow(t, 1, false);
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "not slower");
        });
        // 剣にウィザー、矢に火がつく / 凍結のダメージ+30%
        c("goety:wither_skeleton_servant", () -> {
            frost(1.3);
            hit(1);
            hasnt(t, MobEffects.WITHER, "without a sword the enemy");
            hold(Items.IRON_SWORD);
            hit(1);
            yes(t.hasEffect(MobEffects.WITHER), "no wither");
            arrow(t, 1, false);
            yes(t.isOnFire(), "no fire");
        });
        // 矢に毒がつく / 火のダメージ+20%
        c("goety:mossy_skeleton_servant", () -> {
            fire(1.2);
            arrow(t, 1, false);
            yes(t.hasEffect(MobEffects.POISON), "no poison");
        });
        // 水の中でも矢がまっすぐ飛び、威力が落ちない / 陸ではクロスボウの装填が少し遅い（Lv.3でなくなる）
        c("goety:sunken_skeleton_servant", () -> {
            hold(Items.CROSSBOW);
            yes(Probe.sum(p, "draw") < 0, "crossbow on land");
            water();
            eq(0, Probe.sum(p, "draw"), "crossbow in water");
            for (int x = -4; x <= 5; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 2; y++) block(x, y, z, Blocks.WATER);
            t.discard();
            n = underwater();
        }).then(6, () -> {
            m = level.getEntity((int) n) == null ? 0 : level.getEntity((int) n).position().distanceTo(v);
            com.dragon.soulcards.game.Souls.equip(p, 0, null);
            n = underwater();
        }).then(6, () -> {
            double plain = level.getEntity((int) n) == null ? 0 : level.getEntity((int) n).position().distanceTo(v);
            yes(m > plain * 1.4, "in 6 ticks " + m + " blocks, without the card " + plain);
        });
        // 武器を持ちかえた直後の一撃が強い / 持ちかえていない間は、攻撃力+5%だけになる
        c("goety:skeleton_villager_servant", () -> {
            hold(Items.IRON_SWORD);
            yes(hit(5) > 6, "just changed");
        }).then(65, () -> {
            eq(5.25, hit(5), "the same weapon");
            hold(Items.IRON_AXE);
            yes(hit(5) > 6, "changed again");
        });
        // 30秒ごとに、1回だけダメージを完全に防ぐ。攻撃の範囲も広がる / 盾がない間は防御力-2（Lv.3でなくなる）
        c("goety:vanguard_servant", () -> {
            yes(reach() > 0.2, "reach");
            eq(0, armorChange(), "armor with the shield");
            eq(0, took(by(t), 8), "first hit");
            eq(8, took(by(t), 8), "second hit");
            yes(armorChange() < 0, "armor without the shield");
        }).then(590, () -> eq(8, took(by(t), 8), "before 30 s")).then(15, () -> eq(0, took(by(t), 8), "after 30 s"));
        // 採掘がとても速くなり、鉱石が増えることがある / 空腹の減りが1.5倍（Lv.3でなくなる）
        c("goety:prisoner", () -> {
            yes(dig(Blocks.STONE) >= 1.4 && dig(Blocks.IRON_ORE) >= 1.4, "stone " + dig(Blocks.STONE) + ", ore " + dig(Blocks.IRON_ORE));
            eq(1.5, hunger(), "hunger");
            hold(Items.IRON_PICKAXE);
            for (int i = 0; i < 100; i++) {
                block(1, 0, 1, Blocks.COAL_ORE);
                p.gameMode.destroyBlock(zero.offset(1, 0, 1));
                if (p.getMainHandItem().isEmpty()) hold(Items.IRON_PICKAXE);
            }
            between(104, 150, items(Items.COAL), "coal of 100 ores");
        });
        // レベルが上がるほど、全部の能力が少しずつ伸びる / はじめは攻撃力-5%（Lv.3でなくなる）
        c("goety:neollager", () -> {
            yes(hit(5) < 4.8, "at the start");
            p.experienceLevel = 15;
            tick(1);
            n = hit(5);
            m = speed();
            p.experienceLevel = 30;
            tick(1);
            yes(n > 5 && hit(5) > n, "level 15: " + n + ", level 30: " + hit(5));
            yes(m > 1 && speed() > m && armor() > 0, "speed " + m + " and " + speed() + ", armor " + armor());
        });
        // 後ろへ下がりながら撃つと、飛び道具の威力が上がる / 近くで殴る攻撃力-5%（Lv.3でなくなる）
        c("goety:pillager_servant", () -> {
            eq(4.75, hit(5), "attack");
            eq(5, arrow(t, 5, false), "standing");
            walk(-0.2, 2);
            yes(arrow(t, 5, false) > 5.5, "going backwards");
            walk(0.2, 2);
            eq(5, arrow(t, 5, false), "going forwards");
        });
        // 攻撃が届く距離が伸びる / 目の前の敵へのダメージ-8%（Lv.3でなくなる）
        c("goety:piker", () -> {
            yes(reach() > 0.5, "reach");
            eq(5, hit(5), "three blocks away");
            t.setPos(at(1.2, 0, 0));
            eq(4.6, hit(5), "right in front");
        });
        // 走って近づいてくる敵へのダメージ+30% / 自分が走っている間は効果が半分
        c("goety:piker_servant", () -> {
            eq(5, hit(5), "one that stands");
            step(t, -0.2);
            eq(6.5, hit(5), "one that comes");
            p.setSprinting(true);
            step(t, -0.2);
            eq(5.75, hit(5), "while running");
        });
        // 止まっている間、防御力が大きく上がる / 動くと元に戻る
        c("goety:imperial_guard_servant", () -> {}).then(10, () -> {
            yes(armor() >= 5, "standing " + armor());
            walk(0.2, 2);
            eq(0, armor(), "walking");
        });
        // 近づく敵を早めに知らせ、鳴らすと味方の足が速くなる / 自分の攻撃力-5%（Lv.3でなくなる）
        c("goety:signaler_servant", () -> {
            eq(4.75, hit(5), "attack");
            a = friend(1, 2);
            use();
            yes(a.hasEffect(MobEffects.MOVEMENT_SPEED), "the horn does nothing");
        }).then(8, () -> yes(did("near"), "no warning"));
        // 斧の威力が上がり、盾を使えなくする / 防御力-1（Lv.3でなくなる）
        c("goety:vindicator_servant", () -> {
            yes(armorChange() < 0, "armor");
            axe();
        });
        // 倒した動物の肉が焼けて落ち、食べ物の回復が増える / 戦いの能力はなし
        c("goety:vindicator_chef_servant", () -> {
            for (int i = 0; i < 8; i++) kill(EntityType.COW);
            yes(items(Items.COOKED_BEEF) > 0 && items(Items.BEEF) == 0, "cooked " + items(Items.COOKED_BEEF) + ", raw " + items(Items.BEEF));
            yes(extraFood(Items.BREAD) >= 1, "bread (5)");
            eq(5, hit(5), "attack");
        });
        // 壁に張りついて登れ、吹き飛ばされにくい / 平地では攻撃力-3%（Lv.3でなくなる）
        c("goety:mountaineer_servant", () -> {
            yes(Probe.sum(p, "climb") > 0, "can't climb"); // ClientSmoke
            p.setDeltaMovement(0, 0, 0);
            p.knockback(1, 1, 0);
            yes(push(p) < 0.75, "pushed " + push(p));
            eq(4.85, hit(5), "on the ground");
            p.setOnGround(false);
            eq(5, hit(5), "on the wall");
        });
        // 溜めた一撃が周りにも当たる / 攻撃の速さ-8%（Lv.3でなくなる）
        c("goety:crusher", () -> {
            eq(0.92, attackSpeed(), "attack speed");
            a = foe(EntityType.VINDICATOR, 3, 2);
            hit(5);
            yes(missing(a) >= 3, "beside it " + missing(a));
        });
        // 持ち物の耐久がゆっくり直る / 戦っている間は、直る量が半分
        c("goety:crusher_servant", () -> {
            ItemStack s = new ItemStack(Items.IRON_SWORD);
            s.setDamageValue(100);
            p.setItemSlot(EquipmentSlot.MAINHAND, s);
            wear = 0;
        });
        c2("goety:crusher_servant", 10, 60, () -> {
            lost(by(t), 0.01F);
            if (wear++ == 0) p.getMainHandItem().setDamageValue(100);
        }, () -> {
            eq(97, p.getMainHandItem().getDamageValue(), "wear after 30 s of fighting");
        }).then(700, () -> between(87, 93, p.getMainHandItem().getDamageValue(), "wear after 35 s of peace"));
        // 正面から受けるダメージ-20%、強い攻撃で敵を押し返す / 背後から受けるダメージ+20%
        c("goety:royal_guard_servant", () -> {
            eq(8, took(by(t), 10), "from the front");
            look(180, 0);
            eq(12, took(by(t), 10), "from behind");
            look(0, 0);
            t.setDeltaMovement(0, 0, 0);
            hit(1);
            yes(push(t) > 0.55, "push " + push(t));
        });
        // しゃがんで攻撃すると、前方に牙が並んで生える / 近くで殴る攻撃力-10%（Lv.3でなくなる）
        c("goety:evoker_servant", () -> {
            a = foe(EntityType.VINDICATOR, 6, 0);
            swing();
            eq(0, missing(a), "without crouching");
            p.setShiftKeyDown(true);
            swing();
            yes(missing(t) >= 4 && missing(a) >= 4, "fangs did " + missing(t) + " and " + missing(a));
            Probe.reset(p);
            p.setShiftKeyDown(false);
            eq(4.5, hit(5), "attack");
        });
        // 使うと前方に岩の柱が立ち、数秒後に爆発する / 柱が立つまで自分は動けない
        c("goety:geomancer_servant", () -> {
            use();
            yes(speed() < 0.05, "can walk");
            eq(0, missing(t), "at once");
        }).then(75, () -> {
            yes(missing(t) >= 5, "blast " + missing(t));
            eq(1, speed(), "afterwards");
        });
        // ときどき、殴った敵の上に氷が落ちる / 火のダメージ+20%
        c("goety:iceologer_servant", () -> {
            fire(1.2);
            for (int i = 0; i < 12; i++) {
                again();
                hit(0.1F);
                t.setDeltaMovement(0, 0, 0);
            }
        }).then(25, () -> yes(missing(t) >= 4 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the ice did " + missing(t)));
        // 体力が減るほど、周りの敵を凍えさせる力が強くなる / 体力満タンでは、1秒の鈍足だけになる
        c("goety:cryologer", () -> {}).then(100, () -> {
            hasnt(t, MobEffects.MOVEMENT_SLOWDOWN, "in full health the enemy");
            p.setHealth(15);
        }).then(90, () -> {
            n = longest;
            p.setHealth(6);
            t.removeAllEffects();
            Probe.forgetWaitingOnly(p);
        }).then(8, () -> {
            m = left(t, MobEffects.MOVEMENT_SLOWDOWN);
            yes(m > 0, "nothing at 6 life");
            t.removeAllEffects();
            p.setHealth(15);
            Probe.forgetWaitingOnly(p);
        }).then(8, () -> yes(left(t, MobEffects.MOVEMENT_SLOWDOWN) > 0 && left(t, MobEffects.MOVEMENT_SLOWDOWN) < m - 0.5, "at 15 life " + left(t, MobEffects.MOVEMENT_SLOWDOWN) + " s, at 6 " + m + " s"));
        // 大きなダメージを受けると、目の前に氷の壁が立つ / 30秒に1回。火に弱い
        c("goety:cryologer_servant", () -> {
            yes(took(p.damageSources().inFire(), 5) > 5.4, "fire");
            lost(by(t), 1);
            wallStops(false);
            took(by(t), 8);
            wallStops(true);
        });
        // 使うと、周りの敵を空へ舞い上げる / 自分も軽くなり、吹き飛ばされやすい
        c("goety:wind_caller_servant", () -> {
            use();
            yes(t.getDeltaMovement().y > 0.6, "up with " + t.getDeltaMovement().y);
            p.setDeltaMovement(0, 0, 0);
            p.knockback(1, 1, 0);
            yes(push(p) > 1.2, "pushed " + push(p));
        });
        // 雷が効かず、受けると足が速くなる。強い攻撃が近くの敵へ放電する / 水の中では放電が自分にも当たる
        c("goety:storm_caster", () -> {
            a = foe(EntityType.VINDICATOR, 3, 3);
            eq(0, took(p.damageSources().lightningBolt(), 5), "lightning");
            yes(p.hasEffect(MobEffects.MOVEMENT_SPEED), "no faster");
            p.setHealth(20);
            hit(1);
            yes(missing(a) > 0, "no spark");
            eq(20, p.getHealth(), "on land the player");
            Probe.reset(p);
            water();
            hit(1);
            yes(p.getHealth() < 20, "in water the player is fine");
        });
        // 逃げる敵や背中を向けた敵へのダメージ+20% / 正面からの敵へのダメージ-3%（Lv.3でなくなる）
        c("goety:ripper", () -> {
            eq(4.85, hit(5), "face to face");
            turn(t, 180);
            eq(6, hit(5), "its back");
        });
        // 肉を食べると、自分と近くのペットの体力も回復する / 肉以外の食べ物の回復量が4分の1減る（Lv.3でなくなる）
        c("goety:ripper_servant", () -> {
            a = friend(1, 2);
            a.setHealth(5);
            p.setHealth(10);
            eat(Items.BREAD);
            eq(10, p.getHealth(), "the player after bread");
            eq(5, a.getHealth(), "the pet after bread");
            eat(Items.COOKED_BEEF);
            yes(p.getHealth() > 12, "the player after a steak " + p.getHealth());
            yes(a.getHealth() > 7, "the pet after a steak " + a.getHealth());
            eq(0, extraFood(Items.COOKED_BEEF), "food of a steak");
            eq(-1, extraFood(Items.BREAD), "food of bread (5)");
        });
        // ダッシュで敵にぶつかると、短く気絶させる / 走り出しが少し遅い（Lv.3でなくなる）
        c("goety:trampler", () -> {
            eq(1, speed(), "standing");
            p.setSprinting(true);
            walk(0.15, 5);
            yes(speed() < 1.25, "the first steps " + speed());
            go(2.2, 0, 0);
            tick(1);
            yes(stone(t), "not stunned");
        }).then(30, () -> {
            go(-5, 0, 3);
            walk(0.1, 30);
            eq(1.3, speed(), "after a while");
        });
        // ジャンプ長押しで力を溜め、離すと突進する / 溜めている間は動けない
        c("goety:trampler_servant", () -> {
            use();
            yes(speed() < 0.05, "can walk");
            yes(push(p) < 0.1, "at once");
        }).then(19, () -> {}).then(1, () -> m = 0).then(2, () -> yes(push(p) > 0.4, "no charge " + push(p)));
        // 敵を倒すほど攻撃力が重なって上がる（最大20体） / 倒れると重なりがなくなる
        c("goety:ravaged", () -> {
            eq(5, hit(5), "at first");
            for (int i = 0; i < 10; i++) kill();
            n = hit(5);
            for (int i = 0; i < 10; i++) kill();
            m = hit(5);
            yes(n > 5.5 && m > n + 0.5, "10 kills " + n + ", 20 kills " + m);
            for (int i = 0; i < 5; i++) kill();
            eq(m, hit(5), "25 kills");
            die();
            eq(5, hit(5), "after dying");
        });
        // 盾で防ぐか大ダメージを受けると、吠えて周りを吹き飛ばす / 移動速度-3%（Lv.3でなくなる）
        c("goety:ravager", () -> {
            eq(0.97, speed(), "speed");
            lost(by(t), 1);
            t.setDeltaMovement(0, 0, 0);
            tick(1);
            eq(0, push(t), "a small hit");
            took(by(t), 9);
            yes(push(t) > 0.6, "a big hit " + push(t));
            t.setDeltaMovement(0, 0, 0);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.ShieldBlockEvent(p, by(t), 5));
            yes(push(t) > 0.6, "a blocked hit " + push(t));
        });
        // 着ている防具の素材で、追加の防御力が変わる / 防具の耐久が少し減りやすい（Lv.3でなくなる）
        c("goety:armored_ravager", () -> {
            eq(0, armorChange(), "without armor");
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        }).then(3, () -> {
            n = extraArmor(Items.IRON_CHESTPLATE);
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        }).then(3, () -> {
            m = extraArmor(Items.NETHERITE_CHESTPLATE);
            yes(n > 0 && m > n, "iron " + n + ", netherite " + m);
            wear = 0;
        });
        c2("goety:armored_ravager", 100, 1, () -> {
            if (wear++ == 0) p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            p.setHealth(20);
            lost(by(t), 4);
        }, () -> between(108, 145, p.getItemBySlot(EquipmentSlot.CHEST).getDamageValue(), "wear after 100 hits (100 is normal)"));
        // 投げた薬が、味方には良い効果だけ、敵には悪い効果だけ効く / 薬がないと能力なし
        c("goety:witch_servant", () -> {
            a = friend(3, 1);
            throwPotion(Potions.POISON);
        }).then(5, () -> {
            yes(t.hasEffect(MobEffects.POISON), "the enemy isn't poisoned");
            hasnt(a, MobEffects.POISON, "the friend");
            throwPotion(Potions.SWIFTNESS);
        }).then(5, () -> {
            yes(a.hasEffect(MobEffects.MOVEMENT_SPEED), "the friend isn't faster");
            hasnt(t, MobEffects.MOVEMENT_SPEED, "the enemy");
        });
        // 殴られるとウォートリングが飛び出し、自分の悪い効果を1つ持っていく / 20秒に1回
        c("goety:warlock_servant", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1000));
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 1000));
            lost(by(t), 1);
            eq(1, bad(p).size(), "bad effects left of two");
        }).then(40, () -> {
            yes(missing(t) > 0, "no wartling");
            lost(by(t), 1);
            eq(1, bad(p).size(), "a second time at once");
        }).then(365, () -> {
            lost(by(t), 1);
            eq(0, bad(p).size(), "after 20 s");
        });
        // 近くの味方を、しゃがんでいる間ゆっくり回復する / 自分は回復しない
        c("goety:heretic_servant", () -> {
            a = friend(1, 2);
            a.setHealth(5);
            p.setHealth(10);
        }).then(100, () -> {
            eq(5, a.getHealth(), "standing");
            p.setShiftKeyDown(true);
        }).then(100, () -> {
            yes(a.getHealth() > 6, "the friend has " + a.getHealth());
            eq(10, p.getHealth(), "the player");
        });
        // 体力が半分を切ると、短い再生と速さの薬が自動で効く / 1分に1回
        c("goety:maverick_servant", () -> {
            wounded(9);
            yes(p.hasEffect(MobEffects.REGENERATION) && p.hasEffect(MobEffects.MOVEMENT_SPEED), "no potion");
            p.removeAllEffects();
            wounded(9);
            hasnt(p, MobEffects.REGENERATION, "a second time the player");
        }).then(1205, () -> {
            wounded(9);
            yes(p.hasEffect(MobEffects.REGENERATION), "not after a minute");
        });
        // ポーションを飲むと、近くの味方やペットにも同じ効果が半分の時間かかる / 悪い効果も分けてしまう
        c("goety:reprobate_servant", () -> {
            a = friend(1, 2);
            b = friend(20, 5);
            drink(Potions.SWIFTNESS);
            eq(PotionUtils.getMobEffects(PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS)).get(0).getDuration() / 40.0, left(a, MobEffects.MOVEMENT_SPEED), "seconds for the pet");
            hasnt(b, MobEffects.MOVEMENT_SPEED, "the pet far away");
            hasnt(t, MobEffects.MOVEMENT_SPEED, "the enemy");
            drink(Potions.POISON);
            yes(a.hasEffect(MobEffects.POISON), "keeps the bad ones to itself");
            hasnt(t, MobEffects.POISON, "the enemy");
            a.removeAllEffects();
            a.setHealth(5);
            drink(Potions.HEALING);
            between(6, 8, a.getHealth(), "healing (4) half as strong");
            a.removeAllEffects();
            eat(Items.HONEY_BOTTLE);
            yes(a.getActiveEffects().isEmpty(), "shares other drinks");
        });
        // 8マス以上走ってからの攻撃が、敵を大きく突き飛ばす / 短い距離では効果が半分
        c("goety:twilight_goat", () -> {
            go(-5, 0, 0);
            p.setSprinting(true);
            walk(0.2, 5);
            t.setDeltaMovement(0, 0, 0);
            hit(1);
            n = push(t);
            t.setDeltaMovement(0, 0, 0);
            t.setPos(at(6, 0, 0));
            walk(0.2, 40);
            hit(1);
            yes(n > 0.7 && push(t) > 1.2 && push(t) > n * 1.4, "after 9 blocks " + push(t) + ", after 1 " + n);
        });
        // 水中で敵を殴ると魚の影が噛みつく。敵の体力が減るほど数が増える（1〜3匹） / 陸では威力が半分
        c("goety:snapper", () -> hit(1)).then(30, () -> {
            eq(2, missing(t), "on land");
            water();
            t.setHealth(24);
            more(t, 0.1F);
        }).then(30, () -> {
            n = missing(t);
            yes(n > 1, "a healthy one lost " + n);
            t.setHealth(12);
            more(t, 0.1F);
        }).then(30, () -> {
            m = 12 - t.getHealth();
            t.setHealth(7.9F);
            more(t, 0.1F);
        }).then(30, () -> yes(Math.abs(m - n * 2) < 0.3 && Math.abs(7.9 - t.getHealth() - n * 3) < 0.4, "bites: healthy " + n + ", half " + m + ", weak " + (7.9 - t.getHealth())));
        // 水中で殴った敵は、しばらく受けるダメージが2割増える / 陸では続く時間が半分
        c("goety:gnasher", () -> {
            eq(5, hit(5), "first hit on land");
            eq(6, hit(5), "second hit on land");
        }).then(55, () -> {
            eq(5, hit(5), "after 2.5 s on land");
            instead(EntityType.VINDICATOR);
            water();
            eq(5, hit(5), "first hit in water");
            eq(6, hit(5), "second hit");
            t.setHealth(24);
            t.invulnerableTime = 0;
            t.hurt(p.damageSources().generic(), 5);
            eq(6, missing(t), "damage by others");
        });
        // 敵を見つめ続けると、溜めて光線を撃つ / 溜めている間に殴られると止まる
        c("goety:guardian_servant", () -> look(0, 4)).then(20, () -> {
            eq(0, missing(t), "too early");
            lost(by(t), 1);
        }).then(20, () -> eq(0, missing(t), "in spite of the hit")).then(30, () -> yes(missing(t) >= 4, "the ray did " + missing(t)));
        // 周りの敵の攻撃の速さを下げる / 陸では範囲が半分
        c("goety:elder_guardian_servant", () -> t.setPos(at(6, 0, 0))).then(100, () -> {
            eq(0, missed(t), "on land, 6 blocks away");
            t.setPos(at(3, 0, 0));
        }).then(100, () -> {
            yes(missed(t) > 5, "on land, 3 blocks away: " + missed(t));
            t.discard();
            t = foe(EntityType.VINDICATOR, 5.4, 0);
            water();
            t.setPos(at(5.4, 0, 0));
        }).then(100, () -> yes(missed(t) > 5, "in water, 5 blocks away: " + missed(t)));
        // 溜めた攻撃が前方の敵全部に当たり、受けるダメージを増やす / 移動速度-3%（Lv.3でなくなる）
        c("goety:bear_servant", () -> {
            eq(0.97, speed(), "speed");
            a = foe(EntityType.VINDICATOR, 3, 1.5);
            hit(1);
            yes(missing(a) >= 2, "the one beside it " + missing(a));
            yes(Probe.slimed(t) && Probe.slimed(a), "not weaker");
        });
        // 凍えず、寒い場所で防御力が上がる / 暑い場所では移動速度-3%（Lv.3でなくなる）
        c("goety:polar_bear_servant", () -> {
            frost(0);
            eq(0, armorChange(), "armor in the plains");
            eq(1, speed(), "in the plains");
            biome("snowy_plains");
            yes(armorChange() > 1, "armor in the cold");
            biome("desert");
            eq(0.97, speed(), "in the desert");
        });
        // 溜めた一撃で敵を高く放り上げる / ネザーの外では、体力が3割を切ると効果が半分
        c("goety:hoglin_servant", () -> {
            hit(1);
            yes(t.getDeltaMovement().y > 0.6, "up with " + t.getDeltaMovement().y);
            p.setHealth(5);
            again();
            t.setDeltaMovement(0, 0, 0);
            hit(1);
            yes(t.getDeltaMovement().y < 0.6, "badly hurt");
            nether(() -> {
                again();
                t.setDeltaMovement(0, 0, 0);
                hit(1);
                yes(t.getDeltaMovement().y > 0.6, "badly hurt in the nether");
            });
        });
        // 燃えている間、足が速くなり、ぶつかった敵を爆発で吹き飛ばす / 燃えていない間は、ぶつかった敵を押し返すだけになる
        c("goety:burning_hoglin", () -> {
            eq(1, speed(), "not burning");
            go(2.2, 0, 0);
            p.setSprinting(true);
            tick(1);
            eq(0, missing(t), "ram without fire");
            p.setSprinting(false);
            p.setSecondsOnFire(10);
            tick(1);
            yes(speed() > 1.1, "burning");
            p.setSprinting(true);
            tick(1);
            yes(missing(t) >= 3 && push(t) > 0.3, "ram with fire " + missing(t));
        });
        // 最初に殴った敵に印がつき、その敵へのダメージ+25%、居場所も見える / 印のない敵へのダメージ-8%（Lv.3でなくなる）
        c("goety:black_beast", () -> {
            hit(5);
            yes(t.hasEffect(MobEffects.GLOWING), "the prey can't be seen");
            eq(6.25, hit(5), "the prey");
            a = foe(EntityType.VINDICATOR, 3, 2);
            eq(4.6, hit(a, 5), "another");
            eq(6.25, hit(5), "the prey again");
        });
        // 届かない距離の敵を攻撃すると、獣の頭が飛んで噛みつく / 8秒に1回
        c("goety:beast_head", () -> {
            t.setPos(at(9, 0, 0));
            look(0, 3);
            swing();
        }).then(30, () -> {
            yes(missing(t) >= 4, "bite " + missing(t));
            t.setHealth(24);
            swing();
        }).then(30, () -> eq(0, missing(t), "again at once"));
        // 攻撃でときどき敵の足に根がからみ、動けなくなる / 火のダメージ+30%
        c("goety:whisperer", () -> {
            fire(1.3);
            for (int i = 0; i < 12; i++) {
                again();
                hit(1);
            }
            yes(stuck(t), "not held");
        });
        // 水中で敵を海藻にからませる / 陸では効果が半分
        c("goety:wavewhisperer", () -> {
            hit(1);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 1.5, "on land");
            instead(EntityType.VINDICATOR);
            Probe.reset(p);
            water();
            hit(1);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 3, "in water");
        });
        // ジャンプ攻撃の着地が周りの敵にも当たる / 着地後1秒は動きが遅い。火に弱い
        c("goety:leapleaf", () -> {
            yes(took(p.damageSources().inFire(), 5) > 5.4, "fire");
            land(1.2F);
            yes(missing(t) >= 3, "landing did " + missing(t));
            yes(speed() < 0.95, "speed after landing");
        }).then(25, () -> eq(1, speed(), "a second later"));
        // 小回りがきき、攻撃が防具を少し無視する / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:stone_ministrosity", () -> {
            eq(19, health(), "health");
            yes(speed() > 1.02, "no nimbler");
            t.getAttribute(Attributes.ARMOR).setBaseValue(18);
            n = hit(8);
            com.dragon.soulcards.game.Souls.equip(p, 0, null);
            yes(n > hit(8) * 1.1, "through armor " + n + ", without the card " + hit(8));
        });
        // 火のダメージを受けず、火の中で速くなる / 水の中では少し遅くなる（Lv.3でなくなる）
        c("goety:redstone_ministrosity", () -> {
            fire(0);
            p.setRemainingFireTicks(100);
            yes(fireSpeed() > 1.1, "in the fire " + fireSpeed());
            p.clearFire();
            water();
            yes(speed() < 0.95, "in water");
        });
        // 強い攻撃がときどき冷気になって広がり、敵を凍えさせる / 火のダメージ+35%
        c("goety:ice_golem", () -> {
            fire(1.35);
            a = foe(EntityType.VINDICATOR, 3, 3);
            for (int i = 0; i < 12; i++) {
                again();
                hit(1);
            }
            yes(a.getTicksFrozen() > 0 && a.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "nobody freezes");
        });
        // しゃがむと足もとに地雷をまき、踏んだ敵が爆発する（地形は壊れない） / 移動速度-3%（Lv.3でなくなる）
        c("goety:redstone_golem", () -> {
            eq(0.97, speed(), "speed");
            p.setShiftKeyDown(true);
        }).then(35, () -> {
            p.setShiftKeyDown(false);
            eq(0, missing(t), "far away");
        }).then(20, () -> t.setPos(at(0.5, 0, 0))).then(5, () -> {
            yes(missing(t) >= 4, "mine " + missing(t));
            eq(20, p.getHealth(), "the player");
            yes(level.getBlockState(zero.below()).is(Blocks.STONE), "a hole in the ground");
        });
        // 殴られると、ときどき足もとに地雷が落ちる / 自分も小さなダメージを受ける
        c("goety:hostile_redstone_golem", () -> {
            for (int i = 0; i < 12 && !did("struck"); i++) lost(by(t), 0.1F);
            yes(p.getHealth() < 20 - 0.9, "the player has " + p.getHealth());
        }).then(25, () -> t.setPos(at(0.5, 0, 0))).then(5, () -> yes(missing(t) >= 4, "mine " + missing(t)));
        // 体が大きく硬くなり、溜めた一撃が地面を割って広がる / 移動速度-10%（Lv.3でなくなる）
        c("goety:redstone_monstrosity", () -> {
            eq(0.9, speed(), "speed");
            yes(health() > 24 && armorChange() > 1, "health " + health() + ", armor " + armorChange());
            a = foe(EntityType.VINDICATOR, 1, 4);
            hit(1);
            yes(missing(a) >= 4, "the ground did " + missing(a));
        });
        // 体力が半分を切ると、レッドストーンキューブを3体呼ぶ / 呼んだ後10秒は防御力ダウン
        c("goety:hostile_redstone_monstrosity", () -> {
            wounded(9);
            eq(3, Probe.pals(p, "cube"), "cubes");
            yes(took(by(t), 5) > 5.5, "right after");
        }).then(205, () -> eq(5, took(by(t), 5), "10 s after"));
        // 倒れた時、持ち物をその場で失わず、守られた形で残す / 移動速度-5%（Lv.3でなくなる）
        c("goety:grave_golem", () -> {
            eq(0.95, speed(), "speed");
            ItemEntity i = drop(Items.DIAMOND, 1, 1);
            var e = new net.minecraftforge.event.entity.living.LivingDropsEvent(p, p.damageSources().generic(), new java.util.ArrayList<>(java.util.List.of(i)), 0, false);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
            yes(i.isInvulnerable() && i.getAge() < 0, "burns or vanishes");
        });
        // 溜めた攻撃で火の玉が3発飛ぶ / 水の中に入るとダメージ
        c("goety:blaze_servant", () -> hit(1)).then(12, () -> {
            yes(missing(t) >= 3 && t.isOnFire(), "fireballs did " + missing(t));
            rain();
        }).then(100, this::hurtByWater);
        // 盾が4枚まわり、1枚ごとに1回ぶんダメージを減らす。火を受けると回復する / 水の中に入ると盾が全部消える
        c("goety:wildfire", () -> eq(0, 0, "")).then(500, () -> {
            eq(4, Probe.plates(p), "shields");
            for (int i = 0; i < 4; i++) yes(took(by(t), 6) < 4, "hit " + (i + 1));
            eq(6, took(by(t), 6), "fifth hit");
            p.setHealth(10);
            p.setRemainingFireTicks(0);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().inFire(), 0.5F);
            yes(p.getHealth() > 10.4, "fire " + p.getHealth());
        }).then(300, () -> {
            yes(Probe.plates(p) > 0, "don't come back");
            water();
            eq(0, Probe.plates(p), "in water");
        });
        // ときどき、小さな火の玉が敵へ飛ぶ / 最大体力ハート半分減少（Lv.3でなくなる）
        c("goety:mini_ghast", () -> eq(19, health(), "health")).then(40, () -> yes(missing(t) > 0 && t.isOnFire(), "no fireball"));
        // 使うと、大きな爆発する弾を撃つ / 防御力-2（Lv.3でなくなる）。打ち返されると大ダメージ
        c("goety:ghast_servant", () -> {
            yes(armorChange() < 0, "armor");
            a = foe(EntityType.VINDICATOR, 3, 2);
            look(0, 5);
            use();
        }).then(15, () -> {
            yes(missing(t) >= 6 && missing(a) > 0, "blast " + missing(t) + " and " + missing(a));
            var ball = new net.minecraft.world.entity.projectile.LargeFireball(level, t, 0, 0, 0, 1);
            yes(took(p.damageSources().fireball(ball, t), 5) >= 9, "a fireball that comes back");
        });
        // 落下のダメージを受けず、高く弾む / 攻撃力-3%（Lv.3でなくなる）
        c("goety:slime_servant", () -> {
            eq(4.85, hit(5), "attack");
            land(12);
            eq(20, p.getHealth(), "a fall");
            yes(Probe.sum(p, "jump") > 0, "no higher jumps"); // ClientSmoke
        });
        // 溶岩の上でも弾み、火のダメージ-50% / 水の中では攻撃力-5%（Lv.3でなくなる）
        c("goety:magma_cube_servant", () -> {
            fire(0.5);
            yes(Probe.sum(p, "lavawalk") > 0 && Probe.sum(p, "jump") > 0, "sinks in lava"); // ClientSmoke
            eq(5, hit(5), "on land");
            water();
            yes(hit(5) < 4.8, "in water");
        });
        // 息が2倍続き、近くの味方の息も回復する / 乾いた場所では防御力-1（Lv.3でなくなる）
        c("goety:tropical_slime_servant", () -> {
            eq(0, armorChange(), "armor in the plains");
            a = friend(1, 2);
            for (int y = 0; y < 5; y++) fill(Blocks.WATER, y);
            p.setAirSupply(200);
            a.setAirSupply(100);
        }).then(60, () -> between(165, 180, p.getAirSupply(), "air after 3 s (140 is normal)")).then(45, () -> {
            yes(a.getAirSupply() > 150, "the friend's air " + a.getAirSupply());
            dry();
            biome("desert");
            yes(armorChange() < 0, "armor in the desert");
        });
        // 火のダメージを受けず、ピグリンが近寄らない / 凍結のダメージ+20%
        c("goety:zpiglin_servant", () -> {
            fire(0);
            frost(1.2);
            Mob pig = foe(EntityType.PIGLIN, 3, 2);
            pig.setTarget(null);
            pig.setTarget(p);
            yes(pig.getTarget() != p, "piglins attack");
        });
        // 金の武器の威力と丈夫さが大きく上がる / 金以外の武器では、威力の上がり方が半分
        c("goety:zpiglin_brute_servant", () -> {
            hold(Items.IRON_SWORD);
            eq(5.75, hit(5), "iron");
            hold(Items.GOLDEN_SWORD);
            eq(6.5, hit(5), "gold");
            p.getMainHandItem().setDamageValue(0);
            int worn = 0;
            for (int i = 0; i < 200; i++) {
                if (p.getMainHandItem().getItem() != Items.GOLDEN_SWORD) hold(Items.GOLDEN_SWORD);
                int before = p.getMainHandItem().getDamageValue();
                attack();
                worn += Math.max(0, p.getMainHandItem().getDamageValue() - before);
                if (p.getMainHandItem().getDamageValue() > 20) p.getMainHandItem().setDamageValue(5);
            }
            between(40, 130, worn, "wear of 200 hits");
        });
        // 空中にいる間、攻撃すると足もとの地面から牙が生える / アンデッド特効のダメージ+20%
        c("goety:bound_evoker", () -> {
            smite(1.2);
            t.setPos(at(1.5, 0, 0));
            t.setHealth(24);
            swing();
            eq(0, missing(t), "on the ground");
            go(0, 2.5, 0);
            p.setOnGround(false);
            tick(1);
            swing();
            yes(missing(t) >= 4, "from the air " + missing(t));
        });
        // 空中でしゃがむと、足もとに一瞬だけ岩の足場ができる / 5秒に1回
        c("goety:bound_geomancer", () -> {
            falling(5, 3);
            p.setDeltaMovement(0, -0.5, 0);
            p.setShiftKeyDown(true);
            tick(1);
            yes(p.getDeltaMovement().y >= 0 && p.fallDistance == 0, "falls on with " + p.getDeltaMovement().y);
            p.setShiftKeyDown(false);
            tick(1);
            p.setDeltaMovement(0, -0.5, 0);
            p.setShiftKeyDown(true);
            tick(1);
            yes(p.getDeltaMovement().y < 0, "twice at once");
        });
        // 殴ってきた敵の頭上に氷が落ちる / 火のダメージ+25%
        c("goety:bound_iceologer", () -> {
            fire(1.25);
            lost(by(t), 1);
        }).then(25, () -> yes(missing(t) >= 4 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the ice did " + missing(t)));
        // 悪い効果が続く時間-40%。殴ってきた敵を凍えさせる / 良い効果も10%短くなる（Lv.3でなくなる）
        c("goety:bound_cryologer", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1000));
            eq(600, p.getEffect(MobEffects.WEAKNESS).getDuration(), "bad");
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1000));
            eq(900, p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration(), "good");
            lost(by(t), 1);
            yes(t.getTicksFrozen() > 0, "not cold");
        });
        // ゆっくり落ち、空中で方向を変えられる / 地上では攻撃力-3%（Lv.3でなくなる）
        c("goety:bound_wind_caller", () -> {
            eq(4.85, hit(5), "on the ground");
            yes(Probe.sum(p, "airsteer") > 0, "no turns in the air"); // ClientSmoke
            falling(8, 4);
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast");
            eq(5, hit(5), "in the air");
        });
        // ダメージを受けるほど電気が溜まり、溜まると周りへ放電する / 水の中では自分にも当たる
        c("goety:bound_storm_caster", () -> {
            a = foe(EntityType.VINDICATOR, 2, 3);
            for (int i = 0; i < 3; i++) lost(by(t), 0.1F);
            eq(0, missing(t), "after three hits");
            lost(by(t), 0.1F);
            yes(missing(t) >= 5 && missing(a) >= 5, "discharge " + missing(t) + " and " + missing(a));
            yes(p.getHealth() > 19, "on land the player lost some");
            Probe.reset(p);
            water();
            p.setHealth(20);
            for (int i = 0; i < 4; i++) lost(by(t), 0.1F);
            yes(p.getHealth() < 19.4, "in water the player is fine");
        });
        // 近くの敵が、少しずつ毒のダメージを受ける / 火のダメージ+30%
        c("goety:insect_swarm", () -> fire(1.3)).then(80, () -> yes(t.hasEffect(MobEffects.POISON) && missing(t) > 0, "no poison: " + missing(t)));
        // 敵を倒すと、短い間だけ繭の殻（追加体力）がつく / 移動速度-3%（Lv.3でなくなる）
        c("goety:carrion_maggot", () -> {
            eq(0.97, speed(), "speed");
            kill();
            yes(p.getAbsorptionAmount() > 1, "no cocoon");
        }).then(320, () -> eq(0, p.getAbsorptionAmount(), "still there after 16 s"));
        // 敵を倒すと、うじ虫が生まれて一緒に戦う（最大3匹） / 敵を倒さずに出せるのは、溜めた攻撃での短い1匹だけ（15秒に1回）
        c("goety:carrion_fly", () -> {
            eq(0, Probe.pals(p, "maggot"), "at first");
            hit(1);
            eq(1, Probe.pals(p, "maggot"), "after a strong hit");
            hit(1);
            eq(1, Probe.pals(p, "maggot"), "after another right away");
            kill();
            eq(2, Probe.pals(p, "maggot"), "after a kill");
            for (int i = 0; i < 5; i++) kill();
            eq(3, Probe.pals(p, "maggot"), "after six");
        }).then(120, () -> yes(missing(t) >= 4, "they did " + missing(t)));
        // 使うと、目の前につるの壁が生える / 火で一気に燃える
        c("goety:quick_growing_vine", () -> {
            use();
            wallStops(true);
        }).then(40, () -> {
            wallStops(true);
            block(3, 0, 0, Blocks.FIRE);
            p.setRemainingFireTicks(0);
        }).then(12, () -> {
            level.removeBlock(zero.offset(3, 0, 0), false);
            wallStops(false);
        });
        // 水中で、追ってくる敵の前に昆布の壁を生やす / 陸では壁の続く時間が半分
        c("goety:quick_growing_kelp", () -> {
            use();
            wallStops(true);
        }).then(70, () -> yes(Probe.walls(p) == 1, "gone before 4 s on land")).then(15, () -> {
            yes(Probe.walls(p) == 0, "still there after 4 s on land");
            water();
            Probe.forgetWaitingOnly(p);
            use();
        }).then(150, () -> yes(Probe.walls(p) == 1, "gone before 8 s in water")).then(15, () -> yes(Probe.walls(p) == 0, "still there after 8 s in water"));
        // 止まっている間、近くの敵へ毒の針を撃つ / 動いている間は、弱い針が6秒に1本だけになる。火に弱い
        c("goety:poison_quill_vine", () -> yes(took(p.damageSources().inFire(), 5) > 5.4, "fire")).then(40, () -> {
            yes(missing(t) > 0 && t.hasEffect(MobEffects.POISON), "no quill");
        });
        // 水中で触れた敵に毒を与え、針を飛ばす / 陸では効果が半分
        c("goety:poison_anemone", () -> {}).then(60, () -> {
            between(0.5, 2.6, missing(t), "on land");
            t.removeAllEffects();
            t.setHealth(t.getMaxHealth());
            water();
        }).then(60, () -> {
            yes(missing(t) > 0, "no needle in water");
            t.discard();
            t = foe(EntityType.VINDICATOR, 1, 0);
            Probe.forgetWaitingOnly(p);
        }).then(8, () -> yes(t.hasEffect(MobEffects.POISON), "touching doesn't poison"));
        // 使うと触手が伸び、前方の敵をまとめて打つ / 水や雨のない場所では短くなる
        c("goety:gulf_tentacle", () -> {
            a = foe(EntityType.VINDICATOR, 3, 1.2);
            b = foe(EntityType.VINDICATOR, 5.4, 0);
            use();
            yes(missing(t) > 0 && missing(a) > 0, "missed: " + missing(t) + ", " + missing(a));
            eq(0, missing(b), "5 blocks away on dry land");
            block(-2, -1, 2, Blocks.WATER);
            tick(1);
            again();
            use();
            yes(missing(b) > 0, "5 blocks away at the water");
        });
        // 使うと火山が生え、燃える岩が降る / 自分も近すぎると当たる
        c("goety:volcano", () -> {
            for (int i = 0; i < 6; i++) foe(EntityType.VINDICATOR, 1 + i, i % 2 == 0 ? 1.5 : -1.5);
            use();
        }).then(120, () -> {
            yes(total() >= 5, "rocks did " + total());
            eq(20, p.getHealth(), "3 blocks away the player");
            t.setPos(at(0.8, 0, 0));
            again();
            use();
        }).then(100, () -> yes(p.getHealth() < 20, "too near, but the player is fine"));
        // 使うと、正面に石の壁が数秒立つ / 後ろと横は守れない
        c("goety:totemic_wall", () -> {
            use();
            wallStops(true);
        }).then(130, () -> wallStops(false));
        // 使うと柱を置き、数秒後に爆発する / 壊されると爆発しない
        c("goety:totemic_bomb", () -> {
            use();
            eq(0, missing(t), "at once");
        }).then(75, () -> yes(missing(t) >= 6, "blast " + missing(t)));
        // 使うと氷の壁が立ち、壊れると敵を鈍らせる霧が広がる / 火や暑い場所ではすぐ溶ける
        c("goety:glacial_wall", () -> {
            use();
            wallStops(true);
            t.setPos(at(4, 0, 0));
        }).then(60, () -> {
            wallStops(true);
            t.setPos(at(4, 0, 0));
        }).then(66, () -> {
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "no fog at the end");
            biome("desert");
            again();
            use();
            wallStops(true);
        }).then(60, () -> wallStops(false));
        // 使うと分身が現れ、敵が分身を狙う / 自分が殴られると分身も消える
        c("goety:doppelganger", () -> {
            use();
            yes(((Mob) t).getTarget() == null, "still after the player");
            ((Mob) t).setTarget(p);
            yes(((Mob) t).getTarget() == null, "finds the player again");
            lost(by(t), 1);
            ((Mob) t).setTarget(p);
            yes(((Mob) t).getTarget() == p, "a hit doesn't end it");
        });
        // 近くの敵がときどき足を止めて光に見とれる / 自分が光って少し見つかりやすい（Lv.3でなくなる）
        c("goety:sprite", () -> {
            eq(1.1, seen(), "seen");
            yes(p.hasEffect(MobEffects.GLOWING), "doesn't glow");
            for (int i = 0; i < 40 && !stone(t); i++) {
                again();
                tick(5);
            }
            yes(stone(t), "never stops");
        });
        // 使うと、レベルに応じた術がランダムで1つ出る / 何が出るか選べない
        c("goety:sorcerer", () -> n = 0);
        c2("goety:sorcerer", 12, 25, () -> {
            t.setHealth(24);
            t.setPos(at(3, 0, 0));
            t.setDeltaMovement(0, 0, 0);
            p.setHealth(10);
            look(0, 5);
            again();
            use();
        }, () -> yes(did("key"), "no spell"));
        // 殴られるたびに剣が1本浮かび（最大5本）、技キーで全部飛ばす / 剣が浮いている間、受けるダメージが増える
        c("goety:envioker", () -> {
            eq(5, took(by(t), 5), "without a sword");
            eq(1, Probe.swords(p), "swords after one hit");
            yes(took(by(t), 5) > 5.4, "with a sword");
            lost(shotBy(t), 0.1F);
            eq(2, Probe.swords(p), "swords after two hits and an arrow");
            for (int i = 0; i < 6; i++) lost(by(t), 0.1F);
            eq(5, Probe.swords(p), "at most");
            use();
            eq(0, Probe.swords(p), "left");
            eq(5, took(shotBy(t), 5), "after throwing them");
        }).then(30, () -> {
            n = missing(t);
            yes(n >= 15, "five swords did " + n);
            t.setHealth(24);
            lost(by(t), 0.1F);
            use();
        }).then(30, () -> {
            eq(n / 5, missing(t), "one sword, five did " + n);
            t.setHealth(24);
            use();
        }).then(30, () -> eq(0, missing(t), "without a sword"));
        // 攻撃していない間は姿が薄く、現れて最初の一撃+30% / 攻撃直後の2秒はよく見える
        c("goety:tormentor", () -> {}).then(10, () -> {
            yes(p.hasEffect(MobEffects.INVISIBILITY), "can be seen");
            eq(6.5, hit(5), "first hit");
            eq(5, hit(5), "second hit");
        }).then(20, () -> hasnt(p, MobEffects.INVISIBILITY, "after attacking the player"));
        // 魔法のダメージ-50%、魔法を使う敵へのダメージ+25% / 自分の良い効果が10%短くなる（Lv.3でなくなる）
        c("goety:inquillager", () -> {
            eq(5, took(p.damageSources().magic(), 10), "magic");
            eq(5, hit(5), "a vindicator");
            instead(EntityType.EVOKER);
            eq(6.25, hit(5), "an evoker");
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1000));
            yes(p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() < 950, "a good potion");
        });
        // 矢が当たった敵に疫病がつき、近くの敵にも広がる / 近くで殴る攻撃力-10%（Lv.3でなくなる）
        c("goety:conquillager", () -> {
            eq(4.5, hit(5), "attack");
            a = foe(EntityType.VINDICATOR, 3, 2);
            arrow(t, 1, false);
            yes(!bad(t).isEmpty() && !bad(a).isEmpty(), "plague " + bad(t) + " and " + bad(a));
        });
        // 近くで一番傷ついた味方を、少しずつ回復する / 自分の攻撃力-12%（Lv.3でなくなる）
        c("goety:preacher", () -> {
            eq(4.4, hit(5), "attack");
            a = friend(1, 2);
            b = friend(1, -2);
            a.setHealth(4);
            b.setHealth(15);
        }).then(130, () -> {
            yes(a.getHealth() > 4.9, "the worst one has " + a.getHealth());
            eq(15, b.getHealth(), "the other one");
        });
        // 使うと味方の力と速さが上がり、敵は弱くなる（30秒） / 使った後、杖の守りがなくなり防御力-2（Lv.3でなくなる）
        c("goety:minister", () -> {
            a = friend(1, 2);
            eq(0, armorChange(), "armor before");
            use();
            has(a, MobEffects.DAMAGE_BOOST, 30, "the friend");
            has(a, MobEffects.MOVEMENT_SPEED, 30, "the friend");
            has(t, MobEffects.WEAKNESS, 30, "the enemy");
            yes(armorChange() < 0, "armor after");
        });
        // 体力が3割を切ると、近くの味方と召喚物の命を吸って大きく回復する / 味方がいないと少ししか回復しない
        c("goety:vizier", () -> {
            wounded(5);
            n = p.getHealth() - 5;
            Probe.reset(p);
            a = friend(1, 2);
            b = friend(1, -2);
            wounded(5);
            m = p.getHealth() - 5;
            yes(n > 0 && m > n + 3, "alone " + n + ", with friends " + m);
            yes(missing(a) > 0 && a.isAlive(), "the friend lost " + missing(a));
        });
        // ダッシュすると残像が残り、少し後に同じ敵へ剣を飛ばす / 防御力-1（Lv.3でなくなる）
        c("goety:vizier_clone", () -> {
            yes(armorChange() < 0, "armor");
            p.setSprinting(true);
        }).then(12, () -> eq(0, missing(t), "at once")).then(40, () -> yes(missing(t) >= 4, "the sword did " + missing(t)));
        // 骨の守りがつき、壊されるまで本体はダメージを受けない（1分で戻る） / 骨の守りが壊れてから10秒間は受けるダメージ+30%
        c("goety:skull_lord", () -> {}).then(5, () -> {
            n = p.getAbsorptionAmount();
            yes(n > 4, "guard " + n);
            p.setHealth(20);
            p.invulnerableTime = 0;
            p.hurt(by(t), 4);
            eq(20, p.getHealth(), "through the guard");
            p.invulnerableTime = 0;
            p.hurt(by(t), (float) n + 3);
            tick(1);
            eq(6.5, took(by(t), 5), "right after it broke");
        }).then(205, () -> eq(5, took(by(t), 5), "10 s after")).then(1000, () -> yes(p.getAbsorptionAmount() > 4, "not back after a minute"));
        // 剣の攻撃で敵がすぐに凍る / 剣以外の武器では効果が半分
        c("goety:bone_lord", () -> {
            hit(1);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 2.5, "a bare hand");
            instead(EntityType.VINDICATOR);
            hold(Items.IRON_SWORD);
            hit(1);
            yes(t.getTicksFrozen() > 0 && t.isFullyFrozen(), "not frozen");
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 5, "a sword");
        });
    }

    /** Shoots an arrow through the water, remembers where from. */
    private int underwater() {
        var o = new net.minecraft.world.entity.projectile.Arrow(level, p);
        o.setPos(at(-4, 0.9, 0));
        o.setNoGravity(true);
        o.shoot(1, 0, 0, 1.2F, 0);
        v = o.position();
        level.addFreshEntity(o);
        return o.getId();
    }

    private double longest;
    private int wear;

    /** More armor than the piece itself gives. */
    private double extraArmor(Item i) {
        return armor() - ((net.minecraft.world.item.ArmorItem) i).getDefense();
    }

    private double fireSpeed() {
        tick(1);
        return speed();
    }

    private boolean stuck(LivingEntity e) {
        return stone(e) || e.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && e.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 3;
    }

    private void axe() {
        eq(5, hit(5), "bare hand");
        hold(Items.IRON_AXE);
        yes(hit(5) > 5.5, "axe");
        // someone behind a shield
        Mob z = foe(EntityType.VINDICATOR, 2, 2);
        z.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        z.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
        look(37, 0);
        hit(z, 1);
        hit(z, 1);
        no(z.isUsingItem(), "still behind the shield");
    }

    /** Lets the mob go a step, positive = away from the player. */
    private void step(LivingEntity e, double x) {
        e.setPos(at(3, 0, 0));
        e.xo = e.getX();
        e.zo = e.getZ();
        e.setPos(e.getX() + x, e.getY(), e.getZ());
    }

    private double total() {
        double out = 0;
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(zero).inflate(20))) out += missing(m);
        return out;
    }

    /** How often of 40 tries the attack of this enemy comes to nothing. */
    private double missed(LivingEntity e) {
        int out = 0;
        for (int i = 0; i < 40; i++) if (took(by(e), 1) == 0) out++;
        return out;
    }

    private void drink(net.minecraft.world.item.alchemy.Potion what) {
        net.minecraftforge.event.ForgeEventFactory.onItemUseFinish(p, PotionUtils.setPotion(new ItemStack(Items.POTION), what), 0, ItemStack.EMPTY);
    }

    private void throwPotion(net.minecraft.world.item.alchemy.Potion what) {
        ThrownPotion o = new ThrownPotion(level, p);
        o.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), what));
        o.setPos(at(3, 1, 0.4));
        o.shoot(0, -1, 0, 0.8F, 0);
        level.addFreshEntity(o);
    }

    /** Is there a wall in front that turns enemies back and stops their arrows? */
    private void wallStops(boolean want) {
        Mob z = foe(EntityType.VINDICATOR, 2.5, 0.2);
        z.setDeltaMovement(0, 0, 0);
        var o = new net.minecraft.world.entity.projectile.Arrow(level, z);
        o.setPos(at(2.5, 1, -0.5));
        o.setNoGravity(true);
        level.addFreshEntity(o);
        Probe.things();
        eq(want ? 1 : 0, push(z) > 0.2 ? 1 : 0, "a wall turns enemies back");
        eq(want ? 1 : 0, o.isRemoved() ? 1 : 0, "a wall stops arrows");
        o.discard();
        z.discard();
    }
}
