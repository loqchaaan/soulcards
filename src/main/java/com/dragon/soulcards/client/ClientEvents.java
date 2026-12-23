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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Keys, and the two skills that move the player (climbing, double jump): players move themselves on the client. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    static final KeyMapping OPEN = new KeyMapping("key.soulcards.open", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_K, "key.categories.soulcards");
    static final KeyMapping SKILL = new KeyMapping("key.soulcards.skill", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_R, "key.categories.soulcards");
    /** Holding the skill key this long switches to the next skill instead of using it. */
    private static final int HOLD = 8;

    private static Card selected;
    private static int held;
    private static boolean jumpBefore, jumpUsed;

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
        for (Card c : ClientSoul.DATA.slots) if (c != null && c.active) out.add(c);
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
        climb(p);
        doubleJump(p);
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

    private static void climb(LocalPlayer p) {
        if (!ClientSoul.DATA.has(Card.SPIDER) || p.onClimbable()) return;
        Vec3 v = p.getDeltaMovement();
        if (p.horizontalCollision && p.input.forwardImpulse > 0) {
            if (v.y < Balance.CLIMB_SPEED) p.setDeltaMovement(v.x, Balance.CLIMB_SPEED, v.z);
        } else if (p.isShiftKeyDown() && !p.onGround() && v.y < 0 && Skills.touchingWall(p)) {
            p.setDeltaMovement(v.x, 0, v.z);
        } else {
            return;
        }
        p.resetFallDistance();
        jumpUsed = false;
    }

    private static void doubleJump(LocalPlayer p) {
        boolean pressed = p.input.jumping && !jumpBefore;
        jumpBefore = p.input.jumping;
        if (p.onGround() || p.onClimbable()) {
            jumpUsed = false;
            return;
        }
        // a wearable elytra opens with the same key: leave the jump key to it
        if (!pressed || jumpUsed || p.getAbilities().mayfly || !ClientSoul.DATA.has(Card.CHICKEN)
                || p.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(p)) return;
        jumpUsed = true;
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, Balance.DOUBLE_JUMP, v.z);
        p.resetFallDistance();
        p.playSound(SoundEvents.PHANTOM_FLAP, 0.4F, 1.6F);
        for (int i = 0; i < 8; i++) {
            p.level().addParticle(ParticleTypes.CLOUD, p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.7, p.getY(), p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.7, 0, -0.05, 0);
        }
    }
}
