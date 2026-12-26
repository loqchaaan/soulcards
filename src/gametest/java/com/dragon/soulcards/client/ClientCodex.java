package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.SoulData;
import com.dragon.soulcards.game.SoulStore;
import com.dragon.soulcards.game.Souls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

/** Dev only: clicks through the orders, the filters, the headings and the stars of the codex. One step per tick, so that each is drawn. */
final class ClientCodex {
    private final Minecraft mc = Minecraft.getInstance();
    private final List<Runnable> steps = new ArrayList<>();
    private final List<String> wrong = new ArrayList<>();
    private int at, checks;
    private String tightest = "";
    private float scale = 1;

    private static Object get(Object of, String name) {
        try {
            if (of instanceof Record r) for (RecordComponent c : r.getClass().getRecordComponents()) if (c.getName().equals(name)) {
                Method m = c.getAccessor();
                m.setAccessible(true);
                return m.invoke(r);
            }
            Field f = (of instanceof Class<?> k ? k : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void yes(boolean ok, String what) {
        checks++;
        if (!ok) wrong.add(what);
    }

    private SoulScreen screen() {
        return (SoulScreen) mc.screen;
    }

    private static int n(Object of, String name) {
        return (int) get(of, name);
    }

    private static String text(String key, Object... with) {
        return Component.translatable("screen.soulcards." + key, with).getString();
    }

    private List<?> buttons(boolean window) {
        return (List<?>) get(screen(), window ? "inWindow" : "buttons");
    }

    /** Clicks the button that starts with this text, as it was drawn. */
    private void press(boolean window, String label) {
        for (Object b : buttons(window)) {
            if (!((Component) get(b, "label")).getString().startsWith(label)) continue;
            screen().mouseClicked(n(b, "x") + n(b, "w") / 2.0, n(b, "y") + n(b, "h") / 2.0, 0);
            return;
        }
        yes(false, "no button " + label);
    }

    private void click(Object row, int column, int button) {
        SoulScreen s = screen();
        screen().mouseClicked(n(s, "left") + 8 + column * 25 + 5, n(s, "top") + 76 + n(row, "y") - scroll() + 5, button);
    }

    private static int scroll() {
        return n(SoulScreen.class, "scroll");
    }

    private List<?> rows() {
        return (List<?>) get(screen(), "rows");
    }

    private Object firstCards() {
        return rows().stream().filter(r -> !((List<?>) get(r, "cards")).isEmpty()).findFirst().orElseThrow();
    }

    private Codex.Page page() {
        return (Codex.Page) get(screen(), "page");
    }

    private SoulData server() {
        return SoulStore.get(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0));
    }

    /** Buttons lie inside of the window, not on each other, and can be read. */
    private void layout(boolean window, String what) {
        SoulScreen s = screen();
        List<?> all = buttons(window);
        int left = n(s, "left"), top = n(s, "top");
        for (int i = 0; i < all.size(); i++) {
            Object b = all.get(i);
            int x = n(b, "x"), y = n(b, "y"), w = n(b, "w"), h = n(b, "h");
            String label = ((Component) get(b, "label")).getString();
            yes(!label.startsWith("screen."), what + ": no text for " + label);
            yes(x >= left + 2 && y >= top + 2 && x + w <= left + 310 && y + h <= top + 230, what + ": " + label + " sticks out");
            for (int j = 0; j < i; j++) {
                Object o = all.get(j);
                yes(x >= n(o, "x") + n(o, "w") || n(o, "x") >= x + w || y >= n(o, "y") + n(o, "h") || n(o, "y") >= y + h, what + ": " + label + " lies on " + ((Component) get(o, "label")).getString());
            }
            float fits = Math.min(1, (w - 6F) / mc.font.width(label));
            if (fits < scale) {
                scale = fits;
                tightest = label;
            }
        }
    }

    ClientCodex() {
        int all = Card.available().size();
        steps.add(() -> {
            Codex c = Codex.get();
            c.sort(Codex.Order.MOD);
            c.reverse = c.ownedFirst = c.equippedFirst = false;
            c.filters.clear();
            c.folded.clear();
            c.search = "";
            mc.setScreen(new SoulScreen(null));
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(false, "main");
            yes(page().total() == all && page().sections().get(0).title().getString().equals("Minecraft"), "starts with Minecraft: " + page().sections().get(0).title().getString());
            press(false, text("order.mod"));
        });
        steps.add(() -> {});
        for (Codex.Order o : Codex.Order.values()) {
            for (int turn = 0; turn < 2; turn++) {
                boolean second = turn == 1, first = o == Codex.Order.MOD;
                steps.add(() -> {
                    layout(true, "sort");
                    press(true, o.title().getString());
                });
                steps.add(() -> yes(Codex.get().order == o && Codex.get().reverse == (first != second) && page().total() == all, o + " after click " + second + ": " + Codex.get().order + " " + Codex.get().reverse));
            }
        }
        steps.add(() -> press(true, text("owned_first")));
        steps.add(() -> press(true, text("equipped_first")));
        steps.add(() -> press(true, text("fold_all")));
        steps.add(() -> {
            yes(Codex.get().ownedFirst && Codex.get().equippedFirst, "the switches");
            yes(rows().stream().allMatch(r -> get(r, "head") != null), "only headings are left");
            press(true, text("unfold_all"));
        });
        steps.add(() -> {
            yes(rows().stream().anyMatch(r -> get(r, "head") == null), "cards are back");
            press(true, text("owned_first"));
            press(true, text("equipped_first"));
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            yes(mc.screen instanceof SoulScreen && get(mc.screen, "window").toString().equals("NONE"), "escape closes the window first");
            press(false, text("filter"));
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(true, "filter");
            press(true, text("filter.key"));
        });
        steps.add(() -> press(true, Codex.Group.BIRDS.title().getString()));
        steps.add(() -> {
            long want = Card.available().stream().filter(c -> c.active() && Codex.Group.of(c) == Codex.Group.BIRDS).count();
            yes(page().total() == want && want > 0, "birds with the skill key: " + page().total() + " of " + want);
            press(true, text("close"));
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(false, "main with filters");
            press(false, text("filter.some", 2));
        });
        steps.add(() -> {});
        steps.add(() -> press(true, text("filter.clear")));
        // attacks, then only those with a bow, then only the ones with a key as well
        steps.add(() -> press(true, text("role.attack")));
        steps.add(() -> {
            yes(page().total() == 221, "attacks: " + page().total());
            press(true, text("attack.bow"));
        });
        steps.add(() -> {
            yes(page().total() == 20 && page().cards().stream().allMatch(c -> Codex.attacks(c).contains(Codex.Attack.BOW)), "with a bow: " + page().total());
            layout(true, "filter with roles");
            press(true, text("filter.clear"));
        });
        steps.add(() -> {
            yes(page().total() == all && Codex.get().filters.isEmpty(), "cleared");
            // next to the window: only closes it
            Card before = (Card) get(SoulScreen.class, "chosen");
            screen().mouseClicked(n(screen(), "left") - 5, n(screen(), "top") + 100, 0);
            yes(get(mc.screen, "window").toString().equals("NONE") && get(SoulScreen.class, "chosen") == before, "a click beside it closes the window");
        });
        // a heading folds and unfolds; by mod there are many
        steps.add(() -> press(false, text("order.newest")));
        steps.add(() -> {});
        steps.add(() -> {
            press(true, text("order.mod"));
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
        });
        steps.add(() -> click(rows().get(0), 0, 0));
        steps.add(() -> {
            yes(get(rows().get(1), "head") != null, "folded");
            click(rows().get(0), 0, 0);
        });
        // a star, on the server too
        Card[] one = new Card[1];
        steps.add(() -> {
            one[0] = (Card) ((List<?>) get(firstCards(), "cards")).get(1);
            yes(server().isNew(one[0]) && ClientSoul.DATA.isNew(one[0]), one[0].id + " is new");
            click(firstCards(), 1, 1);
            yes(ClientSoul.DATA.isFavourite(one[0]), "a star at once");
            yes(get(SoulScreen.class, "chosen") != one[0], "the right button doesn't choose");
        });
        wait(10);
        steps.add(() -> {
            yes(server().isFavourite(one[0]), "the server knows the star");
            click(firstCards(), 1, 0);
            yes(get(SoulScreen.class, "chosen") == one[0], "chosen");
        });
        wait(10);
        steps.add(() -> {
            yes(!ClientSoul.DATA.isNew(one[0]) && !server().isNew(one[0]), "no longer new on both sides");
            click(firstCards(), 1, 1);
            // to the very end and back
            for (int i = 0; i < 300; i++) screen().mouseScrolled(n(screen(), "left") + 20, n(screen(), "top") + 100, -1);
            yes(scroll() == n(screen(), "content") - 100, "the end: " + scroll());
        });
        steps.add(() -> {
            Object last = rows().get(rows().size() - 1);
            List<?> cards = (List<?>) get(last, "cards");
            click(last, cards.size() - 1, 0);
            yes(get(SoulScreen.class, "chosen") == cards.get(cards.size() - 1), "the last card can be clicked");
            for (int i = 0; i < 300; i++) screen().mouseScrolled(n(screen(), "left") + 20, n(screen(), "top") + 100, 1);
            yes(scroll() == 0, "back at the top");
            // closing writes the config
            Codex.get().sort(Codex.Order.NEWEST);
            Codex.get().toggle(Codex.STAR);
            mc.setScreen(null);
        });
        steps.add(() -> {
            yes(SoulCards.CODEX_ORDER.get() == Codex.Order.NEWEST && SoulCards.CODEX_FILTERS.get().equals(List.of("star")), "kept in the config: " + SoulCards.CODEX_ORDER.get() + " " + SoulCards.CODEX_FILTERS.get());
            try {
                String file = java.nio.file.Files.readString(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("soulcards-client.toml"));
                yes(file.contains("NEWEST") && file.contains("star"), "written to the file");
            } catch (java.io.IOException e) {
                yes(false, e.toString());
            }
            // the list next to the inventory: same order, but all owned cards
            Codex.get().sort(Codex.Order.NAME);
            mc.setScreen(new InventoryScreen(mc.player));
        });
        steps.add(() -> {});
        steps.add(() -> {
            try {
                Field open = InventoryCards.class.getDeclaredField("open");
                open.setAccessible(true);
                open.set(null, 0);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        steps.add(() -> {});
        steps.add(() -> {
            Codex like = new Codex();
            like.order = Codex.Order.NAME;
            List<?> mine = (List<?>) get(InventoryCards.class, "owned");
            yes(mine.size() == all && mine.equals(like.arrange(ClientSoul.DATA).cards()), "the inventory list has the same order: " + mine.size());
            Codex.get().sort(Codex.Order.MOD);
            Codex.get().filters.clear();
            Codex.get().save();
            mc.setScreen(null);
        });
        loadouts();
        lists();
    }

    private void onServer(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> what) {
        mc.getSingleplayerServer().execute(() -> what.accept(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)));
    }

    /** Saved sets and taking cards out: in the codex, with the key, next to the inventory. */
    private void loadouts() {
        steps.add(() -> onServer(p -> {
            SoulData d = SoulStore.get(p);
            for (int i = 0; i < SoulData.LOADOUTS; i++) d.forget(i);
            for (int i = 0; i < 3; i++) d.add(Card.BAT);
            Souls.equip(p, 0, Card.BAT);
            Souls.equip(p, 1, Card.WOLF);
            Souls.equip(p, 2, null);
        }));
        wait(10);
        steps.add(() -> {
            mc.setScreen(new SoulScreen(null));
            screen().show(Card.BAT);
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(false, "card with spare ones");
            press(false, text("take", ClientSoul.DATA.spare(Card.BAT)));
        });
        wait(10);
        steps.add(() -> {
            int n = 0;
            for (var s : mc.player.getInventory().items) if (com.dragon.soulcards.game.SoulCardItem.of(s) == Card.BAT) n += s.getCount();
            yes(n == 1, "taken out: " + n);
            onServer(p -> p.getInventory().clearOrCountMatchingItems(s -> com.dragon.soulcards.game.SoulCardItem.of(s) == Card.BAT, -1, p.inventoryMenu.getCraftSlots()));
            press(false, text("loadouts"));
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(true, "empty sets");
            press(true, text("loadout.save"));
        });
        wait(10);
        steps.add(() -> {
            layout(true, "one set");
            yes(ClientSoul.DATA.wears(0) && server().wears(0), "the first set is kept and marked");
            press(true, text("loadout.rename"));
        });
        steps.add(() -> {});
        steps.add(() -> {
            for (char c : "釣り用kv".toCharArray()) screen().charTyped(c, 0);
            // the key of the codex is only a letter now
            screen().keyPressed(ClientEvents.OPEN.getKey().getValue(), 0, 0);
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0);
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0);
            press(true, text("loadout.rename.done"));
            yes((int) get(screen(), "naming") == -1, "the naming is over");
        });
        wait(10);
        steps.add(() -> {
            yes(ClientSoul.DATA.loadouts[0].name().equals("釣り用"), "name: " + ClientSoul.DATA.loadouts[0].name());
            // begun and left with escape: nothing changes, and the window stays
            press(true, text("loadout.rename"));
            screen().charTyped('x', 0);
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            yes(get(screen(), "window").toString().equals("LOADOUTS"), "escape only ends the naming");
            onServer(p -> Souls.equip(p, 2, Card.CREEPER));
        });
        wait(10);
        steps.add(() -> {
            yes(ClientSoul.DATA.loadouts[0].name().equals("釣り用") && !ClientSoul.DATA.wears(0), "another card: no longer this set");
            press(true, text("loadout.save"));
        });
        wait(10);
        steps.add(() -> press(true, "釣り用"));
        wait(10);
        steps.add(() -> {
            layout(true, "two sets");
            yes(ClientSoul.DATA.wears(0) && !ClientSoul.DATA.has(Card.CREEPER), "changed back into the first one");
            press(true, text("loadout.forget"));
        });
        wait(5);
        steps.add(() -> {
            yes(ClientSoul.DATA.loadouts[0] != null, "forgotten without asking");
            // a click on nothing takes the question back
            screen().mouseClicked(n(screen(), "left") + 170, n(screen(), "top") + 12, 0);
        });
        steps.add(() -> press(true, text("loadout.forget")));
        wait(5);
        steps.add(() -> {
            yes(ClientSoul.DATA.loadouts[0] != null, "the question was taken back");
            screen().mouseClicked(n(screen(), "left") - 5, n(screen(), "top") + 100, 0);
            yes(get(screen(), "window").toString().equals("NONE"), "a click beside it closes the window");
            mc.setScreen(null);
        });
        steps.add(() -> net.minecraft.client.KeyMapping.click(ClientEvents.LOADOUT.getKey()));
        wait(10);
        steps.add(() -> {
            yes(ClientSoul.DATA.wears(1), "the key changes into the second set");
            mc.setScreen(new InventoryScreen(mc.player));
        });
        steps.add(() -> {});
        steps.add(() -> {
            var s = (InventoryScreen) mc.screen;
            s.mouseClicked(0, 0, 0);
            net.minecraftforge.client.ForgeHooksClient.onScreenMouseClickedPre(s, s.getGuiLeft() + 4 * 22 + 5, s.getGuiTop() - 18, 0);
            yes(n(InventoryCards.class, "open") == 4, "the sets are open");
        });
        steps.add(() -> {});
        steps.add(() -> {
            var s = (InventoryScreen) mc.screen;
            net.minecraftforge.client.ForgeHooksClient.onScreenMouseClickedPre(s, s.getGuiLeft() + 4 * 22 + 20, s.getGuiTop() - 1 + 10, 0);
        });
        wait(10);
        steps.add(() -> {
            yes(ClientSoul.DATA.wears(0) && n(InventoryCards.class, "open") == -1, "changed next to the inventory");
            mc.setScreen(null);
            onServer(p -> {
                for (int i = 0; i < SoulData.LOADOUTS; i++) SoulStore.get(p).forget(i);
                Souls.sync(p);
            });
        });
    }

    /** To the end of the list and back; every line that comes by is looked at. */
    private void scrollThrough(String what, int lines) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < lines; i++) steps.add(() -> {
            layout(true, what);
            for (Object b : buttons(true)) seen.add(((Component) get(b, "label")).getString());
            screen().mouseScrolled(n(screen(), "left") + 100, n(screen(), "top") + 100, -1);
        });
        steps.add(() -> {
            yes(n(screen(), "listAt") == n(screen(), "listEnd"), what + ": the end, " + n(screen(), "listAt") + " of " + n(screen(), "listEnd"));
            if (what.equals("goals")) for (com.dragon.soulcards.game.Goal g : com.dragon.soulcards.game.Goal.values()) {
                yes(seen.contains(g.title().getString()), "never saw " + g);
                yes(g.cover == null || seen.contains(g.cover.title().getString()), "never saw the cover of " + g);
            }
            for (int i = 0; i < 60; i++) screen().mouseScrolled(n(screen(), "left") + 100, n(screen(), "top") + 100, 1);
            yes(n(screen(), "listAt") == 0, what + ": back at the top");
        });
    }

    /** The windows with the combos, the resonances and the goals, and every cover. */
    private void lists() {
        steps.add(() -> onServer(p -> {
            SoulData d = SoulStore.get(p);
            d.combos.clear();
            Souls.equip(p, 0, Card.BAT);
            Souls.equip(p, 1, Card.WOLF);
            Souls.equip(p, 2, Card.byId("minecraft:cow"));
        }));
        wait(10);
        steps.add(() -> mc.setScreen(new SoulScreen(null)));
        steps.add(() -> {});
        steps.add(() -> {
            layout(false, "main with a resonance");
            yes(com.dragon.soulcards.game.Resonance.of(ClientSoul.DATA) == com.dragon.soulcards.game.Resonance.WILD_SENSE, "three beasts");
            press(false, text("combos", 0, 30));
        });
        steps.add(() -> {});
        steps.add(() -> {
            layout(true, "no combos");
            press(true, text("close"));
            onServer(p -> {
                for (com.dragon.soulcards.game.Combo c : com.dragon.soulcards.game.Combo.values()) com.dragon.soulcards.game.Probe.discover(p, c);
            });
        });
        wait(15);
        steps.add(() -> press(false, text("combos", 30, 30)));
        steps.add(() -> {});
        scrollThrough("combos", 32);
        steps.add(() -> press(true, text("close")));
        steps.add(() -> {});
        steps.add(() -> press(false, text("resonance")));
        steps.add(() -> {});
        scrollThrough("resonance", 16);
        steps.add(() -> {
            // beside it is nothing: this window is as wide as the codex
            screen().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            yes(get(screen(), "window").toString().equals("NONE"), "escape closes the list");
        });
        steps.add(() -> {});
        steps.add(() -> press(false, text("goals", ClientSoul.DATA.goals.size(), 28)));
        steps.add(() -> {});
        steps.add(() -> {
            // a goal that is not reached gives nothing
            yes(!ClientSoul.DATA.goals.contains(com.dragon.soulcards.game.Goal.GIFTS), "gifts without a friend");
            press(true, com.dragon.soulcards.game.Goal.CARDS_25.title().getString());
        });
        wait(10);
        steps.add(() -> {
            yes(ClientSoul.DATA.title == com.dragon.soulcards.game.Goal.CARDS_25, "the title: " + ClientSoul.DATA.title);
            press(true, com.dragon.soulcards.game.Cover.LEATHER.title().getString());
        });
        wait(10);
        steps.add(() -> yes(ClientSoul.DATA.cover == com.dragon.soulcards.game.Cover.LEATHER, "the cover: " + ClientSoul.DATA.cover));
        scrollThrough("goals", 30);
        steps.add(() -> press(true, text("close")));
        for (com.dragon.soulcards.game.Cover c : com.dragon.soulcards.game.Cover.values()) {
            steps.add(() -> onServer(p -> {
                SoulStore.get(p).goals.addAll(List.of(com.dragon.soulcards.game.Goal.values()));
                Souls.show(p, true, c.ordinal());
            }));
            wait(6);
            steps.add(() -> {
                yes(ClientSoul.DATA.cover == c, "cover " + c);
                layout(false, "main with the cover " + c);
            });
        }
        steps.add(() -> onServer(p -> {
            Souls.show(p, true, 0);
            Souls.show(p, false, -1);
        }));
        wait(5);
        steps.add(() -> mc.setScreen(null));
    }

    private void wait(int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {});
    }

    /** One client tick. Returns true when finished. */
    boolean tick() {
        if (at < steps.size()) {
            steps.get(at++).run();
            return false;
        }
        System.out.println("SMOKE codex: " + checks + " checks, " + (wrong.isEmpty() ? "all right" : wrong.size() + " wrong") + "; smallest text " + Math.round(scale * 100) + "% (" + tightest + "), language " + mc.options.languageCode);
        for (String w : wrong) System.out.println("SMOKE   " + w);
        return true;
    }
}
