package com.dragon.soulcards.test;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Probe;
import com.dragon.soulcards.game.SoulStore;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;

/** What the cards still do in the wrong place, at the wrong time or alone, and what is gone at level 3 (0.11.0). */
final class SpecWeak extends Spec {
    SpecWeak(GameTestHelper h, ServerPlayer p) {
        super(h, p, 8, false);
    }

    private void grown(String id) {
        SoulTests.max(p, Card.byId(id), false);
        tick(1);
    }

    private void fair() {
        day();
        weather(false, false);
    }

    @Override
    void cases() {
        // ---- the first cards
        // 水や雨にぬれていると、ワープの距離が半分
        c("enderman", () -> {
            fair();
            t.setPos(at(3, 0, 5));
            p.setPos(at(0, 0, 0));
            use();
            between(10, 13, p.getX() - at(0, 0, 0).x, "a dry warp");
            go(0, 0, 0);
            Probe.ready(p, "enderman");
            weather(true, false);
            use();
            between(4.5, 6.5, p.getX() - at(0, 0, 0).x, "a warp in the rain");
            fair();
        });
        // 昼の空の下では回復が半分
        c("bat", () -> {
            night();
            p.setHealth(10);
            hit(5);
            eq(11, p.getHealth(), "at night");
            Probe.ready(p, "bat");
            fair();
            p.setHealth(10);
            hit(5);
            eq(10.5, p.getHealth(), "by day");
        });
        // 1人の時は、続けて殴った敵への+10%になる
        c("wolf", () -> {
            eq(5, hit(5), "first");
            eq(5, hit(5), "second");
            eq(5.5, hit(5), "third");
            b = foe(EntityType.VINDICATOR, 3, 2);
            eq(5, hit(b, 5), "someone else");
            a = friend(1, 2);
            Probe.lookAgain(p);
            hit(5);
            eq(5, hit(5), "with a friend who does nothing");
            t.invulnerableTime = 0;
            t.hurt(by(a), 1);
            eq(6, hit(5), "the friend has bitten it");
        });
        // 走っている間は、出る確率が半分
        c("lobster", () -> {
            t.setPos(at(1.5, 0, 0));
            eq(0, 0, "");
            double[] out = new double[2];
            for (int run = 0; run < 2; run++) {
                p.setSprinting(run == 1);
                for (int i = 0; i < 400; i++) {
                    t.setHealth(t.getMaxHealth());
                    t.invulnerableTime = 0;
                    took(by(t), 1);
                    if (missing(t) > 0) out[run]++;
                }
            }
            between(85, 155, out[0], "of 400 standing");
            between(35, 88, out[1], "of 400 running");
        });
        c("chicken", () -> {
            p.setDeltaMovement(0, 0, 0);
            p.knockback(0.4, 1, 0);
            n = push(p);
            grown("chicken");
            p.setDeltaMovement(0, 0, 0);
            p.knockback(0.4, 1, 0);
            eq(1.25, n / push(p), "knockback against level 3");
        });
        c("rattled", () -> {
            eq(4.75, hit(5), "attack");
            grown("rattled");
            eq(5, hit(5), "attack at level 3");
        });
        for (String s : new String[]{"minnow", "bluejay"}) c(s, () -> {
            eq(19, health(), "health");
            grown(s);
            eq(20, health(), "health at level 3");
        });
        c("hippocampus", () -> {
            eq(0.93, speed(), "speed on land");
            grown("hippocampus");
            eq(1, speed(), "speed on land at level 3");
        });

        // ---- gone at level 3
        c("alexsmobs:devils_hole_pupfish", () -> {
            eq(17, health(), "health");
            grown("alexsmobs:devils_hole_pupfish");
            eq(20, health(), "health at level 3");
        });
        c("goety:preacher", () -> {
            eq(4.4, hit(5), "attack");
            grown("goety:preacher");
            eq(5, hit(5), "attack at level 3");
        });
        c("goety:redstone_monstrosity", () -> {
            eq(0.9, speed(), "speed");
            grown("goety:redstone_monstrosity");
            eq(1, speed(), "speed at level 3");
        });
        c("goety:sprite", () -> {
            yes(p.hasEffect(MobEffects.GLOWING), "doesn't glow");
            grown("goety:sprite");
            p.removeAllEffects();
            tick(1);
            hasnt(p, MobEffects.GLOWING, "at level 3 the player");
            eq(1, seen(), "seen at level 3");
        });
        // the others are still halved
        c("goety:wraith", () -> {
            eq(6.25, took(p.damageSources().inFire(), 5), "fire");
            grown("goety:wraith");
            eq(5.625, took(p.damageSources().inFire(), 5), "fire at level 3");
        });

        // ---- rain is no water
        c("goety:watchling", () -> {
            fair();
            weather(true, false);
            yes(p.isInWaterOrRain() && !p.isInWater(), "no rain here");
        }).then(90, () -> {
            eq(20, p.getHealth(), "in the rain");
            fair();
            water();
        }).then(90, () -> {
            between(17, 18.1, p.getHealth(), "in water");
            grown("goety:watchling");
            p.setHealth(20);
        }).then(170, () -> between(17, 18.1, p.getHealth(), "twice as long in water at level 3"));
        c("goety:wildfire", () -> eq(0, 0, "")).then(500, () -> {
            weather(true, false);
            tick(3);
            eq(4, Probe.plates(p), "shields in the rain");
            fair();
        });

        // ---- alone
        // 味方がいない時は、自分を傷つけた敵への+25%になる
        c("minecraft:polar_bear", () -> {
            eq(5, hit(5), "nothing done yet");
            lost(by(t), 1);
            eq(6.25, hit(5), "who hurt the player");
            eq(5, hit(5), "the second blow");
        });
        c("minecraft:guardian", () -> {
            eq(5.5, hit(5), "only one enemy");
            foe(EntityType.VINDICATOR, 3, 3);
            Probe.lookAgain(p);
            eq(5, hit(5), "two enemies");
        });
        c("goety:necromancer_servant", () -> {
            eq(5.25, hit(5), "alone");
            friend(1, 2);
            Probe.lookAgain(p);
            eq(5, hit(5), "with a friend");
        });
        c("goety:irk_servant", () -> {
            p.setHealth(10);
            kill();
            eq(11, p.getHealth(), "after a kill");
            kill();
            eq(11, p.getHealth(), "after another right away");
        });
        c("exoticbirds:budgerigar", () -> {
            t.discard();
            Probe.lookAgain(p);
            tick(1);
            eq(1.06, attackSpeed(), "alone");
            grown("exoticbirds:budgerigar");
            eq(1.09, attackSpeed(), "alone at level 3");
        });

        // ---- without the thing it wants
        // 左手が空だと、右手の物と同じ物を8マス以内から運ぶ
        c("minecraft:allay", () -> {
            hold(Items.STICK);
            drop(Items.STICK, 5, 2);
            drop(Items.STICK, 11, 2);
            drop(Items.BONE, 5, 3);
        }).then(45, () -> {
            eq(2, p.getInventory().countItem(Items.STICK), "sticks");
            eq(0, p.getInventory().countItem(Items.BONE), "bones");
        });
        c("goety:skeleton_pillager", () -> {
            a = friend(1, 2);
            int[] through = new int[2];
            for (int bow = 0; bow < 2; bow++) {
                hold(bow == 1 ? Items.BOW : Items.CROSSBOW);
                for (int i = 0; i < 100; i++) {
                    Arrow o = new Arrow(level, p);
                    var e = new net.minecraftforge.event.entity.ProjectileImpactEvent(o, new EntityHitResult(a));
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
                    if (e.getImpactResult() == net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.SKIP_ENTITY) through[bow]++;
                }
            }
            eq(100, through[0], "past the friend with a crossbow");
            between(35, 65, through[1], "past the friend with a bow");
        });
        c("farlanders:enderminion", () -> {
            eq(2, armorChange(), "empty hand");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIRT));
            eq(2, armorChange(), "dirt");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_INGOT));
            eq(4, armorChange(), "iron");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SUGAR));
            eq(0, armorChange(), "sugar");
        });
        c("minecraft:tropical_fish", () -> {
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            eq(0, Probe.sum(p, "armor"), "one piece of leather");
        });

        // ---- in the wrong place
        c("minecraft:squid", () -> {
            ((Mob) t).setTarget(p);
            eq(0, Probe.inkClouds(p), "at first");
            lost(by(t), 1);
            eq(1, Probe.inkClouds(p), "after a blow on land");
            lost(by(t), 1);
            eq(1, Probe.inkClouds(p), "after another right away");
        });
        c("minecraft:skeleton_horse", () -> {
            eq(1, Probe.sum(p, "halfbreath"), "on foot");
            a = foe(EntityType.HORSE, 0, 0);
            ((Mob) a).setTarget(null);
            p.startRiding(a, true);
            tick(1);
            eq(0, Probe.sum(p, "halfbreath"), "on horseback");
            p.stopRiding();
        });
        c("exoticbirds:duck", () -> eq(7.5, took(p.damageSources().fall(), 10), "a fall on land"));
        c("exoticbirds:gull", () -> {
            yes(Probe.sum(p, "pick") == 2, "doesn't snatch inland");
            ItemEntity i = drop(Items.STICK, 2, 1);
            i.setNoPickUpDelay();
        }).then(25, () -> {
            yes(items(Items.STICK) == 1 && level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(at(2, 0, 1), at(2, 0, 1)).inflate(0.4)).isEmpty(), "the stick stays");
            biome("beach");
            eq(0, Probe.sum(p, "pick"), "at the beach");
        });
        c("aquaculture:perch", () -> {
            eq(1.04, speed(), "on land");
            water();
            eq(1, speed(), "in water");
        });
        c("aquaculture:capitaine", () -> eq(1.08, swim(), "swimming"));
        c("aquaculture:carp", () -> {
            eq(8, Probe.sum(p, "jump"), "jumps on land"); // ClientEvents.jumped
            water();
            eq(0, Probe.sum(p, "jump"), "jumps in water");
        });
        c("alexsmobs:flying_fish", () -> eq(10, Probe.sum(p, "sprintleap"), "leaps on land"));
        c("aquaculture:gar", () -> {
            p.setSprinting(true);
            hit(1);
            no(stone(t), "stopped without a wall");
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 1, "without a wall");
        });
        c("exoticbirds:robin", () -> p.setHealth(10)).then(250, () -> eq(11, p.getHealth(), "12 s without snow"));
        c("iceandfire:fire_dragon", () -> {
            water();
            eq(0, took(p.damageSources().inFire(), 5), "fire in water");
            t.setHealth(24);
            p.setShiftKeyDown(true);
        }).then(40, () -> {
            yes(missing(t) > 0, "no breath in water");
            p.setShiftKeyDown(false);
        });
        c("goety:zombie_servant", this::fair).then(20, () -> {
            Mob z = foe(EntityType.HUSK, 12, 0);
            z.setTarget(null);
            z.setTarget(p);
            yes(z.getTarget() != p, "one far away attacks");
            z.setPos(at(5, 0, 0));
            z.setTarget(p);
            yes(z.getTarget() == p, "one close by is fooled by day");
            night();
            z.setTarget(null);
            z.setTarget(p);
            yes(z.getTarget() != p, "one close by attacks at night");
            day();
        });

        // ---- before it gets going
        // 倒れるまでは、体力が3割を切った時に1匹出るだけ（2分に1回）
        c("goety:spider_egg", () -> {
            p.setHealth(10);
            tick(1);
            eq(0, Probe.pals(p, "spider"), "at half health");
            lost(by(t), 5);
            tick(1);
            eq(1, Probe.pals(p, "spider"), "badly hurt");
            lost(by(t), 1);
            tick(1);
            eq(1, Probe.pals(p, "spider"), "hurt once more");
        });
        // 鈍足でない敵には、まず2秒の鈍足だけが付く
        c("goety:icy_spider_servant", () -> {
            hit(1);
            has(t, MobEffects.MOVEMENT_SLOWDOWN, 2, "the first hit");
            no(t.isFullyFrozen(), "frozen at once");
            hit(1);
            yes(t.isFullyFrozen(), "the second hit doesn't freeze");
        });
        c("goety:burning_hoglin", () -> {
            go(2.2, 0, 0);
            t.setDeltaMovement(0, 0, 0);
            p.setSprinting(true);
            tick(1);
            eq(0, missing(t), "damage without fire");
            yes(push(t) > 0.2, "not pushed: " + push(t));
        });
        c("goety:cryologer", () -> {}).then(30, () -> {
            yes(t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || did("near"), "nothing in full health");
            eq(0, t.getTicksFrozen(), "frozen in full health");
        });
        c("goety:hoglin_servant", () -> {
            t.setDeltaMovement(0, 0, 0);
            swing();
            hit(1);
            n = t.getDeltaMovement().y;
            Probe.reset(p);
            p.setHealth(5);
            t.setDeltaMovement(0, 0, 0);
            swing();
            hit(1);
            yes(t.getDeltaMovement().y > n * 0.4 && t.getDeltaMovement().y < n * 0.8, "badly hurt " + t.getDeltaMovement().y + ", else " + n);
        });
        c("mutantmonsters:mutant_creeper", () -> {
            go(2, 0, 0);
            land(7);
            n = missing(t);
            foe(EntityType.CAT, 1, 2).setTarget(null);
            Probe.reset(p);
            Probe.lookAgain(p);
            t.setHealth(t.getMaxHealth());
            t.invulnerableTime = 0;
            go(2, 0, 0);
            land(7);
            yes(missing(t) > n * 0.35 && missing(t) < n * 0.65, "beside a cat " + missing(t) + ", else " + n);
        });
        c("goety:poison_quill_vine", () -> {});
        c2("goety:poison_quill_vine", 80, 1, () -> {
            p.setPos(p.getX() + (wear++ % 2 == 0 ? 0.1 : -0.1), p.getY(), p.getZ());
            if (wear == 10) {
                Probe.reset(p);
                t.removeAllEffects();
                t.setHealth(t.getMaxHealth());
            }
        }, () -> between(3, 6, missing(t), "two weak quills in seven seconds while moving"));
    }

    private int wear;
}
