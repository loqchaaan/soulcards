package com.dragon.soulcards.game;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** One player's cards. Saved with the player, copied over on death, and sent to that player's client. */
public final class SoulData {
    public static final int SLOTS = 3;

    private final Map<Card, Integer> copies = new EnumMap<>(Card.class);
    /** Kills so far without having the card. */
    public final Map<Card, Integer> kills = new EnumMap<>(Card.class);
    public final Card[] slots = new Card[SLOTS];
    public final Set<Combo> combos = EnumSet.noneOf(Combo.class);
    /** Skill id -> game time at which it is ready again. */
    private final Map<String, Long> readyAt = new HashMap<>();
    /** The cards given for the very first enemy and the very first animal. */
    public boolean enemyStarter, animalStarter;

    // not saved
    /** Ticks until the creeper skill goes off, 0 = not charging. */
    int fuse;
    int watchedId = -1, watchTicks;
    boolean climbing;
    double lastY = Double.NaN;
    private record Heal(long time, float amount) {}
    private final Deque<Heal> heals = new ArrayDeque<>();

    public int copies(Card c) {
        return copies.getOrDefault(c, 0);
    }

    public boolean owns(Card c) {
        return copies(c) > 0;
    }

    public int add(Card c) {
        kills.remove(c);
        return copies.merge(c, 1, Integer::sum);
    }

    public boolean has(Card c) {
        for (Card s : slots) if (s == c) return true;
        return false;
    }

    public boolean has(Combo c) {
        return has(c.a) && has(c.b);
    }

    /** Puts an owned card into a slot (null empties it). A card is only ever in one slot. */
    public boolean equip(int slot, Card c) {
        if (slot < 0 || slot >= SLOTS || c != null && !owns(c)) return false;
        if (c != null) for (int i = 0; i < SLOTS; i++) if (slots[i] == c) slots[i] = null;
        slots[slot] = c;
        return true;
    }

    public int cooldown(String skill, long now) {
        return (int) Math.max(0, readyAt.getOrDefault(skill, 0L) - now);
    }

    public void startCooldown(String skill, long now, int ticks) {
        readyAt.put(skill, now + ticks);
    }

    /** How much of a heal is still allowed (all cards share one limit); counts it as used. */
    float takeHeal(float amount, long now) {
        heals.removeIf(h -> now - h.time >= Balance.HEAL_WINDOW);
        float used = 0;
        for (Heal h : heals) used += h.amount;
        float ok = Math.max(0, Math.min(amount, Balance.HEAL_CAP - used));
        if (ok > 0) heals.add(new Heal(now, ok));
        return ok;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.put("copies", ints(copies));
        t.put("kills", ints(kills));
        CompoundTag ready = new CompoundTag();
        readyAt.forEach(ready::putLong);
        t.put("ready", ready);
        for (int i = 0; i < SLOTS; i++) if (slots[i] != null) t.putString("slot" + i, slots[i].id);
        ListTag found = new ListTag();
        for (Combo c : combos) found.add(StringTag.valueOf(c.id));
        t.put("combos", found);
        t.putBoolean("enemyStarter", enemyStarter);
        t.putBoolean("animalStarter", animalStarter);
        return t;
    }

    public void load(CompoundTag t) {
        read(t.getCompound("copies"), copies);
        read(t.getCompound("kills"), kills);
        readyAt.clear();
        CompoundTag ready = t.getCompound("ready");
        for (String k : ready.getAllKeys()) readyAt.put(k, ready.getLong(k));
        for (int i = 0; i < SLOTS; i++) {
            Card c = Card.byId(t.getString("slot" + i));
            slots[i] = c != null && owns(c) ? c : null;
        }
        combos.clear();
        for (Tag f : t.getList("combos", Tag.TAG_STRING)) {
            Combo c = Combo.byId(f.getAsString());
            if (c != null) combos.add(c);
        }
        enemyStarter = t.getBoolean("enemyStarter");
        animalStarter = t.getBoolean("animalStarter");
    }

    private static CompoundTag ints(Map<Card, Integer> m) {
        CompoundTag t = new CompoundTag();
        m.forEach((c, n) -> t.putInt(c.id, n));
        return t;
    }

    private static void read(CompoundTag t, Map<Card, Integer> m) {
        m.clear();
        for (String k : t.getAllKeys()) {
            Card c = Card.byId(k);
            if (c != null) m.put(c, t.getInt(k));
        }
    }
}
