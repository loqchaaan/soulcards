package com.dragon.soulcards.network;

import com.dragon.soulcards.game.Souls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the title to go by (the number of its goal, -1 = none), or the cover of the codex. */
public record ShowPacket(boolean cover, int index) {
    ShowPacket(FriendlyByteBuf b) {
        this(b.readBoolean(), b.readVarInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeBoolean(cover);
        b.writeVarInt(index);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p != null) Souls.show(p, cover, index);
    }
}
