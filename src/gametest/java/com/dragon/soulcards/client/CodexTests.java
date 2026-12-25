package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.SoulData;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Dev only: the orders and filters of the codex, with the Japanese names. All cards, also those whose mod isn't here. */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class CodexTests {
    private static final List<Card> ALL = List.of(Card.values());
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what);
    }

    /** Runs with the Japanese texts, which a server doesn't have. */
    private static void japanese(Runnable what) {
        Map<String, String> texts = new HashMap<>();
        try (var in = new InputStreamReader(SoulCards.class.getResourceAsStream("/assets/soulcards/lang/ja_jp.json"), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e -> texts.put(e.getKey(), e.getValue().getAsString()));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        Language before = Language.getInstance();
        Language.inject(new Language() {
            @Override public String getOrDefault(String key, String other) { return texts.getOrDefault(key, other); }
            @Override public boolean has(String key) { return texts.containsKey(key); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public FormattedCharSequence getVisualOrder(FormattedText text) { return FormattedCharSequence.EMPTY; }
        });
        try {
            what.run();
        } finally {
            Language.inject(before);
        }
    }

    private static Card card(String id) {
        Card c = Card.byId(id);
        check(c != null, "no card " + id);
        return c;
    }

    private static Codex.Page page(Codex x, SoulData d) {
        return x.arrange(d, ALL, TODAY);
    }

    private static List<String> titles(Codex.Page p) {
        return p.sections().stream().map(s -> s.title().getString()).toList();
    }

    private static Codex.Section section(Codex.Page p, String title) {
        return p.sections().stream().filter(s -> s.title().getString().equals(title)).findFirst().orElseThrow(() -> new IllegalStateException("no heading " + title + " in " + titles(p)));
    }

    /** Every third card owned, with levels, spare copies, stars and days. */
    private static SoulData some() {
        SoulData d = new SoulData();
        for (int i = 0; i < ALL.size(); i++) {
            Card c = ALL.get(i);
            if (i % 3 == 0) {
                for (int k = 0; k <= i % 8; k++) d.add(c);
                if (i % 5 == 0) d.upgrade(c, false);
                if (i % 10 == 0) d.upgrade(c, false);
                if (i % 7 == 0) d.makeRainbow(c);
            } else if (i % 4 == 1) {
                d.kills.put(c, 1 + i % 19);
            }
            if (i % 11 == 0) d.favourite(c, true);
        }
        CompoundTag t = d.save(), since = t.getCompound("since");
        int n = 0;
        for (String k : List.copyOf(since.getAllKeys())) {
            int days = n++ % 12;
            if (days == 11) since.remove(k);
            else since.putLong(k, TODAY.minusDays(days).atTime(12, n % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        }
        d.load(t);
        return d;
    }

    @GameTest(template = "empty")
    public static void codexOrders(GameTestHelper h) {
        japanese(() -> {
            SoulData d = some();
            for (int i = 0; i < 3; i++) d.equip(i, ALL.get(i * 30));
            for (Codex.Order o : Codex.Order.values()) for (int how = 0; how < 8; how++) {
                Codex x = new Codex();
                x.order = o;
                x.reverse = (how & 1) > 0;
                x.ownedFirst = (how & 2) > 0;
                x.equippedFirst = (how & 4) > 0;
                String name = o + " " + how;
                Codex.Page p = page(x, d);
                List<Card> cards = p.cards();
                check(cards.size() == ALL.size() && new HashSet<>(cards).size() == ALL.size(), name + ": every card once, got " + cards.size());
                check(new HashSet<>(p.sections().stream().map(Codex.Section::id).toList()).size() == p.sections().size(), name + ": a heading twice " + titles(p));
                check(titles(p).stream().noneMatch(t -> t.startsWith("screen.")), name + ": a text is missing " + titles(p));
                check(p.sections().stream().filter(s -> !s.id().equals("equipped")).mapToInt(Codex.Section::total).sum() == ALL.size(), name + ": the headings count all cards");
                if (x.equippedFirst) check(p.sections().get(0).id().equals("equipped") && p.sections().get(0).cards().equals(List.of(d.slots)), name + ": the equipped ones are on top");
                for (Codex.Section s : p.sections()) {
                    boolean missing = false;
                    for (Card c : s.cards()) {
                        if (x.ownedFirst) check(!missing || !d.owns(c), name + ": an owned card after a missing one in " + s.title().getString());
                        missing |= !d.owns(c);
                    }
                }
            }

            Codex x = new Codex();
            check(page(x, d).sections().get(0).cards().size() == 76, "the default starts with the 76 of the game itself");
            check(page(x, d).sections().size() == 11, "a heading per mod");

            // by name
            x.sort(Codex.Order.NAME);
            check(titles(page(x, d)).equals(List.of("あ行", "か行", "さ行", "た行", "な行", "は行", "ま行", "や行", "ら行", "わ行")), "rows: " + titles(page(x, d)));
            for (String[] in : new String[][]{{"か行", "goety:volcano"}, {"や行", "iceandfire:pixie"}, {"さ行", "queen"}, {"あ行", "minecraft:witch"}, {"さ行", "goety:zombie_servant"}, {"ま行", "minecraft:villager"}, {"か行", "aquaculture:muskellunge"}})
                check(section(page(x, d), in[0]).cards().contains(card(in[1])), in[1] + " belongs to " + in[0]);
            check(Codex.fold("ヴァンガード").equals("うあんかあと") && Codex.fold("（仮）ピューマ・1").equals("仮ひゆうま1") && Codex.fold("ｶﾞ").equals("か"), "folded: " + Codex.fold("ヴァンガード") + " " + Codex.fold("（仮）ピューマ・1"));
            List<Card> up = page(x, d).cards();
            for (int i = 1; i < up.size(); i++) {
                String a = up.get(i - 1).key(), b = up.get(i).key(), l = Codex.fold(name(a)), r = Codex.fold(name(b));
                check(l.compareTo(r) <= 0, name(a) + " before " + name(b));
            }
            for (Card c : ALL) check(name(c.key()).codePoints().noneMatch(Character::isIdeographic), "no reading for " + name(c.key()));
            x.sort(Codex.Order.NAME);
            check(x.reverse && titles(page(x, d)).get(0).equals("わ行"), "the same button turns it around");
            x.sort(Codex.Order.GROUP);
            check(!x.reverse && page(x, d).sections().size() == Codex.Group.values().length, "another one starts forwards; no empty group");
            x.sort(Codex.Order.SOURCE);
            check(titles(page(x, d)).equals(List.of("見守る", "従者と戦う", "倒す", "釣る", "強敵", "話しかける")), "sources: " + titles(page(x, d)));

            // these have cards without a rank: always last
            x.sort(Codex.Order.LEVEL);
            check(titles(page(x, d)).equals(List.of("Lv.3", "Lv.2", "Lv.1", "まだ持っていない")), "levels: " + titles(page(x, d)));
            check(section(page(x, d), "Lv.2").cards().stream().allMatch(c -> d.level(c) == 2), "level 2");
            x.sort(Codex.Order.LEVEL);
            check(titles(page(x, d)).equals(List.of("Lv.1", "Lv.2", "Lv.3", "まだ持っていない")), "levels turned around: " + titles(page(x, d)));

            x.sort(Codex.Order.COPIES);
            check(titles(page(x, d)).equals(List.of("余り 5 枚以上", "余り 1〜4 枚", "余りなし", "まだ持っていない")), "spare: " + titles(page(x, d)));
            falling(page(x, d).cards().stream().filter(d::owns).map(c -> (long) d.spare(c)).toList(), "spare");
            x.sort(Codex.Order.KILLS);
            check(titles(page(x, d)).equals(List.of("あと少し（10 体以上）", "倒したことがある", "まだ倒していない", "ほかの方法で手に入る", "持っている")), "kills: " + titles(page(x, d)));
            falling(page(x, d).cards().stream().filter(c -> !d.owns(c)).map(c -> (long) d.kills.getOrDefault(c, 0)).toList(), "kills");
            check(section(page(x, d), "まだ倒していない").cards().stream().allMatch(c -> c.source == Card.Source.KILL), "only those to be defeated");
            x.sort(Codex.Order.NEWEST);
            check(titles(page(x, d)).equals(List.of("今日", "昨日", "この 7 日間", "それより前", "前から持っている", "まだ持っていない")), "newest: " + titles(page(x, d)));
            falling(page(x, d).cards().stream().filter(d::owns).map(d::since).toList(), "newest");
            x.sort(Codex.Order.NEWEST);
            check(titles(page(x, d)).equals(List.of("それより前", "この 7 日間", "昨日", "今日", "前から持っている", "まだ持っていない")), "oldest: " + titles(page(x, d)));
        });
        h.succeed();
    }

    /** The numbers of the list the player agreed to (mob-traits), and some cards of it. */
    @GameTest(template = "empty")
    public static void codexRoles(GameTestHelper h) {
        SoulData d = new SoulData();
        for (Card c : ALL) d.add(c);
        for (Card c : ALL) check(!Codex.roles(c).isEmpty() && Codex.roles(c).contains(Codex.Role.ATTACK) == !Codex.attacks(c).isEmpty(), c.id + " has no role, or an odd one");
        int[] roles = {221, 109, 45, 88, 82, 18, 73}, attacks = {82, 72, 40, 20, 16, 15};
        for (Codex.Role r : Codex.Role.values()) check(only(d, Codex.role(r)).size() == roles[r.ordinal()], r + ": " + only(d, Codex.role(r)).size());
        for (Codex.Attack k : Codex.Attack.values()) check(only(d, Codex.attack(k)).size() == attacks[k.ordinal()], k + ": " + only(d, Codex.attack(k)).size());
        // any attack is an attack, so both together show the same
        check(only(d, "role:ATTACK", "attack:BOW").equals(only(d, "attack:BOW")), "attack, narrowed down to bows");
        check(only(d, "attack:BOW", "attack:COUNTER").size() == 35, "bows or counters");
        String[][] some = {{"minecraft:cat", "GUARD", ""}, {"minecraft:parrot", "HOLD,ATTACK", "MINION"}, {"exoticbirds:macaw", "LIFE", ""}, {"minecraft:bee", "ATTACK", "MELEE,POISON"}, {"farlanders:titan", "ATTACK,GUARD,HEAL,MOVE", "MELEE"},
                {"creeper", "ATTACK,HOLD", "SKILL"}, {"lobster", "ATTACK", "COUNTER"}, {"goety:necromancer", "ATTACK", "MINION"}, {"minecraft:shulker", "ATTACK,HOLD", "BOW"}, {"minecraft:trader_llama", "ALLIES", ""}, {"minecraft:evoker", "GUARD,ATTACK", "MELEE"}};
        for (String[] s : some) {
            String is = String.join(",", Codex.roles(card(s[0])).stream().map(Enum::name).toList()), kind = String.join(",", Codex.attacks(card(s[0])).stream().map(Enum::name).toList());
            check(is.equals(s[1]) && kind.equals(s[2]), s[0] + " is " + is + " / " + kind);
        }
        h.succeed();
    }

    private static List<Card> only(SoulData d, String... filters) {
        Codex x = new Codex();
        for (String f : filters) x.toggle(f);
        return page(x, d).cards();
    }

    private static String name(String key) {
        return Language.getInstance().getOrDefault(key + ".yomi", Language.getInstance().getOrDefault(key));
    }

    private static void falling(List<Long> l, String what) {
        for (int i = 1; i < l.size(); i++) check(l.get(i) <= l.get(i - 1), what + " goes up at " + i);
    }

    @GameTest(template = "empty")
    public static void codexFilters(GameTestHelper h) {
        japanese(() -> {
            SoulData d = some();
            Map<String, Predicate<Card>> each = new java.util.LinkedHashMap<>();
            each.put(Codex.OWNED, d::owns);
            each.put(Codex.MISSING, c -> !d.owns(c));
            each.put(Codex.UPGRADE, c -> d.owns(c) && d.level(c) < 3 && d.spare(c) > 0);
            each.put(Codex.RAINBOW, d::isRainbow);
            each.put(Codex.STAR, d::isFavourite);
            each.put(Codex.KEY, c -> d.owns(c) && c.active());
            each.put(Codex.ALWAYS, c -> d.owns(c) && !c.active());
            each.put("mod:goety", c -> c.mobId.getNamespace().equals("goety"));
            each.put("group:BIRDS", c -> c.family.equals("bird") || c.family.equals("phoenix"));
            each.put("source:FISH", c -> c.source == Card.Source.FISH);
            each.put("role:GUARD", c -> d.owns(c) && Codex.roles(c).contains(Codex.Role.GUARD));
            each.put("role:ATTACK", c -> d.owns(c) && Codex.roles(c).contains(Codex.Role.ATTACK));
            each.put("attack:BOW", c -> d.owns(c) && Codex.attacks(c).contains(Codex.Attack.BOW));
            // alone, and every two together
            for (String a : each.keySet()) for (String b : each.keySet()) {
                Codex x = new Codex();
                x.toggle(a);
                if (!b.equals(a)) x.toggle(b);
                // two of a kind: either of them
                Predicate<Card> want = !x.filters.contains(a) ? each.get(b) : a.startsWith("role:") && b.startsWith("role:") ? each.get(a).or(each.get(b)) : each.get(a).and(each.get(b));
                List<Card> cards = page(x, d).cards();
                check(new HashSet<>(cards).equals(new HashSet<>(ALL.stream().filter(want).toList())), a + " + " + b + " shows " + cards.size());
            }
            Codex x = new Codex();
            x.toggle(Codex.OWNED);
            x.toggle(Codex.MISSING);
            check(x.filters.equals(java.util.Set.of(Codex.MISSING)), "owned or missing, not both");
            x.toggle(Codex.MISSING);
            check(x.filters.isEmpty(), "off again");
            x.toggle("mod:goety");
            x.toggle("mod:minecraft");
            check(page(x, d).total() == 187 + 76, "two mods together: " + page(x, d).total());
            x.toggle("source:TALK");
            check(page(x, d).cards().stream().allMatch(c -> c.source == Card.Source.TALK) && page(x, d).total() > 0, "of these, those to talk to");
            d.shards = 5;
            x.filters.clear();
            x.toggle(Codex.UPGRADE);
            check(page(x, d).total() == ALL.stream().filter(c -> d.owns(c) && d.level(c) < 3).count(), "with five shards every owned card can level up");

            // a kind of skill must not say anything about a missing card
            List<String> telling = new ArrayList<>(List.of(Codex.KEY, Codex.ALWAYS));
            for (Codex.Role r : Codex.Role.values()) telling.add(Codex.role(r));
            for (Codex.Attack k : Codex.Attack.values()) telling.add(Codex.attack(k));
            for (String f : telling) {
                x.filters.clear();
                x.toggle(f);
                check(page(x, d).cards().stream().allMatch(d::owns), "only owned cards");
                check(page(x, d).hidden() == ALL.stream().filter(c -> !d.owns(c)).count(), f + ": the hidden ones are all missing ones: " + page(x, d).hidden());
            }
            x.filters.clear();
            check(page(x, d).hidden() == 0, "nothing hidden");

            // searching: readings too, and nothing about the skill of a missing card
            Card volcano = card("goety:volcano");
            SoulData none = new SoulData(), one = new SoulData();
            one.add(volcano);
            x.search = "かざん";
            check(page(x, none).cards().contains(volcano), "found by its reading");
            x.search = "火山";
            check(page(x, none).cards().contains(volcano), "found by its name");
            x.search = volcano.text("skill").getString();
            check(page(x, one).cards().contains(volcano) && !page(x, none).cards().contains(volcano), "a skill is only found on an owned card");
            // what was searched for is never folded away
            Codex.Section s = page(x, one).sections().get(0);
            x.folded.add(s.id());
            check(!x.isFolded(s), "open while searching");
            x.search = "";
            check(x.isFolded(s), "folded again");
        });
        h.succeed();
    }
}
