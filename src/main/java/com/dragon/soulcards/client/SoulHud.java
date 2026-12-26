package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Goal;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.network.FanfarePacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Bottom left: the equipped cards with their cooldowns. Top: the banner for new cards and combos. */
final class SoulHud {
    private static final int BANNER_TIME = 90;
    private static FanfarePacket banner;
    private static int bannerAge;

    private SoulHud() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (banner != null && ++bannerAge > BANNER_TIME) banner = null;
        if (banner != null || ClientSoul.FANFARES.isEmpty() || mc.screen != null && !(mc.screen instanceof SoulScreen)) return;
        banner = ClientSoul.FANFARES.poll();
        bannerAge = 0;
        if (banner.kind() == FanfarePacket.Kind.COMBO || banner.kind() == FanfarePacket.Kind.GOAL) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1));
        } else {
            Card c = Card.byIndex(banner.index());
            if (c != null) mc.gameRenderer.displayItemActivation(stack(c));
            if (banner.kind() == FanfarePacket.Kind.RAINBOW) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.3F, 1));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2F, 0.8F));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1));
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        if (SoulCards.SHOW_HUD.get() && !mc.player.isSpectator()) cards(mc, g, height);
        if (banner != null) banner(mc.font, g, partial, width);
    }

    private static void cards(Minecraft mc, GuiGraphics g, int height) {
        SoulData d = ClientSoul.DATA;
        if (d.slots[0] == null && d.slots[1] == null && d.slots[2] == null) return;
        long now = mc.level.getGameTime();
        Card selected = ClientEvents.selected();
        int y = height - 22;
        for (int i = 0; i < SoulData.SLOTS; i++) {
            Card c = d.slots[i];
            int x = 4 + i * 20;
            g.fill(x, y, x + 18, y + 18, 0x80101018);
            if (c == null) continue;
            g.renderItem(stack(c), x + 1, y + 1);
            if (d.isRainbow(c)) g.renderOutline(x, y, 18, 18, rainbow(i * 0.15F));
            if (c == selected) {
                g.renderOutline(x - 1, y - 1, 20, 20, 0xFFFFE27A);
                Component key = ClientEvents.SKILL.getTranslatedKeyMessage();
                g.drawCenteredString(mc.font, key, x + 9, y - 11, 0xFFE27A);
            }
            cooldown(mc.font, g, x, y, d.cooldown(c.id, now), d.cooldownLength(c.id));
            // what the card has stored: blood (bright when full), an egg
            if (c == Card.MOSQUITO && d.blood > 0) stored(mc.font, g, x, y, String.valueOf(d.blood), d.bloodFull() ? 0xFF4050 : 0xE8A0A0);
            if (c == Card.QUEEN && d.egg) stored(mc.font, g, x, y, "●", 0xF0E4FF);
            int n = c.does("plates") ? d.plates : c.does("load") ? d.loaded : c.does("swallow") ? d.bellySize : c.does("sword") ? d.swords : d.shown.getOrDefault(c.id, 0);
            if (n > 0) stored(mc.font, g, x, y, String.valueOf(n), 0xFFE0A0);
        }
        for (Combo c : d.combos) {
            // what happens a few times an hour would only hide the card
            if (d.has(c) && d.cooldownLength(c.id) <= 1200) cooldown(mc.font, g, 4 + slotOf(d, c.b) * 20, y, d.cooldown(c.id, now), d.cooldownLength(c.id));
        }
    }

    private static void stored(Font font, GuiGraphics g, int x, int y, String text, int color) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.drawString(font, text, x + 18 - font.width(text), y + 10, color);
        g.pose().popPose();
    }

    private static int slotOf(SoulData d, Card c) {
        for (int i = 0; i < SoulData.SLOTS; i++) if (d.slots[i] == c) return i;
        return 0;
    }

    /** The item of an owned card, with the glint if it is a rainbow one. */
    static ItemStack stack(Card c) {
        ItemStack s = SoulCards.stack(c);
        if (ClientSoul.DATA.isRainbow(c)) SoulCardItem.makeRainbow(s);
        return s;
    }

    /** A colour that wanders through the rainbow; offset 0-1 shifts it. */
    static int rainbow(float offset) {
        return 0xFF000000 | Mth.hsvToRgb((Util.getMillis() % 3000 / 3000F + offset) % 1, 0.6F, 1);
    }

    /** The frame colour of an owned card. */
    static int frame(Card c) {
        return ClientSoul.DATA.isRainbow(c) ? rainbow(c.ordinal() * 0.07F) : 0xFF000000 | c.color;
    }

    private static void cooldown(Font font, GuiGraphics g, int x, int y, int left, int total) {
        if (left <= 0) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        int h = Mth.clamp(Mth.ceil(18F * left / total), 1, 18);
        g.fill(x, y + 18 - h, x + 18, y + 18, 0xA0000000);
        g.drawCenteredString(font, String.valueOf((left + 19) / 20), x + 9, y + 5, 0xFFFFFF);
        g.pose().popPose();
    }

    private static void banner(Font font, GuiGraphics g, float partial, int width) {
        float age = bannerAge + partial;
        float show = Mth.clamp(Math.min(age / 6, (BANNER_TIME - age) / 10), 0, 1);
        Goal goal = banner.kind() == FanfarePacket.Kind.GOAL ? Goal.values()[Mth.clamp(banner.index(), 0, Goal.values().length - 1)] : null;
        Card card = Card.byIndex(banner.index());
        Combo combo = banner.kind() == FanfarePacket.Kind.COMBO ? Combo.values()[Mth.clamp(banner.index(), 0, Combo.values().length - 1)] : null;
        if (card == null && combo == null && goal == null) return;
        Component top = Component.translatable("banner.soulcards." + banner.kind().name().toLowerCase(java.util.Locale.ROOT));
        Component name = goal != null ? goal.title() : combo != null ? combo.title() : card.title();
        int color = combo != null || goal != null ? 0xFFC83D : banner.kind() == FanfarePacket.Kind.RAINBOW ? rainbow(0) & 0xFFFFFF : card.color;

        int w = Math.max(font.width(top), font.width(name) * 2) + 40, h = 44;
        g.pose().pushPose();
        g.pose().translate(width / 2F, 18 + (1 - show) * -70, 300);
        g.fill(-w / 2, 0, w / 2, h, 0xD0101018);
        g.fill(-w / 2, 0, w / 2, 2, 0xFF000000 | color);
        g.fill(-w / 2, h - 2, w / 2, h, 0xFF000000 | color);
        g.drawCenteredString(font, top, 0, 7, 0xFFFFFF);
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(font, name, 0, 11, color);
        g.pose().popPose();
    }
}
