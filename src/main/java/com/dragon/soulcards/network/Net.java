package com.dragon.soulcards.network;

import com.dragon.soulcards.SoulCards;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String VERSION = "8";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SoulCards.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() {}

    public static void register() {
        CHANNEL.messageBuilder(SyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncPacket::write).decoder(SyncPacket::new).consumerMainThread(SyncPacket::handle).add();
        CHANNEL.messageBuilder(FanfarePacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FanfarePacket::write).decoder(FanfarePacket::new).consumerMainThread(FanfarePacket::handle).add();
        CHANNEL.messageBuilder(EquipPacket.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder(EquipPacket::write).decoder(EquipPacket::new).consumerMainThread(EquipPacket::handle).add();
        CHANNEL.messageBuilder(UseSkillPacket.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UseSkillPacket::write).decoder(UseSkillPacket::new).consumerMainThread(UseSkillPacket::handle).add();
        CHANNEL.messageBuilder(SwingPacket.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SwingPacket::write).decoder(SwingPacket::new).consumerMainThread(SwingPacket::handle).add();
        CHANNEL.messageBuilder(MovePacket.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MovePacket::write).decoder(MovePacket::new).consumerMainThread(MovePacket::handle).add();
        CHANNEL.messageBuilder(LoadoutPacket.class, 7, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LoadoutPacket::write).decoder(LoadoutPacket::new).consumerMainThread(LoadoutPacket::handle).add();
        CHANNEL.messageBuilder(ShowPacket.class, 8, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShowPacket::write).decoder(ShowPacket::new).consumerMainThread(ShowPacket::handle).add();
        CHANNEL.messageBuilder(CardActionPacket.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CardActionPacket::write).decoder(CardActionPacket::new).consumerMainThread(CardActionPacket::handle).add();
    }

    public static void send(ServerPlayer p, Object packet) {
        if (p.connection != null) CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet);
    }
}
