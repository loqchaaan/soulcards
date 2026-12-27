package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

/** Game events for the listed cards ({@link Rule}). Those for the first cards are in Events. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
public final class PerkEvents {
    private PerkEvents() {}

    private static ServerPlayer real(Object o) {
        return Events.real(o);
    }

    // ---- getting hurt

    /** Damage that doesn't happen at all. */
    @SubscribeEvent
    public static void attacked(LivingAttackEvent e) {
        if (e.getEntity().level().isClientSide) return;
        DamageSource s = e.getSource();
        if (s.getDirectEntity() instanceof LivingEntity a && Acts.misses(a)) {
            e.setCanceled(true);
            return;
        }
        if (s.getEntity() instanceof ServerPlayer a && real(a) != null && s.is(DamageTypes.PLAYER_ATTACK) && !Skills.followUp && SoulStore.get(real(a)).live.on("ghost", a.level().getGameTime())) {
            e.setCanceled(true);
            return;
        }
        ServerPlayer p = real(e.getEntity());
        if (p == null || !p.isAlive() || p.getAbilities().invulnerable || s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        SoulData d = SoulStore.get(p);
        Live v = d.live;
        long now = p.level().getGameTime();
        if (d.standing > 0) {
            // as good as dead already
            e.setCanceled(true);
            return;
        }
        if (!Perks.any(d)) return;
        // here and not later: some of the cards take no damage from it at all
        if (s.is(DamageTypeTags.IS_EXPLOSION)) Perks.fire(p, d, "blasted", null);
        if (s.is(DamageTypeTags.IS_FIRE)) Perks.fire(p, d, "burned", null);
        if (s.is(DamageTypeTags.IS_LIGHTNING)) Perks.fire(p, d, "bolted", null);
        boolean magic = isMagic(s), ghost = v.on("ghost", now) && !magic;
        boolean lava = s.is(DamageTypes.LAVA) || s.is(DamageTypes.HOT_FLOOR);
        boolean fire = s.is(DamageTypeTags.IS_FIRE) && (Perks.has(p, d, "nofire") || lava && Perks.has(p, d, "lavaswim"));
        boolean wither = s.is(DamageTypes.WITHER) && Perks.has(p, d, "immune.wither");
        if (fire || wither) v.spared = now;
        if (ghost || fire || wither) {
            e.setCanceled(true);
            return;
        }
        if (s.is(DamageTypeTags.IS_PROJECTILE) && s.getEntity() != p && p.getRandom().nextDouble() * 100 < Math.min(75, Perks.sum(p, d, "dodge"))) {
            p.level().playSound(null, p, SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.8F, 1.6F);
            e.setCanceled(true);
            if (Perks.has(p, d, "dodgewarp")) Acts.flee(p, 4);
        }
    }

    private static boolean isMagic(DamageSource s) {
        return s.is(DamageTypes.MAGIC) || s.is(DamageTypes.INDIRECT_MAGIC) || s.is(DamageTypes.SONIC_BOOM) || s.is(DamageTypes.DRAGON_BREATH) || s.is(DamageTypes.WITHER)
                || s.typeHolder().unwrapKey().map(k -> k.location().getPath().contains("magic") || k.location().getPath().contains("spell")).orElse(false);
    }

    private static boolean kind(String name, DamageSource s, LivingEntity by, ServerPlayer p) {
        Entity direct = s.getDirectEntity();
        // what is in the hand only counts for a blow with it, not for an arrow or a spell
        ItemStack weapon = by == null || direct != by ? ItemStack.EMPTY : by.getMainHandItem();
        return switch (name) {
            case "fire" -> s.is(DamageTypeTags.IS_FIRE);
            case "lava" -> s.is(DamageTypes.LAVA);
            case "fall" -> s.is(DamageTypeTags.IS_FALL);
            case "frost" -> s.is(DamageTypeTags.IS_FREEZING);
            case "blast" -> s.is(DamageTypeTags.IS_EXPLOSION);
            case "bolt" -> s.is(DamageTypeTags.IS_LIGHTNING);
            case "cactus" -> s.is(DamageTypes.CACTUS);
            case "shot" -> s.is(DamageTypeTags.IS_PROJECTILE);
            case "fireball" -> direct instanceof Fireball || s.is(DamageTypes.FIREBALL) || s.is(DamageTypes.UNATTRIBUTED_FIREBALL);
            case "magic" -> isMagic(s);
            case "melee" -> by != null && direct == by && !s.is(DamageTypeTags.IS_PROJECTILE);
            case "far" -> by != null && by.distanceTo(p) > 8;
            case "head" -> direct instanceof Projectile o && o.getY() > p.getEyeY() - 0.3 || s.is(DamageTypes.FALLING_ANVIL) || s.is(DamageTypes.FALLING_BLOCK);
            case "smite" -> EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SMITE, weapon) > 0;
            case "bane" -> EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BANE_OF_ARTHROPODS, weapon) > 0;
            case "silver" -> weapon.getItem().toString().contains("silver");
            default -> throw new IllegalArgumentException("no damage " + name);
        };
    }

    /** How much of the damage is left. */
    static float reduce(ServerPlayer p, SoulData d, DamageSource s, float amount) {
        if (s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        LivingEntity by = s.getEntity() instanceof LivingEntity l ? l : null;
        long now = p.level().getGameTime();
        double less = 0, out = 1;
        for (Rule r : Perks.rules(d)) for (Rule.Stat st : r.stats()) {
            String n = st.name();
            if (!n.equals("res") && !n.startsWith("res.") && !n.equals("lowres") && !n.equals("mountres") || !Conds.all(r, p, d, by)) continue;
            double x = st.value() * Conds.scale(r, p, d, by) / 100;
            switch (n) {
                case "res" -> {
                    if (x > 0) less += x;
                    else out *= 1 - x;
                }
                case "lowres" -> less += x * (1 - p.getHealth() / p.getMaxHealth());
                case "mountres" -> {}
                case "res.front", "res.back" -> {
                    if (by == null || Conds.facing(p, by) > 0 != n.equals("res.front")) continue;
                    if (x > 0) less += x;
                    else out *= 1 - x;
                }
                default -> {
                    if (kind(n.substring(4), s, by, p)) out *= Math.max(0, 1 - x);
                }
            }
        }
        less += Resonances.guard(d);
        if (by != null || s.is(DamageTypeTags.IS_EXPLOSION)) less = Math.max(less, Things.guarded(p, amount) / 100);
        if (d.live.on("open", now)) out *= 1.2;
        if (d.live.plates > 0 && by != null) {
            d.live.plates--;
            out *= 0.5;
            p.level().playSound(null, p, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 0.7F);
            Souls.syncState(p);
        }
        out *= Vanilla.reduce(p, d, s, by);
        if (by != null || s.is(DamageTypeTags.IS_EXPLOSION)) out *= Resonances.reduce(p, d, s);
        return (float) (amount * out * (1 - Math.min(0.4, less)));
    }

    /** The next hit is taken away completely, now and then. */
    static boolean ward(ServerPlayer p, SoulData d, DamageSource s) {
        if (Resonances.spared(p, d, s)) return true;
        if (!(s.getEntity() instanceof LivingEntity by) || by == p) return false;
        for (Rule r : Perks.rules(d)) {
            boolean fits = switch (r.trigger()) {
                case "ward" -> true;
                case "wardshot" -> s.is(DamageTypeTags.IS_PROJECTILE);
                case "wardhit" -> s.getDirectEntity() == by;
                case "wardback" -> Conds.facing(p, by) < 0 && !s.is(DamageTypeTags.BYPASSES_SHIELD);
                default -> false;
            };
            if (!fits) continue;
            if (!Perks.once(r, p, d, by)) continue;
            p.level().playSound(null, p, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1, 1.4F);
            return true;
        }
        return false;
    }

    /** The mount of the undead horse card. */
    @SubscribeEvent
    public static void mount(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (Entity r : e.getEntity().getPassengers()) {
            ServerPlayer p = real(r);
            if (p != null) e.setAmount((float) (e.getAmount() * (1 - Math.min(40, Perks.sum(p, SoulStore.get(p), "mountres")) / 100)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void damaged(LivingDamageEvent e) {
        LivingEntity t = e.getEntity();
        if (t.level().isClientSide || e.getAmount() <= 0) return;
        DamageSource s = e.getSource();
        LivingEntity by = s.getEntity() instanceof LivingEntity l && l != t ? l : null;
        Vanilla.linked(t, e.getAmount());
        ServerPlayer victim = real(t);
        if (victim != null) {
            SoulData d = SoulStore.get(victim);
            if (by != null && !Skills.followUp) Perks.struck(victim, d, by, e.getAmount(), s.getDirectEntity() == by);
        } else if (by != null) {
            // a friend was hit
            for (ServerPlayer p : t.level().getEntitiesOfClass(ServerPlayer.class, t.getBoundingBox().inflate(16), p -> !(p instanceof FakePlayer)))
                if (Conds.isAlly(p, t) && Skills.isFoe(p, by)) Perks.fire(p, SoulStore.get(p), "allyhurt", by);
        }
        ServerPlayer p = real(s.getEntity());
        if (p != null && p != t) Perks.provoke(p, t);
        if (p == null || p == t || Skills.followUp) return;
        SoulData d = SoulStore.get(p);
        if (s.is(DamageTypes.PLAYER_ATTACK) && s.getDirectEntity() == p) {
            if (t instanceof Animal a && a.getTarget() != p && !(t instanceof Enemy)) d.live.set("sin", p.level().getGameTime(), 60);
            Perks.hit(p, d, t, e.getAmount(), "melee");
        } else if (s.getDirectEntity() instanceof AbstractArrow a) {
            d.live.drawn = a.isCritArrow();
            Perks.hit(p, d, t, e.getAmount(), "arrow");
        } else if (s.getDirectEntity() instanceof Snowball) {
            Perks.hit(p, d, t, e.getAmount(), "snowball");
        }
    }

    /** A plain snowball does no damage, so nothing above would notice it. */
    @SubscribeEvent
    public static void snowball(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof Snowball s) || !(e.getRayTraceResult() instanceof EntityHitResult h) || !(h.getEntity() instanceof LivingEntity t) || t instanceof net.minecraft.world.entity.monster.Blaze) return;
        ServerPlayer p = real(s.getOwner());
        if (p != null && Things.mayHit(p, t)) Perks.hit(p, SoulStore.get(p), t, 0, "snowball");
    }

    // ---- dying

    /** Before grave mods and the like: whoever gets up again hasn't died. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void death(LivingDeathEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || p != e.getEntity() || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        SoulData d = SoulStore.get(p);
        for (Rule r : Perks.rules(d)) {
            if (!r.trigger().equals("death") || d.cooldown("revive", p.level().getGameTime()) > 0) continue;
            d.standingFor = e.getSource();
            // alive again first: some of what follows only works on the living
            p.setHealth(1);
            if (!Perks.once(r, p, d, null)) {
                p.setHealth(0);
                continue;
            }
            // all cards share one waiting time: no taking turns
            d.startCooldown("revive", p.level().getGameTime(), r.cooldown());
            d.startCooldown(r.card().id, p.level().getGameTime(), r.cooldown());
            p.invulnerableTime = 40;
            Souls.syncState(p);
            e.setCanceled(true);
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.level().isClientSide) return;
        ServerPlayer gone = real(dead);
        if (gone != null) {
            SoulData d = SoulStore.get(gone);
            Perks.fire(gone, d, "died", null);
            d.live.rage = 0;
            d.standing = 0;
        }
        for (ServerPlayer p : dead.level().getEntitiesOfClass(ServerPlayer.class, dead.getBoundingBox().inflate(16), p -> p != dead && !(p instanceof FakePlayer))) {
            if (!p.isAlive()) continue;
            if (Conds.isAlly(p, dead) || dead instanceof Player || dead instanceof net.minecraft.world.entity.OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())) Perks.fire(p, SoulStore.get(p), "allydeath", null);
        }
        ServerPlayer p = real(e.getSource().getEntity());
        if (p == null || p == dead || !p.isAlive()) return;
        SoulData d = SoulStore.get(p);
        d.live.killed = p.level().getGameTime();
        // shadows and shots finish many of them: the skills for a kill count those too
        boolean before = Skills.followUp;
        Skills.followUp = false;
        try {
            if (dead instanceof Enemy || dead instanceof Player || dead instanceof Mob m && m.getTarget() == p) Perks.saved(p, d);
            if (dead instanceof Enemy || dead instanceof Mob m && m.getTarget() == p) d.live.rage = Math.min(20, d.live.rage + 1);
            Vanilla.killed(p, d, dead);
            Combos.killed(p, d, dead);
            Resonances.killed(p, d, dead);
            Perks.fire(p, d, "kill", dead);
        } finally {
            Skills.followUp = before;
        }
    }

    // ---- loot

    @SubscribeEvent
    public static void looting(LootingLevelEvent e) {
        if (e.getDamageSource() == null) return;
        ServerPlayer p = real(e.getDamageSource().getEntity());
        if (p != null) e.setLootingLevel(e.getLootingLevel() + (int) Math.round(Perks.sum(p, SoulStore.get(p), "looting")));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void drops(LivingDropsEvent e) {
        ServerPlayer dead = real(e.getEntity());
        if (dead != null) {
            // the grave golem watches over them
            if (Perks.has(dead, SoulStore.get(dead), "keepdrops")) for (ItemEntity i : e.getDrops()) {
                i.setUnlimitedLifetime();
                i.setInvulnerable(true);
                i.setGlowingTag(true);
                i.setTarget(dead.getUUID());
            }
            return;
        }
        ServerPlayer p = real(e.getSource().getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (Perks.has(p, d, "cook")) for (ItemEntity i : e.getDrops()) {
            var inv = new net.minecraft.world.SimpleContainer(i.getItem());
            p.level().getRecipeManager().getRecipeFor(RecipeType.SMOKING, inv, p.level()).ifPresent(r -> {
                ItemStack done = r.getResultItem(p.level().registryAccess()).copy();
                done.setCount(i.getItem().getCount());
                i.setItem(done);
            });
        }
        if (Perks.rules(d).stream().anyMatch(r -> r.acts().stream().anyMatch(a -> a.verb().equals("swallow")))) {
            e.getDrops().removeIf(i -> !(i.getItem().getItem() instanceof SoulCardItem) && swallow(d, i.getItem()));
        }
    }

    private static boolean swallow(SoulData d, ItemStack s) {
        for (ItemStack in : d.belly) if (ItemStack.isSameItemSameTags(in, s)) {
            int more = Math.min(s.getCount(), in.getMaxStackSize() - in.getCount());
            in.grow(more);
            s.shrink(more);
        }
        if (s.isEmpty()) return true;
        if (d.belly.size() >= Combos.BELLY) return false;
        d.belly.add(s.copy());
        return true;
    }

    @SubscribeEvent
    public static void xp(LivingExperienceDropEvent e) {
        ServerPlayer p = real(e.getAttackingPlayer());
        if (p != null) e.setDroppedExperience((int) Math.round(e.getDroppedExperience() * (1 + Perks.sum(p, SoulStore.get(p), "xp") / 100)));
    }

    // ---- moving

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void fall(LivingFallEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        Perks.fire(p, d, "land", null, e.getDistance());
        if (Perks.has(p, d, "nofall")) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        double less = d.live.on("steady", p.level().getGameTime()) ? 100 : Math.min(100, Perks.sum(p, d, "kbres") + (Perks.has(p, d, "nopull") ? 40 : 0));
        if (less != 0) e.setStrength((float) (e.getStrength() * (1 - less / 100)));
    }

    @SubscribeEvent
    public static void jumped(LivingEvent.LivingJumpEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p != null && Perks.has(p, SoulStore.get(p), "climbhunger")) p.causeFoodExhaustion(0.25F);
    }

    // ---- being noticed

    @SubscribeEvent
    public static void visibility(LivingEvent.LivingVisibilityEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || p != e.getEntity()) return;
        double hide = Perks.sum(p, SoulStore.get(p), "hide");
        if (hide != 0) e.modifyVisibility(Math.max(0.05, 1 - Math.min(95, hide) / 100));
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent e) {
        ServerPlayer p = real(e.getNewTarget());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        long now = p.level().getGameTime();
        if (!Perks.any(d)) return;
        if (Perks.takesForDead(p, d, e.getEntity())) {
            e.setCanceled(true);
            return;
        }
        if (d.live.on("decoy", now) && !Skills.isBoss(e.getEntity()) || d.live.on("under", now) || Perks.has(p, d, "piglinfear") && e.getEntity() instanceof AbstractPiglin && e.getEntity().getLastHurtByMob() != p) e.setCanceled(true);
    }

    // ---- attacking

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attack(AttackEntityEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        d.live.charged = p.getAttackStrengthScale(0.5F) > 0.9F;
        if (!Perks.any(d)) return;
        d.live.until.remove("decoy");
        if (d.live.on("ghost", p.level().getGameTime()) || Perks.has(p, d, "noattack")
                || Perks.has(p, d, "carrots") && e.getTarget() instanceof LivingEntity t && (t.getMainHandItem().is(Items.CARROT) || t.getOffhandItem().is(Items.CARROT))) e.setCanceled(true);
    }

    /** The player swings at nothing (told by the client). */
    public static void swing(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        SoulData d = SoulStore.get(p);
        Vanilla.swung(p, d);
        if (p.getAttackStrengthScale(0.5F) < 0.9F) return;
        if (!Perks.any(d)) return;
        LivingEntity prey = Combos.prey(p, d);
        Perks.fire(p, d, "swing", prey != null ? prey : Skills.aimed(p, LivingEntity.class, 14, 0.4, e -> Skills.isFoe(p, e)));
    }

    /** Throwing the loaded blocks uses them up one by one. */
    static void thrown(SoulData d) {
        if (d.live.loaded > 0) d.live.loaded--;
    }

    // ---- shooting

    private static final String BOUNCED = "SoulBounced", COPY = "SoulCopy";

    @SubscribeEvent
    public static void launched(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || e.loadedFromDisk() || !(e.getEntity() instanceof Projectile o) || o.tickCount > 0) return;
        ServerPlayer p = real(o.getOwner());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        double faster = Perks.sum(p, d, "arrowspeed");
        if (faster != 0 && o instanceof AbstractArrow) o.setDeltaMovement(o.getDeltaMovement().scale(1 + faster / 100));
        if (o instanceof AbstractArrow a && Perks.has(p, d, "waterarrow")) Things.add(new Things.Often(p, 200, 1, () -> {
            if (a.isRemoved()) return false;
            // the water would take 40% of the speed every tick
            if (a.isInWater()) a.setDeltaMovement(a.getDeltaMovement().scale(0.98 / 0.6));
            return true;
        }));
        if (o instanceof AbstractArrow a && a.isCritArrow() && !a.getPersistentData().contains(COPY) && p.getMainHandItem().getItem() instanceof BowItem && Perks.has(p, d, "triple")) {
            for (int i = 1; i <= 2; i++) {
                int n = i;
                Things.add(new Things.Later(p, i * 3, q -> {
                    net.minecraft.world.entity.projectile.Arrow b = new net.minecraft.world.entity.projectile.Arrow(q.level(), q);
                    b.getPersistentData().putBoolean(COPY, true);
                    b.shootFromRotation(q, q.getXRot(), q.getYRot(), 0, 2.6F, 3);
                    b.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                    b.addEffect(new MobEffectInstance(n == 1 ? MobEffects.POISON : q.getRandom().nextBoolean() ? MobEffects.HUNGER : MobEffects.MOVEMENT_SLOWDOWN, 80));
                    q.level().addFreshEntity(b);
                    q.level().playSound(null, q, SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 0.7F, 1.3F);
                }));
            }
        }
    }

    @SubscribeEvent
    public static void impact(ProjectileImpactEvent e) {
        Projectile o = e.getProjectile();
        if (o.level().isClientSide) return;
        ServerPlayer p = real(o.getOwner());
        if (p == null || p.level() != o.level()) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        HitResult h = e.getRayTraceResult();
        // the second and third arrow follow so quickly that the first would protect the enemy from them
        if (h instanceof EntityHitResult x && o.getPersistentData().contains(COPY)) x.getEntity().invulnerableTime = 0;
        if (h instanceof EntityHitResult x && x.getEntity() instanceof LivingEntity t && o instanceof AbstractArrow && Conds.isAlly(p, t) && (Perks.has(p, d, "phasearrow") || (o.getId() & 1) == 0 && Perks.has(p, d, "phasearrow.some"))) {
            e.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            return;
        }
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK && o instanceof ThrowableProjectile && !o.getPersistentData().contains(BOUNCED) && Perks.has(p, d, "bounce")) {
            o.getPersistentData().putBoolean(BOUNCED, true);
            Vec3 v = o.getDeltaMovement(), n = Vec3.atLowerCornerOf(b.getDirection().getNormal());
            o.setDeltaMovement(v.subtract(n.scale(2 * v.dot(n))).scale(0.8));
            o.hasImpulse = true;
            o.level().playSound(null, o.getX(), o.getY(), o.getZ(), SoundEvents.SLIME_BLOCK_HIT, SoundSource.PLAYERS, 1, 1.2F);
            e.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            return;
        }
        if (o instanceof ThrownPotion potion && h.getType() != HitResult.Type.MISS && !potion.getItem().is(Items.LINGERING_POTION) && !PotionUtils.getMobEffects(potion.getItem()).isEmpty() && Perks.has(p, d, "fairpotion")) {
            // friends only get the good, enemies only the bad
            for (LivingEntity t : o.level().getEntitiesOfClass(LivingEntity.class, o.getBoundingBox().inflate(4, 2, 4))) {
                boolean friend = t == p || Conds.isAlly(p, t);
                double near = Math.max(0.25, 1 - Math.sqrt(o.distanceToSqr(t)) / 4);
                for (MobEffectInstance m : PotionUtils.getMobEffects(potion.getItem())) {
                    boolean bad = m.getEffect().getCategory() == MobEffectCategory.HARMFUL;
                    // healing hurts the undead and the other way round
                    if (m.getEffect().isInstantenous()) {
                        if (bad != friend) m.getEffect().applyInstantenousEffect(potion, p, t, m.getAmplifier(), near);
                    } else if (bad != friend) {
                        t.addEffect(new MobEffectInstance(m.getEffect(), Math.max(20, (int) (m.getDuration() * near)), m.getAmplifier()), p);
                    }
                }
            }
            o.level().levelEvent(2002, o.blockPosition(), PotionUtils.getColor(potion.getItem()));
            o.discard();
            e.setCanceled(true);
        }
    }

    // ---- using things (both sides: the client has to know how long it takes)

    @SubscribeEvent
    public static void using(LivingEntityUseItemEvent.Tick e) {
        if (!(e.getEntity() instanceof Player p) || p instanceof FakePlayer) return;
        SoulData d = Perks.data(p);
        if (d == null || !Perks.any(d)) return;
        double faster = e.getItem().getItem() instanceof BowItem || e.getItem().getItem() instanceof CrossbowItem ? Perks.sum(p, d, "draw") : e.getItem().isEdible() ? Perks.sum(p, d, "eatspeed") : 0;
        if (faster == 0) return;
        int each = (int) Math.max(1, Math.round(100 / Math.abs(faster)));
        // by the clock, not by what is left: adding a tick back would otherwise come to the same number again and again
        if (p.level().getGameTime() % each == 0) e.setDuration(Math.max(1, e.getDuration() + (faster > 0 ? -1 : 1)));
    }

    @SubscribeEvent
    public static void eaten(LivingEntityUseItemEvent.Finish e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        ItemStack s = e.getItem();
        FoodProperties f = s.getFoodProperties(p);
        Vanilla.eaten(p, d, s, f);
        if (f != null) {
            Perks.fire(p, d, "eat.any", null);
            boolean meat = f.isMeat() || s.is(ItemTags.FISHES);
            double more = Perks.sum(p, d, "meal") + (meat ? Perks.sum(p, d, "meal.meat") : Perks.sum(p, d, "meal.plant")) + (s.is(Items.APPLE) ? Perks.sum(p, d, "meal.apple") : 0);
            int extra = (int) Math.round(f.getNutrition() * more / 100);
            if (extra > 0) p.getFoodData().eat(extra, f.getSaturationModifier());
            else if (extra < 0) p.getFoodData().setFoodLevel(Math.max(1, p.getFoodData().getFoodLevel() + extra));
        }
        if (f != null && (f.isMeat() || s.is(ItemTags.FISHES))) Perks.fire(p, d, "eat.meat", null);
        double share = Perks.sum(p, d, "sharedrink") / 100;
        if (share > 0 && s.is(Items.POTION)) for (LivingEntity o : Acts.friends(p)) for (MobEffectInstance m : PotionUtils.getMobEffects(s)) {
            // for half as long; what works at once works half as well
            if (m.getEffect().isInstantenous()) m.getEffect().applyInstantenousEffect(p, p, o, m.getAmplifier(), share);
            else o.addEffect(new MobEffectInstance(m.getEffect(), Math.max(20, (int) (m.getDuration() * share)), m.getAmplifier()), p);
        }
        if (s.is(Items.HONEY_BOTTLE)) {
            Perks.fire(p, d, "eat.honey", null);
            Combos.honey(p, d);
        }
        if (s.is(Items.ROTTEN_FLESH)) Perks.fire(p, d, "eat.rotten", null);
        if (s.is(ItemTags.FISHES)) Perks.fire(p, d, "eat.fish", null);
        if (s.is(Items.CARROT) || s.is(Items.GOLDEN_CARROT)) Perks.fire(p, d, "eat.carrot", null);
        if (s.is(Items.CHORUS_FRUIT)) Perks.fire(p, d, "eat.chorus", null);
        if (s.is(Items.MUSHROOM_STEW) || s.is(Items.SUSPICIOUS_STEW) || s.is(Items.RABBIT_STEW)) Perks.fire(p, d, "eat.mushroom", null);
        if (s.is(Items.APPLE) || s.is(Items.GOLDEN_APPLE) || s.is(Items.MELON_SLICE) || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Items.CHORUS_FRUIT)
                || s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new net.minecraft.resources.ResourceLocation("forge", "fruits")))) Perks.fire(p, d, "eat.fruit", null);
    }

    /** The night is over. Getting up earlier or being woken by a hit comes with other flags. */
    @SubscribeEvent
    public static void morning(net.minecraftforge.event.entity.player.PlayerWakeUpEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || e.wakeImmediately() || e.updateLevel() || !p.isSleepingLongEnough()) return;
        Perks.fire(p, SoulStore.get(p), "morning", null);
    }

    @SubscribeEvent
    public static void blocked(ShieldBlockEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d)) return;
        Perks.fire(p, d, "block", e.getDamageSource().getEntity() instanceof LivingEntity l && l != p ? l : null);
        if (p.getRandom().nextDouble() * 100 < Perks.sum(p, d, "shieldsave")) e.setShieldTakesDamage(false);
    }

    // ---- effects

    @SubscribeEvent
    public static void mayAffect(MobEffectEvent.Applicable e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || p != e.getEntity() || e.getEffectInstance() == null || e.getEffectInstance().getEffect().getCategory() != MobEffectCategory.HARMFUL) return;
        SoulData d = SoulStore.get(p);
        if (!Perks.any(d) || isOwn(p)) return;
        MobEffectInstance x = e.getEffectInstance();
        if (x.getEffect() == MobEffects.POISON && Perks.has(p, d, "immune.poison") || x.getEffect() == MobEffects.WITHER && Perks.has(p, d, "immune.wither")
                || p.getRandom().nextDouble() * 100 < Perks.sum(p, d, "nobad")) e.setResult(Event.Result.DENY);
    }

    /** True while a card itself gives the player an effect: its drawbacks are not to be blocked, its boons not stretched twice. */
    private static boolean isOwn(ServerPlayer p) {
        return Perks.acting > 0;
    }

    @SubscribeEvent
    public static void affected(MobEffectEvent.Added e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || p != e.getEntity() || Perks.acting > 0) return;
        SoulData d = SoulStore.get(p);
        MobEffectInstance x = e.getEffectInstance();
        if (!Perks.any(d) || x.isInfiniteDuration() || x.getDuration() < 60 || x.isAmbient()) return;
        boolean bad = x.getEffect().getCategory() == MobEffectCategory.HARMFUL;
        double more = Perks.sum(p, d, bad ? "debuff" : "buff");
        if (more != 0) x.duration = (int) Math.max(20, x.getDuration() * (1 + Math.max(-90, more) / 100));
        if (bad) Things.add(new Things.Later(p, 1, q -> Perks.fire(q, SoulStore.get(q), "cursed", null)));
    }

    // ---- blocks

    @SubscribeEvent
    public static void speed(PlayerEvent.BreakSpeed e) {
        if (e.getEntity() instanceof FakePlayer) return;
        Player p = e.getEntity();
        SoulData d = Perks.data(p);
        if (d == null || !Perks.any(d)) return;
        BlockState s = e.getState();
        double more = Perks.sum(p, d, "dig");
        if (s.is(BlockTags.LEAVES)) more += Perks.sum(p, d, "dig.leaf");
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) more += Perks.sum(p, d, "dig.wood");
        if (s.is(Tags.Blocks.ORES)) more += Perks.sum(p, d, "dig.ore");
        else if (s.is(BlockTags.MINEABLE_WITH_PICKAXE)) more += Perks.sum(p, d, "dig.stone");
        if (more != 0) e.setNewSpeed((float) (e.getNewSpeed() * (1 + more / 100)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dig(BlockEvent.BreakEvent e) {
        ServerPlayer p = real(e.getPlayer());
        if (p == null || p.getAbilities().instabuild) return;
        SoulData d = SoulStore.get(p);
        BlockState s = e.getState();
        if (s.is(Tags.Blocks.ORES)) d.lastOre = s.getBlock();
        if (!Perks.any(d)) return;
        if (s.is(BlockTags.LEAVES)) Perks.fire(p, d, "break.leaf", null);
        if (s.is(Tags.Blocks.ORES)) for (Rule r : Perks.rules(d)) if (r.trigger().equals("break.ore") && Perks.once(r, p, d, null)) Acts.moreOre(p, s, e.getPos());
        if (s.getBlock() instanceof CropBlock c && c.isMaxAge(s)) for (Rule r : Perks.rules(d)) if (r.trigger().equals("break.crop")) {
            var pos = e.getPos().immutable();
            Things.add(new Things.Later(p, 2, q -> {
                ItemStack seed = c.getCloneItemStack(q.level(), pos, s);
                int slot = Skills.find(q, i -> i.is(seed.getItem()));
                BlockState young = c.getStateForAge(0);
                if (!q.level().getBlockState(pos).isAir() || !young.canSurvive(q.level(), pos)) return;
                // the seed comes from the pocket, or from the harvest lying there
                if (slot >= 0) {
                    q.getInventory().getItem(slot).shrink(1);
                } else {
                    List<ItemEntity> there = q.level().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5), i -> i.getItem().is(seed.getItem()));
                    if (there.isEmpty()) return;
                    ItemStack rest = there.get(0).getItem().copy();
                    rest.shrink(1);
                    if (rest.isEmpty()) there.get(0).discard();
                    else there.get(0).setItem(rest);
                }
                q.level().setBlockAndUpdate(pos, young);
            }));
        }
    }

    // ---- trading

    /** Offers with a price of ours: the price then, and how much of it is ours. */
    private static final java.util.Map<MerchantOffer, int[]> PRICES = new java.util.WeakHashMap<>();

    /** Better prices for friends of the far lands, worse ones for those who smell. */
    @SubscribeEvent
    public static void trade(PlayerContainerEvent.Open e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || !(e.getContainer() instanceof MerchantMenu m)) return;
        SoulData d = SoulStore.get(p);
        double less = Perks.sum(p, d, "price") - (d.live.on("grudge", p.level().getGameTime()) ? 25 : 0);
        if (less == 0 && PRICES.isEmpty()) return;
        // after the villager has worked out its own prices and sent them
        Things.add(new Things.Later(p, 1, q -> {
            if (q.containerMenu != m) return;
            for (MerchantOffer o : m.getOffers()) {
                // villagers forget special prices when the window closes, travelling traders don't: take back the last one first
                int[] last = PRICES.remove(o);
                if (last != null && o.getSpecialPriceDiff() == last[0]) o.addToSpecialPriceDiff(last[1]);
                if (less == 0) continue;
                int n = (int) Math.round(o.getBaseCostA().getCount() * less / 100);
                if (n == 0 && less != 0 && o.getBaseCostA().getCount() > 1) n = less > 0 ? 1 : -1;
                o.addToSpecialPriceDiff(-n);
                if (n != 0) PRICES.put(o, new int[]{o.getSpecialPriceDiff(), n});
            }
            q.sendMerchantOffers(m.containerId, m.getOffers(), m.getTraderLevel(), m.getTraderXp(), m.showProgressBar(), m.canRestock());
        }));
    }

    @SubscribeEvent
    public static void traded(TradeWithVillagerEvent e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null) return;
        Perks.fire(p, SoulStore.get(p), "trade", null);
    }

    /** Some just want to be talked to: their card. */
    @SubscribeEvent
    public static void talk(PlayerInteractEvent.EntityInteract e) {
        ServerPlayer p = real(e.getEntity());
        if (p == null || !(e.getTarget() instanceof LivingEntity t)) return;
        Card c = Card.byMob(t.getType());
        if (c != null && c.source == Card.Source.TALK) Souls.onFriend(p, t);
    }
}
