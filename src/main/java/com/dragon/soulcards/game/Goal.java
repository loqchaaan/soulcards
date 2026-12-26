package com.dragon.soulcards.game;

import com.dragon.soulcards.client.Codex;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Small goals of the codex, decided in mob-traits (コンボ・ごほうび・共鳴の案). They give a title and some of them a cover, never strength. */
public enum Goal {
    CARDS_3(3, null, own(c -> true)), CARDS_25(25, Cover.LEATHER, own(c -> true)), CARDS_100(100, null, own(c -> true)),
    CARDS_200(200, Cover.OLD_BOOK, own(c -> true)), CARDS_300(300, null, own(c -> true)), CARDS_450(450, Cover.GOLD, own(c -> true)),

    BEASTS(30, Cover.FOREST, Codex.Group.BEASTS), BIRDS(25, Cover.SKY, Codex.Group.BIRDS), SEA(10, Cover.SEA, Codex.Group.SEA), FISH(20, null, Codex.Group.FISH),
    BUGS(15, null, Codex.Group.BUGS), REPTILES(10, null, Codex.Group.REPTILES), UNDEAD(20, null, Codex.Group.UNDEAD), GHOSTS(20, Cover.NIGHT, Codex.Group.GHOSTS),
    ENDER(15, Cover.END, Codex.Group.ENDER), NETHER(10, Cover.HELLFIRE, Codex.Group.NETHER), GOLEMS(8, null, Codex.Group.GOLEMS),
    PHOENIXES(5, null, own(c -> c.family.equals("phoenix"))), DRAGONS(4, Cover.DRAGON, own(c -> c.family.equals("dragon"))),

    BOSSES_5(5, null, own(c -> c.source == Card.Source.BOSS)), BOSSES_20(20, null, own(c -> c.source == Card.Source.BOSS)), SERVANTS(30, null, own(c -> c.source == Card.Source.SERVANT)),
    RAINBOW_1(1, null, d -> count(d, d::isRainbow)), RAINBOW_10(10, Cover.RAINBOW, d -> count(d, d::isRainbow)),
    LEVELS(10, null, d -> count(d, c -> d.level(c) >= Balance.MAX_LEVEL)),
    COMBOS_5(5, null, d -> d.combos.size()), COMBOS_20(20, null, d -> d.combos.size()), GIFTS(10, null, d -> d.given);

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    public final int need;
    /** Null for most of them. */
    public final Cover cover;
    private final ToIntFunction<SoulData> have;

    Goal(int need, Cover cover, ToIntFunction<SoulData> have) {
        this.need = need;
        this.cover = cover;
        this.have = have;
    }

    Goal(int need, Cover cover, Codex.Group group) {
        this(need, cover, own(c -> Codex.Group.of(c) == group));
    }

    private static int count(SoulData d, Predicate<Card> what) {
        int n = 0;
        for (Card c : Card.values()) if (d.owns(c) && what.test(c)) n++;
        return n;
    }

    private static ToIntFunction<SoulData> own(Predicate<Card> what) {
        return d -> count(d, what);
    }

    /** How far the player is, at most what is needed. */
    public int progress(SoulData d) {
        return Math.min(need, have.applyAsInt(d));
    }

    /** What to do. */
    public MutableComponent text() {
        return Component.translatable("goal.soulcards." + id, need);
    }

    /** What the player may call themselves. */
    public MutableComponent title() {
        return Component.translatable("goal.soulcards." + id + ".title");
    }

    public static Goal byId(String id) {
        for (Goal g : values()) if (g.id.equals(id)) return g;
        return null;
    }

    public static Goal byCover(Cover c) {
        for (Goal g : values()) if (g.cover == c) return g;
        return null;
    }
}
