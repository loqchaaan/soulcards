package com.dragon.soulcards.client;

import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.network.CardActionPacket;
import com.dragon.soulcards.network.CardActionPacket.Action;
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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Left: the three slots, all cards, found combos. Right: the chosen card and its upgrades. */
public class SoulScreen extends Screen {
    private static final int W = 312, H = 232;
    private static final int SLOT_W = 47, SLOT_H = 40, CELL = 24, COLUMNS = 6;
    private static final int TEXT = 0xE8E6F0, DIM = 0x9A96AC, WEAK = 0xF0A090, GOLD = 0xFFC83D, LEVEL = 0x8FE0F0;

    private static Card chosen = Card.CREEPER;

    /** Where closing leads back to: the inventory, or null for the game. */
    private final Screen parent;
    private final Map<Card, LivingEntity> mobs = new EnumMap<>(Card.class);
    private final List<Card> cards = Card.available();
    private int left, top;

    /** A button of the right side; rebuilt every frame, clicks go to what was drawn last. */
    private record Button(int x, int y, int w, int h, Component label, Component tip, boolean enabled, boolean marked, Runnable action) {}
    private final List<Button> buttons = new ArrayList<>();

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

    /** What the card has gained at its level. */
    static List<Component> upgrades(Card c) {
        List<Component> out = new ArrayList<>();
        int level = ClientSoul.DATA.level(c);
        if (level >= 2) out.add(c.text("lv2"));
        if (level >= 3) out.add(c.hasChoice() ? c.text(ClientSoul.DATA.usesSecond(c) ? "b.text" : "a.text") : c.text("lv3"));
        return out;
    }

    // ---- where things are

    private int slotX(int i) { return left + 8 + i * (SLOT_W + 4); }
    private int slotY() { return top + 20; }
    private int cellX(int i) { return left + 8 + i % COLUMNS * (CELL + 1); }
    private int cellY(int i) { return top + 76 + i / COLUMNS * (CELL + 1); }
    private int detailX() { return left + 164; }
    private int detailW() { return W - 8 - 164; }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        SoulData d = ClientSoul.DATA;
        buttons.clear();
        box(g, left, top, W, H, 0xF0161420, 0xFF4A4460);
        g.drawString(font, title, left + 8, top + 7, TEXT);
        Component shards = Component.translatable("screen.soulcards.shards", d.shards);
        g.drawString(font, shards, left + 158 - font.width(shards), top + 7, LEVEL);

        for (int i = 0; i < SoulData.SLOTS; i++) {
            Card c = d.slots[i];
            boolean hover = in(mx, my, slotX(i), slotY(), SLOT_W, SLOT_H);
            box(g, slotX(i), slotY(), SLOT_W, SLOT_H, 0xFF221F30, c != null ? SoulHud.frame(c) : hover ? 0xFF8A84A8 : 0xFF3A3650);
            if (c != null) {
                mob(g, c, slotX(i) + SLOT_W / 2, slotY() + SLOT_H - 5, SLOT_W - 10, SLOT_H - 11, false);
            } else {
                g.drawCenteredString(font, String.valueOf(i + 1), slotX(i) + SLOT_W / 2, slotY() + SLOT_H / 2 - 4, 0x5A5670);
            }
        }

        int owned = 0;
        for (Card c : cards) if (d.owns(c)) owned++;
        g.drawString(font, Component.translatable("screen.soulcards.codex", owned, cards.size()), left + 8, top + 65, DIM);
        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            int x = cellX(i), y = cellY(i);
            boolean hover = in(mx, my, x, y, CELL, CELL);
            box(g, x, y, CELL, CELL, d.has(c) ? 0xFF3A3458 : 0xFF1E1B2A, c == chosen ? 0xFFFFFFFF : hover ? 0xFF8A84A8 : d.owns(c) ? SoulHud.frame(c) : 0xFF3A3650);
            mob(g, c, x + CELL / 2, y + CELL - 3, CELL - 6, CELL - 6, !d.owns(c));
            // a dot per level above the first
            for (int l = 1; l < d.level(c); l++) g.fill(x + 2, y + 1 + l * 3, x + 4, y + 3 + l * 3, 0xFF000000 | LEVEL);
        }
        combos(g, d);
        detail(g, d);

        Button hovered = null;
        for (Button b : buttons) {
            boolean hover = in(mx, my, b.x, b.y, b.w, b.h);
            if (hover) hovered = b;
            box(g, b.x, b.y, b.w, b.h, b.marked ? 0xFF2F6070 : !b.enabled ? 0xFF201D2C : hover ? 0xFF4A4468 : 0xFF332F48, b.marked ? 0xFF8FE0F0 : b.enabled ? 0xFF6A6488 : 0xFF3A3650);
            float scale = Math.min(1, (b.w - 6F) / font.width(b.label));
            g.pose().pushPose();
            g.pose().translate(b.x + b.w / 2F, b.y + b.h / 2F - 4 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, b.label, 0, 0, b.enabled || b.marked ? TEXT : 0x6A667C);
            g.pose().popPose();
        }
        super.render(g, mx, my, partial);
        if (hovered != null && hovered.tip != null) g.renderTooltip(font, font.split(hovered.tip, 180), mx, my);
    }

    private void combos(GuiGraphics g, SoulData d) {
        int all = 0;
        for (Combo c : Combo.values()) if (c.isAvailable()) all++;
        int y = top + 179;
        g.drawString(font, Component.translatable("screen.soulcards.combos", d.combos.size(), Math.max(all, d.combos.size())), left + 8, y, DIM);
        for (Combo c : d.combos) {
            y += 10;
            fit(g, List.of(Component.translatable("screen.soulcards.recipe", c.title(), c.a.title(), c.b.title())), new int[]{GOLD}, left + 8, y, 150, 10);
        }
    }

    private void detail(GuiGraphics g, SoulData d) {
        Card c = chosen;
        int x = detailX(), w = detailW(), y = top + 8, bottom = top + H - 8;
        boolean owned = d.owns(c);
        box(g, x, y, w, 46, 0xFF0F0D17, owned ? SoulHud.frame(c) : 0xFF3A3650);
        mob(g, c, x + w / 2, y + 42, w - 20, 36, !owned);
        y += 51;

        g.drawString(font, owned ? c.title() : Component.literal("？？？"), x, y, owned ? c.color : DIM);
        if (!owned) {
            List<Component> how = new ArrayList<>(List.of(Component.translatable("screen.soulcards.how." + c.source.name().toLowerCase(java.util.Locale.ROOT))));
            if (c.source == Card.Source.KILL) how.add(Component.translatable("screen.soulcards.kills", d.kills.getOrDefault(c, 0)));
            fit(g, how, new int[]{TEXT, DIM}, x, y + 13, w, bottom - y - 13);
            return;
        }
        int level = d.level(c);
        g.drawString(font, "Lv." + level, x + w - font.width("Lv." + level), y, LEVEL);

        // from the bottom up: equip, then the upgrades, the text gets the rest
        int by = bottom - 16;
        boolean on = d.has(c);
        int free = free(d);
        buttons.add(new Button(x, by, w, 16, Component.translatable("screen.soulcards." + (on ? "remove" : free >= 0 ? "equip" : "full")), null, on || free >= 0, false,
                () -> send(on ? slotOf(d, c) : free, on ? null : c)));
        int spare = d.spare(c), half = w / 2 - 1;
        if (spare > 0) {
            by -= 16;
            buttons.add(new Button(x, by, w, 14, Component.translatable("screen.soulcards.dismantle", spare), Component.translatable("screen.soulcards.dismantle.tip"), true, false, () -> act(c, Action.DISMANTLE)));
        }
        if (level < Balance.MAX_LEVEL) {
            by -= 16;
            buttons.add(new Button(x, by, half, 14, Component.translatable("screen.soulcards.upgrade", spare), Component.translatable("screen.soulcards.upgrade.tip"), spare > 0, false, () -> act(c, Action.UPGRADE)));
            buttons.add(new Button(x + w - half, by, half, 14, Component.translatable("screen.soulcards.upgrade_shards", d.shards, Balance.SHARDS_PER_LEVEL), Component.translatable("screen.soulcards.upgrade_shards.tip", Balance.SHARDS_PER_LEVEL), d.shards >= Balance.SHARDS_PER_LEVEL, false, () -> act(c, Action.UPGRADE_SHARDS)));
        } else if (c.hasChoice()) {
            by -= 16;
            boolean b = d.usesSecond(c);
            buttons.add(new Button(x, by, half, 14, c.text("a"), c.text("a.text"), true, !b, () -> act(c, Action.CHOOSE_A)));
            buttons.add(new Button(x + w - half, by, half, 14, c.text("b"), c.text("b.text"), true, b, () -> act(c, Action.CHOOSE_B)));
        }

        List<Component> lines = new ArrayList<>(List.of(c.text("personality"), c.text("ability"), c.text("weakness")));
        int[] colors = {DIM, TEXT, WEAK, 0, 0};
        lines.add(Component.translatable("screen.soulcards.level", 2, c.text("lv2")));
        lines.add(Component.translatable("screen.soulcards.level", 3, c.hasChoice() ? Component.translatable("screen.soulcards.or", c.text("a"), c.text("b")) : c.text("lv3")));
        colors[3] = level >= 2 ? LEVEL : 0x5F6A78;
        colors[4] = level >= 3 ? LEVEL : 0x5F6A78;
        fit(g, lines, colors, x, y + 13, w, by - y - 16);
    }

    /** Writes paragraphs into a box, as large as they fit. */
    private void fit(GuiGraphics g, List<Component> texts, int[] colors, int x, int y, int w, int h) {
        for (float scale = 1; ; scale -= 0.05F) {
            List<List<FormattedCharSequence>> parts = new ArrayList<>();
            float need = 0;
            for (Component t : texts) {
                List<FormattedCharSequence> lines = font.split(t, (int) (w / scale));
                parts.add(lines);
                need += lines.size() * 10 + 3;
            }
            if ((need - 3) * scale > h && scale > 0.55F) continue;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            int line = 0;
            for (int i = 0; i < parts.size(); i++) {
                for (FormattedCharSequence s : parts.get(i)) {
                    g.drawString(font, s, 0, line, colors[i]);
                    line += 10;
                }
                line += 3;
            }
            g.pose().popPose();
            return;
        }
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, fill);
        g.renderOutline(x, y, w, h, border);
    }

    /** Draws the mob itself, or only its shadow while the card is unknown. */
    private void mob(GuiGraphics g, Card c, int x, int bottom, int maxW, int maxH, boolean shadow) {
        LivingEntity e = mobs.computeIfAbsent(c, k -> k.mob() != null && k.mob().create(minecraft.level) instanceof LivingEntity made ? made : null);
        if (e == null) return;
        e.tickCount = minecraft.player.tickCount;
        int scale = (int) Math.max(4, Math.min(maxH / Math.max(0.5F, e.getBbHeight()), maxW / Math.max(0.5F, e.getBbWidth() * 1.2F)));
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

    private static void act(Card c, Action what) {
        Net.CHANNEL.sendToServer(new CardActionPacket(c.ordinal(), what));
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
        for (int i = 0; i < cards.size(); i++) {
            if (in(mx, my, cellX(i), cellY(i), CELL, CELL)) {
                chosen = cards.get(i);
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
        for (Button b : buttons) {
            if (b.enabled && in(mx, my, b.x, b.y, b.w, b.h)) {
                b.action.run();
                return true;
            }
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
