package com.dragon.soulcards.client;

import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.Combo;
import com.dragon.soulcards.game.Cover;
import com.dragon.soulcards.game.Goal;
import com.dragon.soulcards.game.Resonance;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.Souls;
import com.dragon.soulcards.network.CardActionPacket;
import com.dragon.soulcards.network.CardActionPacket.Action;
import com.dragon.soulcards.network.EquipPacket;
import com.dragon.soulcards.network.LoadoutPacket;
import com.dragon.soulcards.network.Net;
import com.dragon.soulcards.network.ShowPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Left: the three slots, all cards, the ways to the windows. Right: the chosen card and its upgrades. */
public class SoulScreen extends Screen {
    private static final int W = 312, H = 232;
    private static final int SLOT_W = 47, SLOT_H = 40, CELL = 24, COLUMNS = 6;
    /** The part with all cards: headings and rows of cards, scrolled by pixels. */
    private static final int GRID_X = 8, GRID_Y = 76, GRID_W = COLUMNS * (CELL + 1) - 1, GRID_H = 4 * (CELL + 1), HEAD = 12;
    private static final int TEXT = 0xE8E6F0, DIM = 0x9A96AC, WEAK = 0xF0A090, GOLD = 0xFFC83D, LEVEL = 0x8FE0F0;

    private static Card chosen = Card.CREEPER;
    private static int scroll;
    private enum Window { NONE, SORT, FILTER, LOADOUTS, COMBOS, RESONANCE, GOALS }
    private Window window = Window.NONE;
    private final Codex codex = Codex.get();
    private EditBox searchBox;
    /** Saved sets: which one is being named, and what has to be clicked a second time (set * 2, + 1 to forget it). -1 = none. */
    private EditBox nameBox;
    private int naming = -1, justNamed = -1, sure = -1;

    /** Where closing leads back to: the inventory, or null for the game. */
    private final Screen parent;
    private final Map<Card, LivingEntity> mobs = new java.util.HashMap<>();
    private Codex.Page page = codex.arrange(ClientSoul.DATA);
    /** One line of the grid: a heading, up to six cards, or only a note. */
    private record Row(int y, int h, Codex.Section head, List<Card> cards, Component note) {}
    private final List<Row> rows = new ArrayList<>();
    private int content, revision;
    private int left, top;

    /** A button of the right side; rebuilt every frame, clicks go to what was drawn last. */
    private record Button(int x, int y, int w, int h, Component label, Component tip, boolean enabled, boolean marked, Runnable action) {}
    private final List<Button> buttons = new ArrayList<>();

    public SoulScreen(Screen parent) {
        super(Component.translatable("screen.soulcards.title"));
        this.parent = parent;
    }

    /** Applies the order and the filters. */
    private void arrange() {
        revision = ClientSoul.DATA.revision;
        page = codex.arrange(ClientSoul.DATA);
        rows.clear();
        content = 0;
        for (Codex.Section s : page.sections()) {
            row(HEAD, s, List.of(), null);
            if (codex.isFolded(s)) continue;
            for (int i = 0; i < s.cards().size(); i += COLUMNS) row(CELL + 1, null, s.cards().subList(i, Math.min(i + COLUMNS, s.cards().size())), null);
        }
        if (page.hidden() > 0) row(HEAD, null, List.of(), Component.translatable("screen.soulcards.hidden", page.hidden()));
        else if (page.total() == 0) row(HEAD, null, List.of(), Component.translatable("screen.soulcards.nothing"));
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private void row(int h, Codex.Section head, List<Card> cards, Component note) {
        rows.add(new Row(content, h, head, cards, note));
        content += h;
    }

    /** After a click on an order or a filter. */
    private void changed() {
        scroll = 0;
        arrange();
    }

    private int maxScroll() {
        return Math.max(0, content - GRID_H);
    }

    /** Chooses a card and scrolls to it. */
    void show(Card c) {
        chosen = c;
        for (Row r : rows) if (r.cards.contains(c)) scroll = Mth.clamp(r.y - HEAD, 0, maxScroll());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        searchBox = new EditBox(font, left + 52, top + 5, 60, 11, Component.translatable("screen.soulcards.search"));
        searchBox.setHint(Component.translatable("screen.soulcards.search").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        searchBox.setMaxLength(30);
        searchBox.setValue(codex.search);
        searchBox.setResponder(s -> {
            codex.search = s;
            changed();
        });
        addRenderableWidget(searchBox);
        naming = -1;
        nameBox = new EditBox(font, 0, 0, 72, 14, Component.translatable("screen.soulcards.loadout.name"));
        nameBox.setMaxLength(SoulData.NAME_LENGTH);
        arrange();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** What the card has gained at its level. */
    static List<Component> upgrades(Card c) {
        List<Component> out = new ArrayList<>();
        int level = ClientSoul.DATA.level(c);
        if (level >= 2 && !c.byHand()) out.add(Component.translatable(level >= 3 ? "screen.soulcards.lv3.any" : "screen.soulcards.lv2.any"));
        if (!c.byHand()) return out;
        if (level >= 2) out.add(c.text("lv2"));
        if (level >= 3) out.add(c.hasChoice() ? c.text(ClientSoul.DATA.usesSecond(c) ? "b.text" : "a.text") : c.text("lv3"));
        return out;
    }

    // ---- where things are

    private int slotX(int i) { return left + 8 + i * (SLOT_W + 4); }
    private int slotY() { return top + 20; }
    private int gridY() { return top + GRID_Y; }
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
        page(g, d.cover);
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

        fit(g, List.of(Component.translatable("screen.soulcards.codex", page.owned(), page.total())), new int[]{DIM}, left + 8, top + 65, 44, 10);
        Component arrow = Component.literal(codex.reverse ? " ▲" : " ▼");
        buttons.add(new Button(left + 54, top + 62, 56, 12, codex.order.title().copy().append(arrow), Component.translatable("screen.soulcards.sort.tip"), true, window == Window.SORT, () -> window = Window.SORT));
        int filters = codex.filters.size();
        buttons.add(new Button(left + 112, top + 62, 46, 12, filters == 0 ? Component.translatable("screen.soulcards.filter") : Component.translatable("screen.soulcards.filter.some", filters),
                Component.translatable("screen.soulcards.filter.tip"), true, filters > 0, () -> window = Window.FILTER));
        // what lies under a window doesn't light up
        grid(g, d, window == Window.NONE ? mx : -1, my);
        below(g, d);
        // the windows to sort and with the saved sets take the place of the chosen card, so that the cards stay in view
        if (window != Window.SORT && window != Window.LOADOUTS) detail(g, d);
        Button hovered = draw(g, buttons, window == Window.NONE ? mx : -1, my);
        super.render(g, mx, my, partial);
        if (window != Window.NONE) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            inWindow.clear();
            if (window == Window.SORT) sortWindow(g);
            else if (window == Window.LOADOUTS) loadoutWindow(g, d);
            else if (window == Window.COMBOS) comboWindow(g, d);
            else if (window == Window.RESONANCE) resonanceWindow(g, d);
            else if (window == Window.GOALS) goalWindow(g, d);
            else filterWindow(g);
            hovered = draw(g, inWindow, mx, my);
            if (naming >= 0) nameBox.render(g, mx, my, partial);
            g.pose().popPose();
        }
        if (hovered == null || hovered.tip == null) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 600);
        g.renderTooltip(font, font.split(hovered.tip, 180), mx, my);
        g.pose().popPose();
    }

    /** Returns the one under the mouse. */
    private Button draw(GuiGraphics g, List<Button> list, int mx, int my) {
        Button hovered = null;
        for (Button b : list) {
            boolean hover = in(mx, my, b.x, b.y, b.w, b.h);
            if (hover) hovered = b;
            box(g, b.x, b.y, b.w, b.h, b.marked ? 0xFF2F6070 : !b.enabled ? 0xFF201D2C : hover ? 0xFF4A4468 : 0xFF332F48, b.marked ? hover ? 0xFFFFFFFF : 0xFF8FE0F0 : b.enabled ? 0xFF6A6488 : 0xFF3A3650);
            float scale = Math.min(1, (b.w - 6F) / font.width(b.label));
            g.pose().pushPose();
            g.pose().translate(b.x + b.w / 2F, b.y + b.h / 2F - 4 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, b.label, 0, 0, b.enabled || b.marked ? TEXT : 0x6A667C);
            g.pose().popPose();
        }
        return hovered;
    }

    private void grid(GuiGraphics g, SoulData d, int mx, int my) {
        int x = left + GRID_X, y = gridY();
        if (maxScroll() > 0) {
            int bar = Math.max(8, GRID_H * GRID_H / content);
            g.fill(left + 159, y, left + 161, y + GRID_H, 0xFF26222F);
            g.fill(left + 159, y + (GRID_H - bar) * scroll / maxScroll(), left + 161, y + (GRID_H - bar) * scroll / maxScroll() + bar, 0xFF8A84A8);
        }
        boolean inside = in(mx, my, x, y, GRID_W, GRID_H);
        g.enableScissor(x, y, x + GRID_W, y + GRID_H);
        for (Row r : rows) {
            int ry = y + r.y - scroll;
            if (ry + r.h <= y || ry >= y + GRID_H) continue;
            if (r.head != null) {
                boolean hover = inside && my >= ry && my < ry + r.h;
                g.fill(x, ry, x + GRID_W, ry + HEAD - 1, hover ? 0xFF3A3458 : 0xFF26222F);
                Component count = Component.literal(r.head.owned() + "/" + r.head.total());
                int w = font.width(count);
                g.drawString(font, count, x + GRID_W - w - 2, ry + 2, r.head.owned() == r.head.total() ? GOLD : DIM);
                line(g, Component.literal(codex.isFolded(r.head) ? "▶ " : "▼ ").append(r.head.title()), x + 2, ry + 2, GRID_W - w - 8, TEXT);
            } else if (r.note != null) {
                line(g, r.note, x + 2, ry + 2, GRID_W - 4, DIM);
            }
            for (int i = 0; i < r.cards.size(); i++) {
                Card c = r.cards.get(i);
                int cx = x + i * (CELL + 1);
                boolean hover = inside && in(mx, my, cx, ry, CELL, CELL);
                box(g, cx, ry, CELL, CELL, d.has(c) ? 0xFF3A3458 : 0xFF1E1B2A, c == chosen ? 0xFFFFFFFF : hover ? 0xFF8A84A8 : d.owns(c) ? SoulHud.frame(c) : 0xFF3A3650);
                mob(g, c, cx + CELL / 2, ry + CELL - 3, CELL - 6, CELL - 6, !d.owns(c));
                marks(g, c, cx, ry, CELL);
                int kills = d.kills.getOrDefault(c, 0);
                String number = codex.order == Codex.Order.COPIES && d.spare(c) > 0 ? "+" + d.spare(c) : codex.order == Codex.Order.KILLS && !d.owns(c) && kills > 0 ? kills + "/20" : "";
                small(g, number, cx + CELL - 1 - font.width(number) * 0.5F, ry + CELL - 6, TEXT);
            }
        }
        g.disableScissor();
    }

    /** The signs on a card: a dot per level above the first, the star, and that it is new. Above the mob. */
    static void marks(GuiGraphics g, Card c, int x, int y, int size) {
        SoulData d = ClientSoul.DATA;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        for (int l = 1; l < d.level(c); l++) g.fill(x + 2, y + 1 + l * 3, x + 4, y + 3 + l * 3, 0xFF000000 | LEVEL);
        g.pose().popPose();
        if (d.isFavourite(c)) small(g, "★", x + size - 6, y + 1, GOLD);
        if (d.isNew(c)) small(g, "NEW", x + 2, y + size - 6, 0xFF7A7A);
    }

    /** Half as large, above the mobs. */
    private static void small(GuiGraphics g, String s, float x, float y, int color) {
        if (s.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 300);
        g.pose().scale(0.5F, 0.5F, 1);
        g.drawString(Minecraft.getInstance().font, s, 0, 0, color);
        g.pose().popPose();
    }

    /** One line, smaller if it is too long. */
    private void line(GuiGraphics g, Component text, int x, int y, int w, int color) {
        float scale = Math.min(1, (float) w / font.width(text));
        g.pose().pushPose();
        g.pose().translate(x, y + 4 - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color);
        g.pose().popPose();
    }

    // ---- the windows

    private final List<Button> inWindow = new ArrayList<>();
    private static final int SORT_H = 134, FILTER_Y = 18;

    /** On the right, in the place of the chosen card. */
    private boolean aside() { return window == Window.SORT || window == Window.LOADOUTS; }
    private int windowX() { return aside() ? detailX() : left; }
    private int windowY() { return top + (window == Window.SORT ? GRID_Y - 14 : window == Window.LOADOUTS ? 8 : FILTER_Y); }
    private int windowW() { return aside() ? detailW() : W; }
    private int windowH() { return window == Window.SORT ? SORT_H : window == Window.LOADOUTS ? H - 16 : H - FILTER_Y; }

    private void chip(int x, int y, int w, Component label, Component tip, boolean marked, Runnable action) {
        // a name that had to shrink can be read in the tooltip
        if (tip == null && font.width(label) > (w - 6) * 1.4F) tip = label;
        inWindow.add(new Button(x, y, w, 12, label, tip, true, marked, action));
    }

    private void sortWindow(GuiGraphics g) {
        int x = windowX(), y = windowY(), w = windowW(), half = (w - 11) / 2;
        box(g, x, y, w, SORT_H, 0xFF161420, 0xFF8A84A8);
        g.drawString(font, Component.translatable("screen.soulcards.sort"), x + 5, y + 4, TEXT);
        y += 16;
        Codex.Order[] orders = Codex.Order.values();
        for (int i = 0; i < orders.length; i++) {
            Codex.Order o = orders[i];
            boolean on = o == codex.order;
            chip(x + 4 + i % 2 * (half + 3), y + i / 2 * 14, half, on ? o.title().copy().append(codex.reverse ? " ▲" : " ▼") : o.title(), Component.translatable("screen.soulcards.order." + o.id() + ".tip"), on, () -> {
                codex.sort(o);
                changed();
            });
        }
        y += 60;
        chip(x + 4, y, w - 8, Component.translatable("screen.soulcards.owned_first"), null, codex.ownedFirst, () -> {
            codex.ownedFirst = !codex.ownedFirst;
            changed();
        });
        chip(x + 4, y + 14, w - 8, Component.translatable("screen.soulcards.equipped_first"), null, codex.equippedFirst, () -> {
            codex.equippedFirst = !codex.equippedFirst;
            changed();
        });
        chip(x + 4, y + 32, half, Component.translatable("screen.soulcards.fold_all"), null, false, () -> {
            for (Codex.Section s : page.sections()) codex.folded.add(s.id());
            changed();
        });
        chip(x + 7 + half, y + 32, half, Component.translatable("screen.soulcards.unfold_all"), null, false, () -> {
            for (Codex.Section s : page.sections()) codex.folded.remove(s.id());
            changed();
        });
    }

    private static void send(int set, LoadoutPacket.Action what, String name) {
        Net.CHANNEL.sendToServer(new LoadoutPacket(set, what, name));
    }

    /** Six sets of three cards: put on, keep, name, forget. */
    private void loadoutWindow(GuiGraphics g, SoulData d) {
        int x = windowX(), y = windowY(), w = windowW(), third = (w - 12) / 3;
        box(g, x, y, w, windowH(), 0xFF161420, 0xFF8A84A8);
        g.drawString(font, Component.translatable("screen.soulcards.loadouts"), x + 5, y + 5, TEXT);
        y += 17;
        boolean any = d.slots[0] != null || d.slots[1] != null || d.slots[2] != null;
        for (int i = 0; i < SoulData.LOADOUTS; i++, y += 33) {
            int set = i;
            SoulData.Loadout l = d.loadouts[i];
            if (l == null) {
                inWindow.add(new Button(x + 4, y, w - 8, 16, Component.translatable("screen.soulcards.loadout.save"), Component.translatable("screen.soulcards.loadout.save.tip"), any, false, () -> send(set, LoadoutPacket.Action.SAVE, "")));
                continue;
            }
            Component name = Souls.loadoutName(l, i);
            if (naming == i) nameBox.setPosition(x + 5, y + 1);
            else inWindow.add(new Button(x + 4, y, 74, 16, name, Component.translatable("screen.soulcards.loadout.wear.tip"), true, d.wears(i), () -> send(set, LoadoutPacket.Action.WEAR, "")));
            for (int s = 0; s < SoulData.SLOTS; s++) {
                Card c = l.cards().get(s);
                inWindow.add(new Button(x + 81 + s * 18, y, 17, 16, Component.empty(), c == null ? null : c.title(), false, false, () -> {}));
                if (c != null) g.renderItem(SoulHud.stack(c), x + 81 + s * 18, y);
            }
            twice(x + 4, y + 18, third, "save", i * 2, any && !d.wears(i), () -> send(set, LoadoutPacket.Action.SAVE, ""));
            inWindow.add(new Button(x + 6 + third, y + 18, third, 12, Component.translatable("screen.soulcards.loadout.rename" + (naming == i ? ".done" : "")), null, true, naming == i, () -> {
                if (justNamed == set) return;
                naming = set;
                nameBox.setValue(l.name());
                nameBox.setFocused(true);
                nameBox.moveCursorToEnd();
            }));
            twice(x + 8 + third * 2, y + 18, third, "forget", i * 2 + 1, true, () -> send(set, LoadoutPacket.Action.CLEAR, ""));
        }
    }

    /** What would lose something asks first. */
    private void twice(int x, int y, int w, String what, int id, boolean enabled, Runnable action) {
        inWindow.add(new Button(x, y, w, 12, Component.translatable("screen.soulcards.loadout." + (sure == id ? "sure" : what.equals("save") ? "replace" : what)), what.equals("save") ? Component.translatable("screen.soulcards.loadout.replace.tip") : null, enabled, sure == id, () -> {
            if (sure == id) {
                sure = -1;
                action.run();
            } else {
                sure = id;
            }
        }));
    }

    private void named() {
        if (naming >= 0) send(naming, LoadoutPacket.Action.RENAME, nameBox.getValue());
        naming = -1;
    }

    private void closeWindow() {
        named();
        sure = -1;
        window = Window.NONE;
    }

    private void filterWindow(GuiGraphics g) {
        int x = left, y = windowY();
        box(g, x, y, W, windowH(), 0xFF161420, 0xFF8A84A8);
        y += 4;
        Map<String, Component> state = new java.util.LinkedHashMap<>(), skill = new java.util.LinkedHashMap<>(), role = new java.util.LinkedHashMap<>(), attack = new java.util.LinkedHashMap<>(), source = new java.util.LinkedHashMap<>(), group = new java.util.LinkedHashMap<>(), mod = new java.util.LinkedHashMap<>();
        for (String s : List.of(Codex.OWNED, Codex.MISSING, Codex.UPGRADE, Codex.RAINBOW, Codex.STAR)) state.put(s, Component.translatable("screen.soulcards.filter." + s));
        for (String s : List.of(Codex.KEY, Codex.ALWAYS)) skill.put(s, Component.translatable("screen.soulcards.filter." + s));
        for (Codex.Role r : Codex.Role.values()) role.put(Codex.role(r), r.title());
        for (Codex.Attack k : Codex.Attack.values()) attack.put(Codex.attack(k), k.title());
        for (Card.Source s : Codex.SOURCES) source.put(Codex.source(s), Codex.sourceName(s));
        for (Codex.Group k : Codex.Group.values()) group.put(Codex.group(k), k.title());
        for (String m : Codex.mods(Card.available())) mod.put("mod:" + m, Codex.modName(m));
        // state and skill share a line
        chips(g, "state", state, left + 8, y, 205, 5);
        y = chips(g, "skill", skill, left + 217, y, 89, 2);
        y = chips(g, "role", role, left + 8, y, W - 14, 7);
        // what kind of attack: right below, no heading of its own
        line(g, Component.literal("└"), left + 11, y, 10, DIM);
        y = chips(g, null, attack, left + 22, y - 2, W - 28, 6);
        y = chips(g, "source", source, left + 8, y, W - 14, 6);
        y = chips(g, "group", group, left + 8, y, W - 14, 5);
        chips(g, "mod", mod, left + 8, y, W - 14, 5);
        int by = top + H - 17;
        Component count = page.hidden() > 0 ? Component.translatable("screen.soulcards.filter.count_hidden", page.total(), page.hidden()) : Component.translatable("screen.soulcards.filter.count", page.total());
        line(g, count, x + 8, by + 3, 160, LEVEL);
        inWindow.add(new Button(x + W - 134, by, 62, 13, Component.translatable("screen.soulcards.filter.clear"), null, !codex.filters.isEmpty(), false, () -> {
            codex.filters.clear();
            changed();
        }));
        inWindow.add(new Button(x + W - 70, by, 62, 13, Component.translatable("screen.soulcards.close"), null, true, false, () -> window = Window.NONE));
    }

    /** A heading and its filters; returns where the next one starts. */
    private int chips(GuiGraphics g, String title, Map<String, Component> filters, int x, int y, int w, int columns) {
        if (title != null) {
            line(g, Component.translatable("screen.soulcards.filter.by." + title), x, y, w, DIM);
            y += 10;
        }
        int step = w / columns, i = 0;
        for (var f : filters.entrySet()) {
            chip(x + i % columns * step, y + i / columns * 13, step - 2, f.getValue(), null, codex.filters.contains(f.getKey()), () -> {
                codex.toggle(f.getKey());
                changed();
            });
            i++;
        }
        return y + (i + columns - 1) / columns * 13 + 2;
    }

    // ---- the lists: found combos, resonances, goals

    /** First line that is shown of the window with a list, and how many lines it can go down. */
    private int listAt, listEnd;

    private void open(Window w) {
        window = w;
        listAt = 0;
    }

    private void send(boolean cover, int index) {
        Net.CHANNEL.sendToServer(new ShowPacket(cover, index));
    }

    /** The frame of such a window; returns where the first line goes. */
    private int listWindow(GuiGraphics g, Component head, int lines, int h) {
        int y = windowY(), room = (windowH() - 38) / h;
        box(g, left, y, W, windowH(), 0xFF161420, 0xFF8A84A8);
        line(g, head, left + 8, y + 5, W - 16, TEXT);
        listEnd = Math.max(0, lines - room);
        listAt = Mth.clamp(listAt, 0, listEnd);
        if (listEnd > 0) {
            int all = room * h, bar = Math.max(8, all * room / lines);
            g.fill(left + W - 6, y + 17, left + W - 4, y + 17 + all, 0xFF26222F);
            g.fill(left + W - 6, y + 17 + (all - bar) * listAt / listEnd, left + W - 4, y + 17 + (all - bar) * listAt / listEnd + bar, 0xFF8A84A8);
        }
        inWindow.add(new Button(left + W - 70, top + H - 17, 62, 13, Component.translatable("screen.soulcards.close"), null, true, false, this::closeWindow));
        return y + 17;
    }

    private boolean shown(int i, int h) {
        return i >= listAt && i < listAt + (windowH() - 38) / h;
    }

    private void comboWindow(GuiGraphics g, SoulData d) {
        List<Combo> all = new ArrayList<>(d.combos);
        int missing = combosLeft(d), h = 27;
        int y = listWindow(g, Component.translatable("screen.soulcards.combos", all.size(), all.size() + missing), all.size(), h);
        for (int i = 0; i < all.size(); i++) {
            if (!shown(i, h)) continue;
            Combo c = all.get(i);
            int cy = y + (i - listAt) * h;
            boolean on = d.has(c);
            g.fill(left + 6, cy, left + W - 9, cy + h - 2, on ? 0xFF3A3458 : 0xFF1E1B2A);
            line(g, c.title(), left + 9, cy + 1, 100, GOLD);
            line(g, Component.translatable("screen.soulcards.pair", c.a.title(), c.b.title()), left + 114, cy + 1, W - 126, on ? LEVEL : DIM);
            fit(g, List.of(c.text()), new int[]{TEXT}, left + 9, cy + 11, W - 21, 14);
        }
        line(g, missing > 0 ? Component.translatable("screen.soulcards.combos.left", missing) : Component.translatable("screen.soulcards.combos.all"), left + 8, top + H - 14, W - 84, DIM);
    }

    private static int combosLeft(SoulData d) {
        int n = 0;
        for (Combo c : Combo.values()) if (c.isAvailable() && !d.combos.contains(c)) n++;
        return n;
    }

    private void resonanceWindow(GuiGraphics g, SoulData d) {
        Resonance[] all = Resonance.values();
        int h = 27, y = listWindow(g, Component.translatable("screen.soulcards.resonance.head"), all.length, h);
        for (int i = 0; i < all.length; i++) {
            if (!shown(i, h)) continue;
            Resonance r = all[i];
            int cy = y + (i - listAt) * h, n = r.cards(d);
            g.fill(left + 6, cy, left + W - 9, cy + h - 2, n == 3 ? 0xFF3A3458 : 0xFF1E1B2A);
            line(g, r.group.title(), left + 9, cy + 3, 84, n > 0 ? LEVEL : DIM);
            line(g, Component.literal(n + "/3"), left + 9, cy + 13, 30, n == 3 ? GOLD : DIM);
            line(g, r.title(), left + 98, cy + 1, 120, GOLD);
            fit(g, List.of(r.text()), new int[]{TEXT}, left + 98, cy + 11, W - 112, 14);
        }
    }

    private void goalWindow(GuiGraphics g, SoulData d) {
        Goal[] all = Goal.values();
        int h = 15, y = listWindow(g, Component.translatable("screen.soulcards.goals.head"), all.length + 1, h);
        for (int i = 0; i <= all.length; i++) {
            if (!shown(i, h)) continue;
            int cy = y + (i - listAt) * h;
            Goal goal = i == 0 ? null : all[i - 1];
            boolean done = goal == null || d.goals.contains(goal);
            g.fill(left + 6, cy, left + W - 9, cy + h - 1, 0xFF1E1B2A);
            line(g, goal == null ? Component.translatable("screen.soulcards.goals.none") : goal.text(), left + 9, cy + 3, 118, done ? TEXT : DIM);
            if (goal != null) line(g, done ? Component.literal("✔") : Component.literal(goal.progress(d) + "/" + goal.need), left + 131, cy + 3, 38, done ? GOLD : DIM);
            inWindow.add(new Button(left + 172, cy + 1, 78, 12, goal == null ? Component.translatable("screen.soulcards.goals.no_title") : goal.title(), Component.translatable("screen.soulcards.goals.title.tip"), done, done && d.title == goal,
                    () -> send(false, goal == null ? -1 : goal.ordinal())));
            Cover c = goal == null ? Cover.PLAIN : goal.cover;
            if (c != null) inWindow.add(new Button(left + 252, cy + 1, 50, 12, c.title(), Component.translatable("screen.soulcards.goals.cover.tip"), done, d.cover == c, () -> send(true, c.ordinal())));
        }
        line(g, Component.translatable("screen.soulcards.goals.count", d.goals.size(), all.length), left + 8, top + H - 14, W - 84, LEVEL);
    }

    // ---- the cover

    /** Small pictures, one per cover, scattered over the page. */
    private static final Map<Cover, String[]> SIGNS = Map.ofEntries(
            Map.entry(Cover.LEATHER, new String[]{"##...##", ".......", "##...##"}),
            Map.entry(Cover.OLD_BOOK, new String[]{"#######", ".......", "#####..", ".......", "######."}),
            Map.entry(Cover.GOLD, new String[]{"...#...", "..###..", ".#####.", "..###..", "...#..."}),
            Map.entry(Cover.FOREST, new String[]{"....##.", "..####.", ".####..", ".###...", "#......"}),
            Map.entry(Cover.SKY, new String[]{"..###..", ".#####.", "#######"}),
            Map.entry(Cover.SEA, new String[]{".##....", "#..#..#", "....##."}),
            Map.entry(Cover.NIGHT, new String[]{"...#...", "...#...", ".#####.", "...#...", "...#..."}),
            Map.entry(Cover.END, new String[]{"..###..", ".#...#.", "#..#..#", ".#...#.", "..###.."}),
            Map.entry(Cover.HELLFIRE, new String[]{"...#...", "..##...", "..###..", ".####..", ".#####.", "..###.."}),
            Map.entry(Cover.DRAGON, new String[]{"#.....#", "##...##", ".#####.", "...#..."}),
            Map.entry(Cover.RAINBOW, new String[]{"..###..", ".#...#.", "#..#..#", "..#.#.."}));

    /** The page itself: its colour, the signs on it and the frame. */
    private void page(GuiGraphics g, Cover c) {
        int frame = c == Cover.RAINBOW ? SoulHud.rainbow(0) : 0xFF000000 | c.frame;
        box(g, left, top, W, H, 0xF0000000 | c.page, frame);
        String[] sign = SIGNS.get(c);
        if (sign == null) return;
        g.renderOutline(left + 2, top + 2, W - 4, H - 4, frame & 0x60FFFFFF);
        for (int row = 0, y = top + 8; y < top + H - 8; row++, y += 18) for (int x = left + 8 + row % 2 * 13; x < left + W - 10; x += 26) {
            // faint enough to read what stands on it
            int color = (c == Cover.RAINBOW ? SoulHud.rainbow((x - left) / (float) W) & 0xFFFFFF : c.sign) | 0x1E000000;
            for (int i = 0; i < sign.length; i++) for (int k = 0; k < sign[i].length(); k++) if (sign[i].charAt(k) == '#') g.fill(x + k, y + i, x + k + 1, y + i + 1, color);
        }
    }

    /** Left, below the cards: the ways to the windows, and what holds right now. */
    private void below(GuiGraphics g, SoulData d) {
        int y = top + 179, x = left + 8, half = 74;
        buttons.add(new Button(x, y, half, 13, Component.translatable("screen.soulcards.loadouts"), Component.translatable("screen.soulcards.loadouts.tip"), true, window == Window.LOADOUTS, () -> open(Window.LOADOUTS)));
        buttons.add(new Button(x + 76, y, half, 13, Component.translatable("screen.soulcards.combos", d.combos.size(), d.combos.size() + combosLeft(d)), Component.translatable("screen.soulcards.combos.tip"), true, false, () -> open(Window.COMBOS)));
        buttons.add(new Button(x, y + 15, half, 13, Component.translatable("screen.soulcards.resonance"), Component.translatable("screen.soulcards.resonance.tip"), true, Resonance.of(d) != null, () -> open(Window.RESONANCE)));
        buttons.add(new Button(x + 76, y + 15, half, 13, Component.translatable("screen.soulcards.goals", d.goals.size(), Goal.values().length), Component.translatable("screen.soulcards.goals.tip"), true, false, () -> open(Window.GOALS)));
        Resonance best = null;
        for (Resonance r : Resonance.values()) if (r.cards(d) > (best == null ? 1 : best.cards(d))) best = r;
        if (best != null) line(g, best.cards(d) == 3 ? Component.translatable("screen.soulcards.resonance.on", best.group.title(), best.title()) : Component.translatable("screen.soulcards.resonance.count", best.group.title(), best.cards(d)), x, y + 31, 150, best.cards(d) == 3 ? GOLD : DIM);
        if (d.title != null) line(g, Component.translatable("screen.soulcards.my_title", d.title.title()), x, y + 41, 150, LEVEL);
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
            buttons.add(new Button(x, by, half, 14, Component.translatable("screen.soulcards.dismantle"), Component.translatable("screen.soulcards.dismantle.tip"), true, false, () -> act(c, Action.DISMANTLE)));
            buttons.add(new Button(x + w - half, by, half, 14, Component.translatable("screen.soulcards.take", spare), Component.translatable("screen.soulcards.take.tip"), true, false, () -> act(c, hasShiftDown() ? Action.TAKE_ALL : Action.TAKE)));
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

        List<Component> lines = new ArrayList<>(List.of(Combo.story(c), ability(c), c.text("weakness")));
        int[] colors = {DIM, TEXT, WEAK, 0, 0, DIM};
        lines.add(Component.translatable("screen.soulcards.level", 2, c.byHand() ? c.text("lv2") : Component.translatable("screen.soulcards.lv2.any")));
        lines.add(Component.translatable("screen.soulcards.level", 3, !c.byHand() ? Component.translatable("screen.soulcards.lv3.any") : c.hasChoice() ? Component.translatable("screen.soulcards.or", c.text("a"), c.text("b")) : c.text("lv3")));
        colors[3] = level >= 2 ? LEVEL : 0x5F6A78;
        colors[4] = level >= 3 ? LEVEL : 0x5F6A78;
        lines.add(kin(c));
        fit(g, lines, colors, x, y + 13, w, by - y - 16);
    }

    /** Its group, and how many of them are in use. */
    static Component kin(Card c) {
        Resonance r = Resonance.of(Codex.Group.of(c));
        return Component.translatable("screen.soulcards.resonance.count", r.group.title(), r.cards(ClientSoul.DATA));
    }

    /** The skill with its name, if it has one. */
    static Component ability(Card c) {
        Component text = c.text("ability");
        if (!I18n.exists(c.key() + ".skill")) return text;
        return Component.translatable(c.active() ? "screen.soulcards.skill.key" : "screen.soulcards.skill", c.text("skill"), text);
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

    private static final Set<Card> BROKEN = new HashSet<>();

    /** Draws the mob itself, or only its shadow while the card is unknown. */
    private void mob(GuiGraphics g, Card c, int x, int bottom, int maxW, int maxH, boolean shadow) {
        LivingEntity e = mobs.computeIfAbsent(c, k -> k.mob() != null && k.mob().create(minecraft.level) instanceof LivingEntity made ? made : null);
        if (e == null || BROKEN.contains(c)) {
            g.renderItem(SoulHud.stack(c), x - 8, bottom - maxH / 2 - 8);
            return;
        }
        e.tickCount = minecraft.player.tickCount;
        int scale = (int) Math.max(1, Math.min(maxH / Math.max(0.5F, e.getBbHeight()), maxW / Math.max(0.5F, e.getBbWidth() * 1.2F)));
        // the long ones (serpents, dragons) must not reach into the cells next to theirs
        g.enableScissor(x - maxW / 2 - 2, bottom - maxH - 2, x + maxW / 2 + 2, bottom + 2);
        if (shadow) g.setColor(0.05F, 0.05F, 0.08F, 1);
        g.pose().pushPose();
        try {
            InventoryScreen.renderEntityInInventoryFollowsAngle(g, x, bottom, scale, 0.5F, 0, e);
        } catch (RuntimeException broken) {
            // a mob that can't be drawn outside of the world: its picture instead, for good
            BROKEN.add(c);
            com.mojang.logging.LogUtils.getLogger().warn("Soul Cards can't draw {}", c.mobId, broken);
        }
        g.pose().popPose();
        if (shadow) g.setColor(1, 1, 1, 1);
        g.disableScissor();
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
        if (window != Window.NONE) {
            if (button == 0) {
                if (naming >= 0 && nameBox.mouseClicked(mx, my, button)) return true;
                // a click on anything else ends the naming, and the question
                justNamed = naming;
                named();
                int before = sure;
                if (press(inWindow, mx, my)) sound();
                else if (!in(mx, my, windowX(), windowY(), windowW(), windowH())) closeWindow();
                justNamed = -1;
                if (before == sure) sure = -1;
            }
            return true;
        }
        Card star = button == 1 ? cardAt(mx, my) : null;
        if (star != null) {
            SoulData d = ClientSoul.DATA;
            d.favourite(star, !d.isFavourite(star));
            act(star, d.isFavourite(star) ? Action.FAVOURITE : Action.NO_FAVOURITE);
            if (codex.filters.contains(Codex.STAR)) arrange();
            sound();
            return true;
        }
        if (button == 0 && click(mx, my)) {
            setFocused(null);
            searchBox.setFocused(false);
            sound();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private static void sound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    private Row rowAt(double mx, double my) {
        if (!in(mx, my, left + GRID_X, gridY(), GRID_W, GRID_H)) return null;
        double y = my - gridY() + scroll;
        for (Row r : rows) if (y >= r.y && y < r.y + r.h) return r;
        return null;
    }

    private Card cardAt(double mx, double my) {
        Row r = rowAt(mx, my);
        if (r == null || my - gridY() + scroll - r.y >= CELL) return null;
        for (int i = 0; i < r.cards.size(); i++) if (in(mx, my, left + GRID_X + i * (CELL + 1), gridY(), CELL, GRID_H)) return r.cards.get(i);
        return null;
    }

    private static boolean press(List<Button> list, double mx, double my) {
        for (Button b : list) {
            if (b.enabled && in(mx, my, b.x, b.y, b.w, b.h)) {
                b.action.run();
                return true;
            }
        }
        return false;
    }

    private boolean click(double mx, double my) {
        SoulData d = ClientSoul.DATA;
        Card c = cardAt(mx, my);
        if (c != null) {
            chosen = c;
            return true;
        }
        Row r = rowAt(mx, my);
        if (r != null && r.head != null) {
            if (!codex.search.isBlank()) return false;
            if (!codex.folded.remove(r.head.id())) codex.folded.add(r.head.id());
            arrange();
            return true;
        }
        for (int i = 0; i < SoulData.SLOTS; i++) {
            if (!in(mx, my, slotX(i), slotY(), SLOT_W, SLOT_H)) continue;
            // an owned card that isn't in use goes into the clicked slot; otherwise the slot's card is shown
            if (d.owns(chosen) && !d.has(chosen)) send(i, chosen);
            else if (d.slots[i] != null) chosen = d.slots[i];
            return true;
        }
        return press(buttons, mx, my);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        if (window == Window.COMBOS || window == Window.RESONANCE || window == Window.GOALS) {
            listAt = Mth.clamp(listAt - (int) Math.signum(by), 0, listEnd);
            return true;
        }
        if (window == Window.FILTER || window == Window.LOADOUTS || mx >= left + 164 || maxScroll() == 0) return super.mouseScrolled(mx, my, by);
        scroll = Mth.clamp(scroll - (int) Math.signum(by) * (hasShiftDown() ? GRID_H : CELL + 1), 0, maxScroll());
        return true;
    }

    @Override
    public void tick() {
        searchBox.tick();
        nameBox.tick();
        if (revision != ClientSoul.DATA.revision) arrange();
        // it is on the right now: no longer new
        if (window == Window.NONE) see(chosen);
    }

    static void see(Card c) {
        if (ClientSoul.DATA.seen(c)) act(c, Action.SEEN);
    }

    @Override
    public void removed() {
        named();
        codex.save();
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return naming >= 0 ? nameBox.charTyped(c, mods) : super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (naming >= 0) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) naming = -1;
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) named();
            else nameBox.keyPressed(key, scan, mods);
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && window != Window.NONE) {
            closeWindow();
            return true;
        }
        if (!searchBox.isFocused() && ClientEvents.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
