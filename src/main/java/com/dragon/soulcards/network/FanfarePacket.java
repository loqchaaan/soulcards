package com.dragon.soulcards.network;

import com.dragon.soulcards.client.ClientSoul;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Goal;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: celebrate a new card, a rainbow card, a found combo or a reached goal. */
public record FanfarePacket(Kind kind, int index) {
    public enum Kind { CARD, RAINBOW, COMBO, GOAL }

    public static FanfarePacket card(Card c, boolean rainbow) {
        return new FanfarePacket(rainbow ? Kind.RAINBOW : Kind.CARD, c.ordinal());
    }

    public static FanfarePacket combo(Combo c) {
        return new FanfarePacket(Kind.COMBO, c.ordinal());
    }

    public static FanfarePacket goal(Goal g) {
        return new FanfarePacket(Kind.GOAL, g.ordinal());
    }

    FanfarePacket(FriendlyByteBuf b) {
        this(b.readEnum(Kind.class), b.readVarInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeEnum(kind);
        b.writeVarInt(index);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ClientSoul.FANFARES.add(this);
    }
}
