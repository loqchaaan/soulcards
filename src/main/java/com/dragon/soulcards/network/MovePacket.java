package com.dragon.soulcards.network;

import com.dragon.soulcards.game.Vanilla;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: something only the client notices. The server checks whether there is a card for it. */
public record MovePacket(What what, int arg) {
    /** arg: 1 = left, -1 = right; nothing; the id of the enemy behind the wall. */
    public enum What { SIDESTEP, BUMP, THROUGH_WALL }

    MovePacket(FriendlyByteBuf b) {
        this(b.readEnum(What.class), b.readVarInt());
    }

    void write(FriendlyByteBuf b) {
        b.writeEnum(what);
        b.writeVarInt(arg);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p == null) return;
        switch (what) {
            case SIDESTEP -> Vanilla.sidestep(p, arg);
            case BUMP -> Vanilla.bump(p);
            case THROUGH_WALL -> Vanilla.throughWall(p, arg);
        }
    }
}
