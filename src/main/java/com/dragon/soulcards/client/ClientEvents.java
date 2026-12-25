package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.network.Net;
import com.dragon.soulcards.network.UseSkillPacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Keys, and the two skills that move the player (climbing, double jump): players move themselves on the client. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    static final KeyMapping OPEN = new KeyMapping("key.soulcards.open", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_K, "key.categories.soulcards");
    static final KeyMapping SKILL = new KeyMapping("key.soulcards.skill", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_V, "key.categories.soulcards");
    /** Holding the skill key this long switches to the next skill instead of using it. */
    private static final int HOLD = 8;

    private static Card selected;
    private static int held;
    private static boolean jumpBefore;
    private static int jumpsUsed;

    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(OPEN);
            e.register(SKILL);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("cards", SoulHud::render);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        ClientSoul.DATA.load(new SoulData().save());
        ClientSoul.FANFARES.clear();
        selected = null;
    }

    static List<Card> skills() {
        List<Card> out = new ArrayList<>();
        for (Card c : ClientSoul.DATA.slots) if (c != null && c.active()) out.add(c);
        return out;
    }

    /** The card the skill key uses, or null. */
    static Card selected() {
        List<Card> skills = skills();
        if (!skills.contains(selected)) selected = skills.isEmpty() ? null : skills.get(0);
        return selected;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) return;
        SoulHud.tick();
        while (OPEN.consumeClick()) if (mc.screen == null) mc.setScreen(new SoulScreen(null));
        skillKey();
        if (p.isSpectator() || p.getAbilities().flying || p.isPassenger() || p.isFallFlying() || p.isInWater() || p.isInLava()) {
            jumpBefore = p.input.jumping;
            return;
        }
        boolean jump = p.input.jumping && !jumpBefore;
        jumpBefore = p.input.jumping;
        if (!climb(p, jump)) airJump(p, jump);
    }

    private static void skillKey() {
        List<Card> skills = skills();
        boolean tapped = false;
        while (SKILL.consumeClick()) tapped = true;
        if (skills.isEmpty()) {
            held = 0;
            return;
        }
        if (skills.size() == 1) {
            held = 0;
            if (tapped) use(skills.get(0));
            return;
        }
        if (SKILL.isDown()) {
            if (++held == HOLD) {
                selected = skills.get((skills.indexOf(selected()) + 1) % skills.size());
                Minecraft.getInstance().player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.5F);
            }
        } else {
            if (held > 0 && held < HOLD || held == 0 && tapped) use(selected());
            held = 0;
        }
    }

    private static void use(Card c) {
        Net.CHANNEL.sendToServer(new UseSkillPacket(c.ordinal()));
    }

    /** Returns true if the jump key was used up for a jump off the wall. */
    private static boolean climb(LocalPlayer p, boolean jump) {
        SoulData d = ClientSoul.DATA;
        if (!d.has(Card.SPIDER) || p.onClimbable()) return false;
        Vec3 v = p.getDeltaMovement();
        if (jump && !p.onGround() && d.hasB(Card.SPIDER) && Skills.touchingWall(p)) {
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * Balance.WALL_JUMP_FORWARD, Balance.WALL_JUMP, look.z * Balance.WALL_JUMP_FORWARD);
            p.resetFallDistance();
            p.playSound(SoundEvents.SPIDER_STEP, 0.6F, 1.4F);
            jumpsUsed = 0;
            return true;
        }
        double speed = d.at(Card.SPIDER, Balance.CLIMB_SPEED);
        if (p.horizontalCollision && p.input.forwardImpulse > 0) {
            if (v.y < speed) p.setDeltaMovement(v.x, speed, v.z);
        } else if (p.isShiftKeyDown() && !p.onGround() && v.y < 0 && Skills.touchingWall(p)) {
            p.setDeltaMovement(v.x, 0, v.z);
        } else {
            return false;
        }
        p.resetFallDistance();
        jumpsUsed = 0;
        return false;
    }

    private static void airJump(LocalPlayer p, boolean jump) {
        SoulData d = ClientSoul.DATA;
        if (p.onGround() || p.onClimbable()) {
            jumpsUsed = 0;
            return;
        }
        // a wearable elytra opens with the same key: leave the jump key to it
        if (p.getAbilities().mayfly || !d.has(Card.CHICKEN) || p.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(p)) return;
        Vec3 v = p.getDeltaMovement();
        if (jump && jumpsUsed < (d.hasA(Card.CHICKEN) ? 2 : 1)) {
            jumpsUsed++;
            p.setDeltaMovement(v.x, d.at(Card.CHICKEN, Balance.DOUBLE_JUMP), v.z);
            p.resetFallDistance();
            p.playSound(SoundEvents.PHANTOM_FLAP, 0.4F, 1.6F);
            for (int i = 0; i < 8; i++) {
                p.level().addParticle(ParticleTypes.CLOUD, p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.7, p.getY(), p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.7, 0, -0.05, 0);
            }
        } else if (p.input.jumping && v.y < Balance.GLIDE && d.hasB(Card.CHICKEN)) {
            p.setDeltaMovement(v.x, Balance.GLIDE, v.z);
        }
    }

    /** Kiwi: jumps are a little lower. */
    @SubscribeEvent
    public static void jumped(LivingEvent.LivingJumpEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !ClientSoul.DATA.has(Card.KIWI)) return;
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, v.y * Balance.KIWI_JUMP, v.z);
    }
}
