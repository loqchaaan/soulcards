package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Game events -> Souls (getting cards) and Skills (what they do). Everything here only acts on the server. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
public final class Events {
    private Events() {}

    /**
     * The real player on the server, or null (client side, fake players of machines, logged out).
     * Fire, TNT and the like may still know the body from before the last death: that means the player of today.
     */
    static ServerPlayer real(Object o) {
        if (!(o instanceof ServerPlayer p) || p instanceof FakePlayer) return null;
        // (some mods bring the old body back to life for a moment, so asking whether it is removed is not enough)
        ServerPlayer now = p.server.getPlayerList().getPlayer(p.getUUID());
        return now != null ? now : p.isRemoved() ? null : p;
    }

    private static boolean melee(DamageSource s, ServerPlayer p) {
        return s.is(DamageTypes.PLAYER_ATTACK) && s.getDirectEntity() == p && !Skills.followUp;
    }

    // ---- player life cycle

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (real(e.getEntity()) == null) return;
        Souls.sync((ServerPlayer) e.getEntity());
        ((ServerPlayer) e.getEntity()).refreshTabListName();
    }

    /** The title stands behind the name in the list of players. */
    @SubscribeEvent
    public static void listed(PlayerEvent.TabListNameFormat e) {
        ServerPlayer p = real(e.getEntity());
        // asked once before the player has any data
        if (p == null || !SoulStore.has(p) || SoulStore.get(p).title == null) return;
        Component name = e.getDisplayName() != null ? e.getDisplayName() : p.getDisplayName();
        e.setDisplayName(name.copy().append(Component.translatable("screen.soulcards.titled", SoulStore.get(p).title.title()).withStyle(ChatFormatting.GOLD)));
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (real(e.getEntity()) == null) return;
        Souls.sync((ServerPlayer) e.getEntity());
        ((ServerPlayer) e.getEntity()).refreshTabListName();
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
        Card boss = Card.byMob(dead.getType());
        if (boss != null && boss.source == Card.Source.BOSS) for (ServerPlayer f : Skills.fighters(dead)) Souls.onBoss(f, dead, boss);
        ServerPlayer p = real(e.getSource().getEntity());
        // fire, falls, pets: counts if the player has hit it lately too
        if (p == null) {
            p = real(dead.getKillCredit());
            if (p != null && !Skills.tookPart(dead, p)) return;
        }
        if (p != null && p != dead) Souls.onKill(p, dead);
        Souls.onServants(dead, e.getSource().getEntity());
    }

    @SubscribeEvent
    public static void pickup(EntityItemPickupEvent e) {
        ServerPlayer p = real(e.getEntity());
        Card c = SoulCardItem.of(e.getItem().getItem());
        if (p == null || c == null) return;
        if (!SoulCardItem.mayPickUp(e.getItem().getItem(), p)) {
            e.setCanceled(true);
            return;
        }
        int n = e.getItem().getItem().getCount();
        p.take(e.getItem(), n);
        e.getItem().discard();
        e.setCanceled(true);
        Souls.collect(p, e.getItem().getItem(), n);
    }

    @SubscribeEvent
    public static void feed(PlayerInteractEvent.EntityInteract e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && e.getTarget() instanceof Animal a && a.isAlive() && a.isFood(e.getItemStack())) Souls.onFriend(p, a);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void fished(ItemFishedEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null) Souls.onFish(p, e.getDrops());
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
            d.live.incoming = e.getAmount();
            if (PerkEvents.ward(victim, d, e.getSource())) {
                e.setCanceled(true);
                return;
            }
            e.setAmount(PerkEvents.reduce(victim, d, e.getSource(), e.getAmount()));
            if (d.climbing && !d.hasA(Card.SPIDER)) e.setAmount(e.getAmount() * Balance.CLIMB_HURT);
            if (d.has(Card.ZOMBIE) && e.getSource().is(DamageTypeTags.IS_FIRE)) e.setAmount(e.getAmount() * Balance.ZOMBIE_FIRE_HURT);
            if (d.has(Card.ICY_SPIDER) && e.getSource().is(DamageTypeTags.IS_FIRE)) e.setAmount(e.getAmount() * Balance.ICY_FIRE_HURT);
            if (d.has(Card.CRYPT_SLIME) && !victim.onGround() && !d.climbing && !victim.isInWater()) e.setAmount(e.getAmount() * Balance.SLIME_AIR_HURT);
            if (d.bloodFull()) e.setAmount(e.getAmount() * Balance.BLOOD_FULL_HURT);
            if (d.slide > 0 && d.hasA(Card.TERRAPIN)) e.setAmount(e.getAmount() * Balance.SLIDE_ARMOR);
        }
        // only the highest multiplier counts, and never more than the cap
        float easier = Math.max(Passives.isSlimed(e.getEntity()) ? Balance.SLIME_DAMAGE : 1, Math.max(Combos.cracked(e.getEntity()), Resonances.focus(e.getEntity(), e.getSource().getEntity() instanceof LivingEntity by ? by : null)));
        ServerPlayer p = real(e.getSource().getEntity());
        if (p != null && melee(e.getSource(), p)) {
            SoulData d = SoulStore.get(p);
            float best = easier;
            if (d.has(Card.WOLF) && Skills.friendHit(e.getEntity(), p)) best = Math.max(best, d.at(Card.WOLF, Balance.WOLF_DAMAGE));
            // alone it stays with one prey
            else if (d.has(Card.WOLF) && Conds.check("t.same", Card.WOLF, p, d, e.getEntity()) && !Conds.check("ally", Card.WOLF, p, d, null))
                best = Math.max(best, 1 + (d.at(Card.WOLF, Balance.WOLF_DAMAGE) - 1) * Balance.PART);
            if (d.hasA(Card.GORGON) && Passives.isStunned(e.getEntity())) best = Math.max(best, Balance.BRITTLE);
            float weak = d.suffers(Card.RATTLED) ? Balance.RATTLED_MELEE : 1;
            e.setAmount(Perks.attack(p, d, e.getEntity(), e.getAmount(), best, false) * weak);
        } else if (p != null && !Skills.followUp && e.getSource().is(DamageTypeTags.IS_PROJECTILE) && e.getSource().getDirectEntity() != p) {
            e.setAmount(Perks.attack(p, SoulStore.get(p), e.getEntity(), e.getAmount(), easier, true));
        } else if (!Skills.followUp && easier > 1) {
            e.setAmount(e.getAmount() * easier);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide || e.getAmount() <= 0) return;
        ServerPlayer victim = real(target);
        if (victim != null) {
            Skills.cancelFuse(victim, SoulStore.get(victim));
            if (!Skills.followUp && e.getSource().getDirectEntity() instanceof LivingEntity near && near == e.getSource().getEntity()) Passives.struck(victim, SoulStore.get(victim), near);
        }
        if (e.getSource().getEntity() instanceof LivingEntity attacker && attacker != target) {
            Skills.rememberHit(target, attacker);
            if (victim != null) Passives.layEgg(victim, SoulStore.get(victim), attacker);
        }

        ServerPlayer p = real(e.getSource().getEntity());
        if (p == null || p == target || Skills.followUp) return;
        if (e.getSource().getDirectEntity() instanceof AbstractArrow) {
            Passives.arrowHit(p, SoulStore.get(p), target);
            Combos.arrow(p, SoulStore.get(p), target);
        }
        if (!melee(e.getSource(), p)) return;
        Passives.meleeHit(p, SoulStore.get(p), target, e.getAmount());
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && SoulStore.get(p).has(Card.CHICKEN)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && SoulStore.get(p).suffers(Card.CHICKEN)) e.setStrength(e.getStrength() * Balance.CHICKEN_KNOCKBACK);
    }

    @SubscribeEvent
    public static void eat(LivingEntityUseItemEvent.Finish e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (e.getItem().is(Items.POTION)) Passives.drank(p, d, e.getItem());
        if (!e.getItem().is(Items.ROTTEN_FLESH) || !d.has(Card.ZOMBIE)) return;
        p.removeEffect(MobEffects.HUNGER);
        Skills.heal(p, d, d.at(Card.ZOMBIE, Balance.FLESH_HEAL));
    }

    @SubscribeEvent
    public static void ranOut(MobEffectEvent.Expired e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && e.getEffectInstance() != null) Passives.ranOut(SoulStore.get(p), e.getEffectInstance().getEffect());
    }

    /** Milk and the like: nothing left to play back later. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void removed(MobEffectEvent.Remove e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null) SoulStore.get(p).drunk.remove(e.getEffect());
    }

    /** Turned to stone by the gorgon card: the mob simply doesn't tick. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void mobTick(LivingEvent.LivingTickEvent e) {
        LivingEntity m = e.getEntity();
        if (m.level().isClientSide || m instanceof Player || !m.isAlive() || !Passives.isStunned(m)) return;
        // otherwise the first hit would protect it until it moves again
        if (m.invulnerableTime > 0) m.invulnerableTime--;
        if (m.hurtTime > 0) m.hurtTime--;
        Passives.holdStill(m);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void blocked(ShieldBlockEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null) Passives.blocked(p, SoulStore.get(p));
    }

    /** No swinging from inside the shell. */
    @SubscribeEvent
    public static void attack(AttackEntityEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && SoulStore.get(p).slide > 0) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void target(LivingChangeTargetEvent e) {
        ServerPlayer p = real(e.getNewTarget());
        if (p != null && !(e.getEntity() instanceof Mob m && m.getTarget() == p)) Passives.targeted(p);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dig(BlockEvent.BreakEvent e) {
        ServerPlayer p = real(e.getPlayer());
        if (p != null) Passives.dug(p, e.getState(), e.getPos());
    }

    @SubscribeEvent
    public static void impact(ProjectileImpactEvent e) {
        if (e.getProjectile() instanceof ThrownEgg egg && e.getRayTraceResult().getType() != HitResult.Type.MISS) {
            ServerPlayer p = real(egg.getOwner());
            if (p != null && p.level() == egg.level()) Skills.eggHit(p, e.getRayTraceResult().getLocation());
        }
    }
}
