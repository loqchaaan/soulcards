package com.dragon.soulcards.network;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Skills;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the skill key was pressed for this card. */
public record UseSkillPacket(int card) {
    UseSkillPacket(FriendlyByteBuf b) {
        this(b.readVarInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(card);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p != null) Skills.use(p, Card.byIndex(card));
    }
}
