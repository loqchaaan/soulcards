package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Balance;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.SoulData;
import com.electronwill.nightconfig.core.Config;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What the codex shows and in which order. No Minecraft client classes here: the config refers to it on servers too.
 * Cards of the same rank are sorted by group, then by name.
 */
public final class Codex {
    public enum Order {
        /** The game's own mobs first, then mod by mod. */
        MOD, NAME, GROUP, SOURCE, LEVEL,
        /** Most spare copies first. */
        COPIES,
        /** Most kills without the card first: it is certain at the 20th. */
        KILLS,
        NEWEST;

        public Component title() {
            return Component.translatable("screen.soulcards.order." + id());
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** The 27 families of the pictures are too many to choose from. */
    public enum Group {
        BEASTS("beast"), BIRDS("bird", "phoenix"), FISH("fish"), SEA("water"), BUGS("bug"), REPTILES("reptile", "frog"),
        UNDEAD("zombie", "skeleton"), GHOSTS("ghost"), PEOPLE("folk", "illager", "cultist"), ENDER("ender"), NETHER("nether"),
        SPIRITS("spirit", "magic", "plant"), GOLEMS("golem"), MONSTERS("creeper", "slime", "monster", "weird", "myth", "giant", "dragon");

        private static final Map<String, Group> BY_FAMILY = new HashMap<>();

        static {
            for (Group g : values()) for (String f : g.families) BY_FAMILY.put(f, g);
        }

        private final List<String> families;

        Group(String... families) {
            this.families = List.of(families);
        }

        public static Group of(Card c) {
            return BY_FAMILY.get(c.family);
        }

        public Component title() {
            return Component.translatable("screen.soulcards.group." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** What a card is good for. Decided card by card, see roles.txt. */
    public enum Role {
        ATTACK, GUARD, HEAL, MOVE, HOLD, ALLIES, LIFE;

        public Component title() {
            return Component.translatable("screen.soulcards.role." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** The cards with the role ATTACK are almost half of all. */
    public enum Attack {
        MELEE, SKILL, POISON, BOW, MINION, COUNTER;

        public Component title() {
            return Component.translatable("screen.soulcards.attack." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** The first one is the main one. */
    private static final Map<Card, List<Role>> ROLES = new HashMap<>();
    private static final Map<Card, List<Attack>> ATTACKS = new HashMap<>();

    static {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(Codex.class.getResourceAsStream("/data/soulcards/roles.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\\s*\\|\\s*");
                Card c = Card.byId(p[0]);
                if (c == null) throw new IllegalStateException("roles.txt: no card " + p[0]);
                ROLES.put(c, Arrays.stream(p[1].split(",")).map(Role::valueOf).toList());
                ATTACKS.put(c, p[2].equals("-") ? List.of() : Arrays.stream(p[2].split(",")).map(Attack::valueOf).toList());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<Role> roles(Card c) {
        return ROLES.getOrDefault(c, List.of());
    }

    public static List<Attack> attacks(Card c) {
        return ATTACKS.getOrDefault(c, List.of());
    }

    /** From the most to the least common way. */
    static final List<Card.Source> SOURCES = List.of(Card.Source.WATCH, Card.Source.SERVANT, Card.Source.KILL, Card.Source.FISH, Card.Source.BOSS, Card.Source.TALK);
    static final String OWNED = "owned", MISSING = "missing", UPGRADE = "upgrade", RAINBOW = "rainbow", STAR = "star", KEY = "key", ALWAYS = "always";
    /** Only one of the two can be chosen. */
    private static final Map<String, String> OPPOSITE = Map.of(OWNED, MISSING, MISSING, OWNED, KEY, ALWAYS, ALWAYS, KEY);

    public Order order = Order.MOD;
    public boolean reverse, ownedFirst, equippedFirst;
    public String search = "";
    /** The names above, "mod:ID", "group:NAME", "source:NAME", "role:NAME" and "attack:NAME". Of the last five kinds one of each is enough, all others have to fit. */
    public final Set<String> filters = new HashSet<>();
    /** The headings whose cards are folded away: ORDER/KEY. */
    public final Set<String> folded = new HashSet<>();

    /** A heading with its cards; owned and total count those moved to the equipped ones too. */
    public record Section(String id, Component title, List<Card> cards, int owned, int total) {}
    /** hidden = missing cards that may or may not fit: saying which would give their skills away. */
    public record Page(List<Section> sections, int owned, int total, int hidden) {
        /** All cards in order, folded or not. */
        public List<Card> cards() {
            return sections.stream().flatMap(s -> s.cards.stream()).toList();
        }
    }

    // ---- filters

    public void toggle(String filter) {
        if (filters.remove(filter)) return;
        filters.add(filter);
        String other = OPPOSITE.get(filter);
        if (other != null) filters.remove(other);
    }

    /** The same button again turns it around. */
    public void sort(Order by) {
        reverse = by == order && !reverse;
        order = by;
    }

    public boolean isFolded(Section s) {
        // what was searched for must not stay hidden
        return search.isBlank() && folded.contains(s.id);
    }

    static String mod(Card c) {
        return "mod:" + c.mobId.getNamespace();
    }

    static String group(Group g) {
        return "group:" + g.name();
    }

    static String source(Card.Source s) {
        return "source:" + s.name();
    }

    static String role(Role r) {
        return "role:" + r.name();
    }

    static String attack(Attack a) {
        return "attack:" + a.name();
    }

    private boolean any(String kind, String mine) {
        return filters.contains(mine) || filters.stream().noneMatch(f -> f.startsWith(kind));
    }

    /** Is there a filter that would tell what a missing card does? */
    private boolean skills() {
        return filters.contains(KEY) || filters.contains(ALWAYS) || filters.stream().anyMatch(f -> f.startsWith("role:") || f.startsWith("attack:"));
    }

    private boolean skillFits(Card c) {
        return !filters.contains(c.active() ? ALWAYS : KEY)
                && (roles(c).stream().anyMatch(r -> any("role:", role(r))) || filters.stream().noneMatch(f -> f.startsWith("role:")))
                && (attacks(c).stream().anyMatch(k -> any("attack:", attack(k))) || filters.stream().noneMatch(f -> f.startsWith("attack:")));
    }

    static boolean canUpgrade(SoulData d, Card c) {
        return d.owns(c) && d.level(c) < Balance.MAX_LEVEL && (d.spare(c) > 0 || d.shards >= Balance.SHARDS_PER_LEVEL);
    }

    /** All but what the skill is like. */
    private boolean fits(SoulData d, Card c) {
        return any("mod:", mod(c)) && any("group:", group(Group.of(c))) && any("source:", source(c.source))
                && (!filters.contains(OWNED) || d.owns(c)) && (!filters.contains(MISSING) || !d.owns(c))
                && (!filters.contains(UPGRADE) || canUpgrade(d, c)) && (!filters.contains(RAINBOW) || d.isRainbow(c)) && (!filters.contains(STAR) || d.isFavourite(c))
                && matches(d, c);
    }

    /** Unknown cards are only found by the name of the mob, so that searching doesn't give their skills away. */
    private boolean matches(SoulData d, Card c) {
        String s = search.toLowerCase(Locale.ROOT).strip();
        if (s.isEmpty() || c.title().getString().toLowerCase(Locale.ROOT).contains(s) || hiragana(reading(c)).contains(hiragana(s))) return true;
        if (!d.owns(c)) return false;
        for (String part : List.of("skill", "ability", "weakness")) if (Language.getInstance().has(c.key() + "." + part) && c.text(part).getString().toLowerCase(Locale.ROOT).contains(s)) return true;
        return false;
    }

    // ---- names

    private static Language language;
    private static final Map<Card, String> NAMES = new HashMap<>();

    /** The name, without kanji if there is a reading for it. */
    private static String reading(Card c) {
        return (Language.getInstance().has(c.key() + ".yomi") ? c.text("yomi") : c.title()).getString().toLowerCase(Locale.ROOT);
    }

    private static String hiragana(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= 'ァ' && c <= 'ヶ' ? (char) (c - 0x60) : c);
        return b.toString();
    }

    private static final String SMALL = "ぁぃぅぇぉっゃゅょゎゕゖ", LARGE = "あいうえおつやゆよわかけ";
    private static final String[] VOWELS = {"あかさたなはまやらわ", "いきしちにひみりゐ", "うくすつぬふむゆる", "えけせてねへめれゑ", "おこそとのほもよろを"};
    private static final String[] ROWS = {"あいうえお", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの", "はひふへほ", "まみむめも", "やゆよ", "らりるれろ", "わゐゑをん"};

    /** As in a dictionary: katakana = hiragana, dots and size don't count, a long vowel counts as its vowel, signs are skipped. */
    static String fold(String name) {
        StringBuilder b = new StringBuilder();
        for (char c : hiragana(Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFKC)).toCharArray()) {
            c = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).charAt(0);
            int small = SMALL.indexOf(c);
            if (small >= 0) c = LARGE.charAt(small);
            if (c == 'ー') {
                char last = b.isEmpty() ? ' ' : b.charAt(b.length() - 1);
                for (String v : VOWELS) if (v.indexOf(last) >= 0) b.append(v.charAt(0));
            } else if (Character.isLetterOrDigit(c)) {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static String sortName(Card c) {
        if (language != Language.getInstance()) {
            language = Language.getInstance();
            NAMES.clear();
        }
        return NAMES.computeIfAbsent(c, k -> fold(reading(k)) + "\n" + reading(k));
    }

    // ---- order

    /** Where a card belongs. The last ones stay last when turned around: they have nothing to sort by. */
    private record Place(boolean last, int rank, String key, Component title) {}

    private static Component text(String key, Object... with) {
        return Component.translatable("screen.soulcards.section." + key, with);
    }

    private static final Place MISSING_LAST = new Place(true, 9, "missing", text("missing"));

    private Place place(SoulData d, Card c, List<String> mods, LocalDate today) {
        return switch (order) {
            case MOD -> new Place(false, mods.indexOf(c.mobId.getNamespace()), c.mobId.getNamespace(), modName(c.mobId.getNamespace()));
            case NAME -> {
                char first = sortName(c).charAt(0);
                int row = 0;
                while (row < ROWS.length && ROWS[row].indexOf(first) < 0) row++;
                yield row < ROWS.length ? new Place(false, 1000 + row, ROWS[row].substring(0, 1), text("row", ROWS[row].substring(0, 1)))
                        : new Place(false, Character.toUpperCase(first), "letter" + (int) first, Component.literal(String.valueOf(Character.toUpperCase(first))));
            }
            case GROUP -> new Place(false, Group.of(c).ordinal(), Group.of(c).name(), Group.of(c).title());
            case SOURCE -> new Place(false, SOURCES.indexOf(c.source), c.source.name(), sourceName(c.source));
            case LEVEL -> d.owns(c) ? new Place(false, -d.level(c), "lv" + d.level(c), Component.literal("Lv." + d.level(c))) : MISSING_LAST;
            case COPIES -> {
                if (!d.owns(c)) yield MISSING_LAST;
                int spare = d.spare(c);
                yield spare >= 5 ? new Place(false, 0, "many", text("spare.many")) : spare > 0 ? new Place(false, 1, "some", text("spare.some")) : new Place(false, 2, "none", text("spare.none"));
            }
            case KILLS -> {
                if (d.owns(c)) yield new Place(true, 2, "owned", text("owned"));
                int kills = d.kills.getOrDefault(c, 0);
                yield kills >= 10 ? new Place(false, 0, "soon", text("kills.soon")) : kills > 0 ? new Place(false, 1, "some", text("kills.some"))
                        : c.source == Card.Source.KILL ? new Place(true, 0, "none", text("kills.none")) : new Place(true, 1, "other", text("kills.other"));
            }
            case NEWEST -> {
                if (!d.owns(c)) yield MISSING_LAST;
                if (d.since(c) == 0) yield new Place(true, 0, "unknown", text("since.unknown"));
                long days = LocalDate.ofInstant(Instant.ofEpochMilli(d.since(c)), ZoneId.systemDefault()).until(today, java.time.temporal.ChronoUnit.DAYS);
                yield days <= 0 ? new Place(false, 0, "today", text("since.today")) : days == 1 ? new Place(false, 1, "yesterday", text("since.yesterday"))
                        : days < 7 ? new Place(false, 2, "week", text("since.week")) : new Place(false, 3, "older", text("since.older"));
            }
        };
    }

    /** Smaller = earlier. Only what differs within a section. */
    private long value(SoulData d, Card c) {
        return switch (order) {
            case COPIES -> -d.spare(c);
            case KILLS -> d.owns(c) ? 0 : -d.kills.getOrDefault(c, 0);
            case NEWEST -> -d.since(c);
            default -> 0;
        };
    }

    private Comparator<Card> comparator(SoulData d) {
        Comparator<Card> name = Comparator.comparing(Codex::sortName), by = Comparator.comparingLong(c -> value(d, c));
        if (order == Order.NAME) by = name;
        if (reverse) by = by.reversed();
        by = by.thenComparing(Group::of).thenComparing(name).thenComparingInt(Card::ordinal);
        return ownedFirst ? Comparator.<Card>comparingInt(c -> d.owns(c) ? 0 : 1).thenComparing(by) : by;
    }

    public static List<String> mods(Collection<Card> cards) {
        List<String> out = new ArrayList<>(cards.stream().map(c -> c.mobId.getNamespace()).distinct().toList());
        if (out.remove("minecraft")) out.add(0, "minecraft");
        return out;
    }

    public Page arrange(SoulData d) {
        return arrange(d, Card.available(), LocalDate.now());
    }

    public Page arrange(SoulData d, List<Card> from, LocalDate today) {
        List<String> mods = mods(from);
        Comparator<Place> places = (a, b) -> a.last != b.last ? Boolean.compare(a.last, b.last) : reverse && !a.last ? Integer.compare(b.rank, a.rank) : Integer.compare(a.rank, b.rank);
        Map<Place, List<Card>> found = new TreeMap<>(places);
        int owned = 0, total = 0, hidden = 0;
        for (Card c : from) {
            if (!fits(d, c)) continue;
            if (skills()) {
                if (!d.owns(c)) {
                    hidden++;
                    continue;
                }
                if (!skillFits(c)) continue;
            }
            total++;
            if (d.owns(c)) owned++;
            found.computeIfAbsent(place(d, c, mods, today), k -> new ArrayList<>()).add(c);
        }
        List<Section> out = new ArrayList<>();
        List<Card> equipped = new ArrayList<>();
        Comparator<Card> by = comparator(d);
        found.forEach((p, cards) -> {
            cards.sort(by);
            int have = (int) cards.stream().filter(d::owns).count(), all = cards.size();
            if (equippedFirst) for (Card c : d.slots) if (c != null && cards.remove(c)) equipped.add(c);
            if (!cards.isEmpty()) out.add(new Section(order.id() + "/" + p.key, p.title, cards, have, all));
        });
        // in the order of the slots
        if (!equipped.isEmpty()) {
            List<Card> slots = Arrays.stream(d.slots).filter(equipped::contains).toList();
            out.add(0, new Section("equipped", text("equipped"), slots, slots.size(), slots.size()));
        }
        return new Page(out, owned, total, hidden);
    }

    // ---- texts

    static Component modName(String id) {
        return Component.literal(ModList.get().getModContainerById(id).map(m -> m.getModInfo().getDisplayName()).orElse(id));
    }

    static Component sourceName(Card.Source s) {
        return Component.translatable("screen.soulcards.source." + s.name().toLowerCase(Locale.ROOT));
    }

    // ---- kept in config/soulcards-client.toml

    private static Codex kept;

    /** The one of the player, shared by the codex and the list next to the inventory. */
    public static Codex get() {
        if (kept == null) {
            kept = new Codex();
            kept.order = SoulCards.CODEX_ORDER.get();
            kept.reverse = SoulCards.CODEX_REVERSE.get();
            kept.ownedFirst = SoulCards.CODEX_OWNED_FIRST.get();
            kept.equippedFirst = SoulCards.CODEX_EQUIPPED_FIRST.get();
            kept.filters.addAll(SoulCards.CODEX_FILTERS.get());
            kept.folded.addAll(SoulCards.CODEX_FOLDED.get());
            // a mod that is gone would hide everything
            Set<String> mods = new HashSet<>();
            for (Card c : Card.available()) mods.add(mod(c));
            Set<String> known = new HashSet<>(List.of(OWNED, MISSING, UPGRADE, RAINBOW, STAR, KEY, ALWAYS));
            for (Group g : EnumSet.allOf(Group.class)) known.add(group(g));
            for (Card.Source s : SOURCES) known.add(source(s));
            for (Role r : Role.values()) known.add(role(r));
            for (Attack k : Attack.values()) known.add(attack(k));
            kept.filters.removeIf(f -> !known.contains(f) && !mods.contains(f));
        }
        return kept;
    }

    /**
     * Everything at once. With set() of the values, each of them writes the file, and Forge, which reads the file again
     * whenever it changes, could put back the old value of the next one in between.
     */
    public void save() {
        ModConfig file = ConfigTracker.INSTANCE.fileMap().get(SoulCards.MODID + "-client.toml");
        if (file == null || file.getConfigData() == null) return;
        Config all = file.getConfigData();
        Map<String, Object> now = Map.of("order", order, "reverse", reverse, "ownedFirst", ownedFirst, "equippedFirst", equippedFirst,
                "filters", filters.stream().sorted().toList(), "folded", folded.stream().sorted().toList());
        // it isn't there for a moment while the file is being read
        if (all.get("codex") instanceof Config codex) now.forEach(codex::set);
        else now.forEach((k, v) -> all.set("codex." + k, v));
        SoulCards.CLIENT.afterReload();
        SoulCards.CLIENT.save();
    }
}
