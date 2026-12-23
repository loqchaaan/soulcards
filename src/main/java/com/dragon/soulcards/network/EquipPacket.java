package com.dragon.soulcards.network;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Souls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: put a card into a slot (card -1 empties the slot). */
public record EquipPacket(int slot, int card) {
    EquipPacket(FriendlyByteBuf b) {
        this(b.readVarInt(), b.readInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(slot);
        b.writeInt(card);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p != null) Souls.equip(p, slot, Card.byIndex(card));
    }
}
