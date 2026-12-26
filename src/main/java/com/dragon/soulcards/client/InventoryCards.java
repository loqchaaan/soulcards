package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.Souls;
import com.dragon.soulcards.network.EquipPacket;
import com.dragon.soulcards.network.LoadoutPacket;
import com.dragon.soulcards.network.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The three card slots next to the inventory (above it; in creative left of it, because of the tabs).
 * Left click a slot: choose from the owned cards. Right click: take the card off. The book opens the codex,
 * the bundle the saved sets.
 */
@Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT)
public final class InventoryCards {
    private static final int SIZE = 20, STEP = 22, COLUMNS = 7, ROWS = 6, BOOK = SoulData.SLOTS, SETS = BOOK + 1, SET_WIDTH = 142;

    /** The slot whose list of cards is open, SETS = the saved sets, -1 = none. */
    private static int open = -1;
    /** We took the last mouse press, so the inventory must not see its release (it would drop a held item). */
    private static boolean tookPress;
    /** First visible row of the list. */
    private static int scroll;
    private static boolean ownTooltip;

    private InventoryCards() {}

    private static AbstractContainerScreen<?> inventory(Screen s) {
        if (!SoulCards.INVENTORY_CARDS.get()) return null;
        return s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen ? (AbstractContainerScreen<?>) s : null;
    }

    // ---- where things are (index 0-2 = slots, 3 = codex, 4 = saved sets)

    private static boolean creative(Screen s) {
        return s instanceof CreativeModeInventoryScreen;
    }

    private static int x(AbstractContainerScreen<?> s, int i) {
        return creative(s) ? Math.max(0, s.getGuiLeft() - STEP - 2) : s.getGuiLeft() + i * STEP;
    }

    private static int y(AbstractContainerScreen<?> s, int i) {
        return creative(s) ? s.getGuiTop() + i * STEP : Math.max(0, s.getGuiTop() - STEP - 1);
    }

    private static int listX(AbstractContainerScreen<?> s) {
        return creative(s) ? x(s, 0) + STEP : x(s, open);
    }

    private static int listY(AbstractContainerScreen<?> s) {
        return creative(s) ? y(s, open == SETS ? 0 : open) : y(s, 0) + STEP;
    }

    private static int listWidth() {
        return open == SETS ? SET_WIDTH : COLUMNS * STEP + 6;
    }

    private static int listHeight(int cards) {
        if (open == SETS) return SoulData.LOADOUTS * STEP + 6;
        return Math.min(ROWS, Math.max(1, (cards + COLUMNS - 1) / COLUMNS)) * STEP + 6;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    /** Sorted like the codex. Made once per frame, so that a click hits what was drawn. */
    private static List<Card> owned = List.of();

    private static List<Card> owned() {
        return owned;
    }

    private static List<Card> sorted() {
        Codex like = Codex.get(), mine = new Codex();
        mine.order = like.order;
        mine.reverse = like.reverse;
        mine.equippedFirst = like.equippedFirst;
        mine.filters.add(Codex.OWNED);
        return mine.arrange(ClientSoul.DATA).cards();
    }

    private static int lastRow(int cards) {
        return Math.max(0, (cards + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private static int visible(List<Card> cards) {
        scroll = Math.max(0, Math.min(scroll, lastRow(cards.size())));
        return Math.min(COLUMNS * ROWS, cards.size() - scroll * COLUMNS);
    }

    /** Index of the bar button under the mouse, or -1. */
    private static int barAt(AbstractContainerScreen<?> s, double mx, double my) {
        for (int i = 0; i <= SETS; i++) if (in(mx, my, x(s, i), y(s, i), SIZE, SIZE)) return i;
        return -1;
    }

    private static Card listAt(AbstractContainerScreen<?> s, double mx, double my) {
        List<Card> cards = owned();
        for (int i = 0; i < visible(cards); i++) {
            if (in(mx, my, listX(s) + 4 + i % COLUMNS * STEP, listY(s) + 4 + i / COLUMNS * STEP, SIZE, SIZE)) return cards.get(i + scroll * COLUMNS);
        }
        return null;
    }

    /** The saved set under the mouse, or -1. */
    private static int setAt(AbstractContainerScreen<?> s, double mx, double my) {
        for (int i = 0; i < SoulData.LOADOUTS; i++) if (in(mx, my, listX(s) + 4, listY(s) + 4 + i * STEP, SET_WIDTH - 8, SIZE)) return i;
        return -1;
    }

    // ---- drawing

    @SubscribeEvent
    public static void opened(ScreenEvent.Init.Post e) {
        open = -1;
        tookPress = false;
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post e) {
        AbstractContainerScreen<?> s = inventory(e.getScreen());
        if (s == null) return;
        GuiGraphics g = e.getGuiGraphics();
        int mx = e.getMouseX(), my = e.getMouseY();
        SoulData d = ClientSoul.DATA;
        int hover = barAt(s, mx, my);
        for (int i = 0; i < SoulData.SLOTS; i++) {
            Card c = d.slots[i];
            cell(g, x(s, i), y(s, i), c, i == open || i == hover ? 0xFFFFFFFF : c != null ? SoulHud.frame(c) : 0xFF6A6488);
            if (c == null) g.drawCenteredString(Minecraft.getInstance().font, "+", x(s, i) + SIZE / 2, y(s, i) + 6, 0x8A84A8);
        }
        cell(g, x(s, BOOK), y(s, BOOK), null, hover == BOOK ? 0xFFFFFFFF : 0xFF6A6488);
        g.renderItem(new ItemStack(Items.KNOWLEDGE_BOOK), x(s, BOOK) + 2, y(s, BOOK) + 2);
        cell(g, x(s, SETS), y(s, SETS), null, hover == SETS || open == SETS ? 0xFFFFFFFF : 0xFF6A6488);
        g.renderItem(new ItemStack(Items.BUNDLE), x(s, SETS) + 2, y(s, SETS) + 2);

        Card inList = null;
        List<Component> aboutSet = null;
        if (open == SETS) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            aboutSet = sets(g, s, mx, my);
            g.pose().popPose();
        } else if (open >= 0) {
            owned = sorted();
            // above item tooltips and the item held by the mouse
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            inList = list(g, s, mx, my);
            g.pose().popPose();
        }
        if (inList != null) SoulScreen.see(inList);
        List<Component> lines = aboutSet != null ? aboutSet : inList != null ? describe(inList, open >= 0 && d.slots[open] == inList ? "remove" : "equip")
                : open >= 0 || hover < 0 ? List.of()
                : hover == BOOK ? List.of(Component.translatable("inventory.soulcards.codex"))
                : hover == SETS ? List.of(Component.translatable("inventory.soulcards.sets"))
                : d.slots[hover] != null ? describe(d.slots[hover], "slot")
                : List.of(Component.translatable("inventory.soulcards.empty"));
        if (lines.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 700);
        ownTooltip = true;
        g.renderComponentTooltip(Minecraft.getInstance().font, lines, mx, my);
        ownTooltip = false;
        g.pose().popPose();
    }

    /** Draws the saved sets; returns what to say about the one under the mouse. */
    private static List<Component> sets(GuiGraphics g, AbstractContainerScreen<?> s, int mx, int my) {
        SoulData d = ClientSoul.DATA;
        var font = Minecraft.getInstance().font;
        int x = listX(s), y = listY(s), hover = setAt(s, mx, my);
        g.fill(x, y, x + listWidth(), y + listHeight(0), 0xFF161420);
        g.renderOutline(x, y, listWidth(), listHeight(0), 0xFF8A84A8);
        for (int i = 0; i < SoulData.LOADOUTS; i++) {
            int cy = y + 4 + i * STEP;
            SoulData.Loadout l = d.loadouts[i];
            g.fill(x + 4, cy, x + SET_WIDTH - 4, cy + SIZE, 0xE0221F30);
            g.renderOutline(x + 4, cy, SET_WIDTH - 8, SIZE, i == hover ? 0xFFFFFFFF : d.wears(i) ? 0xFFFFC83D : 0xFF3A3650);
            Component name = l == null ? Component.translatable("screen.soulcards.loadout.save") : Souls.loadoutName(l, i);
            int room = l == null ? SET_WIDTH - 16 : 70;
            float scale = Math.min(1, (float) room / font.width(name));
            g.pose().pushPose();
            g.pose().translate(x + 8, cy + SIZE / 2F - 4 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, name, 0, 0, l == null ? 0x8A84A8 : 0xE8E6F0);
            g.pose().popPose();
            if (l != null) for (int k = 0; k < SoulData.SLOTS; k++) if (l.cards().get(k) != null) g.renderItem(SoulHud.stack(l.cards().get(k)), x + 82 + k * 18, cy + 2);
        }
        if (hover < 0) return List.of();
        SoulData.Loadout l = d.loadouts[hover];
        if (l == null) return List.of(Component.translatable("screen.soulcards.loadout.save.tip"));
        List<Component> out = new ArrayList<>(List.of(Souls.loadoutName(l, hover)));
        for (Card c : l.cards()) if (c != null) out.add(c.title().withStyle(st -> st.withColor(c.color)));
        out.add(Component.translatable(d.wears(hover) ? "inventory.soulcards.set.worn" : "inventory.soulcards.equip").withStyle(ChatFormatting.YELLOW));
        return out;
    }

    /** Draws the open list; returns the card under the mouse. */
    private static Card list(GuiGraphics g, AbstractContainerScreen<?> s, int mx, int my) {
        List<Card> cards = owned();
        int x = listX(s), y = listY(s), w = listWidth(), h = listHeight(cards.size());
        g.fill(x, y, x + w, y + h, 0xFF161420);
        g.renderOutline(x, y, w, h, 0xFF8A84A8);
        if (cards.isEmpty()) {
            g.drawCenteredString(Minecraft.getInstance().font, Component.translatable("inventory.soulcards.none"), x + w / 2, y + h / 2 - 4, 0x9A96AC);
            return null;
        }
        Card hover = listAt(s, mx, my);
        if (lastRow(cards.size()) > 0) {
            int bar = Math.max(8, (h - 4) * ROWS / (lastRow(cards.size()) + ROWS)), at = y + 2 + (h - 4 - bar) * scroll / lastRow(cards.size());
            g.fill(x + w - 3, at, x + w - 1, at + bar, 0xFF8A84A8);
        }
        for (int i = 0; i < visible(cards); i++) {
            Card c = cards.get(i + scroll * COLUMNS);
            int cx = x + 4 + i % COLUMNS * STEP, cy = y + 4 + i / COLUMNS * STEP;
            cell(g, cx, cy, c, c == hover ? 0xFFFFFFFF : ClientSoul.DATA.has(c) ? 0xFFFFC83D : 0xFF3A3650);
            SoulScreen.marks(g, c, cx, cy, SIZE);
        }
        return hover;
    }

    private static void cell(GuiGraphics g, int x, int y, Card c, int border) {
        g.fill(x, y, x + SIZE, y + SIZE, 0xE0221F30);
        g.renderOutline(x, y, SIZE, SIZE, border);
        if (c != null) g.renderItem(SoulHud.stack(c), x + 2, y + 2);
    }

    private static List<Component> describe(Card c, String action) {
        List<Component> out = new ArrayList<>();
        out.add(c.title().withStyle(st -> st.withColor(c.color).withBold(true)).append(Component.literal("  Lv." + ClientSoul.DATA.level(c)).withStyle(ChatFormatting.GRAY)));
        wrap(out, com.dragon.soulcards.game.Combo.story(c), ChatFormatting.GRAY);
        wrap(out, SoulScreen.ability(c), ChatFormatting.WHITE);
        for (Component up : SoulScreen.upgrades(c)) wrap(out, up, ChatFormatting.AQUA);
        wrap(out, c.text("weakness"), ChatFormatting.RED);
        wrap(out, SoulScreen.kin(c), ChatFormatting.DARK_AQUA);
        out.add(Component.translatable("inventory.soulcards." + action).withStyle(ChatFormatting.YELLOW));
        return out;
    }

    /** Japanese text has no spaces, so long lines are broken here to keep the tooltip narrow. */
    private static void wrap(List<Component> out, Component text, ChatFormatting color) {
        for (FormattedText line : Minecraft.getInstance().font.getSplitter().splitLines(text, 170, Style.EMPTY)) {
            out.add(Component.literal(line.getString()).withStyle(color));
        }
    }

    /** While the list is open, tooltips of the items behind it would only be in the way. */
    @SubscribeEvent
    public static void tooltip(RenderTooltipEvent.Pre e) {
        if (open >= 0 && !ownTooltip && inventory(Minecraft.getInstance().screen) != null) e.setCanceled(true);
    }

    // ---- input

    @SubscribeEvent
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre e) {
        AbstractContainerScreen<?> s = inventory(e.getScreen());
        tookPress = s != null && click(s, e.getMouseX(), e.getMouseY(), e.getButton());
        if (tookPress) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void released(ScreenEvent.MouseButtonReleased.Pre e) {
        if (!tookPress) return;
        tookPress = false;
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void scrolled(ScreenEvent.MouseScrolled.Pre e) {
        AbstractContainerScreen<?> s = inventory(e.getScreen());
        if (s == null || open < 0 || open == SETS || !in(e.getMouseX(), e.getMouseY(), listX(s), listY(s), listWidth(), listHeight(owned().size()))) return;
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(e.getScrollDelta()), lastRow(owned().size())));
        e.setCanceled(true);
    }

    /** Esc closes the list first, then the inventory. */
    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (open < 0 || e.getKeyCode() != GLFW.GLFW_KEY_ESCAPE || inventory(e.getScreen()) == null) return;
        open = -1;
        e.setCanceled(true);
    }

    private static boolean click(AbstractContainerScreen<?> s, double mx, double my, int button) {
        SoulData d = ClientSoul.DATA;
        if (open >= 0 && in(mx, my, listX(s), listY(s), listWidth(), listHeight(owned().size()))) {
            if (open == SETS) {
                int set = setAt(s, mx, my);
                boolean worn = d.slots[0] != null || d.slots[1] != null || d.slots[2] != null;
                if (set < 0 || d.loadouts[set] == null && !worn) return true;
                sound();
                Net.CHANNEL.sendToServer(new LoadoutPacket(set, d.loadouts[set] == null ? LoadoutPacket.Action.SAVE : LoadoutPacket.Action.WEAR));
                if (d.loadouts[set] != null) open = -1;
                return true;
            }
            Card c = listAt(s, mx, my);
            if (c != null) {
                send(open, d.slots[open] == c ? null : c);
                open = -1;
            }
            return true;
        }
        int i = barAt(s, mx, my);
        if (i < 0) {
            // a click next to the open list only closes it
            boolean wasOpen = open >= 0;
            open = -1;
            return wasOpen;
        }
        if (i == BOOK) {
            // an item held by the mouse would be lost on the way
            if (s.getMenu().getCarried().isEmpty()) {
                sound();
                Minecraft.getInstance().setScreen(new SoulScreen(s));
            }
        } else if (i == SETS) {
            sound();
            open = open == SETS ? -1 : SETS;
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            open = -1;
            if (d.slots[i] != null) send(i, null);
        } else {
            sound();
            open = open == i ? -1 : i;
            owned = sorted();
        }
        return true;
    }

    private static void send(int slot, Card c) {
        sound();
        Net.CHANNEL.sendToServer(new EquipPacket(slot, c == null ? -1 : c.ordinal()));
    }

    private static void sound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }
}
