package com.dragon.soulcards.network;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Souls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: a button of the card screen, a star, or a new card was looked at. */
public record CardActionPacket(int card, Action action) {
    public enum Action { UPGRADE, UPGRADE_SHARDS, DISMANTLE, CHOOSE_A, CHOOSE_B, FAVOURITE, NO_FAVOURITE, SEEN, TAKE, TAKE_ALL }

    CardActionPacket(FriendlyByteBuf b) {
        this(b.readVarInt(), b.readEnum(Action.class));
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(card);
        b.writeEnum(action);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        Card what = Card.byIndex(card);
        if (p != null && what != null) Souls.act(p, what, action);
    }
}
