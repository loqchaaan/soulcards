package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Perks;
import com.dragon.soulcards.game.Skills;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.Vanilla;
import com.dragon.soulcards.network.LoadoutPacket;
import com.dragon.soulcards.network.MovePacket;
import com.dragon.soulcards.network.Net;
import com.dragon.soulcards.network.SwingPacket;
import com.dragon.soulcards.network.UseSkillPacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;

/** Keys, and the two skills that move the player (climbing, double jump): players move themselves on the client. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    static final KeyMapping OPEN = new KeyMapping("key.soulcards.open", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_K, "key.categories.soulcards");
    static final KeyMapping SKILL = new KeyMapping("key.soulcards.skill", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_V, "key.categories.soulcards");
    /** Changes into the next saved set. */
    static final KeyMapping LOADOUT = new KeyMapping("key.soulcards.loadout", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_U, "key.categories.soulcards");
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
            e.register(LOADOUT);
        }

        /** One item for hundreds of cards: which picture, in which colour. */
        @SubscribeEvent
        public static void pictures(FMLClientSetupEvent e) {
            e.enqueueWork(() -> ItemProperties.register(SoulCards.ANY_CARD.get(), new ResourceLocation(SoulCards.MODID, "family"), (stack, level, who, seed) -> {
                Card c = SoulCardItem.of(stack);
                return c == null ? 0 : Math.max(0, Card.FAMILIES.indexOf(c.family));
            }));
        }

        @SubscribeEvent
        public static void colours(RegisterColorHandlersEvent.Item e) {
            e.register((stack, layer) -> {
                Card c = layer == 0 ? SoulCardItem.of(stack) : null;
                return c == null ? -1 : c.color;
            }, SoulCards.ANY_CARD.get());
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
        boolean change = false;
        while (LOADOUT.consumeClick()) change = true;
        if (change) nextLoadout(p);
        skillKey();
        listed(p);
        if (p.isSpectator() || p.getAbilities().flying || p.isPassenger() || p.isFallFlying() || p.isInWater() || p.isInLava()) {
            jumpBefore = p.input.jumping;
            return;
        }
        boolean jump = p.input.jumping && !jumpBefore;
        jumpBefore = p.input.jumping;
        if (!climb(p, jump)) airJump(p, jump);
    }

    private static void nextLoadout(LocalPlayer p) {
        int next = ClientSoul.DATA.nextLoadout();
        if (next >= 0) Net.CHANNEL.sendToServer(new LoadoutPacket(next, LoadoutPacket.Action.WEAR));
        else p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.soulcards.no_loadout"), true);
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
        if (!d.has(Card.SPIDER) && !Perks.has(p, d, "climb") || p.onClimbable()) return false;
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
        int listed = (int) Perks.sum(p, d, "airjump") > 0 ? 1 : 0;
        if (p.getAbilities().mayfly || !d.has(Card.CHICKEN) && listed == 0 || p.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(p)) return;
        Vec3 v = p.getDeltaMovement();
        if (jump && jumpsUsed < (d.hasA(Card.CHICKEN) ? 2 : d.has(Card.CHICKEN) ? 1 : 0) + listed) {
            jumpsUsed++;
            double up = d.has(Card.CHICKEN) ? d.at(Card.CHICKEN, Balance.DOUBLE_JUMP) : 0.5;
            p.setDeltaMovement(v.x, up * (1 + Math.min(100, Perks.sum(p, d, "airjumphigh")) / 100), v.z);
            p.resetFallDistance();
            p.playSound(SoundEvents.PHANTOM_FLAP, 0.4F, 1.6F);
            for (int i = 0; i < 8; i++) {
                p.level().addParticle(ParticleTypes.CLOUD, p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.7, p.getY(), p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.7, 0, -0.05, 0);
            }
        } else if (p.input.jumping && v.y < Balance.GLIDE && d.hasB(Card.CHICKEN)) {
            p.setDeltaMovement(v.x, Balance.GLIDE, v.z);
        }
    }

    private static Vec3 lastMotion = Vec3.ZERO;

    /** Bass: a fishing rod of someone else pulls only half as hard. Pulling happens on the client of whoever is pulled. */
    @SubscribeEvent
    public static void pulled(TickEvent.ClientTickEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (e.phase == TickEvent.Phase.END) {
            lastMotion = p.getDeltaMovement();
            return;
        }
        Vec3 more = p.getDeltaMovement().subtract(lastMotion);
        if (more.lengthSqr() < 0.01 || !Perks.has(p, ClientSoul.DATA, "nopull")) return;
        if (p.level().getEntitiesOfClass(FishingHook.class, p.getBoundingBox().inflate(4), h -> h.getHookedIn() == p).isEmpty()) return;
        p.setDeltaMovement(lastMotion.add(more.scale(0.5)));
    }

    private static int hovered;

    /** The listed cards that move the player. */
    private static void listed(LocalPlayer p) {
        SoulData d = ClientSoul.DATA;
        if (p.isSpectator() || p.getAbilities().flying) return;
        Vec3 v = p.getDeltaMovement();
        float forward = p.input.forwardImpulse, side = p.input.leftImpulse;
        if (p.getVehicle() instanceof Boat b && b.getControllingPassenger() == p) {
            double more = Perks.sum(p, d, "boat");
            Vec3 m = b.getDeltaMovement();
            if (more > 0 && b.isInWater() && forward > 0 && m.horizontalDistance() < 0.4 * (1 + more / 100)) b.setDeltaMovement(m.x * (1 + more / 1000), m.y, m.z * (1 + more / 1000));
        }
        if (p.getVehicle() instanceof net.minecraft.world.entity.LivingEntity m && m.getControllingPassenger() == p && m.isInWater() && Perks.has(p, d, "searide")) {
            // as fast as on land, up with the jump key
            double speed = m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) * 1.8;
            Vec3 way = forward > 0 ? Vec3.directionFromRotation(0, p.getYRot()).scale(speed) : m.getDeltaMovement();
            m.setDeltaMovement(way.x, p.input.jumping ? 0.16 : m.getDeltaMovement().y, way.z);
        }
        vanilla(p, d, forward, side);
        if (p.isPassenger() || p.isFallFlying()) return;
        boolean flying = p.level().getGameTime() < d.flyUntil;
        if (p.onGround() || p.isInWater()) hovered = 0;
        // rising slowly while the jump key is held: two seconds, or as long as the wedding flight lasts
        if (!p.onGround() && !p.isInWater() && p.input.jumping && (flying || hovered < 40 && Perks.has(p, d, "hover"))) {
            if (v.y < 0.16) p.setDeltaMovement(v.x, Math.min(0.16, v.y + 0.11), v.z);
            if (!flying) hovered++;
        } else if (flying && !p.onGround() && !p.isShiftKeyDown() && v.y < -0.05) {
            p.setDeltaMovement(v.x, -0.05, v.z);
        }
        boolean steer = !p.onGround() && !p.isInWater() && (flying || Perks.has(p, d, "airsteer"));
        if ((steer || p.isInWater() && Perks.has(p, d, "swimsteer")) && (forward != 0 || side != 0)) {
            // turns at once instead of drifting on
            v = p.getDeltaMovement();
            double yaw = Math.toRadians(p.getYRot()), speed = Math.max(v.horizontalDistance(), flying ? 0.32 : 0.12);
            Vec3 way = new Vec3(side * Math.cos(yaw) - forward * Math.sin(yaw), 0, forward * Math.cos(yaw) + side * Math.sin(yaw)).normalize().scale(speed);
            p.setDeltaMovement(v.x + (way.x - v.x) * 0.25, v.y, v.z + (way.z - v.z) * 0.25);
        }
        if (p.isInWater() && Perks.has(p, d, "noflow")) {
            FluidState f = p.level().getFluidState(p.blockPosition());
            Vec3 flow = f.getFlow(p.level(), p.blockPosition());
            if (flow.lengthSqr() > 0) p.setDeltaMovement(p.getDeltaMovement().subtract(flow.normalize().scale(0.014)));
        }
        // the ghost runs right through others: nobody pushes it off its way
        if (p.isSprinting() && forward > 0 && Perks.has(p, d, "nopush") && !p.level().getEntities(p, p.getBoundingBox()).isEmpty()) {
            v = p.getDeltaMovement();
            Vec3 way = Vec3.directionFromRotation(0, p.getYRot()).scale(p.onGround() ? 0.16 : 0.28);
            p.setDeltaMovement(way.x, v.y, way.z);
        }
        surface(p, d);
    }

private static float sideBefore;
private static int sideTapped, sideAgo;
private static boolean ranBefore;

/** The cards of the vanilla mobs that move the player, or start from moving. */
private static void vanilla(LocalPlayer p, SoulData d, float forward, float side) {
    Vec3 v = p.getDeltaMovement();
    // rabbit: the same sideways key twice
    int now = side > 0 ? 1 : side < 0 ? -1 : 0;
    sideAgo++;
    if (now != 0 && sideBefore == 0) {
        if (now == sideTapped && sideAgo <= 7 && p.onGround() && !p.isPassenger() && Perks.has(p, d, "sidestepper")) {
            Net.CHANNEL.sendToServer(new MovePacket(MovePacket.What.SIDESTEP, now));
            sideTapped = 0;
        } else {
            sideTapped = now;
        }
        sideAgo = 0;
    }
    sideBefore = now;
    if (p.isPassenger()) return;
    // goat: running ends at a wall
    if (ranBefore && p.horizontalCollision && Perks.has(p, d, "rammer")) Net.CHANNEL.sendToServer(new MovePacket(MovePacket.What.BUMP, 0));
    ranBefore = p.isSprinting();
    // fox: out of the snow like out of water
    if (p.getFeetBlockState().is(net.minecraft.world.level.block.Blocks.POWDER_SNOW) && p.input.jumping && Perks.has(p, d, "slip")) p.setDeltaMovement(v.x, 0.25, v.z);
    if (!p.isInWater()) return;
    // drowned: over the ground as on land, but heavy
    if (p.onGround() && !p.isShiftKeyDown() && !p.isSwimming() && (forward != 0 || side != 0) && Perks.has(p, d, "seabed")) {
        double yaw = Math.toRadians(p.getYRot()), speed = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) * 2;
        Vec3 way = new Vec3(side * Math.cos(yaw) - forward * Math.sin(yaw), 0, forward * Math.cos(yaw) + side * Math.sin(yaw)).normalize().scale(speed);
        p.setDeltaMovement(way.x, v.y, way.z);
    }
    double heavy = Perks.sum(p, d, "slowrise");
    if (heavy > 0 && v.y > 0 && !p.onGround()) p.setDeltaMovement(p.getDeltaMovement().multiply(1, 1 - heavy / 200, 1));
}

/** Vex: a blow at a wall with an enemy behind it goes through. */
@SubscribeEvent
public static void wall(PlayerInteractEvent.LeftClickBlock e) {
    if (!(e.getEntity() instanceof LocalPlayer p) || !Perks.has(p, ClientSoul.DATA, "wallhit")) return;
    net.minecraft.world.entity.LivingEntity t = Vanilla.behindWall(p);
    if (t == null) return;
    if (e.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
        Net.CHANNEL.sendToServer(new MovePacket(MovePacket.What.THROUGH_WALL, t.getId()));
        p.resetAttackStrengthTicker();
    }
    e.setCanceled(true);
}

/** Walking on water or lava, unless sneaking or diving. */
    private static void surface(LocalPlayer p, SoulData d) {
        Vec3 v = p.getDeltaMovement();
        // from high up it is still better to fall into the water than onto it
        if (p.isShiftKeyDown() || v.y > 0 || v.y < -0.6) return;
        BlockPos at = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        if (p.level().getFluidState(at).isEmpty()) at = at.below();
        FluidState f = p.level().getFluidState(at);
        if (f.isEmpty() || !p.level().getFluidState(at.above()).isEmpty()) return;
        if (!Perks.has(p, d, f.is(FluidTags.LAVA) ? "lavawalk" : f.is(FluidTags.WATER) ? "waterwalk" : "-")) return;
        double top = at.getY() + f.getHeight(p.level(), at);
        if (p.getY() < top - 0.35 || p.getY() + v.y > top + 0.02) return;
        p.setPos(p.getX(), top + 0.01, p.getZ());
        p.setDeltaMovement(v.x, 0, v.z);
        p.setOnGround(true);
        p.resetFallDistance();
    }

    /** Some skills start from a swing at nothing. */
    @SubscribeEvent
    public static void swing(PlayerInteractEvent.LeftClickEmpty e) {
        if (!(e.getEntity() instanceof LocalPlayer)) return;
        for (Card c : ClientSoul.DATA.slots) if (c != null && c.swings()) {
            Net.CHANNEL.sendToServer(new SwingPacket());
            return;
        }
    }

    /** Kiwi: jumps are a little lower; others jump higher, or further while running. */
    @SubscribeEvent
    public static void jumped(LivingEvent.LivingJumpEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p)) return;
        SoulData d = ClientSoul.DATA;
        Vec3 v = p.getDeltaMovement();
        double up = (d.suffers(Card.KIWI) ? Balance.KIWI_JUMP : 1) * (1 + Perks.sum(p, d, "jump") / 100), far = p.isSprinting() ? 1 + Perks.sum(p, d, "sprintleap") / 100 : 1;
        if (up != 1 || far != 1) p.setDeltaMovement(v.x * far, v.y * up, v.z * far);
    }
}
