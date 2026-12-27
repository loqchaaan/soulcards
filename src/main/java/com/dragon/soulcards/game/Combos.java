package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What two cards do together, decided in mob-traits (コンボ・ごほうび・共鳴の案). Called from where the cards themselves are at
 * work. A combo is found the first time it does something.
 */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
final class Combos {
    private Combos() {}

    private static void found(ServerPlayer p, SoulData d, Combo c) {
        Skills.discover(p, d, c);
    }

    private static long now(ServerPlayer p) {
        return p.level().getGameTime();
    }

    private static void sound(ServerPlayer p, Vec3 at, SoundEvent s, float loud, float pitch) {
        p.level().playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, loud, pitch);
    }

    private static void tell(ServerPlayer p, String key, ChatFormatting color, Object... args) {
        Souls.tell(p, Component.translatable("message.soulcards." + key, args).withStyle(color));
    }

    private static void line(ServerLevel level, ParticleOptions what, Vec3 from, Vec3 to) {
        int n = (int) Math.max(4, from.distanceTo(to) * 4);
        for (int i = 0; i <= n; i++) {
            Vec3 v = from.lerp(to, i / (double) n);
            level.sendParticles(what, v.x, v.y, v.z, 1, 0.02, 0.02, 0.02, 0);
        }
    }

    /** Enemies around a place, the nearest first. */
    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double range, LivingEntity not) {
        List<LivingEntity> out = new ArrayList<>(Acts.foes(p, at, range));
        out.removeIf(e -> e == not);
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        return out;
    }

    private static boolean give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
        return true;
    }

    // ---- enderman

    /** Creeper: the place left behind blows up a second later. */
    static void leftBehind(ServerPlayer p, SoulData d, Vec3 from) {
        if (!d.has(Combo.LEFT_BEHIND)) return;
        sound(p, from, SoundEvents.CREEPER_PRIMED, 1, 1.2F);
        Things.add(new Things.Later(p, 20, q -> Skills.boom(q, from.add(0, 0.8, 0), 3, 8, false)) {
            @Override
            void during(ServerPlayer q) {
                if (left % 2 == 0) level.sendParticles(ParticleTypes.SMOKE, from.x, from.y + 0.8, from.z, 3, 0.25, 0.5, 0.25, 0.01);
            }
        });
        found(p, d, Combo.LEFT_BEHIND);
    }

    /** Ender dragon: crouching leads back to the crystal, however far the player looks. Null = not now. */
    static Vec3 home(ServerPlayer p, SoulData d) {
        if (!d.has(Combo.HOMECOMING) || !p.isShiftKeyDown()) return null;
        AABB box = p.getBoundingBox().move(p.position().scale(-1));
        for (Vanilla.Crystal c : Things.each(Vanilla.Crystal.class, p)) {
            if (c.level != p.level() || c.at.distanceTo(p.position()) > 64) continue;
            for (int i = 0; i < 16; i++) {
                double w = Math.PI / 4 * i, far = i < 8 ? 1.5 : 2.5;
                Vec3 to = Things.ground(c.level, c.at.add(Math.cos(w) * far, 0, Math.sin(w) * far));
                if (Math.abs(to.y - c.at.y) < 4 && p.level().noCollision(p, box.move(to))) return to;
            }
        }
        return null;
    }

    static void cameHome(ServerPlayer p, SoulData d) {
        found(p, d, Combo.HOMECOMING);
    }

    // ---- hits

    /** For the next hit only: how much more it does (1 = twice as much). */
    static double once(ServerPlayer p, SoulData d) {
        return d.live.on("shed", now(p)) && d.has(Combo.WOLF_IN_WOOL) ? 1 : 0;
    }

    /** Sheep and wolf: the wool is gone. */
    static void shed(ServerPlayer p, SoulData d) {
        if (!d.has(Combo.WOLF_IN_WOOL)) return;
        d.live.set("shed", now(p), 3);
        sound(p, p.position(), SoundEvents.WOLF_GROWL, 1, 0.9F);
        tell(p, "shed", ChatFormatting.GREEN);
    }

    /** Frozen by the gorgon's look, until when. */
    private static final Map<LivingEntity, Long> STATUES = new WeakHashMap<>();

    /** Gorgon and icy spider: the stone is ice through and through. */
    static void statue(ServerPlayer p, SoulData d, LivingEntity t, int ticks) {
        if (!d.has(Combo.FROST_STATUE) || !Passives.isStunned(t)) return;
        STATUES.put(t, now(p) + ticks);
        if (t.canFreeze()) t.setTicksFrozen(t.getTicksRequiredToFreeze() + ticks);
        Things.puff(p.serverLevel(), "ice", t.getBoundingBox().getCenter(), 30, 0.4);
        sound(p, t.position(), SoundEvents.PLAYER_HURT_FREEZE, 1, 0.8F);
    }

    private static final ParticleOptions ICE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());

    /** A hit of the player got through (not one of the cards themselves). */
    static void hit(ServerPlayer p, SoulData d, LivingEntity t, float amount, String how) {
        long now = now(p);
        if (how.equals("snowball")) steam(p, d, t);
        if (!how.equals("melee")) return;
        if (d.live.until.remove("shed") != null && d.has(Combo.WOLF_IN_WOOL)) {
            sound(p, t.position(), SoundEvents.WOLF_AMBIENT, 1, 0.8F);
            found(p, d, Combo.WOLF_IN_WOOL);
        }
        Long until = STATUES.remove(t);
        if (until != null && now <= until && d.has(Combo.FROST_STATUE)) {
            p.serverLevel().sendParticles(ICE, t.getX(), t.getY(0.5), t.getZ(), 60, t.getBbWidth() / 2, t.getBbHeight() / 3, t.getBbWidth() / 2, 0.1);
            sound(p, t.position(), SoundEvents.GLASS_BREAK, 1.5F, 0.8F);
            for (LivingEntity e : near(p, t.getBoundingBox().getCenter(), 3, t)) Skills.freshDamage(p, e, amount / 2);
            found(p, d, Combo.FROST_STATUE);
        }
        if (d.has(Combo.TWO_LOADS) && bag(d) > 0 && Vanilla.share("packatk", p, d.live, now) >= 0.5) found(p, d, Combo.TWO_LOADS);
    }

    /** Snow golem and magma cube: snow on someone who burns. */
    private static void steam(ServerPlayer p, SoulData d, LivingEntity t) {
        if (!d.has(Combo.STEAM) || !t.isOnFire()) return;
        t.clearFire();
        Vec3 at = t.getBoundingBox().getCenter();
        p.serverLevel().sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 50, 1.2, 0.6, 1.2, 0.05);
        sound(p, at, SoundEvents.FIRE_EXTINGUISH, 1.5F, 0.8F);
        List<LivingEntity> all = near(p, at, 3, t);
        if (Things.mayHit(p, t)) all.add(t);
        for (LivingEntity e : all) {
            Skills.freshDamage(p, e, 6);
            if (e.isAlive()) Vanilla.loseSight(p, e, 4);
        }
        found(p, d, Combo.STEAM);
    }

    // ---- donkey and mule

    static int bag(SoulData d) {
        int n = 0;
        for (int i = 0; i < d.bag.getContainerSize(); i++) if (!d.bag.getItem(i).isEmpty()) n++;
        return n;
    }

    // ---- rabbit and turtle

    /** After five seconds of rest the hops need none for a while. */
    static void beforeHop(ServerPlayer p, SoulData d) {
        long now = now(p);
        if (!d.has(Combo.HARE_AND_TORTOISE) || !d.live.on("rested", now)) return;
        boolean waited = false;
        for (Rule r : Combo.HARE_AND_TORTOISE.a.rules) if (r.trigger().equals("sidestep") && d.cooldown(r.key(), now) > 0) {
            d.startCooldown(r.key(), now, 0);
            waited = true;
        }
        if (!waited) return;
        Souls.syncState(p);
        found(p, d, Combo.HARE_AND_TORTOISE);
    }

    // ---- cow and witch

    /** Milk takes only the bad effects. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void milk(MobEffectEvent.Remove e) {
        ServerPlayer p = Events.real(e.getEntity());
        if (p == null || p != e.getEntity() || e.getEffect() == null || e.getEffect().getCategory() == MobEffectCategory.HARMFUL || !p.isUsingItem() || !p.getUseItem().is(Items.MILK_BUCKET)) return;
        SoulData d = SoulStore.get(p);
        if (!d.has(Combo.WITCH_MILK)) return;
        e.setCanceled(true);
        // the game is still going through the effects
        Things.add(new Things.Later(p, 1, q -> found(q, SoulStore.get(q), Combo.WITCH_MILK)));
    }

    // ---- piglin and wandering trader

    /** A whole block of gold in the hand: how often the piglins give something for it. 0 = no such deal. */
    static int deal(ServerPlayer p, SoulData d, ItemStack s) {
        return d.has(Combo.BLACK_MARKET) && s.is(Items.GOLD_BLOCK) ? 12 : 0;
    }

    static void dealt(ServerPlayer p, SoulData d) {
        found(p, d, Combo.BLACK_MARKET);
    }

    // ---- squid and glow squid

    static void inked(ServerPlayer p, LivingEntity e) {
        SoulData d = SoulStore.get(p);
        if (!d.has(Combo.GLOWING_INK) || !(e instanceof Mob) || Skills.isBoss(e)) return;
        Acts.effect(p, e, MobEffects.GLOWING, 8, 0);
        found(p, d, Combo.GLOWING_INK);
    }

    // ---- frog and magma cube

    static void gulped(ServerPlayer p, SoulData d, LivingEntity eaten, boolean burning) {
        if (!burning || eaten.isAlive() || !d.has(Combo.FROGLIGHT)) return;
        var biome = p.level().getBiome(p.blockPosition());
        give(p, new ItemStack(biome.is(BiomeTags.SPAWNS_COLD_VARIANT_FROGS) ? Items.VERDANT_FROGLIGHT : biome.is(BiomeTags.SPAWNS_WARM_VARIANT_FROGS) ? Items.PEARLESCENT_FROGLIGHT : Items.OCHRE_FROGLIGHT));
        sound(p, p.position(), SoundEvents.FROGLIGHT_PLACE, 1, 1);
        found(p, d, Combo.FROGLIGHT);
    }

    // ---- warden and bat

    /** The shock wave has hit these: it comes back to someone near them. */
    static void echo(ServerPlayer p, SoulData d, List<LivingEntity> hit, float damage) {
        if (hit.isEmpty() || !d.has(Combo.ECHO)) return;
        LivingEntity last = hit.get(hit.size() - 1);
        Vec3 from = last.getBoundingBox().getCenter();
        LivingEntity next = near(p, from, 10, null).stream().filter(e -> !hit.contains(e)).findFirst().orElse(null);
        if (next == null) return;
        Things.add(new Things.Later(p, 6, q -> {
            if (!next.isAlive() || next.level() != q.level()) return;
            Vec3 to = next.getBoundingBox().getCenter();
            line(q.serverLevel(), ParticleTypes.SCULK_SOUL, from, to);
            q.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, to.x, to.y, to.z, 1, 0, 0, 0, 0);
            sound(q, to, SoundEvents.WARDEN_SONIC_BOOM, 1.2F, 1.5F);
            boolean before = Skills.followUp;
            Skills.followUp = true;
            try {
                next.invulnerableTime = 0;
                next.hurt(q.damageSources().sonicBoom(q), damage / 2);
            } finally {
                Skills.followUp = before;
            }
            found(q, SoulStore.get(q), Combo.ECHO);
        }));
    }

    // ---- ghast and blaze

    /** Two balls of fire fly along with what was sent back. */
    static void threefold(ServerPlayer p, SoulData d, Vec3 from, Vec3 way) {
        if (!d.has(Combo.THREEFOLD) || way.lengthSqr() < 0.0001) return;
        Vec3 v = way.normalize().scale(1.2);
        for (double turn : new double[]{-0.1, 0.1}) {
            double c = Math.cos(turn), s = Math.sin(turn);
            Things.add(new Things.Bolt(p, from, new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c), "fire", 5, 1));
        }
        sound(p, from, SoundEvents.BLAZE_SHOOT, 1, 1.2F);
        found(p, d, Combo.THREEFOLD);
    }

    // ---- zombie villager and villager

    /** A bad effect is over by itself. */
    @SubscribeEvent
    public static void cured(MobEffectEvent.Expired e) {
        ServerPlayer p = Events.real(e.getEntity());
        if (p == null || p != e.getEntity() || e.getEffectInstance() == null || e.getEffectInstance().getEffect().getCategory() != MobEffectCategory.HARMFUL) return;
        // the game is still going through the effects
        Things.add(new Things.Later(p, 1, q -> {
            SoulData d = SoulStore.get(q);
            if (!q.isAlive() || !d.has(Combo.THANKS) || d.cooldown(Combo.THANKS.id, now(q)) > 0) return;
            d.startCooldown(Combo.THANKS.id, now(q), 24000);
            q.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 6000));
            sound(q, q.position(), SoundEvents.VILLAGER_CELEBRATE, 1, 1);
            tell(q, "thanks", ChatFormatting.GREEN);
            Souls.syncState(q);
            found(q, d, Combo.THANKS);
        }));
    }

    // ---- axolotl and zombie

    static void gotUp(ServerPlayer p) {
        SoulData d = SoulStore.get(p);
        if (!p.isAlive() || !d.has(Combo.GETTING_UP)) return;
        boolean any = false;
        for (LivingEntity e : near(p, p.position(), 8, null)) {
            if (!(e instanceof Mob) || Skills.isBoss(e)) continue;
            Acts.scare(p, e, 80);
            any = true;
        }
        sound(p, p.position(), SoundEvents.ZOMBIE_AMBIENT, 1.5F, 0.6F);
        if (any) found(p, d, Combo.GETTING_UP);
    }

    // ---- dolphin and cod

    /** The third quick catch in a row is a treasure. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void fished(ItemFishedEvent e) {
        ServerPlayer p = Events.real(e.getEntity());
        if (p == null) return;
        SoulData d = SoulStore.get(p);
        Live v = d.live;
        v.fishRow = v.quick ? v.fishRow + 1 : 1;
        if (!d.has(Combo.DRIVE) || v.fishRow < 3) return;
        v.fishRow = 0;
        var hook = e.getHookEntity();
        Vec3 at = hook.position();
        // the game throws what is on its own list: that comes to nothing, the treasure flies instead
        for (ItemStack s : e.getDrops()) s.setCount(0);
        for (ItemStack s : p.server.getLootData().getLootTable(BuiltInLootTables.FISHING_TREASURE).getRandomItems(new LootParams.Builder(p.serverLevel())
                .withParameter(LootContextParams.ORIGIN, at).withParameter(LootContextParams.TOOL, p.getMainHandItem()).withParameter(LootContextParams.THIS_ENTITY, hook).withLuck(p.getLuck()).create(LootContextParamSets.FISHING))) {
            ItemEntity i = new ItemEntity(p.level(), at.x, at.y, at.z, s);
            Vec3 way = p.position().subtract(at);
            i.setDeltaMovement(way.x * 0.1, way.y * 0.1 + Math.sqrt(way.length()) * 0.08, way.z * 0.1);
            p.level().addFreshEntity(i);
        }
        sound(p, p.position(), SoundEvents.DOLPHIN_PLAY, 1, 1);
        found(p, d, Combo.DRIVE);
    }

    // ---- terrapin and lobster

    static void slideHit(ServerPlayer p, SoulData d, LivingEntity t) {
        if (!d.has(Combo.SHELL_AND_CLAWS) || d.slideHit.size() > 3) return;
        Things.add(new Things.Later(p, 5, q -> {
            if (!t.isAlive()) return;
            Skills.freshDamage(q, t, 4);
            sound(q, t.position(), SoundEvents.TURTLE_EGG_CRACK, 1, 1.5F);
            Things.puff(q.serverLevel(), "fang", t.getBoundingBox().getCenter(), 8, 0.2);
            found(q, SoulStore.get(q), Combo.SHELL_AND_CLAWS);
        }));
    }

    // ---- sugar glider and dropbear

    /** Gliding over someone from high enough: down on them. */
    private static void ambush(ServerPlayer p, SoulData d, long now) {
        Live v = d.live;
        if (p.onGround() || p.isInWater() || p.isPassenger() || p.getAbilities().flying || p.isFallFlying() || p.onClimbable() || v.top == Live.NEVER) v.top = p.getY();
        v.top = Math.max(v.top, p.getY());
        if (v.top - p.getY() < 0.5 || v.on("dive", now) || d.cooldown(Combo.AMBUSH.id, now) > 0 || !Perks.has(p, d, "glide")) return;
        double top = v.top;
        LivingEntity t = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(0.6, 0, 0.6).expandTowards(0, -12, 0), e -> Skills.isFoe(p, e) && e.getY() < p.getY() && top - e.getY() - e.getBbHeight() >= 4 && p.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
        if (t == null) return;
        // three hearts from four blocks, eight from twelve
        double high = top - t.getY() - t.getBbHeight();
        float damage = (float) Math.min(16, 6 + (high - 4) * 1.25);
        d.startCooldown(Combo.AMBUSH.id, now, 200);
        v.set("dive", now, 1.5);
        p.removeEffect(MobEffects.SLOW_FALLING);
        sound(p, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
        Things.add(new Things.Often(p, 30, 1, () -> {
            ServerPlayer q = p.server.getPlayerList().getPlayer(p.getUUID());
            if (q == null || !q.isAlive() || !t.isAlive()) return false;
            Vec3 way = t.position().subtract(q.position());
            if (q.getBoundingBox().inflate(0.6, 1, 0.6).intersects(t.getBoundingBox())) {
                Skills.freshDamage(q, t, damage);
                q.resetFallDistance();
                Acts.push(q, new Vec3(0, 0.3, 0));
                q.serverLevel().sendParticles(ParticleTypes.CLOUD, t.getX(), t.getY() + 0.2, t.getZ(), 20, 0.5, 0.1, 0.5, 0.05);
                sound(q, t.position(), SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.7F);
                SoulStore.get(q).live.until.remove("dive");
                found(q, SoulStore.get(q), Combo.AMBUSH);
                return false;
            }
            if (q.onGround() || way.y > 0.5) return false;
            Acts.push(q, new Vec3(Math.max(-0.3, Math.min(0.3, way.x)), -1.5, Math.max(-0.3, Math.min(0.3, way.z))));
            return true;
        }));
        Souls.syncState(p);
    }

    // ---- grizzly bear and bee

    static void honey(ServerPlayer p, SoulData d) {
        if (!d.has(Combo.HONEY_THIEF) || d.cooldown(Combo.HONEY_THIEF.id, now(p)) > 0) return;
        d.startCooldown(Combo.HONEY_THIEF.id, now(p), 400);
        for (int i = 0; i < 3; i++) Things.add(new Things.Pal(p, p.position().add(Math.cos(i * 2.1) * 1.2, 1.4, Math.sin(i * 2.1) * 1.2), "bee", 160, 2));
        sound(p, p.position(), SoundEvents.BEE_LOOP_AGGRESSIVE, 1, 1);
        Souls.syncState(p);
        found(p, d, Combo.HONEY_THIEF);
    }

    // ---- obsidian monolith and rattled

    /** An arrow has hit: lightning from the pillar, and on to one more. */
    static void arrow(ServerPlayer p, SoulData d, LivingEntity t) {
        if (!d.has(Combo.LIGHTNING_ROD)) return;
        Things.Zone pillar = Things.each(Things.Zone.class, p).stream().filter(z -> z.is("monolith") && z.level == t.level()).findFirst().orElse(null);
        if (pillar == null) return;
        Vec3 from = pillar.at.add(0, 3, 0), to = t.getBoundingBox().getCenter();
        line(p.serverLevel(), ParticleTypes.ELECTRIC_SPARK, from, to);
        sound(p, to, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6F, 1.6F);
        LivingEntity next = near(p, to, 5, t).stream().findFirst().orElse(null);
        if (t.isAlive()) Skills.freshDamage(p, t, 4);
        if (next != null) {
            line(p.serverLevel(), ParticleTypes.ELECTRIC_SPARK, to, next.getBoundingBox().getCenter());
            Skills.freshDamage(p, next, 4);
        }
        found(p, d, Combo.LIGHTNING_ROD);
    }

    // ---- rhino and lyrebird

    /** The horn is dry: once per potion there is a drop more. */
    static void hornUsed(ServerPlayer p, SoulData d) {
        if (d.hornHits > 0 || d.hornEchoed || !d.has(Combo.LAST_DROP)) return;
        d.hornEchoed = true;
        d.hornHits = 1;
        d.hornDry = Math.max(d.hornDry, now(p) + 200);
        p.serverLevel().sendParticles(ParticleTypes.NOTE, p.getX(), p.getY() + 2.1, p.getZ(), 5, 0.4, 0.2, 0.4, 1);
        sound(p, p.position(), SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.8F, 1.2F);
        tell(p, "horn", ChatFormatting.LIGHT_PURPLE, d.horn.getEffect().getDisplayName(), 1);
        found(p, d, Combo.LAST_DROP);
    }

    // ---- fly and crimson mosquito

    static void killed(ServerPlayer p, SoulData d, LivingEntity dead) {
        if (dead.getMobType() != MobType.UNDEAD || !d.has(Combo.HELL_HATCH) || d.bloodFull()) return;
        d.blood = d.bloodMax();
        Things.puff(p.serverLevel(), "wart", dead.getBoundingBox().getCenter(), 25, 0.4);
        p.playNotifySound(SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 1, 0.7F);
        tell(p, "blood_full", ChatFormatting.RED);
        Souls.syncState(p);
        found(p, d, Combo.HELL_HATCH);
    }

    // ---- catfish and pigeon

    /** A full belly goes home by itself. */
    private static void mail(ServerPlayer p, SoulData d, long now) {
        if (d.belly.size() < BELLY || d.cooldown(Combo.BOTTOMLESS_MAIL.id, now) > 0) return;
        boolean any = false;
        for (ItemStack s : d.belly) any |= Acts.sendHome(p, s);
        d.belly.removeIf(ItemStack::isEmpty);
        if (!any) {
            // no chest there, or it is full: asks again in a minute
            d.startCooldown(Combo.BOTTOMLESS_MAIL.id, now, 1200);
            tell(p, "stash_home", ChatFormatting.RED);
            return;
        }
        d.startCooldown(Combo.BOTTOMLESS_MAIL.id, now, 6000);
        tell(p, "mailed", ChatFormatting.GREEN);
        sound(p, p.position(), SoundEvents.PARROT_FLY, 1, 1);
        Souls.syncState(p);
        found(p, d, Combo.BOTTOMLESS_MAIL);
    }

    /** Kinds of things that fit into the catfish. */
    static final int BELLY = 27;

    // ---- black beast and beast head

    /** Marked prey is bitten from afar as well. */
    static LivingEntity prey(ServerPlayer p, SoulData d) {
        if (!d.has(Combo.WOLF_MAW)) return null;
        return Skills.aimed(p, LivingEntity.class, 24, 0.4, e -> e.getId() == d.live.preyId && Skills.isFoe(p, e));
    }

    /** How long this rule has to wait: the jaws only half as long after the prey. */
    static int wait(ServerPlayer p, SoulData d, Rule r, LivingEntity t) {
        if (r.card() != Combo.WOLF_MAW.b || t == null || t.getId() != d.live.preyId || !d.has(Combo.WOLF_MAW)) return r.cooldown();
        found(p, d, Combo.WOLF_MAW);
        return r.cooldown() / 2;
    }

    // ---- mutant creeper and its minion

    static void parent(ServerPlayer p, SoulData d, Card c) {
        if (c != Combo.PARENT_AND_CHILD.a || !d.has(Combo.PARENT_AND_CHILD)) return;
        for (int i = 0; i < 3; i++) {
            int n = i;
            Things.add(new Things.Later(p, 8 + i * 5, q -> {
                List<LivingEntity> foes = near(q, q.position(), 7, null);
                double w = Math.PI * 2 / 3 * n + q.getRandom().nextDouble();
                Vec3 at = foes.isEmpty() ? q.position().add(Math.cos(w) * 3, 0.4, Math.sin(w) * 3) : foes.get(n % foes.size()).position().add(0, 0.4, 0);
                Skills.boom(q, at, 2, 6, false);
            }));
        }
        found(p, d, Combo.PARENT_AND_CHILD);
    }

    // ---- fire dragon and ice dragon

    private record Breath(String kind, long time) {}
    private static final Map<LivingEntity, Breath> BREATH = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> CRACKED = new WeakHashMap<>();

    static void breathed(ServerPlayer p, SoulData d, Card c, LivingEntity t, String kind) {
        if (c != Combo.CRACKED.a && c != Combo.CRACKED.b || !d.has(Combo.CRACKED) || !t.isAlive()) return;
        long now = now(p);
        Breath last = BREATH.put(t, new Breath(kind, now));
        if (last == null || last.kind.equals(kind) || now - last.time > 100) return;
        if (now >= CRACKED.getOrDefault(t, 0L)) sound(p, t.position(), SoundEvents.GLASS_BREAK, 1, 0.6F);
        CRACKED.put(t, now + 100);
        p.serverLevel().sendParticles(ICE, t.getX(), t.getY(0.5), t.getZ(), 12, 0.3, 0.4, 0.3, 0.05);
        found(p, d, Combo.CRACKED);
    }

    /** By how much everyone hurts this one more: 1 = as always. */
    static float cracked(LivingEntity t) {
        if (CRACKED.isEmpty()) return 1;
        return t.level().getGameTime() < CRACKED.getOrDefault(t, 0L) ? Skills.isBoss(t) ? 1.15F : 1.3F : 1;
    }

    // ---- every tick

    static void tick(ServerPlayer p, SoulData d) {
        long now = now(p);
        Live v = d.live;
        if (d.has(Combo.HARE_AND_TORTOISE) && v.still >= 100) {
            if (v.still == 100) {
                tell(p, "rested", ChatFormatting.GREEN);
                p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
            }
            v.set("rested", now, 10);
        }
        if (d.has(Combo.AMBUSH)) ambush(p, d, now);
        else v.top = Live.NEVER;
        if (now % 20 == 0 && d.has(Combo.BOTTOMLESS_MAIL)) mail(p, d, now);
    }
}
