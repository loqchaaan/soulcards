package com.dragon.soulcards.game;

import com.dragon.soulcards.SoulCards;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Keeps the SoulData on the player (server side; the client has its own copy in ClientSoul). */
@Mod.EventBusSubscriber(modid = SoulCards.MODID)
public final class SoulStore {
    private static final Capability<SoulData> CAP = CapabilityManager.get(new CapabilityToken<>() {});

    private SoulStore() {}

    public static SoulData get(ServerPlayer p) {
        // a second after death the body is removed and its data locked, but the player still looks at the death screen
        if (!p.getCapability(CAP).isPresent()) p.reviveCaps();
        return p.getCapability(CAP).orElseThrow(() -> new IllegalStateException("no soul data on " + p));
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> e) {
        if (e.getObject() instanceof Player) e.addCapability(new ResourceLocation(SoulCards.MODID, "souls"), new Provider());
    }

    static boolean has(ServerPlayer p) {
        return p.getCapability(CAP).isPresent();
    }

    /** Death and coming back from the End make a new player: cards and cooldowns move over. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        e.getOriginal().reviveCaps();
        e.getOriginal().getCapability(CAP).ifPresent(old ->
                e.getEntity().getCapability(CAP).ifPresent(now -> now.load(old.save())));
        e.getOriginal().invalidateCaps();
    }

    @Mod.EventBusSubscriber(modid = SoulCards.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Register {
        private Register() {}

        @SubscribeEvent
        public static void caps(RegisterCapabilitiesEvent e) {
            e.register(SoulData.class);
        }
    }

    private static final class Provider implements ICapabilitySerializable<CompoundTag> {
        private final SoulData data = new SoulData();
        private final LazyOptional<SoulData> lazy = LazyOptional.of(() -> data);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return CAP.orEmpty(cap, lazy);
        }

        @Override
        public CompoundTag serializeNBT() {
            return data.save();
        }

        @Override
        public void deserializeNBT(CompoundTag t) {
            data.load(t);
        }
    }
}
