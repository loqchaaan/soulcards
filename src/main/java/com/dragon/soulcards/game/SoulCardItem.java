package com.dragon.soulcards.game;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A card lying in the world. Picking it up (or using it) puts it into the collection. */
public class SoulCardItem extends Item {
    /** Whose drop it is: nobody else can pick it up. */
    static final String OWNER = "SoulOwner";

    public final Card card;

    public SoulCardItem(Card card) {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
        this.card = card;
    }

    static boolean mayPickUp(ItemStack stack, Player p) {
        return !stack.hasTag() || !stack.getTag().hasUUID(OWNER) || stack.getTag().getUUID(OWNER).equals(p.getUUID());
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.soulcards.card", card.title());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.soulcards.card.use").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            stack.shrink(1);
            Souls.grant(p, card);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** A thin column of light so the card is easy to find. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity e) {
        Level level = e.level();
        if (level.isClientSide && e.tickCount % 2 == 0) {
            level.addParticle(ParticleTypes.END_ROD, e.getX(), e.getY() + 0.3 + level.random.nextDouble() * 2.5, e.getZ(), 0, 0.04, 0);
        }
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
