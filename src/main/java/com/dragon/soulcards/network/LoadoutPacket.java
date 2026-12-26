package com.dragon.soulcards.network;

import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.Souls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: put on, keep, name or forget one of the saved sets of cards. The name is only for RENAME. */
public record LoadoutPacket(int index, Action action, String name) {
    public enum Action { WEAR, SAVE, RENAME, CLEAR }

    public LoadoutPacket(int index, Action action) {
        this(index, action, "");
    }

    LoadoutPacket(FriendlyByteBuf b) {
        this(b.readVarInt(), b.readEnum(Action.class), b.readUtf(SoulData.NAME_LENGTH));
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(index);
        b.writeEnum(action);
        b.writeUtf(name, SoulData.NAME_LENGTH);
    }

    void handle(Supplier<NetworkEvent.Context> c) {
        ServerPlayer p = c.get().getSender();
        if (p != null) Souls.loadout(p, index, action, name);
    }
}
