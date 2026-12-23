package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntityType;

/** The cards. Texts are in the lang files (card.soulcards.ID.*), numbers of the skills in {@link Balance}. */
public enum Card {
    SPIDER("spider", EntityType.SPIDER, false, false, 0xB0413E),
    CREEPER("creeper", EntityType.CREEPER, false, true, 0x5FBF4A),
    CHICKEN("chicken", EntityType.CHICKEN, true, false, 0xF2D16B),
    ENDERMAN("enderman", EntityType.ENDERMAN, false, true, 0xA45CE0),
    ZOMBIE("zombie", EntityType.ZOMBIE, false, false, 0x4E9A8B),
    BAT("bat", EntityType.BAT, true, false, 0x9C6B4F),
    WOLF("wolf", EntityType.WOLF, true, false, 0xB9C2CC);

    public final String id;
    public final EntityType<?> mob;
    /** Gained by watching or feeding the mob; the others are gained by defeating it. */
    public final boolean peaceful;
    /** Used with the skill key. */
    public final boolean active;
    public final int color;

    Card(String id, EntityType<?> mob, boolean peaceful, boolean active, int color) {
        this.id = id;
        this.mob = mob;
        this.peaceful = peaceful;
        this.active = active;
        this.color = color;
    }

    public MutableComponent title() {
        return Component.translatable("card.soulcards." + id);
    }

    public MutableComponent text(String part) {
        return Component.translatable("card.soulcards." + id + "." + part);
    }

    public static Card byId(String id) {
        for (Card c : values()) if (c.id.equals(id)) return c;
        return null;
    }

    public static Card byMob(EntityType<?> type) {
        for (Card c : values()) if (c.mob == type) return c;
        return null;
    }

    public static Card byIndex(int i) {
        return i >= 0 && i < values().length ? values()[i] : null;
    }
}
