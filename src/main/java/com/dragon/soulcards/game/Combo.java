package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Hidden combos: two cards that make a new skill together. The first four are in Skills and Passives, all others in {@link Combos}. */
public enum Combo {
    BOMB_EGG(Card.CREEPER, Card.CHICKEN, null),
    ELECTRIC_FLOAT(Card.PLATYPUS, Card.MINNOW, null),
    TREASURE_TONGUE(Card.TOAD, Card.KIWI, null),
    BLOOD_CRADLE(Card.MOSQUITO, Card.QUEEN, null),

    // the third one is the card with the hint
    LEFT_BEHIND(Card.ENDERMAN, Card.CREEPER, Card.CREEPER),
    WOLF_IN_WOOL("minecraft:sheep", "wolf", "minecraft:sheep"),
    HARE_AND_TORTOISE("minecraft:rabbit", "minecraft:turtle", "minecraft:turtle"),
    WITCH_MILK("minecraft:cow", "minecraft:witch", "minecraft:cow"),
    BLACK_MARKET("minecraft:piglin", "minecraft:wandering_trader", "minecraft:wandering_trader"),
    GLOWING_INK("minecraft:squid", "minecraft:glow_squid", "minecraft:squid"),
    FROGLIGHT("minecraft:frog", "minecraft:magma_cube", "minecraft:frog"),
    STEAM("minecraft:snow_golem", "minecraft:magma_cube", "minecraft:snow_golem"),
    ECHO("minecraft:warden", "bat", "bat"),
    HOMECOMING("minecraft:ender_dragon", "enderman", "minecraft:ender_dragon"),
    THREEFOLD("minecraft:ghast", "minecraft:blaze", "minecraft:ghast"),
    THANKS("minecraft:zombie_villager", "minecraft:villager", "minecraft:zombie_villager"),
    TWO_LOADS("minecraft:donkey", "minecraft:mule", "minecraft:mule"),
    GETTING_UP("minecraft:axolotl", "zombie", "zombie"),
    DRIVE("minecraft:dolphin", "minecraft:cod", "minecraft:dolphin"),

    SHELL_AND_CLAWS("terrapin", "lobster", "terrapin"),
    FROST_STATUE("gorgon", "icy_spider", "icy_spider"),
    AMBUSH("alexsmobs:sugar_glider", "alexsmobs:dropbear", "alexsmobs:sugar_glider"),
    HONEY_THIEF("alexsmobs:grizzly_bear", "minecraft:bee", "alexsmobs:grizzly_bear"),
    LIGHTNING_ROD("goety:obsidian_monolith", "rattled", "goety:obsidian_monolith"),
    LAST_DROP("rhino", "lyrebird", "lyrebird"),
    HELL_HATCH("alexsmobs:fly", "mosquito", "alexsmobs:fly"),
    BOTTOMLESS_MAIL("alexsmobs:catfish", "exoticbirds:pigeon", "alexsmobs:catfish"),
    WOLF_MAW("goety:black_beast", "goety:beast_head", "goety:beast_head"),
    PARENT_AND_CHILD("mutantmonsters:mutant_creeper", "mutantmonsters:creeper_minion", "mutantmonsters:creeper_minion"),
    CRACKED("iceandfire:fire_dragon", "iceandfire:ice_dragon", "iceandfire:fire_dragon");

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    public final Card a, b;
    /** Whose text says something about it; null for the first four, there it is part of the text. */
    public final Card hint;

    Combo(Card a, Card b, Card hint) {
        this.a = a;
        this.b = b;
        this.hint = hint;
    }

    Combo(String a, String b, String hint) {
        this(card(a), card(b), card(hint));
    }

    private static Card card(String id) {
        Card c = Card.byId(id);
        if (c == null) throw new IllegalStateException("a combo with " + id + ", but there is no such card");
        return c;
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

    /** What kind of card this is, with a hint at its partner if that one exists in this game. */
    public static MutableComponent story(Card c) {
        MutableComponent out = c.text("personality");
        for (Combo o : values()) if (o.hint == c && o.isAvailable()) out.append(Component.translatable("screen.soulcards.hint", Component.translatable("combo.soulcards." + o.id + ".hint")));
        return out;
    }

    public static Combo byId(String id) {
        for (Combo c : values()) if (c.id.equals(id)) return c;
        return null;
    }
}
