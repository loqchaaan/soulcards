package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Hidden combos: two cards that make a new skill together. */
public enum Combo {
    BOMB_EGG("bomb_egg", Card.CREEPER, Card.CHICKEN),
    ELECTRIC_FLOAT("electric_float", Card.PLATYPUS, Card.MINNOW),
    TREASURE_TONGUE("treasure_tongue", Card.TOAD, Card.KIWI),
    BLOOD_CRADLE("blood_cradle", Card.MOSQUITO, Card.QUEEN);

    public final String id;
    public final Card a, b;

    Combo(String id, Card a, Card b) {
        this.id = id;
        this.a = a;
        this.b = b;
    }

    public boolean isAvailable() {
        return a.isAvailable() && b.isAvailable();
    }

    public MutableComponent title() {
        return Component.translatable("combo.soulcards." + id);
    }

    public MutableComponent text() {
        return Component.translatable("combo.soulcards." + id + ".text");
    }

    public static Combo byId(String id) {
        for (Combo c : values()) if (c.id.equals(id)) return c;
        return null;
    }
}
