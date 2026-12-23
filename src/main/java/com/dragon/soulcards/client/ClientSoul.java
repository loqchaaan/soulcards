package com.dragon.soulcards.client;

import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.network.FanfarePacket;

import java.util.ArrayDeque;
import java.util.Deque;

/** The client's copy of its player's cards. No Minecraft client classes here: the packets refer to it on servers too. */
public final class ClientSoul {
    public static final SoulData DATA = new SoulData();
    public static final Deque<FanfarePacket> FANFARES = new ArrayDeque<>();

    private ClientSoul() {}
}
