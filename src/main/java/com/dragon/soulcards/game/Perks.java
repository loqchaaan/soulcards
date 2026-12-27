package com.dragon.soulcards.game;

import com.dragon.soulcards.client.ClientSoul;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.FrostWalkerEnchantment;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The listed cards ({@link Rule}) at work: what is always on, and when something is triggered.
 * Numbers follow the rules shared by all cards: only the highest damage bonus counts (at most +50%, single prepared hits
 * more), general protection adds up to at most 40%, healing is limited in {@link Skills#heal}.
 */
public final class Perks {
    private Perks() {}

    /** More than 0 while a card is doing something. */
    static int acting;
    /** For the tests: hears of every rule that did something. */
    static java.util.function.Consumer<Rule> watcher = r -> {};

    /** The data of this player on either side; on the client only the own player has any. */
    static SoulData data(Player p) {
        if (p instanceof ServerPlayer s) return SoulStore.get(s);
        return p.isLocalPlayer() ? ClientSoul.DATA : null;
    }

    static List<Rule> rules(SoulData d) {
        List<Rule> out = new ArrayList<>();
        for (Card c : d.slots) if (c != null) out.addAll(c.rules);
        return out;
    }

    static boolean any(SoulData d) {
        for (Card c : d.slots) if (c != null && !c.rules.isEmpty()) return true;
        return false;
    }

    // ---- always-on values

    /** Adds up all values of this name whose conditions hold, with the level of their cards. */
    public static double sum(Player p, SoulData d, String stat, LivingEntity t) {
        double out = 0;
        for (Card c : d.slots) if (c != null) for (Rule r : c.rules) for (Rule.Stat s : r.stats())
            if (s.name().equals(stat) && Conds.all(r, p, d, t)) out += s.value() * Conds.scale(r, p, d, t);
        return out;
    }

    public static double sum(Player p, SoulData d, String stat) {
        return sum(p, d, stat, null);
    }

    public static boolean has(Player p, SoulData d, String stat) {
        for (Card c : d.slots) if (c != null) for (Rule r : c.rules) for (Rule.Stat s : r.stats()) if (s.name().equals(stat) && r.scale(d.level(c)) != 0 && Conds.all(r, p, d, null)) return true;
        return false;
    }

    // ---- damage dealt

    /** best = the highest bonus of the cards made by hand (1 = none). Returns the new amount. */
    static float attack(ServerPlayer p, SoulData d, LivingEntity t, float amount, double best, boolean shot) {
        Live v = d.live;
        long now = p.level().getGameTime();
        double up = best - 1, once = 0, down = 1, flat = 0, pierce = Acts.isBroken(t) ? 0.4 : 0;
        up = Math.max(up, Resonances.attack(p, d, t));
        if (!shot) once = Combos.once(p, d);
        double missing = 1 - p.getHealth() / p.getMaxHealth();
        for (Rule r : rules(d)) for (Rule.Stat s : r.stats()) {
            String n = s.name();
            if (!switch (n) {
                case "atk", "lowatk", "atkally", "burst", "heightatk", "flat", "pierce", "streakpierce", "packatk", "streamatk", "hungeratk", "awakeatk", "sickatk", "hopatk", "wallweak" -> !shot;
                case "shot", "farshot" -> shot;
                case "growth", "rage" -> true;
                default -> false;
            } || !Conds.all(r, p, d, t)) continue;
            double x = s.value() * Conds.scale(r, p, d, t) / 100;
            switch (n) {
                case "atk", "shot" -> {
                    if (x > 0) up = Math.max(up, x);
                    else down *= 1 + x;
                }
                case "lowatk" -> up = Math.max(up, x * missing);
                case "atkally" -> up = Math.max(up, x * Math.min(4, Conds.meet(p, d, now).allies));
                case "growth" -> up = Math.max(up, x * Math.min(30, p.experienceLevel) / 30);
                case "rage" -> up = Math.max(up, x * v.rage);
                case "farshot" -> up = Math.max(up, x * Math.min(1, Math.max(0, t.distanceTo(p) - 5) / 15));
                case "burst" -> once = Math.max(once, x);
                case "packatk", "streamatk", "hungeratk", "awakeatk", "sickatk" -> up = Math.max(up, x * Vanilla.share(n, p, v, now));
                case "hopatk" -> once = Math.max(once, x * Vanilla.share(n, p, v, now));
                case "wallweak" -> down *= v.throughWall ? 1 + x : 1;
                case "heightatk" -> once = Math.max(once, x * Math.min(10, p.fallDistance));
                case "flat" -> flat += x * 100;
                case "pierce" -> pierce = Math.max(pierce, x);
                case "streakpierce" -> pierce = Math.max(pierce, v.streakId == t.getId() ? x * Math.min(6, v.streak) : 0);
                default -> {}
            }
        }
        if (v.on("dull", now)) down *= 1 - v.dull;
        if (!shot && v.on("mimic", now)) flat += v.mimic;
        // sweeping and half-charged hits carry less of what is added
        if (!shot && !v.charged) flat *= 0.4;
        up = Math.max(Math.min(up, Balance.MAX_ATTACK_MULTIPLIER - 1), Math.min(once, 2.5));
        double out = Math.max(0, (amount + flat) * (1 + up) * down);
        if (pierce > 0 && t.getArmorValue() > 0) {
            double after = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb((float) out, t.getArmorValue(), (float) t.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            if (after > 0) out *= (after + (out - after) * Math.min(0.8, pierce)) / after;
        }
        return (float) out;
    }

    // ---- health, speed and the like

    private record Mod(Attribute what, UUID id, AttributeModifier.Operation how) {}

    private static UUID uuid(int n) {
        return new UUID(0x5b0c1b5e6e1c4b53L, 0x9d0a8a8a3f1c0100L + n);
    }

    private static List<Mod> mods;

    private static List<Mod> mods() {
        if (mods == null) mods = List.of(
                new Mod(Attributes.MAX_HEALTH, uuid(0), AttributeModifier.Operation.ADDITION),
                new Mod(Attributes.ARMOR, uuid(1), AttributeModifier.Operation.ADDITION),
                new Mod(Attributes.MOVEMENT_SPEED, uuid(2), AttributeModifier.Operation.MULTIPLY_TOTAL),
                new Mod(Attributes.ATTACK_SPEED, uuid(3), AttributeModifier.Operation.MULTIPLY_BASE),
                new Mod(Attributes.LUCK, uuid(4), AttributeModifier.Operation.ADDITION),
                new Mod(ForgeMod.SWIM_SPEED.get(), uuid(5), AttributeModifier.Operation.MULTIPLY_BASE),
                new Mod(ForgeMod.ENTITY_REACH.get(), uuid(6), AttributeModifier.Operation.ADDITION),
                new Mod(ForgeMod.STEP_HEIGHT_ADDITION.get(), uuid(7), AttributeModifier.Operation.ADDITION));
        return mods;
    }

    private static void attributes(ServerPlayer p, SoulData d) {
        Live v = d.live;
        long now = p.level().getGameTime();
        double[] n = new double[8];
        double missing = 1 - p.getHealth() / p.getMaxHealth();
        for (Rule r : rules(d)) for (Rule.Stat s : r.stats()) {
            int i = switch (s.name()) {
                case "health" -> 0;
                case "armor", "armorally", "armorby", "wornarmor" -> 1;
                case "speed", "rush", "growth", "sneakspeed", "bagslow" -> 2;
                case "aspd", "lowaspd", "streakaspd" -> 3;
                case "luck" -> 4;
                case "swim", "leapswim" -> 5;
                case "reach" -> 6;
                case "step" -> 7;
                default -> -1;
            };
            if (i < 0 || !Conds.all(r, p, d, null)) continue;
            double x = s.value() * Conds.scale(r, p, d, null);
            switch (s.name()) {
                case "armorally" -> x *= Math.min(3, Conds.meet(p, d, now).allies);
                case "armorby" -> x *= material(p);
                case "wornarmor" -> x *= v.worn;
                case "bagslow" -> x *= java.util.stream.IntStream.range(0, 9).filter(k -> !d.bag.getItem(k).isEmpty()).count();
                case "leapswim" -> x *= v.leaps;
                // the closer to someone who looks away, in four steps
                case "sneakspeed" -> x *= Math.ceil(Math.max(0, 1 - Conds.meet(p, d, now).sneakUpFar / 16) * 4) / 4;
                case "rush" -> x *= Math.min(10, v.run / 10) / 10.0;
                case "growth" -> {
                    double part = Math.min(30, p.experienceLevel) / 30.0;
                    n[1] += Math.round(x * part * 0.2);
                    x *= part * 0.5;
                }
                case "lowaspd" -> x *= Math.round(missing * 5) / 5.0;
                case "streakaspd" -> x *= now - v.streakTime < 60 ? Math.max(0, Math.min(5, v.streak - 1)) : 0;
                default -> {}
            }
            n[i] += i == 2 || i == 3 || i == 5 ? x / 100 : x;
        }
        n[2] += Resonances.speed(p, d);
        n[2] = Math.max(-0.6, Math.min(0.6, n[2]));
        n[5] = Math.max(-0.6, Math.min(1, n[5]));
        List<Mod> all = mods();
        for (int i = 0; i < n.length; i++) set(p, all.get(i), Math.round(n[i] * 1000) / 1000.0);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void set(ServerPlayer p, Mod m, double amount) {
        AttributeInstance a = p.getAttribute(m.what);
        if (a == null) return;
        AttributeModifier now = a.getModifier(m.id);
        if (now == null ? amount == 0 : now.getAmount() == amount) return;
        if (now != null) a.removeModifier(m.id);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(m.id, "Soul card", amount, m.how));
    }

    /** Armored ravager: what the armour is made of gives more. */
    private static double material(ServerPlayer p) {
        double out = 0;
        for (ItemStack s : p.getArmorSlots()) if (s.getItem() instanceof ArmorItem a)
            out += a.getMaterial() == ArmorMaterials.NETHERITE ? 1.5 : a.getMaterial() == ArmorMaterials.DIAMOND ? 1.25 : a.getMaterial() == ArmorMaterials.IRON ? 1 : 0.5;
        return out;
    }

    // ---- when something happens

    /** Runs all rules of this trigger. arg = the measured distance or height, a rule with a higher number is skipped. */
    static void fire(ServerPlayer p, SoulData d, String trigger, LivingEntity t, double arg) {
        if (Skills.followUp) return;
        for (Rule r : rules(d)) if (r.trigger().equals(trigger) && arg >= r.arg()) once(r, p, d, t);
    }

    static void fire(ServerPlayer p, SoulData d, String trigger, LivingEntity t) {
        fire(p, d, trigger, t, 1000);
    }

    /** One rule, if its conditions, luck and waiting time allow it. */
    static boolean once(Rule r, ServerPlayer p, SoulData d, LivingEntity t) {
        long now = p.level().getGameTime();
        if (d.cooldown(r.key(), now) > 0 || !Conds.some(r, p, d, t, false) || t != null && !area(r) && !Conds.some(r, p, d, t, true)) return false;
        if (r.each() > 1 && d.live.counts.merge(r.key(), 1, Integer::sum) % r.each() != 0) return false;
        double chance = r.weak() ? r.chance() * r.scale(d.level(r.card())) : Math.min(1, r.chance() * Rule.power(d.level(r.card())));
        if (chance < 1 && p.getRandom().nextDouble() >= chance) return false;
        if (!run(r, p, d, t)) return false;
        if (r.cooldown() > 0) {
            d.startCooldown(r.key(), now, Combos.wait(p, d, r, t));
            if (r.isMain()) Souls.syncState(p);
        }
        return true;
    }

    private static boolean run(Rule r, ServerPlayer p, SoulData d, LivingEntity t) {
        acting++;
        try {
            boolean done = Acts.run(r, p, d, t);
            if (done) watcher.accept(r);
            if (done && r.conds().stream().anyMatch(c -> c.name().equals("loaded"))) PerkEvents.thrown(d);
            return done;
        } finally {
            acting--;
        }
    }

    /** Its conditions about the enemy choose who around the player is meant. */
    private static boolean area(Rule r) {
        return r.trigger().equals("every");
    }

    /** The skill key. Several rules may stand for different circumstances: the first that fits is used. */
    static void key(ServerPlayer p, SoulData d, Card c) {
        long now = p.level().getGameTime();
        for (Rule r : c.rules) {
            if (!r.trigger().equals("key") || !Conds.some(r, p, d, null, false)) continue;
            LivingEntity t = null;
            if (Acts.needsEnemy(r) || r.acts().stream().anyMatch(a -> a.verb().equals("zone") || a.verb().equals("rain") || a.verb().equals("pillar") || a.verb().equals("volcano"))) {
                t = Skills.aimed(p, LivingEntity.class, 20, 0.4, e -> Skills.isFoe(p, e));
                if (t == null && Acts.needsEnemy(r)) t = Skills.nearestFoe(p, p.position(), 14);
                if (t == null && Acts.needsEnemy(r) && r.acts().stream().noneMatch(a -> a.scope().equals("me"))) {
                    Souls.tell(p, Component.translatable("message.soulcards.no_enemy").withStyle(ChatFormatting.RED));
                    return;
                }
            }
            if (run(r, p, d, t) && r.cooldown() > 0) {
                d.startCooldown(r.key(), now, r.cooldown());
                Souls.syncState(p);
            }
            return;
        }
        Souls.tell(p, Component.translatable("message.soulcards.not_here", c.title()).withStyle(ChatFormatting.RED));
    }

    // ---- every tick

    private static boolean every(ServerPlayer p, int ticks) {
        return (p.tickCount + p.getId()) % ticks == 0;
    }

    static void tick(ServerPlayer p, SoulData d) {
        Live v = d.live;
        long now = p.level().getGameTime();
        moved(p, d, v, now);
        attributes(p, d);
        standing(p, d);
        if (any(d)) {
            health(p, d, v, now);
            body(p, d, v, now);
            around(p, d, v, now);
            Vanilla.tick(p, d, v, now);
        }
        remember(p, v, now);
    }

    /** Dead on its feet: three seconds to take someone along. Goes on whatever the player does with the cards. */
    private static void standing(ServerPlayer p, SoulData d) {
        if (d.standing <= 0) return;
        d.standing--;
        if (d.standing % 10 == 0) p.serverLevel().sendParticles(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1.2, p.getZ(), 4, 0.3, 0.3, 0.3, 0);
        if (d.standing > 0) {
            if (d.standing % 20 == 0) Souls.tell(p, Component.translatable("message.soulcards.standing_left", d.standing / 20).withStyle(ChatFormatting.DARK_RED));
            return;
        }
        var why = d.standingFor != null ? d.standingFor : p.damageSources().generic();
        d.standingFor = null;
        p.setHealth(0);
        p.die(why);
    }

    /** Someone went down in time. */
    static void saved(ServerPlayer p, SoulData d) {
        if (d.standing <= 0) return;
        d.standing = 0;
        d.standingFor = null;
        p.setHealth(Math.min(p.getMaxHealth(), 4));
        p.invulnerableTime = 40;
        p.level().playSound(null, p, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 0.8F);
        Souls.tell(p, Component.translatable("message.soulcards.standing_saved").withStyle(ChatFormatting.GREEN));
    }

    /** Where the player went since the last tick. */
    private static void moved(ServerPlayer p, SoulData d, Live v, long now) {
        v.dx = p.getX() - d.lastX;
        v.dz = p.getZ() - d.lastZ;
        v.dy = Double.isNaN(d.lastY) ? 0 : p.getY() - d.lastY;
        double far = Math.sqrt(v.dx * v.dx + v.dz * v.dz);
        if (far > 8) v.dx = v.dz = far = 0;
        v.still = far < 0.01 && Math.abs(v.dy) < 0.05 ? v.still + 1 : 0;
        if (p.isShiftKeyDown()) {
            v.sneak++;
        } else {
            if (v.sneak >= 10) v.stoodUp = now;
            v.sneak = 0;
        }
        // running on in the same direction: the heading follows slowly, so a curve counts as well as a sudden turn
        float turn = net.minecraft.util.Mth.wrapDegrees(p.getYRot() - v.yaw);
        v.yaw += turn * 0.12F;
        if (Math.abs(turn) > 40) {
            v.yaw = p.getYRot();
            v.run /= 4;
        }
        if (!p.isSprinting() || v.still > 4) {
            v.run = 0;
            v.ran = 0;
        } else if (far > 0.05) {
            v.run++;
            v.ran += far;
        }
        if (p.isInWater() || p.isInWaterOrRain()) v.wet = now;
        if (v.inLava && !p.isInLava()) v.lavaOut = now;
        if (v.held != p.getMainHandItem().getItem()) {
            if (v.held != null) v.swapped = now;
            v.held = p.getMainHandItem().getItem();
        }
        if (p.onGround() && !p.isInLava() && p.level().getBlockState(p.blockPosition().below()).isFaceSturdy(p.level(), p.blockPosition().below(), net.minecraft.core.Direction.UP)) v.safe = p.position();
        if (now - v.attacked > 200) v.fightStart = now;
    }

    /** Health went down: below half, below a third; a shield is gone. */
    private static void health(ServerPlayer p, SoulData d, Live v, long now) {
        if (v.health >= 0 && p.getHealth() < v.health) {
            if (p.getHealth() <= p.getMaxHealth() * 0.5F) fire(p, d, "low50", null);
            if (p.getHealth() <= p.getMaxHealth() * 0.3F) fire(p, d, "low30", null);
        }
        if (v.absorption > 0 && p.getAbsorptionAmount() <= 0) v.shieldLost = now;
    }

    private static void body(ServerPlayer p, SoulData d, Live v, long now) {
        double regen = sum(p, d, "regen") + sum(p, d, "lowregen") * (1 - p.getHealth() / p.getMaxHealth());
        if (regen > 0 && p.getHealth() < p.getMaxHealth()) {
            v.regen += regen / 200;
            if (v.regen >= 1) {
                v.regen--;
                Skills.heal(p, d, 1);
            }
        }
        // hunger: more or less of what was used up since the last tick
        float used = p.getFoodData().getExhaustionLevel();
        double food = Math.max(-90, sum(p, d, "food"));
        if (food != 0 && used > v.exhaustion) p.getFoodData().setExhaustion((float) Math.max(0, used + (used - v.exhaustion) * food / 100));
        v.exhaustion = p.getFoodData().getExhaustionLevel();

        if (has(p, d, "gills") && p.isEyeInFluidType(ForgeMod.WATER_TYPE.get())) p.setAirSupply(p.getMaxAirSupply());
        if (has(p, d, "halfbreath") && p.isUnderWater() && now % 2 == 0 && p.getAirSupply() < p.getMaxAirSupply() && p.getAirSupply() > 0) p.setAirSupply(p.getAirSupply() + 1);
        if (has(p, d, "night")) quietly(p, MobEffects.NIGHT_VISION, 260, 220);
        if (has(p, d, "unseen")) quietly(p, MobEffects.INVISIBILITY, 12, 6);
        if (has(p, d, "shine")) quietly(p, MobEffects.GLOWING, 30, 20);
        if (has(p, d, "glide") && !v.on("dive", now) && !p.onGround() && v.dy < -0.12 && !p.isShiftKeyDown() && !p.isFallFlying() && !p.isInWater()) quietly(p, MobEffects.SLOW_FALLING, 8, 4);
        if (has(p, d, "icewalk") && !p.isShiftKeyDown()) FrostWalkerEnchantment.onEntityMoved(p, p.level(), p.blockPosition(), 1);
        if (p.isInLava() && has(p, d, "lavaswim") || has(p, d, "nofire")) p.clearFire();
        // jumps in the air and wall climbing: only the way down after the last one counts
        if (v.dy > 0.05 && (has(p, d, "airjump") || has(p, d, "hover") || has(p, d, "climb") || v.on("fly", now))) p.resetFallDistance();
        if (v.on("fly", now)) p.resetFallDistance();
        if (v.wasFlying && !v.on("fly", now) && p.onGround()) {
            v.wasFlying = false;
            fire(p, d, "flown", null);
        } else if (v.on("fly", now)) {
            v.wasFlying = true;
        }
        if (has(p, d, "climb") && !p.onGround() && Math.abs(v.dy) < 0.4 && v.dy > -0.05 && Skills.touchingWall(p)) p.resetFallDistance();
        double wet = sum(p, d, "wet");
        if (wet > 0 && p.isInWater() && every(p, wet < 1 ? 80 : 40) && !p.getAbilities().invulnerable && p.getHealth() > 1.5) p.hurt(p.damageSources().magic(), 1);
        if (has(p, d, "bees") && every(p, 60)) for (Bee b : p.level().getEntitiesOfClass(Bee.class, p.getBoundingBox().inflate(12))) if (!b.hasStung() && b.getTarget() == null && p.canBeSeenAsEnemy()) b.setTarget(p);

        double pick = sum(p, d, "pick");
        if (pick > 0 && now % 4 == 0) for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(pick), e -> !e.hasPickUpDelay() && Skills.mayLick(p, e))) {
            Vec3 way = p.position().add(0, 0.4, 0).subtract(e.position());
            if (way.length() < 1.2) continue;
            e.setDeltaMovement(way.normalize().scale(0.35));
            e.hasImpulse = true;
        }
        double plates = sum(p, d, "plates");
        if (plates > 0) {
            if (p.isInWater()) v.plates = 0;
            else if (v.plates < 4 && every(p, 120)) {
                v.plates++;
                Souls.syncState(p);
            }
            if (now % 5 == 0) for (int i = 0; i < v.plates; i++) {
                double w = now * 0.12 + Math.PI / 2 * i;
                p.serverLevel().sendParticles(ParticleTypes.FLAME, p.getX() + Math.cos(w) * 0.9, p.getY() + 1, p.getZ() + Math.sin(w) * 0.9, 1, 0, 0.1, 0, 0);
            }
        } else {
            v.plates = 0;
        }
        if (p.fishing != null) {
            double fish = sum(p, d, "fishing");
            if (fish > 0 && p.fishing.timeUntilLured > 21 && p.getRandom().nextDouble() < fish / 100) p.fishing.timeUntilLured--;
        }
        if (p.isInLava()) fire(p, d, "burned", null);
        if (now % 10 == 0 && (has(p, d, "deadsmell") || has(p, d, "deadsmell.far"))) for (net.minecraft.world.entity.Mob m : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p && takesForDead(p, d, m))) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
    }

    /** Kept up without particles; renewed when it is about to end. */
    static void quietly(ServerPlayer p, net.minecraft.world.effect.MobEffect e, int ticks, int renew) {
        MobEffectInstance is = p.getEffect(e);
        if (is == null || is.getAmplifier() == 0 && !is.isInfiniteDuration() && is.getDuration() < renew) p.addEffect(new MobEffectInstance(e, ticks, 0, true, false, false));
    }

    private static void around(ServerPlayer p, SoulData d, Live v, long now) {
        boolean near = false, ram = false, look = false;
        if (has(p, d, "circle")) circle(p, v);
        if (d.swords > 0) for (int i = 0; i < d.swords && now % 3 == 0; i++) {
            double w = now * 0.1 + Math.PI * 2 / d.swords * i;
            Things.puff(p.serverLevel(), "sword", p.position().add(Math.cos(w) * 0.8, 2 + Math.sin(now * 0.15 + i) * 0.15, Math.sin(w) * 0.8), 2, 0.04);
        }
        for (Rule r : rules(d)) {
            switch (r.trigger()) {
                case "every" -> {
                    if (d.cooldown(r.key(), now) == 0) {
                        boolean did = once(r, p, d, null);
                        // looked and found nothing: not again on the very next tick
                        if (!did) d.startCooldown(r.key(), now, Math.min(20, r.cooldown()));
                    }
                }
                case "near" -> near = true;
                case "ram" -> ram = true;
                case "gaze", "stare", "crouchgaze" -> look = true;
                case "crouch" -> {
                    if (v.sneak >= 25 && (v.sneak - 25) % 10 == 0 && d.watchTicks == 0) once(r, p, d, null);
                }
                case "breath" -> breath(r, p, d, v, now);
                default -> {}
            }
        }
        if (near && ++v.beat % 5 == 0) {
            LivingEntity foe = Skills.nearestFoe(p, p.position(), 16);
            if (foe != null) for (Rule r : rules(d)) if (r.trigger().equals("near") && foe.distanceTo(p) <= r.arg()) once(r, p, d, foe);
        }
        if (ram && p.isSprinting()) for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(0.5, 0, 0.5), e -> Skills.isFoe(p, e))) fire(p, d, "ram", e);
        if (look) look(p, d, v);
        // out of the water with a jump, into it from high up
        if (v.inWater && !p.isInWater() && v.dy > 0.1) {
            v.surfed = now;
            v.leapt = true;
            fire(p, d, "surf", null);
        }
        if (!v.inWater && p.isInWater() && v.fell > 0) fire(p, d, "plunge", null, v.fell);
        if (p.isSprinting() && !v.wasRunning) fire(p, d, "runstart", Skills.nearestFoe(p, p.position(), 12));
        if (p.isShiftKeyDown() && !v.wasSneaking && !p.onGround() && !p.isInWater() && !p.getAbilities().flying) fire(p, d, "sneakair", null);
        if (p.getY() < p.level().getMinBuildHeight() - 20) fire(p, d, "void", null);
        if (v.on("grudge", now) && every(p, 40)) p.serverLevel().sendParticles(p, ParticleTypes.SMOKE, false, p.getX(), p.getY() + 1, p.getZ(), 2, 0.3, 0.4, 0.3, 0);
    }

    /** Round the prey: once all the way, either direction, close enough to be a threat. */
    private static void circle(ServerPlayer p, Live v) {
        LivingEntity t = v.roundId >= 0 && p.level().getEntity(v.roundId) instanceof LivingEntity e && e.isAlive() && Skills.isFoe(p, e) && e.distanceTo(p) < 9 ? e : null;
        if (t == null) {
            t = Skills.nearestFoe(p, p.position(), 7);
            v.roundId = t == null ? -1 : t.getId();
            v.round = 0;
            if (t == null) return;
            v.roundAt = Math.atan2(p.getZ() - t.getZ(), p.getX() - t.getX());
            return;
        }
        double at = Math.atan2(p.getZ() - t.getZ(), p.getX() - t.getX()), step = at - v.roundAt;
        if (step > Math.PI) step -= Math.PI * 2;
        if (step < -Math.PI) step += Math.PI * 2;
        v.roundAt = at;
        if (v.circledId == t.getId()) return;
        // jumping over it or warping past is not going round
        if (Math.abs(step) < 0.8) v.round += step;
        double part = Math.abs(v.round) / (Math.PI * 2);
        if (part >= 1) {
            v.circledId = t.getId();
            v.round = 0;
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 0.8F);
            Souls.tell(p, Component.translatable("message.soulcards.circled").withStyle(ChatFormatting.RED));
            Things.puff(p.serverLevel(), "wart", t.position().add(0, t.getBbHeight() + 0.3, 0), 12, 0.3);
        } else if (part > 0.15 && ++v.beat % 8 == 0) {
            int done = (int) (part * 10);
            Souls.tell(p, Component.translatable("message.soulcards.circling", "■".repeat(done) + "□".repeat(10 - done)));
        }
    }

    /** One more hit: in time with the ones before, or the first of a new row. */
    private static void beat(ServerPlayer p, Live v, long now) {
        // the others of one sweep
        if (v.beatAt == now) return;
        boolean good = v.beats > 0 && Conds.inRhythm(v, now);
        if (good) {
            v.pause = (int) (now - v.beatAt);
            v.beats++;
        } else {
            v.beats = 1;
        }
        v.beatAt = now;
        p.playNotifySound(SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), SoundSource.PLAYERS, 0.7F, 0.7F + v.beats * 0.2F);
        // the fourth was the strong one
        if (v.beats >= 4) v.beats = 0;
    }

    /** Dragons: as long as the player crouches, at most five seconds, then a rest. */
    private static void breath(Rule r, ServerPlayer p, SoulData d, Live v, long now) {
        String so = r.key() + "/breath";
        if (v.sneak < 15 || d.cooldown(r.key(), now) > 0 || !Conds.some(r, p, d, null, false)) {
            if (v.sneak == 0 && v.counts.remove(so) != null) {
                d.startCooldown(r.key(), now, r.cooldown());
                Souls.syncState(p);
            }
            return;
        }
        // each dragon for itself: two of them breathe at once
        int n = v.counts.merge(so, 1, Integer::sum);
        if (n % 10 == 0) run(r, p, d, null);
        if (n >= 100) {
            v.counts.remove(so);
            d.startCooldown(r.key(), now, r.cooldown());
            Souls.syncState(p);
        }
    }

    /** Looking at the same enemy: gaze = for a second and a half, stare = as long as it lasts, crouchgaze = crouching as well. */
    private static void look(ServerPlayer p, SoulData d, Live v) {
        LivingEntity e = Skills.aimed(p, LivingEntity.class, 16, 0.3, x -> Skills.isFoe(p, x));
        if (e == null || e.getId() != v.stareId) {
            v.stareId = e == null ? -1 : e.getId();
            v.stare = 0;
            return;
        }
        v.stare++;
        if (v.stare >= 10) fire(p, d, "stare", e);
        if (v.stare >= 30 && v.stare % 5 == 0) {
            fire(p, d, "gaze", e);
            if (v.sneak >= 20) fire(p, d, "crouchgaze", e);
        }
    }

    private static void remember(ServerPlayer p, Live v, long now) {
        v.inWater = p.isInWater();
        v.inLava = p.isInLava();
        v.wasRunning = p.isSprinting();
        v.wasSneaking = p.isShiftKeyDown();
        v.wasOnGround = p.onGround();
        v.fell = p.fallDistance;
        v.health = p.getHealth();
        v.absorption = p.getAbsorptionAmount();
    }

    /** A zombie that takes the player for one of its own: until the player has hurt it. In the sun it sees from close by who that is. */
    static boolean takesForDead(ServerPlayer p, SoulData d, LivingEntity e) {
        return Conds.isZombie(e) && !PROVOKED.getOrDefault(e, java.util.Set.of()).contains(p.getUUID()) && (has(p, d, "deadsmell") || e.distanceTo(p) > 8 && has(p, d, "deadsmell.far"));
    }

    private static final java.util.Map<LivingEntity, java.util.Set<UUID>> PROVOKED = new java.util.WeakHashMap<>();

    static void provoke(ServerPlayer p, LivingEntity e) {
        if (Conds.isZombie(e)) PROVOKED.computeIfAbsent(e, k -> new java.util.HashSet<>()).add(p.getUUID());
    }

    // ---- hits, called by PerkEvents

    /** A hit of the player got through. */
    static void hit(ServerPlayer p, SoulData d, LivingEntity t, float amount, String how) {
        Live v = d.live;
        long now = p.level().getGameTime();
        if (v.streakId == t.getId() && now - v.streakTime < 80) {
            v.streak++;
        } else {
            v.streakId = t.getId();
            v.streak = 1;
        }
        v.streakTime = v.attacked = now;
        Combos.hit(p, d, t, amount, how);
        Resonances.hit(p, d, t, how);
        if (!any(d)) return;
        boolean melee = how.equals("melee");
        Vanilla.hit(p, d, t, melee);
        if (melee) {
            fire(p, d, "hit", t);
            if (v.charged) {
                fire(p, d, "strong", t);
                fire(p, d, "swing", t);
            }
            if (p.isSprinting() || now - v.dashed < 10) fire(p, d, "dash", t);
            double drain = sum(p, d, "drain", t);
            if (drain > 0) Skills.heal(p, d, (float) Math.min(4, amount * drain / 100));
            if (Conds.isGold(p.getMainHandItem()) && p.getRandom().nextDouble() * 100 < sum(p, d, "goldsave")) p.getMainHandItem().setDamageValue(Math.max(0, p.getMainHandItem().getDamageValue() - 1));
            if (p.getMainHandItem().isDamageableItem() && p.getRandom().nextDouble() * 100 < sum(p, d, "wear")) p.getMainHandItem().hurtAndBreak(1, p, x -> x.broadcastBreakEvent(net.minecraft.world.InteractionHand.MAIN_HAND));
            // a prepared hit is used up, and so is standing still
            for (Rule r : rules(d)) if (r.stats().stream().anyMatch(s -> s.name().equals("burst"))) v.until.remove(r.card().id + "/ready");
            v.still = 0;
            if (v.circledId == t.getId()) v.circledId = -1;
            if (has(p, d, "rhythm")) beat(p, v, now);
        } else {
            fire(p, d, how, t);
        }
        if (Card.byMob(t.getType()) == null && !Skills.isFoe(p, t)) return;
        v.unaware = v.streak == 1 && t instanceof net.minecraft.world.entity.Mob m && m.getTarget() != p ? now : v.unaware;
    }

    /** The player was hit by someone. */
    static void struck(ServerPlayer p, SoulData d, LivingEntity attacker, float amount, boolean melee) {
        Live v = d.live;
        v.hurt = p.level().getGameTime();
        v.gaze = 0;
        // whoever gets hit loses the aim, and the double is seen through
        v.stare = 0;
        if (v.until.remove("decoy") != null) p.playNotifySound(SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 0.6F);
        if (!any(d)) return;
        if (melee) v.round = 0;
        Vanilla.struck(p, d, attacker, melee);
        // hurt = by any attack, struck = only by a blow from close by, not by arrows
        fire(p, d, "hurt", attacker);
        if (melee) fire(p, d, "struck", attacker);
        if (amount >= 5) fire(p, d, "big", attacker);
        double wear = sum(p, d, "wear.armor");
        if (wear > 0 && p.getRandom().nextDouble() * 100 < wear) p.getInventory().hurtArmor(p.damageSources().mobAttack(attacker), 4, net.minecraft.world.entity.player.Inventory.ALL_ARMOR_SLOTS);
    }

    static boolean isSoft(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(BlockTags.LEAVES);
    }

    static boolean near(BlockPos a, BlockPos b, int far) {
        return a.closerThan(b, far);
    }
}
