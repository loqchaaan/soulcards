package com.dragon.soulcards.test;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Cover;
import com.dragon.soulcards.game.Goal;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import com.dragon.soulcards.network.CardActionPacket;
import com.dragon.soulcards.network.LoadoutPacket;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

/** Dev-only tests on a dedicated server: gradlew runGameTestServer -Pgametest */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class SoulTests {
    /** New players can't be hurt for 60 ticks. */
    static final int VULNERABLE = 70;

    static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    static void near(GameTestHelper h, float want, float got, String what) {
        if (Math.abs(want - got) > 0.01F) h.fail(what + ": wanted " + want + ", got " + got);
    }

    /** A stone floor and a real server player standing on it with these cards equipped. */
    static ServerPlayer player(GameTestHelper h, Card... cards) {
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
            Souls.grant(p, cards[i], false);
            Souls.equip(p, i, cards[i]);
        }
        return p;
    }

    /** A mob that stays where it is. */
    static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T m = h.spawn(type, new Vec3(x, 2, z));
        m.setNoAi(true);
        m.setSilent(true);
        return m;
    }

    static List<ItemEntity> cards(GameTestHelper h, ServerPlayer p, Card c) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8),
                e -> SoulCardItem.of(e.getItem()) == c);
    }

    /** Only in this test's own box: the others go on next door. */
    static <T extends net.minecraft.world.entity.Entity> void clear(GameTestHelper h, Class<T> what) {
        h.getLevel().getEntitiesOfClass(what, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(9, 9, 9))), e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    static void done(GameTestHelper h, ServerPlayer... players) {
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
        check(h, e.copies(Card.BAT) == 2 && e.spare(Card.BAT) == 1 && e.level(Card.BAT) == 1 && e.slots[2] == Card.BAT && e.slots[1] == Card.WOLF, "cards lost");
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
        // (other mods hand out books on the first join)
        check(h, !p.getInventory().hasAnyMatching(s -> s.getItem() instanceof SoulCardItem), "card went into the inventory");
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
            check(h, d.cooldown("creeper", now) == Balance.CREEPER_COOLDOWN[0], "no cooldown");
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
            Souls.grant(p, Card.CHICKEN, false);
            Souls.equip(p, 1, Card.CHICKEN);
            throwEgg(h, p);
        });
        h.runAfterDelay(40, () -> {
            check(h, z.getHealth() < z.getMaxHealth() - 2, "egg did " + (z.getMaxHealth() - z.getHealth()));
            check(h, SoulStore.get(p).combos.contains(Combo.BOMB_EGG), "combo not recorded");
            z.discard();
            clear(h, Chicken.class);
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
            Souls.grant(p, Card.CHICKEN, false);
            Souls.equip(p, 0, Card.CHICKEN);
            p.causeFallDamage(10, 1, sources.fall());
            near(h, 20, p.getHealth(), "a fall with the chicken");

            Souls.grant(p, Card.ZOMBIE, false);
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
            Souls.grant(p, Card.SPIDER, false);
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

    // ---- 0.2.0

    /** Brings an owned card to level 3 and picks upgrade A or B. */
    static void max(ServerPlayer p, Card c, boolean b) {
        SoulData d = SoulStore.get(p);
        d.shards += 10;
        while (d.level(c) < 3 && d.upgrade(c, true)) ;
        d.choose(c, b);
    }

    static void fresh(LivingEntity e, float health) {
        e.setHealth(health);
        e.invulnerableTime = 0;
    }

    @GameTest(template = "empty")
    public static void upgradesAndShards(GameTestHelper h) {
        // a save of 0.1.0 only knows how many copies there are
        CompoundTag old = new CompoundTag(), copies = new CompoundTag();
        copies.putInt("creeper", 4);
        old.put("copies", copies);
        SoulData d = new SoulData();
        d.load(old);
        check(h, d.level(Card.CREEPER) == 1 && d.spare(Card.CREEPER) == 3, "old save misread");
        check(h, !d.choose(Card.CREEPER, true), "chose an upgrade at level 1");
        check(h, !d.upgrade(Card.CREEPER, true), "upgraded without shards");
        check(h, d.upgrade(Card.CREEPER, false) && d.level(Card.CREEPER) == 2 && d.spare(Card.CREEPER) == 2, "merging failed");
        check(h, d.dismantle(Card.CREEPER) && d.shards == 1 && d.spare(Card.CREEPER) == 1, "dismantling failed");
        d.shards = 5;
        check(h, d.upgrade(Card.CREEPER, true) && d.shards == 0 && d.level(Card.CREEPER) == 3, "shards failed");
        check(h, !d.upgrade(Card.CREEPER, false) && d.spare(Card.CREEPER) == 1, "went above level 3");
        check(h, d.dismantle(Card.CREEPER) && !d.dismantle(Card.CREEPER) && d.owns(Card.CREEPER), "the last card was taken apart");
        check(h, !d.upgrade(Card.BAT, true) && !d.dismantle(Card.BAT), "worked on a card nobody owns");
        d.choose(Card.CREEPER, true);
        d.makeRainbow(Card.CREEPER);
        d.equip(0, Card.CREEPER);
        SoulData e = new SoulData();
        e.load(d.save());
        check(h, e.level(Card.CREEPER) == 3 && e.isRainbow(Card.CREEPER) && e.hasB(Card.CREEPER) && !e.hasA(Card.CREEPER), "upgrades lost");
        h.succeed();
    }

    /** Without the other mods only the vanilla cards show, with them (-Pwithmods) all of them. */
    @GameTest(template = "empty")
    public static void cardsOfOtherMods(GameTestHelper h) {
        boolean mods = ModList.get().isLoaded("alexsmobs");
        int want = mods ? Card.values().length : 76;
        check(h, Card.available().size() == want, Card.available().size() + " cards, wanted " + want);
        if (!mods) {
            h.succeed();
            return;
        }
        ServerPlayer p = player(h);
        SoulData d = SoulStore.get(p);
        d.enemyStarter = true;
        StringBuilder missing = new StringBuilder();
        for (Card c : Card.available()) {
            check(h, c.mob().create(h.getLevel()) instanceof LivingEntity, c.id + " is not a living entity");
            if (c.source != Card.Source.KILL && c.source != Card.Source.BOSS) continue;
            d.kills.put(c, 19);
            Mob m = (Mob) h.spawn((EntityType<?>) c.mob(), new Vec3(4.5, 2, 4.5));
            m.setNoAi(true);
            // some take only so much at once, or get up again
            for (int i = 0; i < 400 && !m.isDeadOrDying(); i++) {
                m.invulnerableTime = 0;
                m.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            }
            if (!m.isDeadOrDying()) {
                // the last bosses only die by their own rules
                m.setHealth(0);
                m.die(h.getLevel().damageSources().playerAttack(p));
            }
            if (h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(80), e -> SoulCardItem.of(e.getItem()) == c).isEmpty() && !CardTests.SLOW_DEATHS.contains(c.id)) missing.append(c.id).append(m.isDeadOrDying() ? "" : " (alive with " + m.getHealth() + ")").append(", ");
            cards(h, p, c).forEach(ItemEntity::discard);
            m.discard();
        }
        check(h, missing.isEmpty(), "no card from " + missing);
        // fishing: the first catch ever gives the minnow, a tuna its own card
        Item tuna = ForgeRegistries.ITEMS.getValue(Card.TUNA.mobId);
        p.getInventory().setItem(0, new ItemStack(Items.FISHING_ROD));
        FishingHook hook = new FishingHook(p, h.getLevel(), 0, 0);
        MinecraftForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(tuna)), 1, hook));
        check(h, d.owns(Card.MINNOW) && d.owns(Card.TUNA), "no card for the catch");
        hook.discard();
        // shy birds: watched from 12 blocks (straight up, so that both are in a loaded chunk)
        d.animalStarter = true;
        Mob bird = (Mob) Card.BLUEJAY.mob().create(h.getLevel());
        bird.setNoAi(true);
        bird.setPos(p.position().add(0.5, 13, 0));
        h.getLevel().addFreshEntity(bird);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, bird.getBoundingBox().getCenter());
        p.setShiftKeyDown(true);
        for (int i = 0; i < Balance.WATCH_TIME + 1; i++) Skills.tick(p);
        check(h, d.owns(Card.BLUEJAY), "couldn't watch the bird");
        bird.discard();
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void meleeCards(GameTestHelper h) {
        ServerPlayer p = player(h, Card.RHINO, Card.CRYPT_SLIME, Card.ICY_SPIDER);
        var sources = h.getLevel().damageSources();
        Cow cow = mob(h, EntityType.COW, 4.5, 3.5);
        Skills.use(p, Card.RHINO);
        cow.hurt(sources.playerAttack(p), 1);
        check(h, !cow.hasEffect(MobEffects.WEAKNESS), "horn without a potion");
        near(h, 9, cow.getHealth(), "first hit");
        check(h, cow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "icy spider doesn't slow");
        fresh(cow, 10);
        cow.hurt(sources.playerAttack(p), 5);
        near(h, 4, cow.getHealth(), "hit on a slimed cow");
        fresh(cow, 10);
        cow.hurt(sources.generic(), 5);
        near(h, 4, cow.getHealth(), "others on a slimed cow");

        ItemStack potion = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WEAKNESS);
        p.getInventory().setItem(5, potion);
        Skills.use(p, Card.RHINO);
        check(h, p.getInventory().countItem(Items.POTION) == 0 && p.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "potion not used");
        for (int i = 0; i < 4; i++) {
            cow.removeAllEffects();
            fresh(cow, 10);
            cow.hurt(sources.playerAttack(p), 1);
            Skills.tick(p);
            check(h, cow.hasEffect(MobEffects.WEAKNESS) == i < 3, "horn on hit " + (i + 1));
        }
        cow.discard();
        done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void defenceCards(GameTestHelper h) {
        ServerPlayer p = player(h, Card.LOBSTER, Card.TERRAPIN, Card.BLUEJAY);
        Zombie z = mob(h, EntityType.ZOMBIE, 2.7, 3.5);
        h.runAfterDelay(VULNERABLE, () -> {
            var sources = h.getLevel().damageSources();
            max(p, Card.LOBSTER, false);
            Skills.tick(p);
            near(h, 19, p.getMaxHealth(), "bluejay health");
            int back = 0;
            for (int i = 0; i < 60; i++) {
                fresh(p, 19);
                fresh(z, 20);
                p.hurt(sources.mobAttack(z), 1);
                if (z.getHealth() < 20) back++;
            }
            check(h, back > 10 && back < 50, "lobster hit back " + back + " of 60 times");
            z.setTarget(p);
            check(h, p.hasEffect(MobEffects.MOVEMENT_SPEED), "bluejay didn't notice");

            // terrapin: nothing without a block, a slide after one
            fresh(z, 20);
            p.setSprinting(true);
            Skills.tick(p);
            near(h, 20, z.getHealth(), "slid without a block");
            p.setSprinting(false);
            Skills.tick(p);
            MinecraftForge.EVENT_BUS.post(new ShieldBlockEvent(p, sources.mobAttack(z), 5));
            Skills.tick(p);
            p.setSprinting(true);
            Skills.tick(p);
            check(h, p.getDeltaMovement().x > 0.7 && p.hurtMarked, "no slide");
            check(h, z.getHealth() < 17, "slide did " + (20 - z.getHealth()));
            fresh(z, 20);
            p.attack(z);
            near(h, 20, z.getHealth(), "attacked while sliding");
            for (int i = 0; i < Balance.SLIDE; i++) Skills.tick(p);
            near(h, 20, z.getHealth(), "hit twice in one slide");
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty")
    public static void platypusFindsOre(GameTestHelper h) {
        ServerPlayer p = player(h, Card.PLATYPUS);
        SoulData d = SoulStore.get(p);
        long now = h.getLevel().getGameTime();
        Skills.use(p, Card.PLATYPUS);
        check(h, d.cooldown("platypus", now) == 0, "worked without redstone");
        p.getInventory().setItem(3, new ItemStack(Items.REDSTONE, 2));
        check(h, Skills.oreAhead(p, 6, 1) == null, "ore in an empty room");
        h.setBlock(6, 3, 4, Blocks.IRON_ORE);
        check(h, Skills.oreAhead(p, 6, 1) != null && Skills.oreAhead(p, 6, 1).is(Blocks.IRON_ORE), "missed the ore");
        check(h, Skills.oreAhead(p, 3, 1) == null, "range ignored");
        Skills.use(p, Card.PLATYPUS);
        check(h, p.getInventory().countItem(Items.REDSTONE) == 1 && d.cooldown("platypus", now) > 0, "redstone or cooldown");
        done(h, p);
    }

    /** With both cards and a line in the water the platypus key calls a fish. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void electricFloat(GameTestHelper h) {
        ServerPlayer p = player(h, Card.PLATYPUS, Card.MINNOW);
        for (int x = 3; x < 8; x++) for (int z = 1; z < 6; z++) for (int y = 0; y < 2; y++) h.setBlock(x, y, z, y == 0 ? Blocks.STONE : Blocks.WATER);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        p.getInventory().setItem(3, new ItemStack(Items.REDSTONE, 2));
        FishingHook hook = new FishingHook(p, h.getLevel(), 0, 0);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1.8, 3.5));
        hook.setPos(at);
        hook.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(hook);
        h.runAfterDelay(20, () -> {
            check(h, p.fishing == hook, "the test hook is gone");
            check(h, hook.timeUntilLured > 30, "waiting time " + hook.timeUntilLured);
            Skills.use(p, Card.PLATYPUS);
            check(h, hook.timeUntilLured == 20 && p.getInventory().countItem(Items.REDSTONE) == 1, "no fish called");
            check(h, SoulStore.get(p).combos.contains(Combo.ELECTRIC_FLOAT), "combo not recorded");
        });
        boolean[] bitten = {false};
        h.onEachTick(() -> bitten[0] |= hook.nibble > 0);
        // 20 ticks to come, up to 80 to swim over; where no sky is seen (as here) everything takes about twice as long
        h.runAfterDelay(20 + 2 * (20 + 80) + 60, () -> {
            check(h, bitten[0], "the fish never bit");
            hook.discard();
            done(h, p);
        });
    }

    @GameTest(template = "empty")
    public static void lyrebirdPlaysBack(GameTestHelper h) {
        ServerPlayer p = player(h, Card.LYREBIRD);
        ItemStack potion = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.STRONG_SWIFTNESS);
        ForgeEventFactory.onItemUseFinish(p, potion, 0, ItemStack.EMPTY);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 5, 1));
        for (int i = 0; i < 8; i++) p.doTick();
        MobEffectInstance again = p.getEffect(MobEffects.MOVEMENT_SPEED);
        check(h, again != null && again.getAmplifier() == 1 && again.getDuration() > 40, "no encore: " + again);
        for (int i = 0; i < Balance.ECHO[0] + 5; i++) p.doTick();
        check(h, !p.hasEffect(MobEffects.MOVEMENT_SPEED), "a second encore");
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void bodyCards(GameTestHelper h) {
        ServerPlayer p = player(h, Card.HIPPOCAMPUS, Card.MINNOW, Card.KIWI);
        Skills.tick(p);
        near(h, 19, p.getMaxHealth(), "minnow health");
        near(h, 0.093F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "hippocampus on land");
        near(h, 1.3F, (float) p.getAttributeValue(ForgeMod.SWIM_SPEED.get()), "hippocampus swimming");
        max(p, Card.KIWI, false);
        BlockPos dirt = h.absolutePos(new BlockPos(3, 2, 3));
        for (int i = 0; i < 150; i++) {
            h.getLevel().setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
            p.gameMode.destroyBlock(dirt);
        }
        long finds = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8), e -> !e.getItem().is(Items.DIRT)).size();
        check(h, finds > 3 && finds < 60, "kiwi found " + finds + " things");
        clear(h, ItemEntity.class);
        Souls.equip(p, 0, null);
        Souls.equip(p, 1, null);
        Skills.tick(p);
        near(h, 20, p.getMaxHealth(), "health without the cards");
        near(h, 0.1F, (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED), "speed without the cards");
        done(h, p);
    }

    /** Level 3 of the first cards: quick fuse, firm grip, quick warp. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void thirdLevel(GameTestHelper h) {
        ServerPlayer p = player(h, Card.CREEPER, Card.ENDERMAN);
        max(p, Card.CREEPER, true);
        max(p, Card.ENDERMAN, false);
        SoulData d = SoulStore.get(p);
        long now = h.getLevel().getGameTime();
        Zombie z = mob(h, EntityType.ZOMBIE, 3.5, 3.5);
        Skills.use(p, Card.CREEPER);
        for (int i = 0; i < Balance.CREEPER_FUSE_QUICK; i++) Skills.tick(p);
        check(h, z.getHealth() < 15 && d.cooldown("creeper", now) == 320, "short fuse");
        z.discard();
        for (int y = 2; y < 6; y++) for (int x = 0; x < 7; x++) h.setBlock(6, y, x, Blocks.STONE);
        Skills.use(p, Card.ENDERMAN);
        check(h, d.cooldown("enderman", now) == Balance.WARP_COOLDOWN_QUICK, "quick step");
        Souls.grant(p, Card.CREEPER, true);
        check(h, d.isRainbow(Card.CREEPER) && d.spare(Card.CREEPER) == 1, "rainbow copy");
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void marksOnCards(GameTestHelper h) {
        ServerPlayer p = player(h);
        SoulData d = SoulStore.get(p);
        long before = System.currentTimeMillis();
        Souls.grant(p, Card.WOLF, false);
        long gained = d.since(Card.WOLF);
        check(h, d.isNew(Card.WOLF) && gained >= before && gained <= System.currentTimeMillis(), "a new card is new and has a date");
        Souls.act(p, Card.WOLF, com.dragon.soulcards.network.CardActionPacket.Action.SEEN);
        check(h, !d.isNew(Card.WOLF), "looked at");
        Souls.grant(p, Card.WOLF, false);
        check(h, !d.isNew(Card.WOLF) && d.since(Card.WOLF) == gained && d.copies(Card.WOLF) == 2, "a second one isn't new");
        // stars work on missing cards too, and twice is no harm
        for (int i = 0; i < 2; i++) Souls.act(p, Card.BAT, com.dragon.soulcards.network.CardActionPacket.Action.FAVOURITE);
        Souls.act(p, Card.WOLF, com.dragon.soulcards.network.CardActionPacket.Action.FAVOURITE);
        Souls.act(p, Card.WOLF, com.dragon.soulcards.network.CardActionPacket.Action.NO_FAVOURITE);
        Souls.grant(p, Card.CREEPER, false);
        SoulData copy = new SoulData();
        copy.load(d.save());
        check(h, copy.isFavourite(Card.BAT) && !copy.isFavourite(Card.WOLF) && !copy.owns(Card.BAT), "stars are saved");
        check(h, copy.isNew(Card.CREEPER) && !copy.isNew(Card.WOLF) && copy.since(Card.WOLF) == gained, "new and dates are saved");
        // a world from before 0.7.0
        CompoundTag old = d.save();
        for (String k : List.of("favourites", "unseen", "since")) old.remove(k);
        copy.load(old);
        check(h, copy.owns(Card.WOLF) && !copy.isNew(Card.CREEPER) && copy.since(Card.WOLF) == 0 && !copy.isFavourite(Card.BAT), "old worlds: nothing is new, no dates");
        done(h, p);
        h.succeed();
    }

    /** Saved sets: kept, named, put on at once, saved with the player; only from what is owned. */
    @GameTest(template = "empty")
    public static void loadouts(GameTestHelper h) {
        ServerPlayer p = player(h, Card.BAT, Card.WOLF, Card.MOSQUITO);
        SoulData d = SoulStore.get(p);
        Souls.loadout(p, 0, LoadoutPacket.Action.SAVE, "");
        check(h, d.loadouts[0] != null && d.wears(0) && d.nextLoadout() == -1, "not kept");
        Souls.loadout(p, 0, LoadoutPacket.Action.RENAME, " \u00a7cボス用 ");
        check(h, d.loadouts[0].name().equals("cボス用"), "name: " + d.loadouts[0].name());
        Souls.loadout(p, 0, LoadoutPacket.Action.RENAME, "あいうえおかきくけこさしすせそ");
        check(h, d.loadouts[0].name().length() == SoulData.NAME_LENGTH, "too long a name");
        Souls.loadout(p, 0, LoadoutPacket.Action.RENAME, "探検用");
        d.blood = 2;
        Souls.equip(p, 0, null);
        Souls.equip(p, 1, null);
        Souls.equip(p, 2, null);
        Souls.loadout(p, 1, LoadoutPacket.Action.SAVE, "");
        check(h, d.loadouts[1] == null, "kept a set of nothing");
        Souls.grant(p, Card.SPIDER, false);
        Souls.equip(p, 1, Card.SPIDER);
        Souls.loadout(p, 4, LoadoutPacket.Action.SAVE, "");
        check(h, !d.wears(0) && d.wears(4) && d.nextLoadout() == 0, "next after the fifth is the first");
        Souls.loadout(p, 0, LoadoutPacket.Action.WEAR, "");
        check(h, d.slots[0] == Card.BAT && d.slots[1] == Card.WOLF && d.slots[2] == Card.MOSQUITO, "not put on");
        check(h, d.nextLoadout() == 4, "next after the first is the fifth");
        // the same three in other slots are still this set
        Souls.equip(p, 0, Card.WOLF);
        Souls.equip(p, 1, Card.BAT);
        check(h, d.wears(0), "the order of the slots matters");
        d.blood = 2;
        Souls.loadout(p, 0, LoadoutPacket.Action.WEAR, "");
        check(h, d.blood == 2, "putting on what is worn already empties the cards");
        Souls.loadout(p, 4, LoadoutPacket.Action.WEAR, "");
        check(h, d.slots[0] == null && d.slots[1] == Card.SPIDER && d.slots[2] == null && d.blood == 0, "a set of one card, or the blood is still there");
        SoulData e = new SoulData();
        e.load(d.save());
        check(h, e.loadouts[0].equals(d.loadouts[0]) && e.loadouts[0].name().equals("探検用") && e.loadouts[1] == null && e.wears(4), "lost when saved");
        // nobody may use it to get at cards they don't have
        SoulData none = new SoulData();
        none.loadouts[0] = new SoulData.Loadout("", java.util.Arrays.asList(Card.BAT, null, null));
        none.wear(0);
        check(h, none.slots[0] == null, "a card nobody owns");
        for (LoadoutPacket.Action a : LoadoutPacket.Action.values()) for (int i : new int[]{-1, SoulData.LOADOUTS, 99}) Souls.loadout(p, i, a, "x");
        Souls.loadout(p, 4, LoadoutPacket.Action.CLEAR, "");
        check(h, d.loadouts[4] == null && d.slots[1] == Card.SPIDER, "forgetting a set");
        done(h, p);
    }

    private static int held(ServerPlayer p, Card c) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (SoulCardItem.of(p.getInventory().getItem(i)) == c) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    /** Spare cards as items: never the last one, none lost and none made, and whoever takes them gets them. */
    @GameTest(template = "empty")
    public static void givingCards(GameTestHelper h) {
        ServerPlayer p = player(h, Card.BAT), friend = player(h);
        SoulData d = SoulStore.get(p), f = SoulStore.get(friend);
        // other mods hand out books
        p.getInventory().clearContent();
        Souls.act(p, Card.BAT, CardActionPacket.Action.TAKE);
        Souls.act(p, Card.WOLF, CardActionPacket.Action.TAKE_ALL);
        check(h, held(p, Card.BAT) == 0 && d.copies(Card.BAT) == 1, "the only one was taken out");
        for (int i = 0; i < 20; i++) d.add(Card.BAT);
        d.makeRainbow(Card.BAT);
        Souls.act(p, Card.BAT, CardActionPacket.Action.TAKE);
        check(h, held(p, Card.BAT) == 1 && d.spare(Card.BAT) == 19, "one: " + held(p, Card.BAT) + ", left " + d.spare(Card.BAT));
        Souls.act(p, Card.BAT, CardActionPacket.Action.TAKE_ALL);
        check(h, held(p, Card.BAT) == 17 && d.spare(Card.BAT) == 3, "a stack: " + held(p, Card.BAT) + ", left " + d.spare(Card.BAT));
        // full: nothing happens, in creative mode too
        for (int i = 0; i < 36; i++) if (SoulCardItem.of(p.getInventory().getItem(i)) == null) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).getCount() < 16) p.getInventory().getItem(i).setCount(16);
        int before = held(p, Card.BAT);
        for (GameType mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
            p.setGameMode(mode);
            Souls.act(p, Card.BAT, CardActionPacket.Action.TAKE);
            check(h, held(p, Card.BAT) == before && d.spare(Card.BAT) == 3, "taken out into a full inventory, " + mode);
        }
        p.setGameMode(GameType.SURVIVAL);
        // thrown to a friend
        ItemStack stack = SoulCards.stack(Card.BAT);
        for (int i = 0; i < 36; i++) if (SoulCardItem.of(p.getInventory().getItem(i)) == Card.BAT) stack = p.getInventory().getItem(i);
        ItemEntity thrown = p.drop(stack.split(4), false, true);
        thrown.setNoPickUpDelay();
        thrown.playerTouch(friend);
        check(h, !thrown.isAlive() && f.copies(Card.BAT) == 4 && !f.isRainbow(Card.BAT) && d.given == 4, "the friend has " + f.copies(Card.BAT) + ", given " + d.given);
        // back into the own collection: not a gift
        ItemEntity own = p.drop(stack.split(2), false, true);
        own.setNoPickUpDelay();
        own.playerTouch(p);
        check(h, d.spare(Card.BAT) == 5 && d.given == 4, "own cards back: " + d.spare(Card.BAT));
        // handed over by a chest and used
        friend.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack.split(1));
        friend.getMainHandItem().use(h.getLevel(), friend, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(h, f.copies(Card.BAT) == 5 && friend.getMainHandItem().isEmpty() && d.given == 5, "used: " + f.copies(Card.BAT));
        SoulData e = new SoulData();
        e.load(d.save());
        check(h, e.given == 5, "the number of gifts is lost");
        done(h, p, friend);
    }

    /** Goals are reached once and for all; only what they gave can be shown. */
    @GameTest(template = "empty")
    public static void goalsTitlesAndCovers(GameTestHelper h) {
        ServerPlayer p = player(h, Card.BAT, Card.WOLF);
        SoulData d = SoulStore.get(p);
        check(h, d.goals.isEmpty(), "a goal with two cards: " + d.goals);
        Souls.show(p, false, Goal.CARDS_3.ordinal());
        Souls.show(p, true, Cover.GOLD.ordinal());
        check(h, d.title == null && d.cover == Cover.PLAIN, "shows what it hasn't got");
        Souls.grant(p, Card.CREEPER, false);
        check(h, d.goals.equals(java.util.EnumSet.of(Goal.CARDS_3)), "three cards: " + d.goals);
        Souls.show(p, false, Goal.CARDS_3.ordinal());
        check(h, d.title == Goal.CARDS_3, "no title");
        check(h, p.getTabListDisplayName() != null && p.getTabListDisplayName().getString().contains("soul-test") && p.getTabListDisplayName().getString().length() > "soul-test".length(), "the list of players: " + p.getTabListDisplayName());
        // everything there is: every goal can be reached, exactly with what it says
        SoulData all = new SoulData();
        for (Goal g : Goal.values()) check(h, g.progress(all) == 0 && g.need > 0, g + " starts at " + g.progress(all));
        for (Card c : Card.values()) {
            all.add(c);
            all.makeRainbow(c);
            all.shards += 10;
            all.upgrade(c, true);
            all.upgrade(c, true);
        }
        java.util.Collections.addAll(all.combos, Combo.values());
        all.given = 10;
        for (Goal g : Goal.values()) check(h, g.progress(all) == g.need, g + " can't be reached: " + g.progress(all) + " of " + g.need);
        check(h, Goal.values().length == 28, "goals: " + Goal.values().length);
        for (Cover c : Cover.values()) check(h, c == Cover.PLAIN || Goal.byCover(c) != null, "nobody gets the cover " + c);
        // a collection from before: all at once, and it is kept
        SoulStore.get(p).load(all.save());
        Souls.sync(p);
        check(h, d.goals.size() == 28, "old collection: " + d.goals.size());
        Souls.show(p, true, Cover.RAINBOW.ordinal());
        Souls.show(p, false, Goal.GIFTS.ordinal());
        Souls.show(p, true, 99);
        Souls.show(p, true, -1);
        SoulData e = new SoulData();
        e.load(d.save());
        check(h, e.goals.size() == 28 && e.title == Goal.GIFTS && e.cover == Cover.RAINBOW, "lost when saved");
        Souls.show(p, false, -1);
        check(h, d.title == null && (p.getTabListDisplayName() == null || p.getTabListDisplayName().getString().equals("soul-test")), "the title can't be taken off: " + p.getTabListDisplayName());
        done(h, p);
    }

    /** Combos, resonances, goals and covers have their texts in both languages; every new combo has a hint on one of its two cards. */
    @GameTest(template = "empty")
    public static void textsOfCombosAndGoals(GameTestHelper h) throws java.io.IOException {
        for (String lang : new String[]{"ja_jp", "en_us"}) {
            com.google.gson.JsonObject o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(SoulCards.class.getResourceAsStream("/assets/soulcards/lang/" + lang + ".json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            List<String> keys = new java.util.ArrayList<>();
            for (Combo c : Combo.values()) {
                keys.addAll(List.of("combo.soulcards." + c.id, "combo.soulcards." + c.id + ".text"));
                if (c.ordinal() >= 4) keys.add("combo.soulcards." + c.id + ".hint");
                check(h, c.ordinal() < 4 || c.hint == c.a || c.hint == c.b, "the hint for " + c + " is on " + c.hint);
            }
            for (com.dragon.soulcards.game.Resonance r : com.dragon.soulcards.game.Resonance.values()) keys.addAll(List.of("resonance.soulcards." + r.id, "resonance.soulcards." + r.id + ".text"));
            for (Goal g : Goal.values()) keys.addAll(List.of("goal.soulcards." + g.id, "goal.soulcards." + g.id + ".title"));
            for (Cover c : Cover.values()) keys.add("cover.soulcards." + c.name().toLowerCase(java.util.Locale.ROOT));
            for (String k : keys) check(h, o.has(k), lang + " has no " + k);
        }
        // what is gone at level 3 says so, and only that
        com.google.gson.JsonObject ja = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(SoulCards.class.getResourceAsStream("/assets/soulcards/lang/ja_jp.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        int fading = 0;
        for (Card c : Card.values()) {
            String text = ja.get(c.key() + ".weakness").getAsString();
            if (c.rules.isEmpty()) continue;
            check(h, com.dragon.soulcards.game.Probe.fading(c) > 0 == text.contains("Lv.3でなくなる"), c.id + ": " + text);
            if (com.dragon.soulcards.game.Probe.fading(c) > 0) fading++;
        }
        check(h, fading > 120, "only " + fading + " weaknesses fade");
        // no two combos with the same pair, no card with two hints
        java.util.Set<java.util.Set<Card>> pairs = new java.util.HashSet<>();
        java.util.Set<Card> hints = new java.util.HashSet<>();
        for (Combo c : Combo.values()) check(h, c.a != c.b && pairs.add(java.util.Set.of(c.a, c.b)) && (c.hint == null || hints.add(c.hint)), "twice: " + c);
        h.succeed();
    }
}
