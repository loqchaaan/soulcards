package com.dragon.soulcards.network;

import com.dragon.soulcards.game.PerkEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the player swings at nothing. The server isn't told by itself, and some skills start from it. */
public record SwingPacket() {
    SwingPacket(FriendlyByteBuf b) {
        this();
    }

    void write(FriendlyByteBuf b) {}

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p != null) PerkEvents.swing(p);
    }
}
