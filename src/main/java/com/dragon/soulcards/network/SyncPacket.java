package com.dragon.soulcards.network;

import com.dragon.soulcards.client.ClientSoul;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: the player's own card data, either all of it or only what changes all the time. */
public record SyncPacket(boolean all, CompoundTag data) {
    SyncPacket(FriendlyByteBuf b) {
        this(b.readBoolean(), b.readNbt());
    }

    void write(FriendlyByteBuf b) {
        b.writeBoolean(all);
        b.writeNbt(data);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        if (all) ClientSoul.DATA.load(data);
        else ClientSoul.DATA.loadState(data);
    }
}
