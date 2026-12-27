package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Probe;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Exotic Birds and Aquaculture. */
class SpecBirds extends Spec {
    SpecBirds(GameTestHelper h, ServerPlayer p, int place) {
        super(h, p, place, true);
    }

    @Override
    void cases() {
        // 砂の上で移動速度が上がる / 砂以外では効果が半分
        c("exoticbirds:booby", () -> {
            eq(1.125, speed(), "on stone");
            fill(Blocks.SAND, -1);
            tick(1);
            yes(speed() > 1.1, "on sand");
        });
        // 近くにほかの生き物がいると攻撃が少し速くなる / 1人だと効果が半分
        c("exoticbirds:budgerigar", () -> {
            foe(EntityType.COW, 2, 2).setTarget(null);
            tick(1);
            yes(attackSpeed() > 1.04, "in company");
            level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(20)).forEach(Mob::discard);
            tick(1);
            eq(1.06, attackSpeed(), "alone");
        });
        // 寒い場所で攻撃力が上がる / 寒くない場所では効果が半分
        c("exoticbirds:cardinal", () -> {
            eq(5.375, hit(5), "in the plains");
            biome("snowy_plains");
            yes(hit(5) > 5.3, "in the snow");
            biome("desert");
            eq(5.375, hit(5), "in the desert");
        });
        // 近くに味方やペットがいる間、攻撃力+20%。強い攻撃は蹴りになって敵を押し返す / 味方がいないと、攻撃力の上がり方が半分
        c("exoticbirds:cassowary", () -> {
            eq(5.5, hit(5), "alone");
            yes(push(t) > 0.5, "kick alone " + push(t));
            friend(1, 2);
            t.setDeltaMovement(0, 0, 0);
            tick(1);
            eq(6, hit(5), "with a friend");
            yes(push(t) > 0.5, "kick " + push(t));
        });
        // 約1秒の同じ間隔で殴り続けると、4回目の一撃+60% / 間隔が乱れると最初から
        c("exoticbirds:cockatoo", () -> eq(5, hit(5), "first")).then(19, () -> eq(5, hit(5), "second")).then(19, () -> eq(5, hit(5), "third")).then(19, () -> eq(8, hit(5), "fourth"))
                .then(19, () -> eq(5, hit(5), "a new row, first")).then(16, () -> eq(5, hit(5), "second")).then(17, () -> eq(5, hit(5), "third, a bit faster")).then(16, () -> eq(8, hit(5), "fourth"))
                // much too fast
                .then(40, () -> hit(5)).then(5, () -> hit(5)).then(5, () -> hit(5)).then(5, () -> eq(5, hit(5), "fourth, hammering away"))
                // a pause in the middle
                .then(40, () -> hit(5)).then(19, () -> hit(5)).then(19, () -> hit(5)).then(45, () -> eq(5, hit(5), "after a long pause"))
                .then(19, () -> eq(5, hit(5), "that was the first of a new row")).then(19, () -> eq(5, hit(5), "third of it")).then(19, () -> eq(8, hit(5), "fourth of it"))
                // uneven: 15, then 26 ticks
                .then(40, () -> hit(5)).then(14, () -> hit(5)).then(25, () -> hit(5)).then(14, () -> eq(5, hit(5), "uneven"));
        // 走らずに歩いている間、受けるダメージ-10% / 走ると効果が半分
        c("exoticbirds:crane", () -> {
            walk(0.2, 3);
            eq(9, took(by(t), 10), "walking");
            p.setSprinting(true);
            walk(0.2, 3);
            eq(9.5, took(by(t), 10), "running");
        });
        // 水面をすいすい進み、沈まない / 陸では、落下ダメージが4分の1減るだけになる
        c("exoticbirds:duck", () -> {
            eq(1, speed(), "on land");
            yes(swim() > 1.1 && Probe.sum(p, "waterwalk") > 0, "sinks"); // ClientSmoke
        });
        // 5秒じっとしていると体力が少しずつ回復する / 動くとすぐ切れる
        c("exoticbirds:flamingo", () -> p.setHealth(10)).then(95, () -> eq(10, p.getHealth(), "before 5 s")).then(100, () -> {
            yes(p.getHealth() > 10.5, "healed to " + p.getHealth());
            walk(0.2, 1);
            p.setHealth(10);
        }).then(60, () -> eq(10, p.getHealth(), "after moving"));
        // 海や浜辺で、落ちる速さがゆるやかになる / 内陸では、落ちている物を少し遠くから拾うだけになる
        c("exoticbirds:gull", () -> {
            falling(8, 4);
            hasnt(p, MobEffects.SLOW_FALLING, "inland the player");
            biome("beach");
            falling(8, 4);
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast at the beach");
        });
        // しゃがみから立ち上がった直後の一撃+40% / 走りながらの攻撃-5%（Lv.3でなくなる）
        c("exoticbirds:heron", () -> {
            eq(5, hit(5), "standing");
            p.setShiftKeyDown(true);
        }).then(20, () -> p.setShiftKeyDown(false)).then(3, () -> eq(7, hit(5), "just stood up")).then(40, () -> {
            eq(5, hit(5), "later");
            p.setSprinting(true);
            eq(4.75, hit(5), "running");
        });
        // 花の近くで移動速度と攻撃の速さが上がる / 最大体力ハート1個ぶん減少（Lv.3でなくなる）
        c("exoticbirds:hummingbird", () -> {
            eq(18, health(), "health");
            eq(1, speed(), "without flowers");
            hold(Items.POPPY);
            yes(speed() > 1.1 && attackSpeed() > 1.05, "speed " + speed() + ", attacks " + attackSpeed());
        });
        // 高い所から水に落ちると、魚が手に入ることがある / 乾いた土地では、手に入る確率が半分
        c("exoticbirds:kingfisher", () -> {
            dive();
            yes(allItems() > 0, "no fish");
            p.getInventory().clearContent();
            biome("desert");
            for (int i = 0; i < 40; i++) {
                Probe.reset(p);
                dive();
            }
            between(8, 32, allItems(), "fish of 40 times in the desert");
        });
        // 敵を倒すと、まわりの敵を一瞬ひるませる / 少し気づかれやすくなる（Lv.3でなくなる）
        c("exoticbirds:kookaburra", () -> {
            yes(seen() > 1.05, "seen " + seen());
            kill();
            yes(stone(t), "doesn't flinch");
        });
        // 良い効果が続く時間+10% / 悪い効果も5%長く続く（Lv.3でなくなる）
        c("exoticbirds:macaw", () -> {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1000));
            eq(1100, p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration(), "good");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1000));
            eq(1050, p.getEffect(MobEffects.WEAKNESS).getDuration(), "bad");
        });
        // 敵を倒すと、鉄や金のかけらが落ちることがある / 金の防具を着ていると敵に気づかれやすい
        c("exoticbirds:magpie", () -> {
            for (int i = 0; i < 100; i++) kill(EntityType.SILVERFISH);
            yes(items(Items.IRON_NUGGET) + items(Items.GOLD_NUGGET) > 3, "nuggets " + (items(Items.IRON_NUGGET) + items(Items.GOLD_NUGGET)));
            eq(1, seen(), "seen");
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            yes(seen() > 1.1, "seen in gold");
        });
        // 走り続けるほど速くなり、段差をそのまま越える / 止まるか曲がると速さが元に戻る
        c("exoticbirds:ostrich", () -> {
            go(-5, 0, 3);
            yes(p.getAttributeValue(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get()) >= 0.4, "steps");
            p.setSprinting(true);
            walk(0.15, 20);
            n = speed();
            walk(0.06, 90);
            m = speed();
            yes(m > n + 0.1, "after 1 s " + n + ", after 5 s " + m);
            look(90, 0);
            tick(1);
            yes(speed() < m - 0.1, "in a curve " + speed());
            p.setSprinting(false);
            tick(1);
            eq(1, speed(), "after stopping");
        });
        // しゃがむと尾羽が広がり、周りの敵の動きを鈍らせる / 広げている間は、自分も少し動きが遅い（Lv.3でなくなる）
        c("exoticbirds:peafowl", () -> {
            eq(1, speed(), "standing");
            p.setShiftKeyDown(true);
        }).then(65, () -> {
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the enemy isn't slower");
            yes(speed() < 0.95, "the player isn't slower");
        });
        // 水の近くにいるだけで、ときどき魚が手に入る / 陸では移動速度-3%（Lv.3でなくなる）
        c("exoticbirds:pelican", () -> eq(0.97, speed(), "on land")).then(1300, () -> {
            eq(0, allItems(), "fish without water; there is some at " + find(Blocks.WATER));
            block(3, -1, 3, Blocks.WATER);
        }).then(1300, () -> between(1, 3, allItems(), "fish in a minute at the water"));
        // 氷や雪の上と水中で、とても速くなる / それ以外の地面では移動速度-5%（Lv.3でなくなる）
        c("exoticbirds:penguin", () -> {
            eq(0.95, speed(), "on stone");
            fill(Blocks.PACKED_ICE, -1);
            tick(1);
            yes(speed() > 1.25, "on ice");
            fill(Blocks.SNOW_BLOCK, -1);
            tick(1);
            yes(speed() > 1.25, "on snow");
            water();
            yes(swim() > 1.25 && speed() > 0.99, "in water " + swim());
        });
        // 使うと手に持った物を自宅のチェストへ送る / 5分に1回だけ
        c("exoticbirds:pigeon", () -> {
            block(-3, 0, 2, Blocks.CHEST);
            p.setRespawnPosition(level.dimension(), zero.offset(-3, 0, 0), 0, true, false);
            hold(Items.DIAMOND);
            use();
            BlockPos box = zero.offset(-3, 0, 2);
            yes(level.getBlockEntity(box) instanceof ChestBlockEntity c && c.countItem(Items.DIAMOND) == 1, "not in the chest");
            eq(0, items(Items.DIAMOND), "still in the hand");
            hold(Items.EMERALD);
            use();
            eq(1, items(Items.EMERALD), "a second one at once");
        }).then(5990, () -> {
            use();
            eq(1, items(Items.EMERALD), "before 5 minutes");
        }).then(15, () -> {
            use();
            eq(0, items(Items.EMERALD), "after 5 minutes");
            p.setRespawnPosition(level.dimension(), null, 0, false, false);
        });
        // 走ると速く、砂の上ではさらに速い。サボテンのダメージを受けない / 防御力-1（Lv.3でなくなる）
        c("exoticbirds:roadrunner", () -> {
            eq(1, speed(), "standing");
            p.setSprinting(true);
            tick(1);
            n = speed() / 1.3;
            fill(Blocks.SAND, -1);
            tick(1);
            yes(n > 1.05 && speed() / 1.3 > n + 0.05, "running " + n + ", on sand " + speed() / 1.3);
            eq(0, took(p.damageSources().cactus(), 2), "cactus");
            yes(armorChange() < 0, "armor");
        });
        // 雪の中で体力がゆっくり回復する / 雪の外では、回復の速さが4分の1
        c("exoticbirds:robin", () -> p.setHealth(10)).then(100, () -> {
            eq(10, p.getHealth(), "without snow");
            fill(Blocks.SNOW_BLOCK, -1);
        }).then(120, () -> yes(p.getHealth() > 10.5, "in the snow " + p.getHealth()));
        // 水面にいる間、受けるダメージ-15% / 陸では効果が半分
        c("exoticbirds:swan", () -> {
            eq(9.25, took(by(t), 10), "on land");
            water();
            go(0, 1, 0);
            p.baseTick();
            tick(1);
            eq(8.5, took(by(t), 10), "on the water");
        });
        // 葉を壊すと果物が落ちやすい / 肉の回復量-10%（Lv.3でなくなる）
        c("exoticbirds:toucan", () -> {
            for (int i = 0; i < 100; i++) {
                block(1, 0, 1, Blocks.SPRUCE_LEAVES);
                p.gameMode.destroyBlock(zero.offset(1, 0, 1));
            }
            yes(items(Items.APPLE) + items(Items.SWEET_BERRIES) + items(Items.GLOW_BERRIES) + items(Items.MELON_SLICE) > 3, "no fruit");
            eq(-1, extraFood(Items.COOKED_BEEF), "a steak (8)");
            eq(0, extraFood(Items.BREAD), "bread");
        });
        // 同じ敵を続けて殴るほど、防具を少しずつ無視する。木を切る速さも上がる / 狙う敵を変えると重なりが消える
        c("exoticbirds:woodpecker", () -> {
            yes(dig(Blocks.OAK_LOG) > 1.1, "wood");
            for (Mob e : new Mob[]{(Mob) t, (Mob) (a = foe(EntityType.VINDICATOR, 2, 2))}) e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(18);
            n = hit(8);
            for (int i = 0; i < 4; i++) m = hit(8);
            yes(m > n * 1.15, "first " + n + ", fifth " + m);
            eq(n, hit(a, 8), "someone else");
        });
        // 倒れる時に1回だけ、白い雲とともに体力3割でよみがえり、ゆっくり落ちる / 10分に1回。よみがえった後1分は攻撃力-20%
        c("exoticbirds:cloud_phoenix", () -> {
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            yes(p.hasEffect(MobEffects.SLOW_FALLING), "falls fast");
            eq(4, hit(5), "attack afterwards");
            no(die(), "twice");
        }).then(1190, () -> eq(4, hit(5), "attack after 59 s")).then(20, () -> eq(5, hit(5), "attack after a minute"));
        // 倒れる時に1回だけ、少し離れた安全な場所へワープしてよみがえる / 10分に1回。水の中に入るとダメージ
        c("exoticbirds:ender_phoenix", () -> {
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            yes(p.position().distanceTo(at(0, 0, 0)) > 3, "stayed");
            yes(level.noCollision(p) && !level.getBlockState(p.blockPosition().below()).isAir(), "not a safe place");
            go(0, 0, 0);
            water();
            p.setHealth(20);
        }).then(85, () -> yes(p.getHealth() < 19.5, "water doesn't hurt"));
        // 倒れる時に1回だけ、炎の爆風とともによみがえる（周りの敵を燃やす） / 10分に1回。水の中に入るとダメージ
        c("exoticbirds:fire_phoenix", () -> {
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            yes(t.isOnFire() && missing(t) > 2 && push(t) > 0.2, "no blast of fire");
            water();
            p.setHealth(20);
        }).then(85, () -> yes(p.getHealth() < 19.5, "water doesn't hurt"));
        // 倒れる時に1回だけよみがえり、30秒間は攻撃が火をつける / 10分に1回。水の中に入るとダメージ
        c("exoticbirds:nether_phoenix", () -> {
            hit(1);
            no(t.isOnFire(), "burns before");
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            hit(1);
            yes(t.isOnFire(), "doesn't burn");
            t.clearFire();
            hit(1);
            yes(t.isOnFire(), "the second hit doesn't burn");
        }).then(570, () -> {
            t.clearFire();
            hit(1);
            yes(t.isOnFire(), "over before 30 s");
        }).then(60, () -> {
            t.clearFire();
            hit(1);
            no(t.isOnFire(), "never ends");
            water();
            p.setHealth(20);
        }).then(85, () -> yes(p.getHealth() < 19.5, "water doesn't hurt"));
        // 倒れる時に1回だけよみがえり、骨のかけらが飛び散って周りの敵を傷つける / 10分に1回。アンデッド特効のダメージ+25%
        c("exoticbirds:skeleton_phoenix", () -> {
            a = foe(EntityType.VINDICATOR, 0, 3);
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            smite(1.25);
        }).then(10, () -> yes(missing(t) > 0 || missing(a) > 0, "no splinters"));
        // 倒れる時に1回だけよみがえり、周りの敵を凍えさせる / 10分に1回。火のダメージ+25%
        c("exoticbirds:snowy_phoenix", () -> {
            eq(5, took(p.damageSources().inFire(), 4), "fire");
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            yes(t.getTicksFrozen() > 0 && t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "not frozen");
        });
        // 倒れる時に1回だけよみがえり、体の火と悪い効果を洗い流す / 10分に1回。ネザーでは、半分の体力でよみがえる
        c("exoticbirds:water_phoenix", () -> {
            p.setSecondsOnFire(20);
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600));
            p.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
            yes(die(), "no second life");
            eq(6, p.getHealth(), "back with");
            yes(!p.isOnFire() && !p.hasEffect(MobEffects.WEAKNESS) && !p.hasEffect(MobEffects.POISON), "not washed");
            Probe.reset(p);
            nether(() -> {
                yes(die(), "no second life in the nether");
                eq(3, p.getHealth(), "back in the nether with");
            });
        });

        // ---- Aquaculture
        // 防御力が少し上がる / 陸では移動速度-3%（Lv.3でなくなる）
        c("aquaculture:arapaima", () -> {
            yes(armorChange() > 0, "armor");
            eq(0.97, speed(), "on land");
            water();
            eq(1, speed(), "in water");
        });
        // 防御力が上がり、水中で少し速い / 移動速度-5%（Lv.3でなくなる）
        c("aquaculture:arrau_turtle", () -> {
            yes(armorChange() > 1, "armor");
            yes(swim() > 1.05, "swimming");
            eq(0.95, speed(), "speed");
        });
        // 寒い場所で移動速度が上がる / 寒くない場所では効果が半分
        c("aquaculture:atlantic_cod", () -> {
            eq(1.075, speed(), "in the plains");
            biome("snowy_plains");
            yes(speed() > 1.05, "in the cold");
            biome("desert");
            eq(1.075, speed(), "in the heat");
        });
        // しゃがんでいる間、受けるダメージ-15% / しゃがむ速度が少し遅い（Lv.3でなくなる）
        c("aquaculture:atlantic_halibut", () -> {
            eq(10, took(by(t), 10), "standing");
            eq(1, speed(), "standing");
            p.setShiftKeyDown(true);
            tick(1);
            eq(8.5, took(by(t), 10), "crouching");
            yes(speed() < 0.95, "speed crouching");
        });
        // 近くに味方がいるほど防御力が上がる / 1人だと、防御力+1だけになる
        c("aquaculture:atlantic_herring", () -> {
            eq(1, armorChange(), "alone");
            friend(1, 2);
            tick(1);
            n = armorChange();
            friend(1, -2);
            tick(1);
            yes(n > 0 && armorChange() > n, "one friend " + n + ", two " + armorChange());
        });
        // 水中で空腹が減りにくい / 最大体力ハート半分減少（Lv.3でなくなる）
        c("aquaculture:bluegill", () -> {
            eq(19, health(), "health");
            eq(1, hunger(), "on land");
            water();
            yes(hunger() < 0.9, "in water");
        });
        // 砂漠やサバンナで空腹が減りにくい / それ以外の場所では効果が半分
        c("aquaculture:boulti", () -> {
            eq(0.825, hunger(), "in the plains");
            biome("savanna");
            yes(hunger() < 0.9, "in the savanna");
            biome("desert");
            yes(hunger() < 0.9, "in the desert");
            biome("snowy_plains");
            eq(0.825, hunger(), "in the snow");
        });
        // 動かずにしゃがむと、受けるダメージ-40% / こもっている間は攻撃できない
        c("aquaculture:box_turtle", () -> p.setShiftKeyDown(true)).then(15, () -> {
            eq(6, took(by(t), 10), "in the shell");
            eq(0, attack(), "attacks from the shell");
            p.setShiftKeyDown(false);
            tick(1);
            eq(10, took(by(t), 10), "outside");
            yes(attack() > 0, "can't attack outside");
        });
        // キノコを食べると体力が少し回復する / キノコ島の外では効果半分
        c("aquaculture:brown_shrooma", () -> {
            p.setHealth(10);
            eat(Items.MUSHROOM_STEW);
            n = p.getHealth() - 10;
            Probe.reset(p);
        }).then(105, () -> {
            biome("mushroom_fields");
            p.setHealth(10);
            eat(Items.MUSHROOM_STEW);
            yes(n > 0, "no healing");
            eq(n * 2, p.getHealth() - 10, "on the island, else " + n);
        });
        // 水の流れに押されない / 溶岩から受けるダメージ+10%
        c("aquaculture:brown_trout", () -> {
            yes(Probe.sum(p, "noflow") > 0, "drifts"); // ClientSmoke
            eq(5.5, took(p.damageSources().lava(), 5), "lava");
        });
        // ボートに乗っている間、速くなる / ボートを降りると、泳ぎが8%速いだけになる
        c("aquaculture:capitaine", () -> {
            yes(Probe.sum(p, "boat") > 0, "no faster boat"); // ClientSmoke
            eq(1, speed(), "on land");
        });
        // 水面から高く跳び出せる / 陸では、少し高く跳べるだけになる
        c("aquaculture:carp", () -> {
            p.setPos(p.getX(), p.getY() + 1, p.getZ());
            tick(1);
            yes(p.getDeltaMovement().y < 0.1, "jumps on land");
            go(0, 0, 0);
            water();
            floorless();
            p.setPos(p.getX(), p.getY() + 1.5, p.getZ());
            p.baseTick();
            tick(1);
            yes(p.getDeltaMovement().y > 0.6, "jump " + p.getDeltaMovement().y);
        });
        // 水底に立っている間、攻撃力が上がる / 泳いでいる間は速度-3%（Lv.3でなくなる）
        c("aquaculture:catfish", () -> {
            eq(5, hit(5), "on land");
            water();
            p.setOnGround(true);
            yes(hit(5) > 5.3, "on the bottom");
            p.setOnGround(false);
            tick(1);
            eq(5, hit(5), "swimming");
            eq(0.97, swim(), "swimming speed");
        });
        // 壁ぎわの敵を走って突くと、壁に縫いとめて1秒動けなくする / 壁のない場所では、1秒の鈍足だけになる
        c("aquaculture:gar", () -> {
            p.setSprinting(true);
            hit(1);
            no(stone(t), "in the open");
            // a step on the ground is no wall, a wall beside or before it doesn't help
            block(4, 0, 0, Blocks.STONE);
            Probe.forgetWaiting(p);
            hit(1);
            no(stone(t), "at a low step");
            block(4, 0, 0, Blocks.AIR);
            for (int y = 0; y < 3; y++) block(3, y, 2, Blocks.STONE);
            hit(1);
            no(stone(t), "beside a wall");
            for (int y = 0; y < 3; y++) block(4, y, 0, Blocks.STONE);
            t.setPos(at(3, 0, 0));
            p.setSprinting(false);
            hit(1);
            no(stone(t), "without running");
            p.setSprinting(true);
            hit(1);
            yes(stone(t), "not pinned to the wall");
        }).then(17, () -> yes(stone(t), "loose before a second is over")).then(5, () -> no(stone(t), "still pinned after a second"));
        // 触れてきた敵に小さなダメージを返し、一瞬しびれさせる / 地上では移動速度-5%（Lv.3でなくなる）
        c("aquaculture:jellyfish", () -> {
            eq(0.95, speed(), "on land");
            lost(by(t), 1);
            yes(missing(t) > 0 && stone(t), "no sting");
            water();
            eq(1, speed(), "in water");
        });
        // ダッシュ直後の一撃が強い / ダッシュ後2秒は遅くなる
        c("aquaculture:muskellunge", () -> {
            eq(5, hit(5), "standing");
            p.setSprinting(true);
            tick(1);
            yes(hit(5) > 6.5, "running");
            p.setSprinting(false);
            tick(1);
            yes(speed() < 0.95, "speed afterwards");
        }).then(45, () -> eq(1, speed(), "speed after 2 s"));
        // 水底で止まると、敵に見つかりにくい / 動くと切れる
        c("aquaculture:pacific_halibut", () -> eq(1, seen(), "on land")).then(1, this::water).then(10, () -> {
            yes(seen() < 0.6, "on the bottom " + seen());
            walk(0.2, 1);
            eq(1, seen(), "after a step");
        });
        // 泳ぎながら素早く向きを変えられる / 陸では、足が4%速いだけになる
        c("aquaculture:perch", () -> yes(Probe.sum(p, "swimsteer") > 0, "no turns")); // ClientSmoke
        // ベッドやリスポーン地点へ向かう間、足が速い / それ以外の向きでは、足の速さ+5%だけになる
        c("aquaculture:pink_salmon", () -> {
            eq(1.05, speed(), "without a home");
            p.setRespawnPosition(level.dimension(), zero.offset(200, 0, 0), 0, true, false);
            tick(1);
            yes(speed() > 1.1, "on the way home");
            look(180, 0);
            tick(1);
            eq(1.05, speed(), "the other way");
            p.setRespawnPosition(level.dimension(), null, 0, false, false);
        });
        // 体力が減っている敵へのダメージ+20% / 体力満タンの敵へのダメージ-5%（Lv.3でなくなる）
        c("aquaculture:piranha", () -> {
            eq(4.75, hit(5), "full health");
            t.setHealth(12);
            eq(6, more(t, 5), "wounded");
        });
        // いる場所の温度で小さな効果が変わる（寒い＝防御、川＝速さ） / それ以外の場所では、防御力+1だけになる
        c("aquaculture:rainbow_trout", () -> {
            eq(1, armorChange(), "armor in the plains");
            eq(1, speed(), "speed in the plains");
            eq(1, swim(), "swimming in the plains");
            biome("snowy_plains");
            yes(armorChange() > 0 && speed() < 1.01, "in the cold");
            biome("river");
            yes(armorChange() == 0 && (speed() > 1.05 || swim() > 1.05), "in the river");
        });
        // 食べ物の回復量が少し増える / 食べる時間がほんの少し長い（Lv.3でなくなる）
        c("aquaculture:red_grouper", () -> {
            yes(extraFood(Items.BREAD) >= 1, "bread (5)");
            yes(Probe.sum(p, "eatspeed") < 0, "eats as fast as ever"); // the time itself: CardTests.eatingEnds
        });
        // キノコシチューで短い跳躍力アップ / キノコ島の外では効果半分
        c("aquaculture:red_shrooma", () -> {
            eat(Items.MUSHROOM_STEW);
            n = left(p, MobEffects.JUMP);
            p.removeAllEffects();
            biome("mushroom_fields");
            eat(Items.MUSHROOM_STEW);
            yes(n > 0, "no jumps");
            eq(n * 2, left(p, MobEffects.JUMP), "on the island, else " + n);
        });
        // つかまれたり引き寄せられたりしにくい / 防御力-1（Lv.3でなくなる）
        c("aquaculture:smallmouth_bass", () -> {
            yes(armorChange() < 0, "armor");
            p.knockback(1, 1, 0);
            yes(push(p) < 0.8, "pushed " + push(p));
            p.setDeltaMovement(0, 0, 0);
            // a fishing rod: ClientSmoke
        });
        // 葉や木の実を壊す速さが上がり、植物系の食べ物の回復が増える / 肉の回復量-10%（Lv.3でなくなる）
        c("aquaculture:tambaqui", () -> {
            yes(dig(Blocks.OAK_LEAVES) > 1.2 && dig(Blocks.COCOA) > 1.05, "leaves " + dig(Blocks.OAK_LEAVES) + ", cocoa " + dig(Blocks.COCOA));
            yes(extraFood(Items.BREAD) >= 1, "bread (5)");
            yes(extraFood(Items.COOKED_BEEF) <= -1, "a steak (8)");
        });
    }

    private void dive() {
        dry();
        falling(6, 2);
        p.fallDistance = 6;
        tick(1);
        for (int y = 0; y < 2; y++) fill(Blocks.WATER, y);
        go(0, 0.5, 0);
        p.baseTick();
        tick(1);
    }
}
