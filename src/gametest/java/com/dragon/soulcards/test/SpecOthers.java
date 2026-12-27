package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Probe;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

import java.util.HashSet;
import java.util.Set;

/** Ice and Fire, Mutant Monsters, The Farlanders, the lava goblin, the caracal and the ghost of the player. */
class SpecOthers extends Spec {
    SpecOthers(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, true);
    }

    private void wounded(float health) {
        p.setHealth(Math.min(p.getMaxHealth(), health + 6));
        tick(1);
        p.setHealth(health);
        tick(1);
    }

    private void rain() {
        go(0, 0, 0);
        water();
        p.setHealth(20);
    }

    private void hurtByWater() {
        between(1, 4, 20 - p.getHealth(), "damage in water for 5 s");
    }

    private void again() {
        Probe.forgetWaitingOnly(p);
    }

    private Set<MobEffect> bad(LivingEntity e) {
        Set<MobEffect> s = new HashSet<>();
        for (MobEffectInstance i : e.getActiveEffects()) s.add(i.getEffect());
        return s;
    }

    /** The breath of a dragon in front, in two rows. */
    private void crouch() {
        a = foe(EntityType.VINDICATOR, 3, 1);
        look(0, 5);
        p.setShiftKeyDown(true);
    }

    @Override
    void cases() {
        // しゃがみ長押しで前方に炎の息を吐き続ける。火のダメージを受けない / 水に入っている間は、息の威力が半分で、受けるダメージ+25%
        c("iceandfire:fire_dragon", () -> {
            eq(0, took(p.damageSources().inFire(), 5), "fire");
            crouch();
        }).then(40, () -> {
            n = missing(t);
            yes(n > 0 && t.isOnFire() && missing(a) > 0, "no breath: " + n + ", " + missing(a));
        }).then(30, () -> {
            yes(missing(t) > n, "stops at once");
            p.setShiftKeyDown(false);
            Probe.reset(p);
            water();
            t.setHealth(24);
            t.clearFire();
            eq(5, took(by(t), 4), "a hit in water");
            p.setShiftKeyDown(true);
        }).then(40, () -> eq(0, missing(t), "breath in water"));
        // しゃがみ長押しで前方の敵を凍らせる冷気を吐く。水中で息が続く / 受ける火のダメージ+50%
        c("iceandfire:ice_dragon", () -> {
            eq(6, took(p.damageSources().inFire(), 4), "fire");
            crouch();
        }).then(40, () -> {
            yes(t.getTicksFrozen() > 0 && a.getTicksFrozen() > 0, "nobody freezes");
            p.setShiftKeyDown(false);
            for (int y = 0; y < 4; y++) fill(Blocks.WATER, y);
            p.setAirSupply(50);
        }).then(10, () -> yes(p.getAirSupply() > 200, "air " + p.getAirSupply()));
        // ジャンプ中にもう一度ジャンプすると羽ばたいて高く舞い上がる / 空中で受けるダメージ+20%
        c("iceandfire:hippogryph", () -> {
            yes(Probe.sum(p, "airjump") > 0 && Probe.sum(p, "airjumphigh") > 0, "no second jump"); // ClientSmoke
            eq(5, took(by(t), 5), "on the ground");
            p.setOnGround(false);
            eq(6, took(by(t), 5), "in the air");
        });
        // 気づかれずに近づいて殴ると、敵の持ち物を1つ奪うことがある / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("iceandfire:pixie", () -> {
            eq(18, health(), "health");
            eq(0, robbed(true), "robbed while they were watching");
            between(4, 38, robbed(false), "robbed of 40 that didn't notice");
        });
        // 一撃が重くなり、最大まで溜めて殴ると敵を高く放り投げる / 頭に受けるダメージ2倍
        c("iceandfire:cyclops", () -> {
            yes(hit(5) >= 7, "a blow " + hit(5));
            again();
            t.setDeltaMovement(0, 0, 0);
            hit(5);
            yes(t.getDeltaMovement().y > 0.6, "up with " + t.getDeltaMovement().y);
            Arrow o = new Arrow(level, t);
            o.setPos(p.getX(), p.getEyeY(), p.getZ());
            eq(8, took(p.damageSources().arrow(o, t), 4), "an arrow in the head");
            o.setPos(p.getX(), p.getY() + 0.5, p.getZ());
            eq(4, took(p.damageSources().arrow(o, t), 4), "an arrow in the leg");
        });
        // 使うと周りの敵がふらふらと自分に近づき、その間は攻撃してこない / 陸では移動速度-5%（Lv.3でなくなる）
        c("iceandfire:siren", () -> {
            yes(speed() < 0.97, "speed on land");
            t.discard();
            t = foe(EntityType.VINDICATOR, 5, 0);
            use();
        }).then(60, () -> {
            yes(((Mob) t).getTarget() == null, "attacks");
            ((Mob) t).setTarget(p);
        }).then(5, () -> yes(((Mob) t).getTarget() == null, "attacks after another look")).then(20, () -> {
            yes(dist() < 3.5, "still " + dist() + " away");
            water();
            eq(1, speed(), "speed in water");
        });
        // 砂や土の上でしゃがむと地中に潜って移動し、飛び出した場所の敵を打ち上げる / 受ける爆発ダメージ2倍
        c("iceandfire:deathworm", () -> {
            eq(8, took(p.damageSources().explosion(null, t), 4), "blast");
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            no(did("crouch"), "digs into stone");
            p.setShiftKeyDown(false);
            fill(Blocks.DIRT, -1);
        }).then(3, () -> p.setShiftKeyDown(true)).then(30, () -> {
            eq(0, took(by(t), 5), "a hit under the ground");
            yes(p.hasEffect(MobEffects.INVISIBILITY) && ((Mob) t).getTarget() == null, "still seen");
            go(2, 0, 0);
            p.setShiftKeyDown(false);
        }).then(62, () -> yes(missing(t) >= 4, "coming up did " + missing(t)));
        // 見つめた敵が枯れていく（ウィザー）。長く見るほど強くなる / 盲目や暗闇の効果中は、続く時間が半分
        c("iceandfire:cockatrice", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
            look(0, 5);
        }).then(50, () -> {
            between(0.4, 1.6, left(t, MobEffects.WITHER), "while the player is blind");
            t.removeAllEffects();
            p.removeAllEffects();
        }).then(25, () -> {
            yes(t.hasEffect(MobEffects.WITHER), "no withering");
            n = t.hasEffect(MobEffects.WITHER) ? t.getEffect(MobEffects.WITHER).getAmplifier() : 99;
            t.setHealth(24);
        }).then(100, () -> yes(t.hasEffect(MobEffects.WITHER) && t.getEffect(MobEffects.WITHER).getAmplifier() > n, "doesn't get stronger: " + t.getEffect(MobEffects.WITHER)));
        // 攻撃を振ると4本の羽が扇形に飛ぶ / 体力が3割を切ると攻撃力-30%（弱気）
        c("iceandfire:stymphalian_bird", () -> {
            a = foe(EntityType.VINDICATOR, 5, 1.8);
            b = foe(EntityType.VINDICATOR, 5, -1.8);
            look(0, 6);
            swing();
        }).then(12, () -> {
            yes(missing(t) > 0 && (missing(a) > 0 || missing(b) > 0), "feathers " + missing(t) + ", " + missing(a) + ", " + missing(b));
            Probe.reset(p);
            eq(5, hit(5), "attack");
            p.setHealth(5);
            eq(3.5, hit(5), "attack when badly hurt");
        });
        // 採掘と収穫が速くなり、落ちている物を遠くから集める / 攻撃力-8%（Lv.3でなくなる）
        c("iceandfire:myrmex_worker", () -> {
            eq(4.6, hit(5), "attack");
            yes(dig(Blocks.STONE) > 1.1 && dig(Blocks.WHEAT) > 1.1 && dig(Blocks.DIRT) > 1.1, "digging");
            drop(Items.GOLD_INGOT, -3.5, 0);
        }).then(50, () -> eq(1, p.getInventory().countItem(Items.GOLD_INGOT), "gold from 3 blocks away"));
        // 近くに味方（仲間・ペット）がいるほど攻撃力と防御力が上がる / 1人の時は、攻撃力+5%だけになる
        c("iceandfire:myrmex_soldier", () -> {
            eq(5.25, hit(5), "alone");
            eq(0, armorChange(), "armor alone");
            friend(1, 2);
            tick(1);
            n = hit(5);
            m = armorChange();
            friend(1, -2);
            tick(1);
            yes(n > 5.1 && hit(5) > n + 0.1, "one friend " + n + ", two " + hit(5));
            yes(m > 0 && armorChange() > m, "armor with one friend " + m + ", with two " + armorChange());
        });
        // 3秒動かずにいると姿が消え、次の一撃が3倍になって毒を与える / 動いている間は攻撃力-5%（Lv.3でなくなる）
        c("iceandfire:myrmex_sentinel", () -> {
            walk(0.2, 1);
            eq(4.75, hit(5), "moving");
            hasnt(t, MobEffects.POISON, "from that the enemy");
        }).then(70, () -> {
            yes(p.hasEffect(MobEffects.INVISIBILITY), "can be seen");
            eq(15, hit(5), "from the ambush");
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            yes(hit(5) < 6, "the second hit " + hit(5));
        });
        // 使うと短い間だけ自由に飛べ、着地するとまわりの敵に毒を与える / 着地後3秒は足が遅い
        c("iceandfire:myrmex_royal", () -> {
            use();
            yes(p.getDeltaMovement().y > 0.3 && Probe.on(p, "fly"), "doesn't take off"); // the flying: ClientSmoke
            p.setOnGround(false);
            go(0, 4, 0);
        }).then(110, () -> {
            hasnt(t, MobEffects.POISON, "before landing the enemy");
            go(0, 0, 0);
            p.setOnGround(true);
        }).then(2, () -> {
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            yes(speed() < 0.95, "speed after landing");
        }).then(65, () -> eq(1, speed(), "3 s after landing"));
        // 体力が半分を切ると、助けに来る働きアリを3匹呼ぶ / 移動速度-5%（Lv.3でなくなる）
        c("iceandfire:myrmex_queen", () -> {
            eq(0.95, speed(), "speed");
            wounded(9);
            eq(3, Probe.pals(p, "ant"), "ants");
        }).then(100, () -> yes(missing(t) >= 4, "they did " + missing(t)));
        // 攻撃が当たるたび、ときどき小さな羽アリが現れて一緒に刺す / 受ける範囲攻撃のダメージ+20%
        c("iceandfire:myrmex_swarmer", () -> {
            eq(6, took(p.damageSources().explosion(null, t), 5), "blast");
            for (int i = 0; i < 15 && Probe.pals(p, "ant") == 0; i++) {
                again();
                hit(0.1F);
            }
            yes(Probe.pals(p, "ant") > 0, "no ant");
        }).then(60, () -> yes(missing(t) >= 2, "it did " + missing(t)));
        // 殴られた時、突風でまわりの敵を押し返す / 飛び道具で受けるダメージ+30%
        c("iceandfire:amphithere", () -> {
            eq(6.5, took(shotBy(t), 5), "an arrow");
            eq(0, push(t), "gust from an arrow");
            a = foe(EntityType.VINDICATOR, 2, 2);
            lost(by(t), 1);
            yes(push(t) > 0.5 && push(a) > 0.5, "gust " + push(t) + ", " + push(a));
        });
        // 水中から跳び出すと大ジャンプになり、着地で周りを押しつぶす / 水から2分以上離れると攻撃力-8%（Lv.3でなくなる）
        c("iceandfire:sea_serpent", () -> {
            land(3);
            eq(0, missing(t), "landing without water");
            water();
            floorless();
            p.setPos(p.getX(), p.getY() + 1.5, p.getZ());
            p.baseTick();
            tick(1);
            yes(p.getDeltaMovement().y > 0.8, "jump " + p.getDeltaMovement().y);
            go(0, 0, 0);
            land(3);
            yes(missing(t) >= 6, "landing did " + missing(t));
            eq(5, hit(5), "attack");
        }).then(2460, () -> eq(4.6, hit(5), "attack after two minutes on land"));
        // 傷つくほど回復が速くなり、攻撃回数も増える / 燃えている間は回復が半分
        c("iceandfire:hydra", () -> {
            eq(1, attackSpeed(), "attacks in good health");
            p.setHealth(15);
        }).then(60, () -> {
            n = p.getHealth() - 15;
            p.setHealth(4);
            tick(1);
            yes(attackSpeed() > 1.1, "attacks when hurt " + attackSpeed());
        }).then(60, () -> {
            m = p.getHealth() - 4;
            yes(m > n && m >= 1, "3 s heal " + n + " at 15 life, " + m + " at 4");
            p.setHealth(10);
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1000));
            p.setRemainingFireTicks(1000);
        }).then(100, () -> eq(11, p.getHealth(), "while burning"));
        // 敵を倒すと、その敵の防御力を30秒だけ自分がまとう / まとっている間、移動速度-8%（Lv.3でなくなる）
        c("iceandfire:dread_thrall", () -> {
            fall(0);
            eq(0, armor(), "from someone without armor");
            eq(1, speed(), "speed before");
            fall(12);
            eq(12, armor(), "armor of a knight");
            yes(speed() < 0.95, "speed in it");
        }).then(400, () -> {
            // someone worse must not make it last longer
            fall(4);
            eq(12, armor(), "after a worse one");
        }).then(190, () -> eq(12, armor(), "before 30 s")).then(20, () -> {
            eq(0, armor(), "after 30 s");
            eq(1, speed(), "speed after 30 s");
            fall(4);
            eq(4, armor(), "the worse one on its own");
            fall(15);
            eq(15, armor(), "a better one");
        });
        // 同じ敵を続けて殴るほど攻撃が速くなる / 空腹が少し減りやすい（Lv.3でなくなる）
        c("iceandfire:dread_ghoul", () -> {
            yes(hunger() > 1.1, "hunger");
            eq(1, attackSpeed(), "at first");
            for (int i = 0; i < 3; i++) hit(1);
            tick(1);
            n = attackSpeed();
            for (int i = 0; i < 3; i++) hit(1);
            tick(1);
            yes(n > 1.05 && attackSpeed() > n, "after 3 hits " + n + ", after 6 " + attackSpeed());
            hit(foe(EntityType.VINDICATOR, 2, 2), 1);
            tick(1);
            eq(1, attackSpeed(), "after changing the enemy");
        });
        // 弱っている敵に向かって走ると速くなる / 最大体力ハート半分減少（Lv.3でなくなる）
        c("iceandfire:dread_beast", () -> {
            eq(19, health(), "health");
            p.setSprinting(true);
            tick(1);
            eq(1.3, speed(), "towards a healthy one");
            t.setHealth(8);
            tick(1);
            yes(speed() > 1.4, "towards a weak one");
            look(180, 0);
            tick(1);
            eq(1.3, speed(), "away from it");
        });
        // 噛みつき（通常攻撃）が鎧の一部を無視する。壁を登れる / 虫特効のダメージ+30%
        c("iceandfire:dread_scuttler", () -> {
            enchanted(Enchantments.BANE_OF_ARTHROPODS, 1.3);
            yes(Probe.sum(p, "climb") > 0, "can't climb"); // ClientSmoke
            t.getAttribute(Attributes.ARMOR).setBaseValue(18);
            n = hit(8);
            com.dragon.soulcards.game.Souls.equip(p, 0, null);
            yes(n > hit(8) * 1.1, "through armor " + n + ", without the card " + hit(8));
        });
        // 一定時間ごとに、近くの敵へ追いかける氷の頭骨を放つ / 近くで殴る攻撃力-10%（Lv.3でなくなる）
        c("iceandfire:dread_lich", () -> {
            eq(4.5, hit(5), "attack");
            t.setHealth(24);
        }).then(40, () -> yes(missing(t) > 0 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the skull did " + missing(t)));
        // 盾で防ぐと次の一撃が強くなり、敵を凍えさせる / 移動速度-5%（Lv.3でなくなる）
        c("iceandfire:dread_knight", () -> {
            eq(0.95, speed(), "speed");
            eq(5, hit(5), "before");
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.ShieldBlockEvent(p, by(t), 5));
            yes(hit(5) > 6, "after blocking");
            yes(t.getTicksFrozen() > 0, "not cold");
            eq(5, hit(5), "the hit after that");
        });
        // 馬などに乗っている間、乗り物も自分もダメージを受けにくい / 降りている間は、受けるダメージ-10%だけになる
        c("iceandfire:dread_horse", () -> {
            eq(4.5, took(by(t), 5), "on foot");
            Mob horse = foe(EntityType.HORSE, 0, 0);
            horse.setTarget(null);
            horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
            horse.setHealth(30);
            p.startRiding(horse, true);
            tick(1);
            yes(took(by(t), 5) < 4, "on a horse");
            horse.invulnerableTime = 0;
            horse.hurt(p.damageSources().generic(), 10);
            yes(missing(horse) > 0 && missing(horse) < 8, "the horse lost " + missing(horse));
            p.stopRiding();
        });

        // ---- Mutant Monsters
        // 高い所から着地すると爆発する（自分と地形は無傷）。爆発を受けると回復する / 猫が近くにいると効果が半分
        c("mutantmonsters:mutant_creeper", () -> {
            land(3);
            eq(0, missing(t), "a small hop");
            p.setHealth(20);
            go(2, 0, 0);
            land(7);
            yes(missing(t) >= 8, "blast " + missing(t));
            yes(level.getBlockState(zero.offset(2, -1, 0)).is(Blocks.STONE), "a hole in the ground");
            p.setHealth(10);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().explosion(null, t), 5);
            yes(p.getHealth() > 10, "a blast doesn't heal");
        }).then(110, () -> {
            foe(EntityType.CAT, 1, 2).setTarget(null);
            tick(1);
            t.setHealth(24);
            again();
            land(7);
            eq(0, missing(t), "beside a cat");
        });
        // 殴った敵の足もとで、ときどき小さな爆発が起きる（地形は壊れない） / 受ける火のダメージ+25%
        c("mutantmonsters:creeper_minion", () -> {
            eq(5, took(p.damageSources().inFire(), 4), "fire");
            a = foe(EntityType.VINDICATOR, 3, 1.5);
            for (int i = 0; i < 25 && missing(a) == 0; i++) {
                again();
                hit(0.1F);
            }
            yes(missing(a) > 0, "never explodes");
            eq(15, p.getHealth(), "the player (15 since the fire)");
        });
        // しゃがんで地面のブロックを持ち上げ、最大4個まで投げつける / 水の中に入るとダメージ
        c("mutantmonsters:mutant_enderman", () -> {
            swing();
            p.setShiftKeyDown(true);
        }).then(160, () -> {
            eq(4, Probe.loaded(p), "blocks picked up");
            eq(0, missing(t), "threw without a block");
            yes(level.getBlockState(zero.below()).is(Blocks.STONE), "the ground is gone");
            p.setShiftKeyDown(false);
            look(0, 3);
            for (int i = 0; i < 6; i++) swing();
            eq(0, Probe.loaded(p), "blocks left");
        }).then(12, () -> {
            yes(missing(t) >= 6, "they did " + missing(t));
            rain();
        }).then(100, this::hurtByWater);
        // 殴られた時、ときどき分身が代わりに受けて消える / 最大体力ハート半分減少（Lv.3でなくなる）
        c("mutantmonsters:endersoul_clone", () -> {
            eq(19, health(), "health");
            int spared = 0, shots = 0;
            for (int i = 0; i < 60; i++) {
                again();
                if (took(by(t), 2) == 0) spared++;
                again();
                if (took(shotBy(t), 2) == 0) shots++;
            }
            between(12, 48, spared, "blows taken by the double, of 60");
            eq(0, shots, "arrows taken by the double");
        });
        // 弓を最大まで引くと3本続けて飛び、どれかに毒・空腹・鈍足がつく / 体力が3割を切ると防御力-20%（骨が崩れる）
        c("mutantmonsters:mutant_skeleton", () -> {
            hold(Items.BOW);
            look(0, -80);
            shoot(false);
        }).then(9, () -> {
            eq(1, arrows(), "arrows of a weak shot");
            shoot(true);
        }).then(9, () -> {
            eq(4, arrows(), "arrows after a full one as well");
            look(0, 5);
            shoot(true);
        }).then(12, () -> {
            yes(!bad(t).isEmpty(), "no effect");
            eq(5, took(by(t), 5), "healthy");
            p.setHealth(6);
            eq(3, lost(by(t), 2.5F), "badly hurt");
        });
        // 強い攻撃のあと、氷の塊が飛んで周りの敵を凍えさせる。水の上を凍らせて歩ける / 砂漠やネザーでは、10秒ごとにハート半分のダメージ
        c("mutantmonsters:mutant_snow_golem", () -> {
            a = foe(EntityType.VINDICATOR, 3.5, 1.5);
            hit(1);
        }).then(12, () -> {
            yes(t.getTicksFrozen() > 0 && a.getTicksFrozen() > 0, "not all are cold");
            fill(Blocks.WATER, -1);
            p.setOnGround(true);
            tick(1);
            yes(level.getBlockState(zero.below()).is(Blocks.FROSTED_ICE), "no ice under the feet");
            fill(Blocks.STONE, -1);
            p.setHealth(20);
        }).then(100, () -> {
            eq(20, p.getHealth(), "in the plains");
            biome("desert");
        }).then(170, () -> between(16, 19, p.getHealth(), "8 s in the desert"));
        // 倒れる時に1回だけ、体力4分の1で起き上がる（5分に1回） / 燃えている間は、半分の体力でしか起き上がれない
        c("mutantmonsters:mutant_zombie", () -> {
            p.setRemainingFireTicks(100);
            yes(die(), "stays down while burning");
            eq(2.5, p.getHealth(), "back from the fire with");
            Probe.reset(p);
            p.clearFire();
            yes(die(), "stays down");
            eq(5, p.getHealth(), "back with");
            no(die(), "twice");
        }).then(5990, () -> no(die(), "before 5 minutes")).then(15, () -> yes(die(), "not after 5 minutes"));
        // 空中でしゃがむと前方へ跳びかかり、着地点の敵を巣で足止めする。毒を受けない / ニンジンを持っている相手を攻撃できない
        c("mutantmonsters:spider_pig", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
            hasnt(p, MobEffects.POISON, "the player");
            falling(4, 2);
            p.setDeltaMovement(0, 0, 0);
            p.setShiftKeyDown(true);
            tick(1);
            yes(p.getDeltaMovement().x > 0.6, "no leap");
            p.setShiftKeyDown(false);
            go(1, 0, 0);
            land(2);
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && t.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 3, "no web");
            yes(attack() > 0, "can't attack");
            t.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT));
            eq(0, attack(), "attacked someone with a carrot");
        });

        // ---- The Farlanders
        // 取引が安くなり、まれに珍しい品が並ぶ / 水の中に入るとダメージ  (the price: CardTests.pricesDontPileUp)
        c("farlanders:farlander", () -> {
            yes(Probe.sum(p, "price") > 0, "no better prices");
            var o = new net.minecraft.world.item.trading.MerchantOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.STICK), 5, 1, 0);
            var v = (net.minecraft.world.entity.npc.AbstractVillager) foe(EntityType.VILLAGER, 2, 2);
            for (int i = 0; i < 100; i++) net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.TradeWithVillagerEvent(p, o, v));
            between(4, 80, allItems(), "rare things in 100 trades");
            rain();
        }).then(100, this::hurtByWater);
        // 殴った敵を大きく吹き飛ばす。得られる経験値が増える / 移動速度-5%（Lv.3でなくなる）。水が苦手
        c("farlanders:elder_farlander", () -> {
            eq(0.95, speed(), "speed");
            hit(1);
            yes(push(t) > 0.8, "push " + push(t));
            var e = new net.minecraftforge.event.entity.living.LivingExperienceDropEvent(t, p, 100);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
            yes(e.getDroppedExperience() > 110, "experience " + e.getDroppedExperience());
            rain();
        }).then(100, this::hurtByWater);
        // 立ち止まっていると、敵が自分に気づくまでの距離が短くなる / 殴ってから5秒間は効果が半分
        c("farlanders:wanderer", () -> {}).then(10, () -> {
            yes(seen() < 0.7, "standing " + seen());
            hit(1);
        }).then(80, () -> eq(0.75, seen(), "4 s after a hit")).then(30, () -> {
            yes(seen() < 0.7, "more than 5 s after a hit");
            walk(0.2, 1);
            eq(1, seen(), "walking");
        });
        // 飛んできた矢を、ときどきワープでかわす。弓の威力が上がる / 近くで殴る攻撃力-8%（Lv.3でなくなる）。水が苦手
        c("farlanders:ender_guardian", () -> {
            eq(4.6, hit(5), "attack");
            yes(arrow(t, 5, false) > 5.5, "arrows");
            int dodged = 0, moved = 0;
            for (int i = 0; i < 100; i++) {
                go(0, 0, 0);
                if (took(shotBy(t), 1) != 0) continue;
                dodged++;
                if (p.position().distanceTo(at(0, 0, 0)) > 1) moved++;
            }
            between(8, 50, dodged, "dodged of 100");
            yes(moved > dodged * 0.7, "warped away " + moved + " times of " + dodged);
            rain();
        }).then(100, this::hurtByWater);
        // 武器を持った敵を殴ると、その武器を奪って落とさせることがある（1体に1回） / 自分の武器の耐久が少し減りやすい（Lv.3でなくなる）
        c("farlanders:looter", () -> {
            int got = 0;
            for (int i = 0; i < 40; i++) {
                Mob z = foe(EntityType.VINDICATOR, 2, 2);
                z.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                more(z, 0.1F);
                if (z.getMainHandItem().isEmpty()) got++;
                z.discard();
            }
            between(2, 25, got, "disarmed of 40");
            eq(got, items(Items.IRON_AXE), "axes on the ground");
            hold(Items.DIAMOND_SWORD);
            for (int i = 0; i < 100; i++) {
                p.getMainHandItem().getOrCreateTag();
                attack();
            }
            between(108, 145, p.getMainHandItem().getDamageValue(), "wear of 100 hits (100 is normal)");
        });
        // 自分より最大体力が高い敵へのダメージ+15%、短い毒を与える / 自分より弱い敵へのダメージ-8%（Lv.3でなくなる）
        c("farlanders:rebel", () -> {
            eq(5.75, hit(5), "a stronger enemy");
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            instead(EntityType.SPIDER);
            eq(4.6, hit(5), "a weaker one");
        });
        // 左手に持った物に合わせて効果が変わる（金リンゴ＝再生、ブレイズ系＝力など） / 合う物を左手に持っていないと、防御力+2だけになる
        c("farlanders:enderminion", () -> {
            eq(5, hit(5), "empty hand");
            left(Items.BLAZE_POWDER);
            yes(hit(5) > 5.5, "blaze powder");
            left(Items.SUGAR);
            yes(speed() > 1.05, "sugar");
            eq(5, hit(5), "attack with sugar");
            left(Items.GOLDEN_APPLE);
            p.setHealth(10);
        }).then(120, () -> {
            yes(p.getHealth() > 11, "golden apple " + p.getHealth());
            left(Items.AIR);
            p.setHealth(10);
        }).then(120, () -> eq(10, p.getHealth(), "empty hand again"));
        // 殴った時、ときどき火の玉も飛んでいく / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("farlanders:mystic_enderminion", () -> {
            eq(18, health(), "health");
            for (int i = 0; i < 12; i++) {
                again();
                hit(0.1F);
            }
        }).then(30, () -> yes(missing(t) >= 3 && t.isOnFire(), "fireball " + missing(t)));
        // 殴られると、相手に盲目・鈍足・弱体のどれか1つを返す（数秒に1回） / 矢などの飛び道具には返せない。水が苦手
        c("farlanders:mystic_enderman", () -> {
            lost(shotBy(t), 1);
            eq(0, bad(t).size(), "effects for an archer");
            Set<MobEffect> all = new HashSet<>();
            for (int i = 0; i < 60; i++) {
                again();
                p.setHealth(20);
                t.removeAllEffects();
                // blind ones may miss, then there is nothing to give back
                if (lost(by(t), 0.1F) == 0) continue;
                eq(1, bad(t).size(), "effects at once");
                all.addAll(bad(t));
            }
            yes(all.equals(Set.of(MobEffects.BLINDNESS, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS)), "all kinds " + all);
            rain();
        }).then(100, this::hurtByWater);
        // 目が合った敵の足取りをふらつかせ、攻撃を外しやすくする / 水が苦手
        c("farlanders:classic_enderman", () -> look(0, 5)).then(20, () -> {
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "walks straight");
            int out = 0;
            for (int i = 0; i < 60; i++) if (took(by(t), 1) == 0) out++;
            between(8, 45, out, "missed of 60");
            rain();
        }).then(100, this::hurtByWater);
        // 自分を見ていない敵へ近づくほど足が速くなり、背後からのダメージ+25% / 正面から見られている間は攻撃力-8%（Lv.3でなくなる）
        c("farlanders:fanmade_enderman", () -> {
            eq(4.6, hit(5), "face to face");
            eq(1, speed(), "seen");
            turn(t, 180);
            tick(1);
            eq(6.25, hit(5), "from behind");
            t.setPos(at(12, 0, 0));
            tick(1);
            n = speed();
            t.setPos(at(3, 0, 0));
            tick(1);
            yes(n > 1.02 && speed() > n + 0.03, "speed 12 blocks away " + n + ", 3 blocks " + speed());
        });
        // 体力が3割を切ると、少し離れた安全な場所へワープして回復する（長い待ち時間） / 使った直後10秒は攻撃力-30%。水が苦手
        c("farlanders:ender_golem", () -> {
            wounded(5);
            yes(p.position().distanceTo(at(0, 0, 0)) > 3, "stayed");
            yes(p.getHealth() > 7, "healed to " + p.getHealth());
            go(0, 0, 0);
            eq(3.5, hit(5), "attack right after");
        }).then(205, () -> {
            eq(5, hit(5), "attack 10 s after");
            wounded(5);
            yes(p.position().distanceTo(at(0, 0, 0)) < 1, "again too soon");
            rain();
        }).then(100, this::hurtByWater);
        // 体力が半分を切ると11秒間、力・耐性・速度・再生がすべてつく / 効果が切れたあと、10秒間は胸（正面）から受けるダメージ+20%
        c("farlanders:titan", () -> {
            eq(5, took(by(t), 5), "before");
            wounded(9);
            for (MobEffect e : new MobEffect[]{MobEffects.DAMAGE_BOOST, MobEffects.DAMAGE_RESISTANCE, MobEffects.MOVEMENT_SPEED, MobEffects.REGENERATION}) has(p, e, 11, "the player");
        }).then(228, () -> {
            hasnt(p, MobEffects.DAMAGE_RESISTANCE, "after 11 s the player");
            eq(6, took(by(t), 5), "from the front, after it is over");
            look(180, 0);
            eq(5, took(by(t), 5), "from behind");
            look(0, 0);
        }).then(200, () -> eq(5, took(by(t), 5), "10 s later"));

        // ---- one each
        // 溶岩の近くで倒した敵の落とす物が増える。火のダメージ-50% / 水中では能力が止まる
        c("goblintraders:vein_goblin_trader", () -> {
            var s = p.damageSources().playerAttack(p);
            eq(0, net.minecraftforge.common.ForgeHooks.getLootingLevel(t, p, s), "loot away from lava");
            eq(2, took(p.damageSources().inFire(), 4), "fire");
            block(2, -1, 3, Blocks.LAVA);
            tick(1);
            yes(net.minecraftforge.common.ForgeHooks.getLootingLevel(t, p, s) >= 1, "loot near lava");
            water();
            block(2, -1, 3, Blocks.LAVA);
            tick(1);
            eq(4, took(p.damageSources().inFire(), 4), "fire in water");
            eq(0, net.minecraftforge.common.ForgeHooks.getLootingLevel(t, p, s), "loot in water");
        });
        // ベッドで朝まで眠ると、枕元に贈り物が1つ置いてある / 最大体力ハート半分減少（Lv.3でなくなる）
        c("aqupdcaracal:caracal", () -> {
            eq(19, health(), "health");
            sleep(false, true);
            eq(0, allItems(), "after getting up in the night");
            sleep(true, true);
            eq(0, allItems(), "after being woken by a hit");
            sleep(false, false);
            var got = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4));
            eq(1, got.size(), "presents in the morning");
            yes(!got.isEmpty() && got.get(0).position().distanceTo(at(1, 0.6, 1)) < 1.2, "not by the pillow");
        });
        // 倒れた場所に自分の幽霊が残り、しばらく周りのモンスターと戦う / アンデッド特効のダメージ+15%
        c("gravestone:player_ghost", () -> {
            smite(1.15);
            t.setHealth(24);
            no(die(), "doesn't die");
            eq(1, Probe.pals(p, "ghost"), "ghosts");
        }).then(150, () -> yes(missing(t) >= 4, "it did " + missing(t)));
    }

    /** An enemy with this much armor falls. */
    private void fall(double armor) {
        Mob z = foe(EntityType.VINDICATOR, 5, 3);
        z.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        z.hurt(p.damageSources().playerAttack(p), 1000);
        z.discard();
        tick(1);
    }

    /** A night in bed and how it ends. */
    private void sleep(boolean atOnce, boolean byItself) {
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(9)).forEach(net.minecraft.world.entity.Entity::discard);
        go(1, 0.6, 1);
        p.startSleeping(zero.offset(1, 0, 1));
        try {
            for (var f : net.minecraft.world.entity.player.Player.class.getDeclaredFields()) if (f.getName().equals("sleepCounter")) {
                f.setAccessible(true);
                f.setInt(p, 100);
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        p.stopSleepInBed(atOnce, byItself);
        go(0, 0, 0);
        p.setPose(net.minecraft.world.entity.Pose.STANDING);
        tick(1);
    }

    private void left(Item i) {
        p.setItemInHand(InteractionHand.OFF_HAND, i == Items.AIR ? ItemStack.EMPTY : new ItemStack(i));
        tick(1);
    }

    /** How many of 40 lose something when they are hit. */
    private int robbed(boolean watching) {
        int out = 0;
        for (int i = 0; i < 40; i++) {
            Mob z = foe(EntityType.VINDICATOR, 2, 2);
            z.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            if (!watching) z.setTarget(null);
            again();
            more(z, 0.1F);
            if (z.getMainHandItem().isEmpty()) out++;
            z.discard();
        }
        return out;
    }

    private void shoot(boolean full) {
        Arrow o = new Arrow(level, p);
        o.setCritArrow(full);
        o.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 2, 0);
        level.addFreshEntity(o);
    }

    private int arrows() {
        return level.getEntitiesOfClass(Arrow.class, p.getBoundingBox().inflate(60)).size();
    }
}
