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
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Dev-only tests on a dedicated server: gradlew runGameTestServer -Pgametest */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class SoulTests {
    /** New players can't be hurt for 60 ticks. */
    private static final int VULNERABLE = 70;

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static void near(GameTestHelper h, float want, float got, String what) {
        if (Math.abs(want - got) > 0.01F) h.fail(what + ": wanted " + want + ", got " + got);
    }

    /** A stone floor and a real server player standing on it with these cards equipped. */
    private static ServerPlayer player(GameTestHelper h, Card... cards) {
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(x, 1, z, Blocks.STONE);
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), new GameProfile(UUID.randomUUID(), "soul-test"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 3.5));
        p.moveTo(at.x, at.y, at.z, -90, 0);
        for (int i = 0; i < cards.length; i++) {
            Souls.grant(p, cards[i]);
            Souls.equip(p, i, cards[i]);
        }
        return p;
    }

    /** A mob that stays where it is. */
    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T m = h.spawn(type, new Vec3(x, 2, z));
        m.setNoAi(true);
        m.setSilent(true);
        return m;
    }

    private static List<ItemEntity> cards(GameTestHelper h, ServerPlayer p, Card c) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8),
                e -> e.getItem().getItem() instanceof SoulCardItem i && i.card == c);
    }

    private static void done(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dataSurvivesSaving(GameTestHelper h) {
        SoulData d = new SoulData();
        check(h, !d.equip(0, Card.BAT), "equipped a card nobody owns");
        d.add(Card.BAT);
        d.add(Card.BAT);
        d.add(Card.WOLF);
        d.equip(0, Card.BAT);
        d.equip(2, Card.BAT);
        d.equip(1, Card.WOLF);
        check(h, d.slots[0] == null && d.slots[2] == Card.BAT, "one card sat in two slots");
        d.combos.add(Combo.BOMB_EGG);
        d.kills.put(Card.ZOMBIE, 7);
        d.startCooldown("x", 100, 50);
        SoulData e = new SoulData();
        e.load(d.save());
        check(h, e.copies(Card.BAT) == 2 && e.slots[2] == Card.BAT && e.slots[1] == Card.WOLF, "cards lost");
        check(h, e.combos.contains(Combo.BOMB_EGG) && e.kills.get(Card.ZOMBIE) == 7 && e.cooldown("x", 120) == 30, "records lost");
        h.succeed();
    }

    /** First enemy ever gives a creeper card, the 20th zombie always gives a zombie card, only for the one who fought. */
    @GameTest(template = "empty")
    public static void killsGiveCards(GameTestHelper h) {
        ServerPlayer p = player(h), other = player(h);
        SoulData d = SoulStore.get(p);
        d.kills.put(Card.ZOMBIE, 19);
        Zombie z = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        z.hurt(h.getLevel().damageSources().playerAttack(p), 100);
        check(h, z.isDeadOrDying(), "zombie lives");
        check(h, cards(h, p, Card.CREEPER).size() == 1, "no starter card");
        List<ItemEntity> drop = cards(h, p, Card.ZOMBIE);
        check(h, drop.size() == 1, "20th kill gave " + drop.size() + " cards");
        for (ItemEntity i : drop) i.setNoPickUpDelay();
        drop.get(0).playerTouch(other);
        check(h, !SoulStore.get(other).owns(Card.ZOMBIE) && drop.get(0).isAlive(), "someone else took the card");
        drop.get(0).playerTouch(p);
        check(h, d.owns(Card.ZOMBIE) && !drop.get(0).isAlive(), "card not collected");
        check(h, p.getInventory().isEmpty(), "card went into the inventory");
        Zombie z2 = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        z2.hurt(h.getLevel().damageSources().lava(), 100);
        check(h, SoulStore.get(p).kills.getOrDefault(Card.ZOMBIE, 0) == 0 && cards(h, p, Card.CREEPER).size() == 1, "a kill by lava counted");
        cards(h, p, Card.CREEPER).forEach(ItemEntity::discard);
        done(h, p, other);
    }

    /** Tamed wolf kills count only if the player helped; damage over time after a hit counts. */
    @GameTest(template = "empty")
    public static void petKillsNeedThePlayer(GameTestHelper h) {
        ServerPlayer p = player(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = true;
        Wolf w = mob(h, EntityType.WOLF, 5.5, 5.5);
        w.tame(p);
        check(h, d.owns(Card.CHICKEN) == d.owns(Card.WOLF), "taming by code should not matter");
        Zombie z = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        z.hurt(h.getLevel().damageSources().mobAttack(w), 100);
        check(h, z.isDeadOrDying() && d.kills.getOrDefault(Card.ZOMBIE, 0) == 0, "a pet alone earned a card");
        Zombie z2 = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        z2.hurt(h.getLevel().damageSources().playerAttack(p), 1);
        z2.invulnerableTime = 0;
        z2.hurt(h.getLevel().damageSources().onFire(), 100);
        check(h, z2.isDeadOrDying() && (d.kills.getOrDefault(Card.ZOMBIE, 0) == 1 || !cards(h, p, Card.ZOMBIE).isEmpty()), "a burning kill didn't count");
        cards(h, p, Card.ZOMBIE).forEach(ItemEntity::discard);
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void watchingAnimals(GameTestHelper h) {
        ServerPlayer p = player(h);
        Wolf w = mob(h, EntityType.WOLF, 4.5, 3.5);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, w.getBoundingBox().getCenter());
        for (int i = 0; i < 100; i++) Skills.tick(p);
        check(h, !SoulStore.get(p).owns(Card.WOLF), "worked without sneaking");
        p.setShiftKeyDown(true);
        for (int i = 0; i < Balance.WATCH_TIME - 1; i++) Skills.tick(p);
        check(h, !SoulStore.get(p).owns(Card.WOLF), "too early");
        for (int i = 0; i < 2; i++) Skills.tick(p);
        check(h, SoulStore.get(p).owns(Card.WOLF) && SoulStore.get(p).owns(Card.CHICKEN), "no wolf or starter card");
        for (int i = 0; i < 100; i++) Skills.tick(p);
        check(h, SoulStore.get(p).copies(Card.WOLF) == 1, "watching gave a second card");
        w.discard();
        done(h, p);
    }

    /** The blast hurts enemies, not the player, animals, pets or blocks; a hit during the fuse stops it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void creeperBlast(GameTestHelper h) {
        ServerPlayer p = player(h, Card.CREEPER);
        Zombie z = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        Cow cow = mob(h, EntityType.COW, 1.5, 5.5);
        h.runAfterDelay(VULNERABLE, () -> {
            SoulData d = SoulStore.get(p);
            long now = h.getLevel().getGameTime();
            Skills.use(p, Card.CREEPER);
            for (int i = 0; i < 10; i++) Skills.tick(p);
            p.hurt(h.getLevel().damageSources().generic(), 1);
            for (int i = 0; i < 40; i++) Skills.tick(p);
            check(h, z.getHealth() == z.getMaxHealth(), "went off although interrupted");
            check(h, d.cooldown("creeper", now) == Balance.CREEPER_CANCEL_COOLDOWN, "no short cooldown");
            Skills.use(p, Card.CREEPER);
            for (int i = 0; i < 40; i++) Skills.tick(p);
            check(h, z.getHealth() == z.getMaxHealth(), "ignored the cooldown");

            d.startCooldown("creeper", now, 0);
            p.setHealth(20);
            p.getFoodData().setFoodLevel(20);
            Skills.use(p, Card.CREEPER);
            for (int i = 0; i < Balance.CREEPER_FUSE; i++) Skills.tick(p);
            check(h, z.getHealth() < z.getMaxHealth() - 5, "zombie unharmed: " + z.getHealth());
            check(h, cow.getHealth() == cow.getMaxHealth(), "hurt a cow");
            near(h, 20, p.getHealth(), "hurt the player");
            check(h, p.getFoodData().getFoodLevel() == 17, "no food used");
            h.assertBlockPresent(Blocks.STONE, 1, 1, 3);
            check(h, d.cooldown("creeper", now) == Balance.CREEPER_COOLDOWN, "no cooldown");
            z.discard();
            cow.discard();
            done(h, p);
        });
    }

    /** A real thrown egg finds the combo; without both cards it is only an egg. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bombEgg(GameTestHelper h) {
        ServerPlayer p = player(h, Card.CREEPER);
        Zombie z = mob(h, EntityType.ZOMBIE, 4.5, 3.5);
        throwEgg(h, p);
        h.runAfterDelay(20, () -> {
            check(h, z.getHealth() == z.getMaxHealth() && SoulStore.get(p).combos.isEmpty(), "exploded without the chicken");
            Souls.grant(p, Card.CHICKEN);
            Souls.equip(p, 1, Card.CHICKEN);
            throwEgg(h, p);
        });
        h.runAfterDelay(40, () -> {
            check(h, z.getHealth() < z.getMaxHealth() - 2, "egg did " + (z.getMaxHealth() - z.getHealth()));
            check(h, SoulStore.get(p).combos.contains(Combo.BOMB_EGG), "combo not recorded");
            z.discard();
            h.getLevel().getEntitiesOfClass(Chicken.class, p.getBoundingBox().inflate(8)).forEach(Chicken::discard);
            done(h, p);
        });
    }

    private static void throwEgg(GameTestHelper h, ServerPlayer p) {
        ThrownEgg egg = new ThrownEgg(h.getLevel(), p);
        egg.shoot(1, 0, 0, 1.5F, 0);
        h.getLevel().addFreshEntity(egg);
    }

    @GameTest(template = "empty")
    public static void warp(GameTestHelper h) {
        ServerPlayer p = player(h, Card.ENDERMAN);
        for (int y = 2; y < 6; y++) for (int z = 0; z < 7; z++) h.setBlock(6, y, z, Blocks.STONE);
        double before = p.getX();
        Skills.use(p, Card.ENDERMAN);
        check(h, p.getX() > before + 3 && p.getX() < before + 4.5, "moved " + (p.getX() - before));
        check(h, h.getLevel().noCollision(p), "stuck in a block");
        double after = p.getX();
        p.setYRot(90);
        Skills.use(p, Card.ENDERMAN);
        check(h, p.getX() == after, "ignored the cooldown");
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void chickenZombieAndSpider(GameTestHelper h) {
        ServerPlayer p = player(h);
        h.runAfterDelay(VULNERABLE, () -> {
            var sources = h.getLevel().damageSources();
            p.causeFallDamage(10, 1, sources.fall());
            near(h, 13, p.getHealth(), "a normal fall");
            heal(p);
            Souls.grant(p, Card.CHICKEN);
            Souls.equip(p, 0, Card.CHICKEN);
            p.causeFallDamage(10, 1, sources.fall());
            near(h, 20, p.getHealth(), "a fall with the chicken");

            Souls.grant(p, Card.ZOMBIE);
            Souls.equip(p, 1, Card.ZOMBIE);
            p.hurt(sources.inFire(), 5);
            near(h, 14, p.getHealth(), "fire with the zombie");
            heal(p);
            p.setHealth(10);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.HUNGER, 200));
            ForgeEventFactory.onItemUseFinish(p, new ItemStack(Items.ROTTEN_FLESH), 0, ItemStack.EMPTY);
            near(h, 12, p.getHealth(), "eating rotten flesh");
            check(h, !p.hasEffect(MobEffects.HUNGER), "still hungry");
            for (int i = 0; i < 3; i++) ForgeEventFactory.onItemUseFinish(p, new ItemStack(Items.ROTTEN_FLESH), 0, ItemStack.EMPTY);
            near(h, 14, p.getHealth(), "the shared healing limit");

            // hanging on a wall: more damage; the wall is at x 3
            for (int y = 2; y < 6; y++) h.setBlock(3, y, 3, Blocks.STONE);
            Souls.grant(p, Card.SPIDER);
            Souls.equip(p, 2, Card.SPIDER);
            Vec3 wall = h.absoluteVec(new Vec3(2.68, 3.5, 3.5));
            p.setPos(wall);
            p.setOnGround(false);
            Skills.tick(p);
            Skills.tick(p);
            heal(p);
            p.hurt(sources.generic(), 5);
            near(h, 14, p.getHealth(), "damage on a wall");
            done(h, p);
        });
    }

    private static void heal(ServerPlayer p) {
        p.setHealth(20);
        p.invulnerableTime = 0;
        p.getFoodData().setFoodLevel(10);
    }

    @GameTest(template = "empty")
    public static void batAndWolf(GameTestHelper h) {
        ServerPlayer p = player(h, Card.BAT, Card.WOLF);
        // a roof: no daylight
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(x, 6, z, Blocks.STONE);
        var sources = h.getLevel().damageSources();
        LivingEntity cow = mob(h, EntityType.COW, 4.5, 3.5);
        p.setHealth(10);
        cow.hurt(sources.playerAttack(p), 5);
        near(h, 5, cow.getHealth(), "hit alone");
        near(h, 11, p.getHealth(), "bat healing");
        cow.setHealth(10);
        cow.invulnerableTime = 0;
        cow.hurt(sources.playerAttack(p), 5);
        near(h, 11, p.getHealth(), "bat healed twice at once");

        Wolf w = mob(h, EntityType.WOLF, 5.5, 5.5);
        w.tame(p);
        cow.setHealth(10);
        cow.invulnerableTime = 0;
        cow.hurt(sources.mobAttack(w), 1);
        cow.invulnerableTime = 0;
        cow.hurt(sources.playerAttack(p), 5);
        near(h, 3, cow.getHealth(), "hit together with the wolf");
        cow.discard();
        w.discard();
        done(h, p);
    }

    /** Death keeps cards, slots and cooldowns. */
    @GameTest(template = "empty")
    public static void deathKeepsCards(GameTestHelper h) {
        ServerPlayer p = player(h, Card.CREEPER, Card.ENDERMAN);
        long now = h.getLevel().getGameTime();
        SoulStore.get(p).startCooldown("creeper", now, 300);
        p.setHealth(0);
        ServerPlayer q = h.getLevel().getServer().getPlayerList().respawn(p, false);
        SoulData d = SoulStore.get(q);
        check(h, q != p && d.slots[0] == Card.CREEPER && d.slots[1] == Card.ENDERMAN, "cards lost on death");
        check(h, d.cooldown("creeper", now) == 300, "death reset the cooldown");
        done(h, q);
    }
}
