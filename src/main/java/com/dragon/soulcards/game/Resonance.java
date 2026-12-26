package com.dragon.soulcards.game;

import com.dragon.soulcards.client.Codex;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Three cards of the same group: something on top. One for each group of the codex, at work in {@link Resonances}. */
public enum Resonance {
    WILD_SENSE(Codex.Group.BEASTS), TAILWIND(Codex.Group.BIRDS), SHOAL(Codex.Group.FISH), HIGH_TIDE(Codex.Group.SEA), SWARM(Codex.Group.BUGS),
    BASKING(Codex.Group.REPTILES), RISING_SHADOW(Codex.Group.UNDEAD), TRANSLUCENT(Codex.Group.GHOSTS), FOCUS(Codex.Group.PEOPLE), WAVERING(Codex.Group.ENDER),
    LEAPING_FLAME(Codex.Group.NETHER), FLOW(Codex.Group.SPIRITS), UNMOVED(Codex.Group.GOLEMS), ROAR(Codex.Group.MONSTERS);

    public final Codex.Group group;
    public final String id = name().toLowerCase(java.util.Locale.ROOT);

    Resonance(Codex.Group group) {
        this.group = group;
    }

    public static Resonance of(Codex.Group g) {
        for (Resonance r : values()) if (r.group == g) return r;
        throw new IllegalStateException("no resonance for " + g);
    }

    /** The one at work, or null. */
    public static Resonance of(SoulData d) {
        Codex.Group g = null;
        for (Card c : d.slots) {
            if (c == null || g != null && Codex.Group.of(c) != g) return null;
            g = Codex.Group.of(c);
        }
        return of(g);
    }

    public boolean on(SoulData d) {
        return of(d) == this;
    }

    /** How many cards of this group are in use. */
    public int cards(SoulData d) {
        int n = 0;
        for (Card c : d.slots) if (c != null && Codex.Group.of(c) == group) n++;
        return n;
    }

    public MutableComponent title() {
        return Component.translatable("resonance.soulcards." + id);
    }

    public MutableComponent text() {
        return Component.translatable("resonance.soulcards." + id + ".text");
    }
}
