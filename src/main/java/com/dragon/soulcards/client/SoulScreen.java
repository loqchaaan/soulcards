package com.dragon.soulcards.client;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.network.EquipPacket;
import com.dragon.soulcards.network.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Left: the three slots, all cards, found combos. Right: the chosen card. */
public class SoulScreen extends Screen {
    private static final int W = 312, H = 212;
    private static final int SLOT_W = 44, SLOT_H = 50, CELL_W = 33, CELL_H = 38;
    private static final int TEXT = 0xE8E6F0, DIM = 0x9A96AC, WEAK = 0xF0A090, GOLD = 0xFFC83D;

    private static Card chosen = Card.CREEPER;

    private final Map<Card, LivingEntity> mobs = new EnumMap<>(Card.class);
    private int left, top;

    /** Where closing leads back to: the inventory, or null for the game. */
    private final Screen parent;

    public SoulScreen(Screen parent) {
        super(Component.translatable("screen.soulcards.title"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- where things are

    private int slotX(int i) { return left + 8 + i * (SLOT_W + 4); }
    private int slotY() { return top + 22; }
    private int cellX(int i) { return left + 8 + i % 4 * (CELL_W + 3); }
    private int cellY(int i) { return top + 90 + i / 4 * (CELL_H + 3); }
    private int detailX() { return left + 160; }
    private int buttonY() { return top + H - 24; }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        SoulData d = ClientSoul.DATA;
        box(g, left, top, W, H, 0xF0161420, 0xFF4A4460);
        g.drawString(font, title, left + 8, top + 8, TEXT);

        for (int i = 0; i < SoulData.SLOTS; i++) {
            Card c = d.slots[i];
            boolean hover = in(mx, my, slotX(i), slotY(), SLOT_W, SLOT_H);
            box(g, slotX(i), slotY(), SLOT_W, SLOT_H, 0xFF221F30, c != null ? 0xFF000000 | c.color : hover ? 0xFF8A84A8 : 0xFF3A3650);
            if (c != null) {
                mob(g, c, slotX(i) + SLOT_W / 2, slotY() + SLOT_H - 6, SLOT_W - 10, SLOT_H - 14, false);
            } else {
                g.drawCenteredString(font, String.valueOf(i + 1), slotX(i) + SLOT_W / 2, slotY() + SLOT_H / 2 - 4, 0x5A5670);
            }
        }

        int owned = 0;
        for (Card c : Card.values()) if (d.owns(c)) owned++;
        g.drawString(font, Component.translatable("screen.soulcards.codex", owned, Card.values().length), left + 8, top + 78, DIM);
        for (Card c : Card.values()) {
            int x = cellX(c.ordinal()), y = cellY(c.ordinal());
            boolean hover = in(mx, my, x, y, CELL_W, CELL_H);
            box(g, x, y, CELL_W, CELL_H, d.has(c) ? 0xFF2E2A44 : 0xFF1E1B2A, c == chosen ? 0xFFFFFFFF : hover ? 0xFF8A84A8 : d.owns(c) ? 0xFF000000 | c.color : 0xFF3A3650);
            mob(g, c, x + CELL_W / 2, y + CELL_H - 4, CELL_W - 8, CELL_H - 9, !d.owns(c));
        }
        combos(g, d);
        detail(g, d, mx, my);
        super.render(g, mx, my, partial);
    }

    private void combos(GuiGraphics g, SoulData d) {
        int y = top + 90 + 2 * (CELL_H + 3) + 4;
        g.drawString(font, Component.translatable("screen.soulcards.combos", d.combos.size(), Combo.values().length), left + 8, y, DIM);
        for (Combo c : d.combos) {
            y += 11;
            g.drawString(font, Component.translatable("screen.soulcards.recipe", c.title(), c.a.title(), c.b.title()), left + 8, y, GOLD);
        }
    }

    private void detail(GuiGraphics g, SoulData d, int mx, int my) {
        Card c = chosen;
        int x = detailX(), w = left + W - 8 - x, y = top + 8;
        boolean owned = d.owns(c);
        box(g, x, y, w, 58, 0xFF0F0D17, owned ? 0xFF000000 | c.color : 0xFF3A3650);
        mob(g, c, x + w / 2, y + 53, w - 20, 46, !owned);
        y += 63;

        g.drawString(font, owned ? c.title() : Component.literal("？？？"), x, y, owned ? c.color : DIM);
        if (d.copies(c) > 1) g.drawString(font, "×" + d.copies(c), x + w - font.width("×" + d.copies(c)), y, DIM);
        y += 13;
        if (!owned) {
            y = text(g, Component.translatable("screen.soulcards.how." + (c.peaceful ? "watch" : "kill"), c.title()), x, y, w, TEXT) + 4;
            if (!c.peaceful) text(g, Component.translatable("screen.soulcards.kills", d.kills.getOrDefault(c, 0)), x, y, w, DIM);
            return;
        }
        y = text(g, c.text("personality"), x, y, w, DIM) + 4;
        y = text(g, c.text("ability"), x, y, w, TEXT) + 4;
        text(g, c.text("weakness"), x, y, w, WEAK);

        boolean hover = in(mx, my, x, buttonY(), w, 16), on = d.has(c);
        box(g, x, buttonY(), w, 16, hover ? 0xFF4A4468 : 0xFF332F48, 0xFF6A6488);
        String label = on ? "remove" : free(d) >= 0 ? "equip" : "full";
        g.drawCenteredString(font, Component.translatable("screen.soulcards." + label), x + w / 2, buttonY() + 4, TEXT);
    }

    private int text(GuiGraphics g, Component t, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(t, w)) {
            g.drawString(font, line, x, y, color);
            y += 10;
        }
        return y;
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, fill);
        g.renderOutline(x, y, w, h, border);
    }

    /** Draws the mob itself, or only its shadow while the card is unknown. */
    private void mob(GuiGraphics g, Card c, int x, int bottom, int maxW, int maxH, boolean shadow) {
        LivingEntity e = mobs.computeIfAbsent(c, k -> (LivingEntity) k.mob.create(minecraft.level));
        if (e == null) return;
        e.tickCount = minecraft.player.tickCount;
        int scale = (int) Math.max(6, Math.min(maxH / e.getBbHeight(), maxW / (e.getBbWidth() * 1.2F)));
        if (shadow) g.setColor(0.05F, 0.05F, 0.08F, 1);
        InventoryScreen.renderEntityInInventoryFollowsAngle(g, x, bottom, scale, 0.5F, 0, e);
        if (shadow) g.setColor(1, 1, 1, 1);
    }

    // ---- input

    private static int free(SoulData d) {
        for (int i = 0; i < SoulData.SLOTS; i++) if (d.slots[i] == null) return i;
        return -1;
    }

    private static int slotOf(SoulData d, Card c) {
        for (int i = 0; i < SoulData.SLOTS; i++) if (d.slots[i] == c) return i;
        return -1;
    }

    private static void send(int slot, Card c) {
        Net.CHANNEL.sendToServer(new EquipPacket(slot, c == null ? -1 : c.ordinal()));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && click(mx, my)) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private boolean click(double mx, double my) {
        SoulData d = ClientSoul.DATA;
        for (Card c : Card.values()) {
            if (in(mx, my, cellX(c.ordinal()), cellY(c.ordinal()), CELL_W, CELL_H)) {
                chosen = c;
                return true;
            }
        }
        for (int i = 0; i < SoulData.SLOTS; i++) {
            if (!in(mx, my, slotX(i), slotY(), SLOT_W, SLOT_H)) continue;
            // an owned card that isn't in use goes into the clicked slot; otherwise the slot's card is shown
            if (d.owns(chosen) && !d.has(chosen)) send(i, chosen);
            else if (d.slots[i] != null) chosen = d.slots[i];
            return true;
        }
        int x = detailX();
        if (d.owns(chosen) && in(mx, my, x, buttonY(), left + W - 8 - x, 16)) {
            if (d.has(chosen)) send(slotOf(d, chosen), null);
            else if (free(d) >= 0) send(free(d), chosen);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientEvents.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
