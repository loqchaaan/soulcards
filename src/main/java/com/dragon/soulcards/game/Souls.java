package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.network.CardActionPacket;
import com.dragon.soulcards.network.FanfarePacket;
import com.dragon.soulcards.network.LoadoutPacket;
import com.dragon.soulcards.network.Net;
import com.dragon.soulcards.network.SyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** Getting cards: kills, watching animals, equipping. Server side only. */
public final class Souls {
    private Souls() {}

    public static void sync(ServerPlayer p) {
        goals(p);
        var all = SoulStore.get(p).save();
        // what is in the bag only matters when it is open, and it may be a lot
        all.remove("bag");
        Net.send(p, new SyncPacket(true, all));
        syncState(p);
    }

    /** Whatever changes the collection comes through sync: the moment to look whether a goal is reached. */
    private static void goals(ServerPlayer p) {
        List<Goal> now = SoulStore.get(p).reach();
        // someone who has collected for long gets a lot at once
        if (now.size() <= 2) for (Goal g : now) Net.send(p, FanfarePacket.goal(g));
        else p.sendSystemMessage(Component.translatable("message.soulcards.goals", now.size()).withStyle(ChatFormatting.GOLD));
    }

    /** Goes by another title, or gives the codex another cover. */
    public static void show(ServerPlayer p, boolean cover, int i) {
        SoulData d = SoulStore.get(p);
        if (cover) {
            if (i < 0 || i >= Cover.values().length || !d.mayShow(Cover.values()[i])) return;
            d.cover = Cover.values()[i];
        } else {
            Goal g = i >= 0 && i < Goal.values().length ? Goal.values()[i] : null;
            if (g != null && !d.goals.contains(g)) return;
            d.title = g;
            p.refreshTabListName();
        }
        sync(p);
    }

    /** Waiting times and stored things: small, sent often. */
    static void syncState(ServerPlayer p) {
        Net.send(p, new SyncPacket(false, SoulStore.get(p).state(p.level().getGameTime())));
    }

    /** Short line above the hotbar. */
    public static void tell(ServerPlayer p, Component text) {
        p.displayClientMessage(text, true);
    }

    /** Adds a card to the collection. */
    public static void grant(ServerPlayer p, Card c, boolean rainbow) {
        SoulData d = SoulStore.get(p);
        int n = d.add(c);
        boolean newRainbow = rainbow && d.makeRainbow(c);
        sync(p);
        if (n == 1 || newRainbow) {
            Net.send(p, FanfarePacket.card(c, newRainbow));
        } else {
            tell(p, Component.translatable("message.soulcards.again", c.title(), d.spare(c)).withStyle(ChatFormatting.AQUA));
            p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        if (newRainbow && SoulCards.ANNOUNCE_RAINBOW.get()) {
            p.server.getPlayerList().broadcastSystemMessage(Component.translatable("message.soulcards.rainbow_all", p.getDisplayName(), c.title()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        }
    }

    private static boolean rollRainbow(ServerPlayer p) {
        return p.getRandom().nextDouble() < Balance.RAINBOW_CHANCE * luck(p);
    }

    /** The rarest fish of all brings a little luck with cards. */
    private static double luck(ServerPlayer p) {
        return 1 + Perks.sum(p, SoulStore.get(p), "cardluck") / 100;
    }

    /** A glowing card on the ground that only this player can pick up. */
    public static void drop(ServerPlayer p, Card c, Vec3 at) {
        boolean rainbow = rollRainbow(p);
        ItemStack stack = SoulCards.stack(c);
        stack.getOrCreateTag().putUUID(SoulCardItem.OWNER, p.getUUID());
        if (rainbow) SoulCardItem.makeRainbow(stack);
        ItemEntity item = new ItemEntity(p.serverLevel(), at.x, at.y + 0.5, at.z, stack);
        item.setGlowingTag(true);
        item.setUnlimitedLifetime();
        item.setDefaultPickUpDelay();
        p.serverLevel().addFreshEntity(item);
        p.serverLevel().playSound(null, at.x, at.y, at.z, rainbow ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5F, 1.2F);
    }

    /** Someone defeated something. */
    public static void onKill(ServerPlayer p, LivingEntity dead) {
        SoulData d = SoulStore.get(p);
        if (dead instanceof Enemy && !d.enemyStarter) {
            d.enemyStarter = true;
            if (!d.owns(Card.CREEPER)) drop(p, Card.CREEPER, dead.position());
        }
        Card c = Card.byMob(dead.getType());
        // friendly ones only if they attacked; those that are fished, talked to or fight for the player have their own ways too
        if (c == null || c.source == Card.Source.BOSS || c.source == Card.Source.TALK || c.source == Card.Source.FISH) return;
        if (c.source == Card.Source.WATCH && !(dead instanceof Mob m && m.getTarget() == p)) return;
        if (Skills.isPet(p, dead)) return;
        double chance;
        if (d.owns(c)) {
            boolean spawner = dead instanceof Mob m && m.getSpawnType() == MobSpawnType.SPAWNER;
            chance = spawner ? Balance.EXTRA_CHANCE_SPAWNER : Balance.EXTRA_CHANCE;
        } else {
            chance = Balance.firstChance(d.kills.merge(c, 1, Integer::sum));
        }
        if (p.getRandom().nextDouble() < chance * luck(p)) drop(p, c, dead.position());
        if (!d.owns(c)) sync(p);
    }

    /** Someone died: servants (and summoned things) of the player nearby have fought along. killer = the servant or its master. */
    static void onServants(LivingEntity dead, Entity killer) {
        if (!(dead instanceof Enemy) && !(dead instanceof Mob)) return;
        if (!(dead.level() instanceof ServerLevel level) || killer == null) return;
        ServerPlayer p = Events.real(killer);
        if (p == null && killer instanceof OwnableEntity o && o.getOwnerUUID() != null) p = Events.real(level.getServer().getPlayerList().getPlayer(o.getOwnerUUID()));
        if (p == null || Skills.isPet(p, dead)) return;
        SoulData d = SoulStore.get(p);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, dead.getBoundingBox().inflate(24), e -> e instanceof OwnableEntity)) {
            Card c = Card.byMob(e.getType());
            if (c != null && c.source == Card.Source.SERVANT && !d.owns(c) && p.getUUID().equals(((OwnableEntity) e).getOwnerUUID())) grant(p, c, rollRainbow(p));
        }
    }

    /** A boss is dead: called for everyone who took part. */
    public static void onBoss(ServerPlayer p, LivingEntity dead, Card c) {
        if (!SoulStore.get(p).owns(c) || p.getRandom().nextDouble() < Balance.EXTRA_CHANCE_BOSS)
            // the dragon may die over the void
            drop(p, c, dead instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon ? p.position() : dead.position());
    }

    /** Watched, fed or tamed an animal. */
    public static void onFriend(ServerPlayer p, LivingEntity animal) {
        SoulData d = SoulStore.get(p);
        if (!d.animalStarter) {
            d.animalStarter = true;
            if (!d.owns(Card.CHICKEN)) grant(p, Card.CHICKEN, rollRainbow(p));
        }
        Card c = Card.byMob(animal.getType());
        if (c != null && (c.source == Card.Source.WATCH || c.source == Card.Source.FISH || c.source == Card.Source.TALK) && !d.owns(c)) grant(p, c, rollRainbow(p));
    }

    /** Something came out of the water on the fishing rod. */
    public static void onFish(ServerPlayer p, List<ItemStack> caught) {
        SoulData d = SoulStore.get(p);
        if (!d.fishStarter && Card.MINNOW.isAvailable()) {
            d.fishStarter = true;
            if (!d.owns(Card.MINNOW)) grant(p, Card.MINNOW, rollRainbow(p));
        }
        for (ItemStack s : caught) for (Card c : Card.available()) {
            if (c.source != Card.Source.FISH || !c.mobId.equals(ForgeRegistries.ITEMS.getKey(s.getItem()))) continue;
            if (!d.owns(c) || p.getRandom().nextDouble() < Balance.EXTRA_CHANCE_FISH) grant(p, c, rollRainbow(p));
        }
    }

    /** The upgrade buttons of the card screen. */
    public static void act(ServerPlayer p, Card c, CardActionPacket.Action what) {
        SoulData d = SoulStore.get(p);
        // the client has already done these itself
        switch (what) {
            case FAVOURITE, NO_FAVOURITE -> {
                d.favourite(c, what == CardActionPacket.Action.FAVOURITE);
                return;
            }
            case SEEN -> {
                d.seen(c);
                return;
            }
            case TAKE, TAKE_ALL -> {
                takeOut(p, d, c, what == CardActionPacket.Action.TAKE_ALL);
                return;
            }
        }
        boolean done = switch (what) {
            case UPGRADE -> d.upgrade(c, false);
            case UPGRADE_SHARDS -> d.upgrade(c, true);
            case DISMANTLE -> d.dismantle(c);
            case CHOOSE_A -> d.choose(c, false);
            case CHOOSE_B -> d.choose(c, true);
            default -> false;
        };
        if (!done) return;
        d.blood = Math.min(d.blood, d.bloodMax());
        if (what == CardActionPacket.Action.UPGRADE || what == CardActionPacket.Action.UPGRADE_SHARDS) {
            p.playNotifySound(SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.5F, 1.6F);
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.3F);
        }
        sync(p);
    }

    private static boolean wantsToWatch(SoulData d, LivingEntity e) {
        if (!e.isAlive()) return false;
        Card c = Card.byMob(e.getType());
        if (c != null) return (c.source == Card.Source.WATCH || c.source == Card.Source.FISH) && (!d.owns(c) || !d.animalStarter);
        return !d.animalStarter && (e instanceof Animal || e instanceof AmbientCreature || e instanceof WaterAnimal);
    }

    /** Sneak and keep looking at an animal for three seconds. */
    static void tickWatching(ServerPlayer p, SoulData d) {
        LivingEntity best = null;
        if (p.isShiftKeyDown()) {
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            double bestDot = 0.94;
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(Balance.WATCH_RANGE), e -> wantsToWatch(d, e))) {
                Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
                double dot = to.normalize().dot(look);
                // keep the one we are already watching while it is in view
                if (e.getId() == d.watchedId && dot > 0.9) dot = 2;
                if (dot > bestDot && to.length() <= Balance.WATCH_RANGE && p.hasLineOfSight(e)) {
                    best = e;
                    bestDot = dot;
                }
            }
        }
        if (best == null) {
            d.watchedId = -1;
            d.watchTicks = 0;
            return;
        }
        if (best.getId() != d.watchedId) {
            d.watchedId = best.getId();
            d.watchTicks = 0;
        }
        d.watchTicks++;
        if (d.watchTicks >= Balance.WATCH_TIME) {
            d.watchedId = -1;
            d.watchTicks = 0;
            p.serverLevel().sendParticles(ParticleTypes.HEART, best.getX(), best.getY() + best.getBbHeight() + 0.3, best.getZ(), 5, 0.3, 0.2, 0.3, 0);
            onFriend(p, best);
        } else if (d.watchTicks % 5 == 1) {
            int done = d.watchTicks * 10 / Balance.WATCH_TIME;
            tell(p, Component.translatable("message.soulcards.watching", best.getType().getDescription(), "■".repeat(done) + "□".repeat(10 - done)));
        }
    }

    public static void equip(ServerPlayer p, int slot, Card c) {
        SoulData d = SoulStore.get(p);
        Resonance before = Resonance.of(d);
        if (!d.equip(slot, c)) return;
        changed(p, d, before);
    }

    private static void changed(ServerPlayer p, SoulData d, Resonance before) {
        d.unequipped();
        Vanilla.unequipped(p, d);
        Things.unguard(p, d);
        sync(p);
        Resonances.changed(p, d, before);
    }

    /** The buttons of the saved sets. */
    public static void loadout(ServerPlayer p, int i, LoadoutPacket.Action what, String name) {
        SoulData d = SoulStore.get(p);
        if (what == LoadoutPacket.Action.WEAR) {
            Resonance before = Resonance.of(d);
            if (!p.isAlive() || !d.wear(i)) return;
            changed(p, d, before);
            p.playNotifySound(SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1, 1.2F);
            tell(p, Component.translatable("message.soulcards.loadout", loadoutName(d.loadouts[i], i)).withStyle(ChatFormatting.AQUA));
            return;
        }
        boolean done = switch (what) {
            case SAVE -> d.keep(i);
            case RENAME -> d.rename(i, name);
            case CLEAR -> d.forget(i);
            default -> false;
        };
        if (done) sync(p);
    }

    /** The given name, or "Set 1". */
    public static net.minecraft.network.chat.MutableComponent loadoutName(SoulData.Loadout l, int i) {
        return l == null || l.name().isEmpty() ? Component.translatable("screen.soulcards.loadout", i + 1) : Component.literal(l.name());
    }

    /** Spare cards become items to hand over, put into a chest or throw to a friend. */
    private static void takeOut(ServerPlayer p, SoulData d, Card c, boolean all) {
        if (!p.isAlive() || d.spare(c) == 0) return;
        ItemStack stack = SoulCards.stack(c);
        SoulCardItem.setGiver(stack, p);
        stack.setCount(all ? Math.min(d.spare(c), stack.getMaxStackSize()) : 1);
        int wanted = stack.getCount();
        // in creative mode what doesn't fit would just vanish
        if (!p.getAbilities().instabuild || p.getInventory().getFreeSlot() >= 0) p.getInventory().add(stack);
        int got = wanted - stack.getCount();
        if (got == 0) {
            tell(p, Component.translatable("message.soulcards.no_space").withStyle(ChatFormatting.RED));
            return;
        }
        d.takeOut(c, got);
        p.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        sync(p);
    }

    /** A card item is taken into the collection: found, or from someone else. */
    static void collect(ServerPlayer p, ItemStack stack, int n) {
        Card c = SoulCardItem.of(stack);
        if (c == null) return;
        for (int i = 0; i < n; i++) grant(p, c, SoulCardItem.isRainbow(stack));
        java.util.UUID giver = SoulCardItem.giver(stack);
        if (giver == null || giver.equals(p.getUUID())) return;
        p.sendSystemMessage(Component.translatable("message.soulcards.gift", SoulCardItem.giverName(stack), c.title(), n).withStyle(ChatFormatting.AQUA));
        ServerPlayer from = p.server.getPlayerList().getPlayer(giver);
        if (from == null) return;
        SoulStore.get(from).given += n;
        from.sendSystemMessage(Component.translatable("message.soulcards.gift_taken", p.getDisplayName(), c.title(), n).withStyle(ChatFormatting.AQUA));
        sync(from);
    }
}
