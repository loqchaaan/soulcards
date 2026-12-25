package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The cards. Texts are in the lang files (card.soulcards.ID.*), numbers of the skills in {@link Balance}.
 * Mobs of other mods are only named here: without the mod the card is hidden.
 */
public enum Card {
    SPIDER("spider", "minecraft:spider", Source.KILL, Kind.CHOICE, 0xB0413E),
    CREEPER("creeper", "minecraft:creeper", Source.KILL, Kind.ACTIVE, 0x5FBF4A),
    CHICKEN("chicken", "minecraft:chicken", Source.WATCH, Kind.CHOICE, 0xF2D16B),
    ENDERMAN("enderman", "minecraft:enderman", Source.KILL, Kind.ACTIVE, 0xA45CE0),
    ZOMBIE("zombie", "minecraft:zombie", Source.KILL, Kind.SIMPLE, 0x4E9A8B),
    BAT("bat", "minecraft:bat", Source.WATCH, Kind.SIMPLE, 0x9C6B4F),
    WOLF("wolf", "minecraft:wolf", Source.WATCH, Kind.SIMPLE, 0xB9C2CC),
    PLATYPUS("platypus", "alexsmobs:platypus", Source.WATCH, Kind.ACTIVE, 0xC98A4B),
    RHINO("rhino", "alexsmobs:rhinoceros", Source.WATCH, Kind.ACTIVE, 0x8E96A8),
    TERRAPIN("terrapin", "alexsmobs:terrapin", Source.WATCH, Kind.CHOICE, 0x7FA34A),
    LYREBIRD("lyrebird", "exoticbirds:lyrebird", Source.WATCH, Kind.CHOICE, 0xD98E5F),
    LOBSTER("lobster", "alexsmobs:lobster", Source.WATCH, Kind.SIMPLE, 0xE0603C),
    RATTLED("rattled", "goety:rattled", Source.KILL, Kind.SIMPLE, 0x6FB7E8),
    ICY_SPIDER("icy_spider", "goety:icy_spider", Source.KILL, Kind.SIMPLE, 0x9ADCF0),
    CRYPT_SLIME("crypt_slime", "goety:crypt_slime", Source.KILL, Kind.SIMPLE, 0x5AC2A0),
    HIPPOCAMPUS("hippocampus", "iceandfire:hippocampus", Source.WATCH, Kind.SIMPLE, 0x3F8FD0),
    BLUEJAY("bluejay", "exoticbirds:bluejay", Source.WATCH, Kind.SIMPLE, 0x4C78E0),
    KIWI("kiwi", "exoticbirds:kiwi", Source.WATCH, Kind.SIMPLE, 0xA8804E),
    MINNOW("minnow", "aquaculture:minnow", Source.FISH, Kind.SIMPLE, 0xA9C4B0),
    TUNA("tuna", "aquaculture:tuna", Source.FISH, Kind.SIMPLE, 0x5670B8),
    MOSQUITO("mosquito", "alexsmobs:crimson_mosquito", Source.KILL, Kind.ACTIVE, 0xC22B3A),
    TOAD("toad", "alexsmobs:warped_toad", Source.WATCH, Kind.ACTIVE, 0x2FA39A),
    QUEEN("queen", "goety:brood_mother", Source.BOSS, Kind.CHOICE, 0x7D4A9E),
    GORGON("gorgon", "iceandfire:gorgon", Source.BOSS, Kind.CHOICE, 0x8FA06A);

    /** How the first card is gained: defeat it, watch or feed it, catch it with a fishing rod, take part in the boss fight. */
    public enum Source { KILL, WATCH, FISH, BOSS }

    /** ACTIVE = used with the skill key. ACTIVE and CHOICE cards choose one of two upgrades at level 3. */
    public enum Kind { ACTIVE, CHOICE, SIMPLE }

    public final String id;
    /** Entity id; for fish also the id of the caught item. */
    public final ResourceLocation mobId;
    public final Source source;
    public final Kind kind;
    public final int color;

    private static List<Card> available;
    private static Map<EntityType<?>, Card> byMob;

    Card(String id, String mobId, Source source, Kind kind, int color) {
        this.id = id;
        this.mobId = ResourceLocation.tryParse(mobId);
        this.source = source;
        this.kind = kind;
        this.color = color;
    }

    public boolean active() {
        return kind == Kind.ACTIVE;
    }

    public boolean hasChoice() {
        return kind != Kind.SIMPLE;
    }

    /** The mob, or null if its mod isn't installed. */
    public EntityType<?> mob() {
        return ForgeRegistries.ENTITY_TYPES.containsKey(mobId) ? ForgeRegistries.ENTITY_TYPES.getValue(mobId) : null;
    }

    public boolean isAvailable() {
        return available().contains(this);
    }

    /** The cards whose mob exists in this game. */
    public static List<Card> available() {
        if (available == null) available = Arrays.stream(values()).filter(c -> c.mob() != null).toList();
        return available;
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
        if (byMob == null) {
            byMob = new HashMap<>();
            for (Card c : available()) byMob.put(c.mob(), c);
        }
        return byMob.get(type);
    }

    public static Card byIndex(int i) {
        return i >= 0 && i < values().length ? values()[i] : null;
    }
}
