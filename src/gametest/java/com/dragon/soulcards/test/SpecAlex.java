package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Probe;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

/** Alex's Mobs. The words behind each card are those of the list: effect / weakness. */
class SpecAlex extends Spec {
    SpecAlex(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, true);
    }

    private void wheat(int x, int z) {
        block(x, -1, z, Blocks.FARMLAND);
        block(x, 0, z, Blocks.WHEAT);
        block(x, 3, z, Blocks.GLOWSTONE);
    }

    /** Walks round the enemy, from one angle to another. */
    private void round(double from, double to) {
        for (double d = 0; d <= Math.abs(to - from); d += 5) {
            double w = Math.toRadians(from + Math.signum(to - from) * d);
            p.setPos(t.getX() + Math.cos(w) * 3, p.getY(), t.getZ() + Math.sin(w) * 3);
            tick(1);
        }
    }

    private int age(int x, int z) {
        var s = level.getBlockState(zero.offset(x, 0, z));
        return s.is(Blocks.WHEAT) ? s.getValue(CropBlock.AGE) : -1;
    }

    @Override
    void cases() {
        // 蜂蜜を飲むと20秒間、攻撃力とノックバック耐性アップ / 近くのハチに狙われやすくなる
        c("alexsmobs:grizzly_bear", () -> {
            p.knockback(1, 1, 0);
            yes(push(p) > 0.2, "no knockback before the honey");
            p.setDeltaMovement(0, 0, 0);
            eat(Items.HONEY_BOTTLE);
            has(p, MobEffects.DAMAGE_BOOST, 20, "honey");
            p.knockback(1, 1, 0);
            eq(0, push(p), "knockback after the honey");
            Mob bee = foe(EntityType.BEE, 5, 2);
            bee.setTarget(null);
            a = bee;
        }).then(130, () -> yes(((Mob) a).getTarget() == p, "the bee doesn't care"));
        // 砂の上で移動速度+40%、サボテン無効 / 最大体力ハート半分減少（Lv.3でなくなる）
        c("alexsmobs:roadrunner", () -> {
            eq(19, health(), "health");
            eq(1, speed(), "on stone");
            fill(Blocks.SAND, -1);
            tick(1);
            eq(1.4, speed(), "on sand");
            eq(0, took(p.damageSources().cactus(), 3), "cactus");
        });
        // 溶岩の中を泳げて、飛び出した直後の一撃が2倍 / 水中での移動速度-15%（Lv.3でなくなる）
        c("alexsmobs:bone_serpent", () -> {
            yes(swim() < 0.9, "swims as fast as ever");
            eq(5, hit(5), "before the lava");
            puddle(Blocks.LAVA);
            eq(0, took(p.damageSources().lava(), 5), "lava");
        }).then(5, () -> {
            eq(p.getMaxHealth(), p.getHealth(), "in the lava");
            dry();
            eq(10, hit(5), "right after the lava");
        }).then(120, () -> eq(5, hit(5), "long after the lava"));
        // 被弾すると4秒間、自分と近くの味方の移動速度アップ / 攻撃力-0.5（Lv.3でなくなる）
        c("alexsmobs:gazelle", () -> {
            a = friend(1, 2);
            eq(4.5, hit(5), "attack -1");
            lost(by(t), 1);
            has(p, MobEffects.MOVEMENT_SPEED, 4, "the player");
            has(a, MobEffects.MOVEMENT_SPEED, 4, "the friend");
        });
        // 水中で攻撃した敵をつかみ、連続ダメージ / 陸では効果が半分
        c("alexsmobs:crocodile", () -> {
            eq(1, speed(), "on land");
            hit(2);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 1.5, "on land the enemy");
        }).then(70, () -> {
            between(1, 3, missing(t) - 2, "the death roll on land");
            t.removeAllEffects();
            Probe.reset(p);
            water();
            eq(1, speed(), "in water");
            hit(2);
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && t.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 3, "not held");
            t.setHealth(20);
        }).then(90, () -> between(3, 6, 20 - t.getHealth(), "the death roll"));
        // アンデッドへの攻撃速度アップ / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("alexsmobs:fly", () -> {
            eq(18, health(), "health");
            eq(1, attackSpeed(), "against the living");
            instead(EntityType.HUSK);
            tick(1);
            yes(attackSpeed() > 1.1, "against the undead " + attackSpeed());
        });
        // 歩いた周りの作物が育ちやすくなり、花の近くで移動速度アップ / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("alexsmobs:hummingbird", () -> {
            eq(18, health(), "health");
            eq(1, speed(), "without flowers");
            block(2, -1, 2, Blocks.GRASS_BLOCK);
            block(2, 0, 2, Blocks.POPPY);
            tick(1);
            yes(speed() > 1.1, "near a flower " + speed());
            for (int z = -2; z < 2; z++) block(1, 3, z, Blocks.GLOWSTONE);
        }).then(10, () -> {
            for (int z = -2; z < 2; z++) wheat(1, z);
        }).then(900, () -> yes(age(1, -2) + age(1, -1) + age(1, 0) + age(1, 1) >= 3, "the crops didn't grow: " + age(1, -2) + age(1, -1) + age(1, 0) + age(1, 1)));
        // 水中にいる間、攻撃速度が大きくアップ / 陸では効果が半分
        c("alexsmobs:orca", () -> {
            eq(5, hit(5), "on land");
            eq(1.2, attackSpeed(), "speed on land");
            water();
            yes(attackSpeed() >= 1.3, "speed in water " + attackSpeed());
            eq(5, hit(5), "in water");
        });
        // 周りのアンデッドを燃やし、落下がゆっくりになる / 無抵抗の動物を攻撃すると、しばらく効果が消える
        c("alexsmobs:sunbird", () -> {
            instead(EntityType.HUSK);
            a = foe(EntityType.VINDICATOR, 3, 2);
            falling(8, 4);
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast");
            go(0, 0, 0);
        }).then(70, () -> {
            yes(t.isOnFire(), "the undead don't burn");
            no(a.isOnFire(), "the living burn");
            Mob cow = foe(EntityType.COW, 2, -2);
            cow.setTarget(null);
            hit(cow, 1);
            cow.discard();
        }).then(120, () -> {
            t.clearFire();
            p.removeAllEffects();
            falling(8, 4);
            hasnt(p, MobEffects.SLOW_FALLING, "after hitting a cow the player");
            go(0, 0, 0);
        }).then(70, () -> no(t.isOnFire(), "still burns after hitting a cow"));
        // しゃがんで胸を叩くと、周りの敵を弱体化し味方を強化 / ツタや葉のない場所では効果が短い
        c("alexsmobs:gorilla", () -> {
            a = friend(1, 2);
            block(-2, 0, 2, Blocks.OAK_LEAVES);
            tick(1);
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            yes(t.hasEffect(MobEffects.WEAKNESS) && a.hasEffect(MobEffects.DAMAGE_BOOST), "nothing happened to the others");
            n = left(p, MobEffects.DAMAGE_BOOST);
            dry();
            p.removeAllEffects();
            p.setShiftKeyDown(false);
            Probe.reset(p);
        }).then(2, () -> p.setShiftKeyDown(true)).then(40, () -> {
            m = left(p, MobEffects.DAMAGE_BOOST);
            yes(m > 0 && m < n - 2, "with leaves " + n + " s, without " + m + " s");
        });
        // 敵が近づくと音で知らせ、反撃に毒が付く / 自分から攻撃したときは毒が付かない
        c("alexsmobs:rattlesnake", () -> {
            hit(1);
            hasnt(t, MobEffects.POISON, "attacked first, the enemy");
            lost(by(t), 1);
            yes(t.hasEffect(MobEffects.POISON), "no poison in return");
        }).then(10, () -> yes(did("near"), "no warning"));
        // ジャンプ長押しでゆっくり上昇 / 地上の移動速度-5%（Lv.3でなくなる）
        c("alexsmobs:endergrade", () -> {
            eq(0.95, speed(), "speed");
            yes(Probe.sum(p, "hover") > 0, "can't hover"); // the rising itself: ClientSmoke
        });
        // 敵の周りをぐるっと1周すると、その敵への次の一撃が2倍 / 途中で殴られると、回った分が消える
        c("alexsmobs:hammerhead_shark", () -> {
            eq(5, hit(5), "without going round");
            round(0, 330);
            eq(5, hit(5), "not quite round");
            round(330, 365);
            a = foe(EntityType.VINDICATOR, 12, 4);
            eq(5, hit(a, 5), "someone else");
            eq(10, hit(5), "all the way round");
            eq(5, hit(5), "the hit after that");
            // the other way round, and back and forth
            round(5, -360);
            eq(10, hit(5), "the other way round");
            for (int i = 0; i < 4; i++) {
                round(0, 170);
                round(170, 0);
            }
            eq(5, hit(5), "back and forth");
            Probe.reset(p);
            tick(1);
            round(0, 300);
            lost(by(t), 1);
            round(300, 420);
            eq(5, hit(5), "hit on the way");
            round(60, 420);
            eq(10, hit(5), "round again after that");
            // warping past it is not going round
            Probe.reset(p);
            tick(1);
            for (int i = 0; i < 12; i++) {
                double w = i * Math.PI / 2;
                p.setPos(t.getX() + Math.cos(w) * 3, p.getY(), t.getZ() + Math.sin(w) * 3);
                tick(1);
            }
            eq(5, hit(5), "warping round");
        });
        // 攻撃に毒。腐った肉を安全に食べられる / 満腹度の減りが少し早い（Lv.3でなくなる）
        c("alexsmobs:komodo_dragon", () -> {
            hit(1);
            yes(t.hasEffect(MobEffects.POISON), "no poison");
            p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 600));
            eat(Items.ROTTEN_FLESH);
            hasnt(p, MobEffects.HUNGER, "after rotten flesh the player");
            yes(hunger() > 1.1, "hunger " + hunger());
        });
        // 小さなサルが敵に石を投げてくれる / 持ち物の食べ物をたまに1つ食べられる
        c("alexsmobs:capuchin_monkey", () -> p.getInventory().add(new ItemStack(Items.BREAD, 10))).then(60, () -> {
            yes(missing(t) > 0, "no stones");
        }).then(2500, () -> between(7, 9, items(Items.BREAD), "bread left of 10"));
        // 移動 ダッシュ攻撃のノックバックが大きくアップ / 狭い場所では効果が半減
        c("alexsmobs:moose", () -> {
            hit(1);
            double normal = push(t);
            t.setDeltaMovement(0, 0, 0);
            p.setSprinting(true);
            hit(1);
            double open = push(t);
            t.setDeltaMovement(0, 0, 0);
            for (int y = 0; y < 3; y++) {
                block(0, y, 1, Blocks.STONE);
                block(0, y, -1, Blocks.STONE);
            }
            tick(1);
            hit(1);
            double tight = push(t);
            yes(open > normal * 1.5, "running " + open + ", normally " + normal);
            yes(tight < open * 0.85 && tight > normal, "in a tight place " + tight + ", in the open " + open);
        });
        // 最後に自分を殴った敵の攻撃力を10秒間まねる / 殴られるまでは、攻撃力+1だけになる
        c("alexsmobs:mimicube", () -> {
            eq(6, hit(5), "before");
            lost(by(t), 1);
            yes(hit(5) > 6.5, "after being hit " + hit(5));
        }).then(205, () -> eq(6, hit(5), "after ten seconds"));
        // 村人やチェスト周りで、まれに追加の品を拾う / 食べ物を手に持つと移動速度-5%（Lv.3でなくなる）
        c("alexsmobs:raccoon", () -> {
            for (int i = 0; i < 80; i++) {
                Probe.forgetWaiting(p);
                tick(1);
            }
            yes(allItems() == 0, "finds without a village");
            foe(EntityType.VILLAGER, 2, 3).setTarget(null);
            for (int i = 0; i < 80; i++) {
                Probe.forgetWaiting(p);
                tick(1);
            }
            yes(allItems() > 5, "found " + allItems() + " in 80 tries");
            p.getInventory().clearContent();
            hold(Items.BREAD);
            eq(0.95, speed(), "speed with bread");
        });
        // 深い水中ほど防御力アップ / 陸では防御力+2だけになる
        c("alexsmobs:blobfish", () -> {
            eq(2, armorChange(), "on land");
            water();
            double low = armorChange();
            for (int y = 0; y < 8; y++) fill(Blocks.WATER, y);
            p.baseTick();
            tick(1);
            yes(low > 0 && armorChange() > low, "shallow " + low + ", deep " + armorChange());
        });
        // 水中での移動速度アップ。魚を食べるとまれに海の宝をもらえる / 陸上の移動速度-5%（Lv.3でなくなる）
        c("alexsmobs:seal", () -> {
            eq(0.95, speed(), "on land");
            yes(swim() > 1.1, "swimming " + swim());
            for (int i = 0; i < 100; i++) eat(Items.COD);
            between(8, 90, allItems(), "treasures of 100 fish");
            n = allItems();
            for (int i = 0; i < 50; i++) eat(Items.BREAD);
            eq(n, allItems(), "treasures from bread");
        });
        // 釣りの待ち時間が減り、宝が出やすい / 被弾すると30秒間、効果が半分
        c("alexsmobs:shoebill", () -> {
            yes(Probe.sum(p, "fishing") > 0 && luck() > 0, "no fishing luck");
            lost(by(t), 1);
            tick(1);
            eq(15, Probe.sum(p, "fishing"), "waiting after a hit");
            eq(1, luck(), "luck after a hit");
        }).then(590, () -> eq(1, luck(), "luck before 30 s")).then(20, () -> eq(2, luck(), "luck after 30 s"));
        // 高い所から着地すると周りを踏みつぶす / 移動速度-5%（Lv.3でなくなる）
        c("alexsmobs:elephant", () -> {
            eq(0.95, speed(), "speed");
            land(2);
            eq(0, missing(t), "a small hop");
            land(6);
            yes(missing(t) >= 5, "stamping did " + missing(t));
        });
        // 気づかれていない敵への一撃が強く、戦利品も増える / 気づかれている敵には、ダメージ+10%だけになる
        c("alexsmobs:snow_leopard", () -> {
            var s = p.damageSources().playerAttack(p);
            eq(5.5, hit(5), "an enemy that knows");
            eq(0, net.minecraftforge.common.ForgeHooks.getLootingLevel(t, p, s), "loot of that");
            instead(EntityType.VINDICATOR);
            ((Mob) t).setTarget(null);
            yes(hit(5) >= 6.5, "an enemy that doesn't");
            yes(net.minecraftforge.common.ForgeHooks.getLootingLevel(t, p, s) >= 1, "no better loot");
        });
        // 5秒間、魔法以外のダメージを無効化 / 霊体化中は攻撃できず、魔法で受けるダメージが増える
        c("alexsmobs:spectre", () -> {
            eq(4, took(p.damageSources().magic(), 4), "magic before");
            use();
            eq(0, took(by(t), 5), "a hit");
            eq(0, took(p.damageSources().inFire(), 5), "fire");
            yes(took(p.damageSources().magic(), 4) > 4.5, "magic");
            eq(0, hit(5), "attacking");
        }).then(102, () -> {
            eq(5, took(by(t), 5), "a hit after 5 s");
            eq(5, hit(5), "attacking after 5 s");
        });
        // アイテムを拾う範囲アップ / くり抜いたカボチャをかぶると無効
        c("alexsmobs:crow", () -> {
            drop(Items.GOLD_INGOT, -3.5, 0);
        }).then(50, () -> {
            yes(p.getInventory().countItem(Items.GOLD_INGOT) == 1, "didn't come");
            level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(9)).forEach(ItemEntity::discard);
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            drop(Items.IRON_INGOT, -3.5, 0);
        }).then(50, () -> yes(p.getInventory().countItem(Items.IRON_INGOT) == 0, "came in spite of the pumpkin"));
        // 3秒間止まっていると、次の一撃が2倍で防御力もアップ / 動くと解除
        c("alexsmobs:alligator_snapping_turtle", () -> {
            eq(5, hit(5), "at once");
            eq(0, armorChange(), "armor at once");
        }).then(65, () -> {
            yes(armorChange() > 0, "no armor");
            eq(10, hit(5), "after 3 s");
            eq(5, hit(5), "the hit after that");
        }).then(65, () -> {
            walk(0.2, 1);
            eq(5, hit(5), "after a step");
        });
        // 見つめたキノコや作物を育てる / 倒れると周りに爆発が起きる
        c("alexsmobs:mungus", () -> {
            wheat(2, 0);
            wheat(2, 3);
            look(0, 38);
        }).then(500, () -> {
            yes(age(2, 0) >= 2, "watched wheat " + age(2, 0));
            yes(age(2, 3) < age(2, 0), "the other wheat grew as well: " + age(2, 3));
            a = foe(EntityType.COW, 1, 2);
            no(die(), "doesn't die");
            yes(missing(a) > 0, "no explosion");
        });
        // 素手の攻撃が強力になり、敵を2秒燃やす / 武器を持つと、1秒燃やすだけになる
        c("alexsmobs:mantis_shrimp", () -> {
            yes(hit(1) >= 5, "fist");
            yes(t.isOnFire() && t.getRemainingFireTicks() <= 60, "burns for " + t.getRemainingFireTicks());
            t.clearFire();
            hold(Items.IRON_SWORD);
            eq(5, hit(5), "sword");
            yes(t.isOnFire() && t.getRemainingFireTicks() <= 20, "a sword burns for " + t.getRemainingFireTicks());
        });
        // 敵を真上へ巻き上げ、飛んでくる矢を弱める / 雨や水中では効果が半分
        c("alexsmobs:guster", () -> {
            yes(took(shotBy(t), 5) < 4, "arrows");
            use();
            yes(t.getDeltaMovement().y > 0.6, "thrown up with " + t.getDeltaMovement().y);
        }).then(60, () -> {
            Probe.reset(p);
            water();
            t.setDeltaMovement(0, 0, 0);
            use();
            between(0.35, 0.6, t.getDeltaMovement().y, "thrown up in water");
            eq(4, took(shotBy(t), 5), "arrows in water");
        });
        // 敵を倒すと5秒間再生し、地面を叩いて周りを攻撃できる / 満腹度の減りが早い（Lv.3でなくなる）
        c("alexsmobs:warped_mosco", () -> {
            kill();
            has(p, MobEffects.REGENERATION, 5, "after a kill");
            use();
            yes(missing(t) >= 5, "the ground did " + missing(t));
            eq(1.25, hunger(), "hunger");
        });
        // 溶岩の上を歩ける。弓の弾速アップ / 溶岩の外では移動速度-3%（Lv.3でなくなる）
        c("alexsmobs:straddler", () -> {
            eq(0.97, speed(), "away from lava");
            yes(Probe.sum(p, "lavawalk") > 0, "can't walk on lava"); // the walking itself: ClientSmoke
            Arrow o = new Arrow(level, p);
            o.shoot(1, 0.3, 0, 2, 0);
            level.addFreshEntity(o);
            yes(o.getDeltaMovement().length() > 2.2, "arrow speed " + o.getDeltaMovement().length());
            block(3, -1, 3, Blocks.LAVA);
            tick(1);
            eq(1, speed(), "at the lava");
        });
        // 投げた物が一度だけ跳ね返る / 最大体力ハート半分減少（Lv.3でなくなる）
        c("alexsmobs:stradpole", () -> {
            eq(19, health(), "health");
            Snowball s = new Snowball(level, p);
            s.setPos(at(-2, 1.5, 2));
            s.shoot(0, -1, 0, 0.6F, 0);
            level.addFreshEntity(s);
            a = null;
            v = s.position();
            n = s.getId();
        }).then(6, () -> yes(level.getEntity((int) n) != null && level.getEntity((int) n).getDeltaMovement().y > 0, "didn't bounce"))
                .then(40, () -> yes(level.getEntity((int) n) == null, "bounces for ever"));
        // 一定確率で飛び道具を回避 / 近接で受けるダメージ+5%（Lv.3でなくなる）
        c("alexsmobs:emu", () -> {
            int dodged = 0;
            for (int i = 0; i < 300; i++) if (took(shotBy(t), 2) == 0) dodged++;
            between(45, 110, dodged, "dodged of 300");
            eq(5.25, took(by(t), 5), "melee");
        });
        // 落下ダメージなし。落ちた高さのぶん攻撃力アップ / 登り降りで満腹度が減る
        c("alexsmobs:dropbear", () -> {
            p.setHealth(20);
            land(15);
            eq(20, p.getHealth(), "after a fall of 15");
            eq(5, hit(5), "on the ground");
            p.fallDistance = 4;
            double low = hit(5);
            p.fallDistance = 9;
            double high = hit(5);
            yes(low > 5.5 && high > low + 1, "from 4 blocks " + low + ", from 9 " + high);
            p.fallDistance = 0;
            p.getFoodData().setExhaustion(0);
            p.jumpFromGround();
            yes(p.getFoodData().getExhaustionLevel() > 0.2, "climbing doesn't make hungry");
        });
        // 近くの敵を数秒間逃げさせる / クールタイムが長く、ボスには無効
        c("alexsmobs:tasmanian_devil", () -> {
            a = foe(EntityType.WARDEN, 5, 3);
            use();
            v = a.position();
            yes(com.dragon.soulcards.game.SoulStore.get(p).cooldown("alexsmobs:tasmanian_devil", level.getGameTime()) >= 500, "ready again too soon");
        }).then(60, () -> {
            yes(dist() > 5, "only " + dist() + " away");
            yes(a.position().distanceTo(v) < 1, "the boss ran");
        });
        // 高く跳べる。体力が減ると手持ちの食べ物を自動で食べる / 歩きがほんの少し遅い（Lv.3でなくなる）
        c("alexsmobs:kangaroo", () -> {
            yes(Probe.sum(p, "jump") > 0, "no higher jumps"); // height: ClientSmoke
            walk(0.2, 3);
            yes(speed() < 0.99 && speed() > 0.9, "walking " + speed());
            p.setSprinting(true);
            tick(1);
            eq(1.3, speed(), "running");
            p.getInventory().add(new ItemStack(Items.BREAD, 3));
            p.setHealth(18);
            tick(1);
            p.setHealth(9);
            tick(1);
            yes(items(Items.BREAD) == 2 && p.getFoodData().getFoodLevel() == 15, "bread " + items(Items.BREAD) + ", food " + p.getFoodData().getFoodLevel());
        });
        // 音を出して周りの敵の位置を透視。水中の突進が強い / 陸上の移動速度-10%（Lv.3でなくなる）
        c("alexsmobs:cachalot_whale", () -> {
            eq(0.9, speed(), "on land");
            a = foe(EntityType.HUSK, 14, 2);
            use();
            yes(t.hasEffect(MobEffects.GLOWING) && a.hasEffect(MobEffects.GLOWING), "nobody glows");
            p.setSprinting(true);
            eq(5, hit(5), "running on land");
            water();
            p.setSprinting(true);
            yes(hit(5) >= 8, "running in water");
        });
        // 葉や木を壊す速度アップ。同じ敵を続けて殴るほど強い / 1人で大勢を相手にすると攻撃力-8%（Lv.3でなくなる）
        c("alexsmobs:leafcutter_ant", () -> {
            yes(dig(Blocks.OAK_LEAVES) > 1.3 && dig(Blocks.OAK_LOG) > 1.3, "leaves " + dig(Blocks.OAK_LEAVES) + ", wood " + dig(Blocks.OAK_LOG));
            eq(1, dig(Blocks.STONE), "stone");
            eq(5, hit(5), "first hit");
            hit(5);
            yes(hit(5) > 5.5, "third hit");
            a = foe(EntityType.VINDICATOR, 2, 2);
            foe(EntityType.VINDICATOR, 2, -2);
            foe(EntityType.VINDICATOR, -2, 0);
            tick(1);
            eq(4.6, hit(a, 5), "against many");
        });
        // 攻撃した敵が、しばらく後に大ダメージを受ける / 自分もコーラスフルーツを食べると効果が切れる
        c("alexsmobs:enderiophage", () -> {
            hit(1);
            eq(1, missing(t), "at once");
        }).then(90, () -> {
            yes(missing(t) >= 9, "later " + missing(t));
            t.setHealth(24);
            Probe.forgetWaiting(p);
            hit(1);
            eat(Items.CHORUS_FRUIT);
        }).then(100, () -> eq(1, missing(t), "after chorus fruit"));
        // ダッシュで跳びかかり、当たった敵をすくませる / 使ったあと5秒間、防御力ダウン
        c("alexsmobs:tiger", () -> {
            hit(2);
            no(stone(t), "stunned without running");
            eq(5, took(by(t), 5), "before");
            p.setSprinting(true);
            p.setDeltaMovement(0, 0, 0);
            hit(2);
            yes(stone(t), "not stunned");
            yes(push(p) > 0.3, "no leap");
            yes(took(by(t), 5) > 5.5, "no weaker after the leap");
        }).then(105, () -> eq(5, took(by(t), 5), "after 5 s"));
        // 虫系の敵を動けなくし、ほかの敵には持続ダメージ / 体力が半分以下の敵には、持続ダメージの時間が半分
        c("alexsmobs:tarantula_hawk", () -> {
            hit(1);
            yes(t.hasEffect(MobEffects.WITHER) && !stone(t), "a vindicator");
            instead(EntityType.VINDICATOR);
            t.setHealth(10);
            more(t, 1);
            has(t, MobEffects.WITHER, 1.5, "a weak one");
            instead(EntityType.SPIDER);
            hit(1);
            yes(stone(t), "a spider moves");
        });
        // 短距離のポータルを開き、出口で追尾弾を放つ / 使うたびに体力を2失う
        c("alexsmobs:void_worm", () -> {
            look(180, 0);
            p.setHealth(16);
            use();
            eq(14, p.getHealth(), "life left");
            yes(p.position().distanceTo(at(0, 0, 0)) > 3, "didn't move");
        }).then(60, () -> yes(missing(t) >= 5, "the shots did " + missing(t)));
        // 止まっていると姿が消え、使うたびに毒・爆発・ビームが入れ替わる / 乾く場所（砂漠・ネザー）では技の威力が半分
        c("alexsmobs:mimic_octopus", () -> {
            use();
            yes(t.hasEffect(MobEffects.POISON), "first: poison");
            t.removeAllEffects();
            Probe.forgetWaitingOnly(p);
            t.setHealth(24);
            use();
            yes(missing(t) > 2, "second: blast " + missing(t));
            t.setHealth(24);
            Probe.forgetWaitingOnly(p);
            look(0, 5);
            use();
            yes(missing(t) > 2, "third: beam " + missing(t));
        }).then(10, () -> {
            yes(p.hasEffect(MobEffects.INVISIBILITY), "can be seen");
            biome("desert");
            p.removeAllEffects();
            Probe.reset(p);
            t.setHealth(24);
            t.removeAllEffects();
            use();
        }).then(10, () -> {
            between(2.4, 3, left(t, MobEffects.POISON), "poison in the desert");
            yes(p.hasEffect(MobEffects.INVISIBILITY), "can be seen in the desert");
        });
        // 埋まった宝やチェストに近づくと音で知らせる / 食べるときに、まれに1つ余分に消える
        c("alexsmobs:seagull", () -> no(did("every"), "a sound without a chest")).then(30, () -> {
            no(did("every"), "a sound without a chest");
            block(4, -1, 3, Blocks.CHEST);
        }).then(230, () -> {
            yes(did("every"), "no sound");
            p.getInventory().add(new ItemStack(Items.BREAD, 64));
            for (int i = 0; i < 100; i++) eat(Items.BREAD);
            between(1, 25, 64 - items(Items.BREAD), "extra bread eaten in 100 meals");
        });
        // 被弾すると氷のとげを四方へ飛ばす。水の上を凍らせて歩ける / 火で受けるダメージ増
        c("alexsmobs:froststalker", () -> {
            yes(took(p.damageSources().inFire(), 5) > 5.5, "fire");
            a = foe(EntityType.VINDICATOR, 0, 3);
            lost(by(t), 1);
        }).then(8, () -> {
            yes(missing(t) > 0 && missing(a) > 0, "spikes did " + missing(t) + " and " + missing(a));
            fill(Blocks.WATER, -1);
            p.setOnGround(true);
            tick(1);
            yes(level.getBlockState(zero.below()).is(Blocks.FROSTED_ICE), "no ice under the feet");
        });
        // 攻撃で敵を高く打ち上げる / キノコを食べると30秒間おとなしくなる（攻撃力ダウン）
        c("alexsmobs:tusklin", () -> {
            eq(5, hit(5), "attack");
            yes(t.getDeltaMovement().y > 0.45, "thrown with " + t.getDeltaMovement().y);
            eat(Items.MUSHROOM_STEW);
            yes(hit(5) < 4.6, "after mushrooms");
        }).then(610, () -> eq(5, hit(5), "half a minute later"));
        // 火に強く、水に触れると硬くなって防御力アップ / 硬くなっている間は移動速度-8%（Lv.3でなくなる）
        c("alexsmobs:laviathan", () -> {
            yes(took(p.damageSources().inFire(), 5) < 3.5, "fire");
            eq(0, armorChange(), "armor on land");
            eq(1, speed(), "speed on land");
            water();
            yes(armorChange() > 3, "armor in water");
            yes(speed() < 0.95, "speed in water");
        });
        // 奈落に落ちると、一度だけ安全な足場へ戻す / 攻撃力-0.5（Lv.3でなくなる）
        c("alexsmobs:cosmaw", () -> {
            eq(4.5, hit(5), "attack");
            tick(1);
            p.setPos(p.getX(), level.getMinBuildHeight() - 40, p.getZ());
            tick(1);
            yes(p.position().distanceTo(at(0, 0, 0)) < 2, "not saved");
            p.setPos(p.getX(), level.getMinBuildHeight() - 40, p.getZ());
            tick(1);
            yes(p.getY() < level.getMinBuildHeight(), "saved twice");
        });
        // 果物を食べると足元に苗木が生える / 肉の回復量が4分の1減る（Lv.3でなくなる）
        c("alexsmobs:toucan", () -> {
            for (int i = 0; i < 40; i++) eat(Items.APPLE);
            yes(allItems() > 8, "saplings of 40 apples: " + allItems());
            eq(-2, extraFood(Items.COOKED_BEEF), "a steak (8)");
            eq(0, extraFood(Items.BREAD), "bread");
        });
        // 近くの動物が寄ってくる。敵にも気づかれやすい / しゃがんでいても少し気づかれやすい（Lv.3でなくなる）
        c("alexsmobs:maned_wolf", () -> {
            yes(seen() > 1.05, "seen " + seen());
            n = seen();
            p.setShiftKeyDown(true);
            tick(1);
            yes(seen() > n, "sneaking " + seen());
            p.setShiftKeyDown(false);
            Mob cow = foe(EntityType.COW, 9, 3);
            cow.setTarget(null);
            a = cow;
        }).then(140, () -> yes(a.distanceTo(p) < 7, "the cow is still " + a.distanceTo(p) + " away"));
        // 攻撃し続けた敵の動きを止め、体力に応じたダメージ / 締めている間は自分も動けない
        c("alexsmobs:anaconda", () -> {
            hit(1);
            yes(speed() > 0.9, "holds at the first hit");
            hit(1);
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && t.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 4, "the enemy walks");
            yes(missing(t) > 2, "no squeeze: " + missing(t));
            yes(speed() < 0.05, "the player walks: " + speed());
            n = missing(t);
        }).then(45, () -> eq(1, speed(), "after letting go"));
        // 虫系の敵へのダメージ+50%、倒すと満腹度が回復 / 虫以外への攻撃力-3%（Lv.3でなくなる）
        c("alexsmobs:anteater", () -> {
            eq(9.7, hit(10), "a vindicator");
            instead(EntityType.SPIDER);
            eq(7.5, hit(5), "a spider");
            kill();
            eq(10, p.getFoodData().getFoodLevel(), "food after a husk");
            kill(EntityType.SPIDER);
            yes(p.getFoodData().getFoodLevel() > 10, "food after a spider");
        });
        // ダッシュ中に転がって敵をはねる。防御力アップ / 水中での移動速度-20%（Lv.3でなくなる）
        c("alexsmobs:rocky_roller", () -> {
            eq(0.8, swim(), "swimming");
            eq(0, armorChange(), "standing");
            go(2.2, 0, 0);
            tick(1);
            eq(0, missing(t), "standing beside the enemy");
            p.setSprinting(true);
            yes(armorChange() > 0, "no armor");
            tick(1);
            yes(missing(t) >= 4 && push(t) > 0.4, "hit " + missing(t) + ", push " + push(t));
        });
        // 花を持っていると、敵を追う花粉弾が自動で飛ぶ / 火で受けるダメージ増
        c("alexsmobs:flutter", () -> yes(took(p.damageSources().inFire(), 5) > 5.5, "fire")).then(100, () -> {
            eq(0, missing(t), "without a flower");
            hold(Items.POPPY);
        }).then(100, () -> yes(missing(t) > 0, "with a flower"));
        // 近くの味方が多いほど攻撃力アップ / 1人のときは攻撃力+4%だけになる
        c("alexsmobs:gelada_monkey", () -> {
            eq(5.2, hit(5), "alone");
            friend(1, 2);
            tick(1);
            n = hit(5);
            friend(1, -2);
            friend(-1, 2);
            tick(1);
            yes(n > 5.1 && hit(5) > n + 0.2, "one friend " + n + ", three " + hit(5));
        });
        // 走りながら跳ぶと加速する / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("alexsmobs:jerboa", () -> {
            eq(18, health(), "health");
            yes(Probe.sum(p, "sprintleap") > 0, "no leap"); // ClientSmoke
        });
        // 体が虹色に光り、周りを少し明るくする / 敵に少し見つかりやすい（Lv.3でなくなる）
        c("alexsmobs:comb_jelly", () -> {
            yes(p.hasEffect(MobEffects.NIGHT_VISION), "no light");
            eq(1.1, seen(), "seen");
        });
        // 被弾すると、近くの味方と一緒に短距離ワープ / 水の中に入るとダメージ
        c("alexsmobs:cosmic_cod", () -> {
            a = friend(1, 2);
            v = a.position();
            lost(by(t), 1);
            yes(p.position().distanceTo(at(0, 0, 0)) > 2, "the player stayed");
            yes(a.position().distanceTo(v) > 2, "the friend stayed");
            go(0, 0, 0);
            water();
            p.setHealth(20);
        }).then(125, () -> between(2, 4, 20 - p.getHealth(), "damage in water for 6 s"));
        // 走るほど勢いがつき、体当たりで敵を跳ね飛ばす / 止まるまで曲がりにくい
        c("alexsmobs:bison", () -> {
            go(-5, 0, 3);
            p.setSprinting(true);
            walk(0.15, 20);
            n = speed();
            walk(0.06, 90);
            yes(n > 1.3 && speed() > n + 0.1, "after 1 s " + n + ", after 6 s " + speed());
            look(80, 0);
            tick(1);
            yes(speed() < 1.6, "keeps its speed in a curve " + speed());
            look(0, 0);
            go(2.2, 0, 0);
            tick(1);
            yes(missing(t) >= 4 && push(t) > 0.6, "hit " + missing(t) + ", push " + push(t));
        });
        // 触手で壁や敵をつかんで引き寄せる / 使ったあとしばらく移動が遅い
        c("alexsmobs:giant_squid", () -> {
            use();
            yes(t.getDeltaMovement().x < -0.1, "not pulled");
            yes(speed() < 0.95, "speed after " + speed());
            t.discard();
            Probe.reset(p);
            p.setDeltaMovement(0, 0, 0);
            for (int y = 0; y < 4; y++) block(9, y, 0, Blocks.STONE);
            use();
            yes(p.getDeltaMovement().x > 0.5, "not pulled to the wall");
        });
        // しゃがみ続けると足元に円ができ、中では受けるダメージが減る / 円から出ると消える
        c("alexsmobs:sea_bear", () -> {
            eq(5, took(by(t), 5), "before");
            p.setShiftKeyDown(true);
        }).then(45, () -> {
            p.setShiftKeyDown(false);
            yes(took(by(t), 5) < 4, "inside");
            go(-5, 0, 0);
        }).then(3, () -> {
            eq(5, took(by(t), 5), "outside");
            go(0, 0, 0);
        }).then(3, () -> eq(5, took(by(t), 5), "back again"));
        // 幸運アップ。レアなカードが少し出やすい / 最大体力ハート1個半ぶん減少（Lv.3でなくなる）
        c("alexsmobs:devils_hole_pupfish", () -> {
            eq(17, health(), "health");
            yes(luck() > 0 && Probe.sum(p, "cardluck") > 0, "no luck");
        });
        // 倒した敵の戦利品を自動で腹にため、まとめて取り出せる / ダメージを受けると一部を吐き出す
        c("alexsmobs:catfish", () -> {
            for (int i = 0; i < 12; i++) kill(EntityType.COW);
            var belly = com.dragon.soulcards.game.SoulStore.get(p).belly;
            yes(!belly.isEmpty() && allItems() == 0, "in the belly " + belly + ", outside " + allItems());
            for (int i = 0; i < 25; i++) lost(by(t), 0.1F);
            yes(allItems() > 0, "nothing spat out by hits");
            for (int i = 0; i < 6; i++) kill(EntityType.COW);
            n = belly.stream().mapToInt(ItemStack::getCount).sum() + allItems();
            use();
            yes(belly.isEmpty() && allItems() == n, "wanted " + n + ", got " + allItems() + ", left " + belly);
        });
        // 水から出るとき大きく跳び、滑空できる / 陸では、走りながら跳ぶと少し加速するだけになる
        c("alexsmobs:flying_fish", () -> {
            p.setPos(p.getX(), p.getY() + 1, p.getZ());
            tick(1);
            yes(p.getDeltaMovement().y < 0.1, "jumps on land");
            go(0, 0, 0);
            water();
            floorless();
            p.setPos(p.getX(), p.getY() + 1.5, p.getZ());
            p.baseTick();
            tick(1);
            yes(p.getDeltaMovement().y > 0.6 && p.hasEffect(MobEffects.SLOW_FALLING), "jump " + p.getDeltaMovement().y);
        });
        // 剣の攻撃速度アップ。水中では突きの間合いも伸びる / 剣以外では効果が半分
        c("alexsmobs:skelewag", () -> {
            eq(1.1, attackSpeed(), "fist");
            hold(Items.IRON_SWORD);
            yes(attackSpeed() > 1.1, "sword");
            eq(0, reach(), "reach on land");
            water();
            yes(reach() > 0.4, "reach in water " + reach());
            hold(Items.IRON_AXE);
            eq(0, reach(), "reach of an axe");
        });
        // 木や葉の近くで止まると敵に見つからない。暗視つき / 動くと解除
        c("alexsmobs:potoo", () -> yes(p.hasEffect(MobEffects.NIGHT_VISION), "no night vision")).then(10, () -> {
            eq(1, seen(), "without a tree");
            block(-1, 0, 2, Blocks.OAK_LEAVES);
        }).then(25, () -> {
            yes(seen() < 0.2, "still seen " + seen());
            walk(0.2, 1);
            eq(1, seen(), "after a step");
        });
        // 泥を吐いて敵の移動を遅くする / 乾いた場所では威力ダウン
        c("alexsmobs:mudskipper", () -> {
            look(0, 5);
            use();
        }).then(12, () -> {
            n = missing(t);
            yes(n > 0 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "mud " + n);
            biome("desert");
            t.setHealth(24);
            t.invulnerableTime = 0;
            Probe.reset(p);
            use();
        }).then(12, () -> yes(missing(t) > 0 && missing(t) < n, "in the desert " + missing(t) + ", else " + n));
        // 落下がゆっくりになり、葉からたまに品物を見つける / 重い防具（鉄以上の胴）では、品物を見つける確率が半分
        c("alexsmobs:sugar_glider", () -> {
            falling(8, 4);
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast");
            p.removeAllEffects();
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            falling(8, 4);
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast with iron");
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            go(0, 0, 0);
            p.setOnGround(true);
            for (int i = 0; i < 150; i++) {
                block(1, 0, 1, Blocks.OAK_LEAVES);
                p.gameMode.destroyBlock(zero.offset(1, 0, 1));
            }
            yes(items(Items.WHEAT_SEEDS) + items(Items.PUMPKIN_SEEDS) + items(Items.MELON_SEEDS) + items(Items.BEETROOT_SEEDS) + items(Items.COCOA_BEANS) > 2, "nothing found");
        });
        // ためてビームを撃つ。防具を一部無視する / ためている間は動けない
        c("alexsmobs:farseer", () -> {
            look(0, 5);
            t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20);
            use();
            yes(speed() < 0.05, "can walk " + speed());
            eq(0, missing(t), "at once, without charging");
        }).then(30, () -> {
            // a normal hit of 10 on this armour does about 3
            yes(missing(t) > 3.5, "through 20 armor " + missing(t));
            eq(1, speed(), "afterwards");
        });
        // 叫んで周りの敵を引きつけ、少しひるませる / 使うと近くの全敵に位置がばれる
        c("alexsmobs:skreecher", () -> {
            Mob far = foe(EntityType.HUSK, 16, 2);
            far.setTarget(null);
            a = far;
            use();
            yes(stone(t), "doesn't flinch");
            yes(far.getTarget() == p, "the far one didn't hear");
        });
        // 頭だけを飛ばして遠くの敵を噛む / 使用中、体は無防備で動けない
        c("alexsmobs:murmur", () -> {
            a = foe(EntityType.VINDICATOR, 12, 0);
            t.discard();
            t = a;
            use();
            yes(speed() < 0.05, "can walk");
            yes(took(by(t), 5) > 5.5, "not open");
        }).then(40, () -> yes(missing(t) >= 6, "bite " + missing(t))).then(10, () -> eq(1, speed(), "afterwards"));
        // 体力が減ると後ろへ霧を出し、敵を混乱させる / 使ったあと、村人の取引が少しいやがられる
        c("alexsmobs:skunk", () -> {
            p.setHealth(18);
            tick(1);
            p.setHealth(9);
            tick(1);
            t.setPos(at(1, 0, 0));
        }).then(25, () -> {
            yes(t.hasEffect(MobEffects.CONFUSION), "not confused");
            yes(Probe.on(p, "grudge"), "the villagers don't mind");
        });
        // 水中で周りの水をどけて動きやすくする。壁に張り付ける / 移動速度-5%（Lv.3でなくなる）
        c("alexsmobs:banana_slug", () -> {
            eq(0.95, speed(), "speed");
            yes(swim() > 1.2 && Probe.sum(p, "climb") > 0, "swim " + swim());
        });
        // 近くの敵が光って見える / 音で敵にも少し気づかれやすい（Lv.3でなくなる）
        c("alexsmobs:blue_jay", () -> yes(seen() > 1.05, "seen " + seen())).then(12, () -> yes(t.hasEffect(MobEffects.GLOWING), "doesn't glow"));
        // 攻撃した敵の動きを短く止める / 止められるのは1体だけ
        c("alexsmobs:caiman", () -> {
            a = foe(EntityType.VINDICATOR, 3, 2);
            hit(1);
            hit(a, 1);
            yes(stone(t), "not held");
            no(stone(a), "two at once");
        });
        // 暗視つき。虫系の敵が近づきにくい / 最大体力ハート半分減少（Lv.3でなくなる）
        c("alexsmobs:triops", () -> {
            eq(19, health(), "health");
            yes(p.hasEffect(MobEffects.NIGHT_VISION), "no night vision");
            a = foe(EntityType.SPIDER, 3, 2);
            ((Mob) a).setTarget(p);
        }).then(110, () -> {
            yes(a.distanceTo(p) > 5, "the spider is " + a.distanceTo(p) + " away");
            yes(dist() < 4, "the vindicator ran as well");
        });
    }
}
