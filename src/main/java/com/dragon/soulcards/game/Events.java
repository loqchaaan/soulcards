package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Game events -> Souls (getting cards) and Skills (what they do). Everything here only acts on the server. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
public final class Events {
    private Events() {}

    /** The real player on the server, or null (client side, fake players of machines). */
    private static ServerPlayer real(Object o) {
        return o instanceof ServerPlayer p && !(p instanceof FakePlayer) ? p : null;
    }

    private static boolean melee(DamageSource s, ServerPlayer p) {
        return s.is(DamageTypes.PLAYER_ATTACK) && s.getDirectEntity() == p && !Skills.followUp;
    }

    // ---- player life cycle

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (real(e.getEntity()) != null) Souls.sync((ServerPlayer) e.getEntity());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (real(e.getEntity()) != null) Souls.sync((ServerPlayer) e.getEntity());
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (real(e.getEntity()) != null) Souls.sync((ServerPlayer) e.getEntity());
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        ServerPlayer p = real(e.player);
        if (p != null && e.phase == TickEvent.Phase.END && p.isAlive() && !p.isSpectator()) Skills.tick(p);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        SoulCommands.register(e.getDispatcher());
    }

    // ---- getting cards

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.level().isClientSide) return;
        ServerPlayer p = real(e.getSource().getEntity());
        // fire, falls, pets: counts if the player has hit it lately too
        if (p == null) {
            p = real(dead.getKillCredit());
            if (p != null && !Skills.tookPart(dead, p)) return;
        }
        if (p != null && p != dead) Souls.onKill(p, dead);
    }

    @SubscribeEvent
    public static void pickup(EntityItemPickupEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || !(e.getItem().getItem().getItem() instanceof SoulCardItem item)) return;
        if (!SoulCardItem.mayPickUp(e.getItem().getItem(), p)) {
            e.setCanceled(true);
            return;
        }
        int n = e.getItem().getItem().getCount();
        p.take(e.getItem(), n);
        e.getItem().discard();
        e.setCanceled(true);
        for (int i = 0; i < n; i++) Souls.grant(p, item.card);
    }

    @SubscribeEvent
    public static void feed(PlayerInteractEvent.EntityInteract e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && e.getTarget() instanceof Animal a && a.isAlive() && a.isFood(e.getItemStack())) Souls.onFriend(p, a);
    }

    @SubscribeEvent
    public static void tame(AnimalTameEvent e) {
        ServerPlayer p = real(e.getTamer());
        if (p != null) Souls.onFriend(p, e.getAnimal());
    }

    // ---- skills

    @SubscribeEvent
    public static void hurt(LivingHurtEvent e) {
        ServerPlayer victim = real(e.getEntity());
        if (victim != null) {
            SoulData d = SoulStore.get(victim);
            if (d.climbing) e.setAmount(e.getAmount() * Balance.CLIMB_HURT);
            if (d.has(Card.ZOMBIE) && e.getSource().is(DamageTypeTags.IS_FIRE)) e.setAmount(e.getAmount() * Balance.ZOMBIE_FIRE_HURT);
        }
        ServerPlayer p = real(e.getSource().getEntity());
        if (p != null && melee(e.getSource(), p)) {
            // only the highest multiplier counts, and never more than the cap
            float best = 1;
            if (SoulStore.get(p).has(Card.WOLF) && Skills.friendHit(e.getEntity(), p)) best = Math.max(best, Balance.WOLF_DAMAGE);
            e.setAmount(e.getAmount() * Math.min(best, Balance.MAX_ATTACK_MULTIPLIER));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide || e.getAmount() <= 0) return;
        ServerPlayer victim = real(target);
        if (victim != null) Skills.cancelFuse(victim, SoulStore.get(victim));
        if (e.getSource().getEntity() instanceof LivingEntity attacker && attacker != target) Skills.rememberHit(target, attacker);

        ServerPlayer p = real(e.getSource().getEntity());
        if (p == null || p == target || !melee(e.getSource(), p)) return;
        SoulData d = SoulStore.get(p);
        long now = p.level().getGameTime();
        if (d.has(Card.BAT) && p.getHealth() < p.getMaxHealth() && d.cooldown(Card.BAT.id, now) == 0 && !Skills.inDaylight(p)) {
            if (Skills.heal(p, d, Math.min(Balance.BAT_MAX, e.getAmount() * Balance.BAT_SHARE)) > 0) {
                d.startCooldown(Card.BAT.id, now, Balance.BAT_COOLDOWN);
            }
        }
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && SoulStore.get(p).has(Card.CHICKEN)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && SoulStore.get(p).has(Card.CHICKEN)) e.setStrength(e.getStrength() * Balance.CHICKEN_KNOCKBACK);
    }

    @SubscribeEvent
    public static void eat(LivingEntityUseItemEvent.Finish e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || !e.getItem().is(Items.ROTTEN_FLESH) || !SoulStore.get(p).has(Card.ZOMBIE)) return;
        p.removeEffect(MobEffects.HUNGER);
        Skills.heal(p, SoulStore.get(p), Balance.FLESH_HEAL);
    }

    @SubscribeEvent
    public static void impact(ProjectileImpactEvent e) {
        if (e.getProjectile() instanceof ThrownEgg egg && e.getRayTraceResult().getType() != HitResult.Type.MISS) {
            ServerPlayer p = real(egg.getOwner());
            if (p != null && p.level() == egg.level()) Skills.eggHit(p, e.getRayTraceResult().getLocation());
        }
    }
}
