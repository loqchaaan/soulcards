package com.dragon.soulcards.network;

import com.dragon.soulcards.client.ClientSoul;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: celebrate a new card or a found combo. */
public record FanfarePacket(boolean isCombo, int index) {
    public static FanfarePacket card(Card c) {
        return new FanfarePacket(false, c.ordinal());
    }

    public static FanfarePacket combo(Combo c) {
        return new FanfarePacket(true, c.ordinal());
    }

    FanfarePacket(FriendlyByteBuf b) {
        this(b.readBoolean(), b.readVarInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeBoolean(isCombo);
        b.writeVarInt(index);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ClientSoul.FANFARES.add(this);
    }
}
