package com.dragon.soulcards.network;

import com.dragon.soulcards.client.ClientSoul;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: all of the player's own card data. */
public record SyncPacket(CompoundTag data) {
    SyncPacket(FriendlyByteBuf b) {
        this(b.readNbt());
    }

    void write(FriendlyByteBuf b) {
        b.writeNbt(data);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ClientSoul.DATA.load(data);
    }
}
