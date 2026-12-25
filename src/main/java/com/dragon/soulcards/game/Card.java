package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The cards: 24 written by hand (numbers in {@link Balance}, skills in Skills and Passives), all others from
 * data/soulcards/cards.txt ({@link Rule}). Texts are in the lang files (card.soulcards.ID.*).
 * Mobs of other mods are only named here: without the mod the card is hidden.
 */
public final class Card {
    /** How the first card is gained: defeat it, watch or feed it, catch it, take part in the boss fight, fight beside your own servant, talk to it. */
    public enum Source { KILL, WATCH, FISH, BOSS, SERVANT, TALK }

    /** ACTIVE = used with the skill key. ACTIVE and CHOICE cards made by hand choose one of two upgrades at level 3. */
    public enum Kind { ACTIVE, CHOICE, SIMPLE }

    /** In the order of the pictures of the card item (tools/CardArt.java). */
    public static final List<String> FAMILIES = List.of("beast", "bird", "fish", "water", "ender", "zombie", "slime", "monster", "frog", "creeper", "myth", "bug", "ghost", "illager", "skeleton", "cultist", "golem", "reptile", "plant", "phoenix", "nether", "magic", "spirit", "dragon", "folk", "weird", "giant");

    private static final List<Card> ALL = new ArrayList<>();
    private static final Map<String, Card> BY_ID = new HashMap<>();

    public static final Card SPIDER = hand("spider", "minecraft:spider", "bug", Source.KILL, Kind.CHOICE, 0xB0413E),
            CREEPER = hand("creeper", "minecraft:creeper", "creeper", Source.KILL, Kind.ACTIVE, 0x5FBF4A),
            CHICKEN = hand("chicken", "minecraft:chicken", "bird", Source.WATCH, Kind.CHOICE, 0xF2D16B),
            ENDERMAN = hand("enderman", "minecraft:enderman", "ender", Source.KILL, Kind.ACTIVE, 0xA45CE0),
            ZOMBIE = hand("zombie", "minecraft:zombie", "zombie", Source.KILL, Kind.SIMPLE, 0x4E9A8B),
            BAT = hand("bat", "minecraft:bat", "beast", Source.WATCH, Kind.SIMPLE, 0x9C6B4F),
            WOLF = hand("wolf", "minecraft:wolf", "beast", Source.WATCH, Kind.SIMPLE, 0xB9C2CC),
            PLATYPUS = hand("platypus", "alexsmobs:platypus", "water", Source.WATCH, Kind.ACTIVE, 0xC98A4B),
            RHINO = hand("rhino", "alexsmobs:rhinoceros", "beast", Source.WATCH, Kind.ACTIVE, 0x8E96A8),
            TERRAPIN = hand("terrapin", "alexsmobs:terrapin", "water", Source.WATCH, Kind.CHOICE, 0x7FA34A),
            LYREBIRD = hand("lyrebird", "exoticbirds:lyrebird", "bird", Source.WATCH, Kind.CHOICE, 0xD98E5F),
            LOBSTER = hand("lobster", "alexsmobs:lobster", "water", Source.WATCH, Kind.SIMPLE, 0xE0603C),
            RATTLED = hand("rattled", "goety:rattled", "skeleton", Source.KILL, Kind.SIMPLE, 0x6FB7E8),
            ICY_SPIDER = hand("icy_spider", "goety:icy_spider", "bug", Source.KILL, Kind.SIMPLE, 0x9ADCF0),
            CRYPT_SLIME = hand("crypt_slime", "goety:crypt_slime", "slime", Source.KILL, Kind.SIMPLE, 0x5AC2A0),
            HIPPOCAMPUS = hand("hippocampus", "iceandfire:hippocampus", "water", Source.WATCH, Kind.SIMPLE, 0x3F8FD0),
            BLUEJAY = hand("bluejay", "exoticbirds:bluejay", "bird", Source.WATCH, Kind.SIMPLE, 0x4C78E0),
            KIWI = hand("kiwi", "exoticbirds:kiwi", "bird", Source.WATCH, Kind.SIMPLE, 0xA8804E),
            MINNOW = hand("minnow", "aquaculture:minnow", "fish", Source.FISH, Kind.SIMPLE, 0xA9C4B0),
            TUNA = hand("tuna", "aquaculture:tuna", "fish", Source.FISH, Kind.SIMPLE, 0x5670B8),
            MOSQUITO = hand("mosquito", "alexsmobs:crimson_mosquito", "bug", Source.KILL, Kind.ACTIVE, 0xC22B3A),
            TOAD = hand("toad", "alexsmobs:warped_toad", "frog", Source.WATCH, Kind.ACTIVE, 0x2FA39A),
            QUEEN = hand("queen", "goety:brood_mother", "bug", Source.BOSS, Kind.CHOICE, 0x7D4A9E),
            GORGON = hand("gorgon", "iceandfire:gorgon", "monster", Source.BOSS, Kind.CHOICE, 0x8FA06A);

    static {
        read();
    }

    public final String id;
    /** Entity id; for fish also the id of the caught item. */
    public final ResourceLocation mobId;
    /** Picks the picture of cards without one of their own. */
    public final String family;
    public final Source source;
    public final Kind kind;
    public final int color;
    /** Empty for the cards made by hand. */
    public final List<Rule> rules;
    private final boolean hand;
    private final int index;

    private static List<Card> available;
    private static Set<Card> availableSet;
    private static Map<EntityType<?>, Card> byMob;

    private Card(String id, String mobId, String family, Source source, Kind kind, int color, String good, String bad) {
        this.id = id;
        this.mobId = ResourceLocation.tryParse(mobId);
        this.family = family;
        this.source = source;
        this.color = color;
        hand = good == null;
        List<Rule> rules = new ArrayList<>();
        if (!hand) {
            rules.addAll(Rule.parse(this, good, false, 0));
            rules.addAll(Rule.parse(this, bad, true, rules.size()));
        }
        this.rules = List.copyOf(rules);
        this.kind = kind != null ? kind : rules.stream().anyMatch(r -> r.trigger().equals("key")) ? Kind.ACTIVE : Kind.SIMPLE;
        index = ALL.size();
        ALL.add(this);
        if (BY_ID.put(id, this) != null) throw new IllegalStateException("two cards " + id);
    }

    private static Card hand(String id, String mob, String family, Source source, Kind kind, int color) {
        return new Card(id, mob, family, source, kind, color, null, null);
    }

    /** mob | source | family | colour | what it does | its weakness */
    private static void read() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(Card.class.getResourceAsStream("/data/soulcards/cards.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\\s*\\|\\s*");
                new Card(p[0], p[0], p[2], Source.valueOf(p[1]), null, Integer.parseInt(p[3], 16), p[4], p[5]);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Card[] values() {
        return ALL.toArray(new Card[0]);
    }

    public int ordinal() {
        return index;
    }

    /** One of the first cards, with its own picture, level texts and upgrades. */
    public boolean byHand() {
        return hand;
    }

    /** Does something when the player swings at nothing. */
    public boolean swings() {
        return rules.stream().anyMatch(r -> r.trigger().equals("swing")) || does("parry");
    }

    /** Has a rule with this value or action. */
    public boolean does(String what) {
        return rules.stream().anyMatch(r -> r.stats().stream().anyMatch(s -> s.name().equals(what)) || r.acts().stream().anyMatch(a -> a.verb().equals(what)));
    }

    public boolean active() {
        return kind == Kind.ACTIVE;
    }

    public boolean hasChoice() {
        return hand && kind != Kind.SIMPLE;
    }

    /** The mob, or null if its mod isn't installed. */
    public EntityType<?> mob() {
        return ForgeRegistries.ENTITY_TYPES.containsKey(mobId) ? ForgeRegistries.ENTITY_TYPES.getValue(mobId) : null;
    }

    public boolean isAvailable() {
        available();
        return availableSet.contains(this);
    }

    /** The cards whose mob exists in this game. */
    public static List<Card> available() {
        if (available == null) {
            available = ALL.stream().filter(c -> c.mob() != null).toList();
            availableSet = new HashSet<>(available);
        }
        return available;
    }

    /** What the texts of this card start with. */
    public String key() {
        return "card.soulcards." + id.replace(':', '.');
    }

    public MutableComponent title() {
        return Component.translatable(key());
    }

    public MutableComponent text(String part) {
        return Component.translatable(key() + "." + part);
    }

    public static Card byId(String id) {
        return BY_ID.get(id);
    }

    public static Card byMob(EntityType<?> type) {
        if (byMob == null) {
            byMob = new HashMap<>();
            for (Card c : available()) byMob.put(c.mob(), c);
        }
        return byMob.get(type);
    }

    public static Card byIndex(int i) {
        return i >= 0 && i < ALL.size() ? ALL.get(i) : null;
    }

    @Override
    public String toString() {
        return id;
    }
}
