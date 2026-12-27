package com.dragon.soulcards.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One player's cards. Saved with the player, copied over on death, and sent to that player's client. */
public final class SoulData {
    public static final int SLOTS = 3;

    /** 1 for the card itself + the spare ones not yet used for an upgrade. */
    private final Map<Card, Integer> copies = new HashMap<>();
    /** Only cards above level 1. */
    private final Map<Card, Integer> levels = new HashMap<>();
    /** Level 3 cards that use their second (B) upgrade instead of the first. */
    private final Set<Card> second = new HashSet<>();
    private final Set<Card> rainbow = new HashSet<>();
    /** Marked with a star by the player; also cards still to be found. */
    private final Set<Card> favourites = new HashSet<>();
    /** Owned, but never looked at. */
    private final Set<Card> unseen = new HashSet<>();
    /** When the first one was gained (ms). Missing for cards from before 0.7.0. */
    private final Map<Card, Long> since = new HashMap<>();
    /** Client: goes up when the collection arrives anew. */
    public int revision;
    /** Kills so far without having the card. */
    public final Map<Card, Integer> kills = new HashMap<>();
    public final Card[] slots = new Card[SLOTS];
    public final Set<Combo> combos = EnumSet.noneOf(Combo.class);
    public int shards;
    /** How many spare cards of this player others have taken into their collection. */
    public int given;
    /** Goals reached: once is enough. */
    public final Set<Goal> goals = EnumSet.noneOf(Goal.class);
    /** The title in use, or null. */
    public Goal title;
    public Cover cover = Cover.PLAIN;
    /** The cards given for the very first enemy, animal and catch. */
    public boolean enemyStarter, animalStarter, fishStarter;

    /** Sets of cards to change into, and how long their names may be. */
    public static final int LOADOUTS = 6, NAME_LENGTH = 12;

    /** Three cards (or fewer) kept under a name; an empty name shows as a number. */
    public record Loadout(String name, List<Card> cards) {}

    /** null = nothing kept there. */
    public final Loadout[] loadouts = new Loadout[LOADOUTS];

    private record Cooldown(long ready, int length) {}
    /** Skill id -> when it is ready again (game time). */
    private final Map<String, Cooldown> cooldowns = new HashMap<>();

    /** Catfish: what it has swallowed. */
    public final List<ItemStack> belly = new ArrayList<>();

    /** Camel: food put by. Sheep: the wool is on. Tadpole: ticks so far, and what it has become (0 = still growing, 1 cold, 2 mild, 3 warm). */
    int hump, grown, grownTo;
    boolean wool;
    /** Donkey. */
    final net.minecraft.world.SimpleContainer bag = new net.minecraft.world.SimpleContainer(9);
    /** Glow squid: where lights were left. */
    record Lamp(ResourceKey<Level> level, BlockPos pos) {}
    final List<Lamp> lamps = new ArrayList<>();
    /** Horse: the last one ridden. */
    java.util.UUID mount;
    BlockPos mountAt;
    ResourceKey<Level> mountLevel;
    /** Numbers of the vanilla cards for the HUD, by card. On both sides. */
    public final Map<String, Integer> shown = new HashMap<>();

    /** What the client knows of the hump is the number on the card. */
    int hump(net.minecraft.world.entity.player.Player p) {
        return p.level().isClientSide ? shown.getOrDefault("minecraft:camel", 0) : hump;
    }

    private static ResourceKey<Level> level(String id) {
        return ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, new net.minecraft.resources.ResourceLocation(id));
    }

    private void saveVanilla(CompoundTag t) {
        t.putInt("hump", hump);
        t.putInt("grown", grown);
        t.putInt("grownTo", grownTo);
        t.putBoolean("wool", wool);
        ListTag in = new ListTag(), lights = new ListTag();
        for (int i = 0; i < bag.getContainerSize(); i++) if (!bag.getItem(i).isEmpty()) {
            CompoundTag s = bag.getItem(i).save(new CompoundTag());
            s.putByte("Slot", (byte) i);
            in.add(s);
        }
        t.put("bag", in);
        for (Lamp l : lamps) {
            CompoundTag s = new CompoundTag();
            s.putString("level", l.level.location().toString());
            s.putLong("pos", l.pos.asLong());
            lights.add(s);
        }
        t.put("lamps", lights);
        if (mount == null || mountAt == null || mountLevel == null) return;
        t.putUUID("mount", mount);
        t.putLong("mountAt", mountAt.asLong());
        t.putString("mountLevel", mountLevel.location().toString());
    }

    private void loadVanilla(CompoundTag t) {
        hump = t.getInt("hump");
        grown = t.getInt("grown");
        grownTo = t.getInt("grownTo");
        wool = t.getBoolean("wool");
        bag.clearContent();
        for (Tag s : t.getList("bag", Tag.TAG_COMPOUND)) bag.setItem(((CompoundTag) s).getByte("Slot") % 9, ItemStack.of((CompoundTag) s));
        lamps.clear();
        for (Tag s : t.getList("lamps", Tag.TAG_COMPOUND)) lamps.add(new Lamp(level(((CompoundTag) s).getString("level")), BlockPos.of(((CompoundTag) s).getLong("pos"))));
        mount = t.hasUUID("mount") ? t.getUUID("mount") : null;
        if (mount == null) return;
        mountAt = BlockPos.of(t.getLong("mountAt"));
        mountLevel = level(t.getString("mountLevel"));
    }

    // ---- not saved

    final Live live = new Live();
    /** The kind of ore mined last. */
    Block lastOre;

    /** Ticks until the creeper skill goes off, 0 = not charging. */
    int fuse;
    int watchedId = -1, watchTicks;
    boolean climbing;
    double lastX, lastY = Double.NaN, lastZ;
    /** Terrapin: ticks the shell stays ready, ticks left of the slide, who was already hit. */
    int shellReady, slide;
    double slideX, slideZ;
    boolean wasSprinting;
    final Set<Integer> slideHit = new HashSet<>();
    /** Rhino: what is on the horn. */
    MobEffectInstance horn;
    int hornHits;
    /** The lyrebird has already given a drop more of this potion. */
    boolean hornEchoed;
    long hornDry;
    /** Lyrebird: the last drunk effects by kind, and what to play back on the next tick. */
    final Map<MobEffect, Integer> drunk = new HashMap<>();
    final Map<MobEffect, Integer> echo = new HashMap<>();
    /** Tuna. */
    int swim, still, tired;
    /** The fishing hook with an electric float. */
    int floatHook = -1;
    /** Mosquito: hits stored, and spider queen: an egg is ready. The client gets these two as well. */
    public int blood;
    public boolean egg;
    int eggRest, back, eggTarget = -1;
    /** Gorgon: who the player is looking at, and for how long. */
    int gazeId = -1, gaze;
    /** Toad + kiwi: the block with something in it, its open side, and until when. */
    BlockPos treasure;
    Direction treasureSide;
    ResourceKey<Level> treasureLevel;
    long treasureUntil;
    /** Things of this player's cards that are flying right now. */
    final List<Shot> shots = new ArrayList<>();
    private record Heal(long time, float amount) {}
    private final Deque<Heal> heals = new ArrayDeque<>();

    // ---- collection

    public int copies(Card c) {
        return copies.getOrDefault(c, 0);
    }

    public int spare(Card c) {
        return Math.max(0, copies(c) - 1);
    }

    public boolean owns(Card c) {
        return copies(c) > 0;
    }

    public int add(Card c) {
        kills.remove(c);
        if (!owns(c)) {
            unseen.add(c);
            since.put(c, System.currentTimeMillis());
        }
        return copies.merge(c, 1, Integer::sum);
    }

    public boolean isRainbow(Card c) {
        return rainbow.contains(c);
    }

    /** Returns false if it already was one. */
    public boolean makeRainbow(Card c) {
        return rainbow.add(c);
    }

    public boolean isFavourite(Card c) {
        return favourites.contains(c);
    }

    public void favourite(Card c, boolean on) {
        if (on) favourites.add(c);
        else favourites.remove(c);
    }

    public boolean isNew(Card c) {
        return unseen.contains(c);
    }

    /** Returns false if it wasn't new. */
    public boolean seen(Card c) {
        return unseen.remove(c);
    }

    /** When the first one was gained (ms), 0 if nobody knows. */
    public long since(Card c) {
        return since.getOrDefault(c, 0L);
    }

    // ---- levels

    /** At level 3 what only makes weaker is gone. */
    public boolean suffers(Card c) {
        return has(c) && level(c) < Balance.MAX_LEVEL;
    }

    public int level(Card c) {
        return owns(c) ? levels.getOrDefault(c, 1) : 0;
    }

    /** Uses up one spare card, or shards. */
    public boolean upgrade(Card c, boolean withShards) {
        if (!owns(c) || level(c) >= Balance.MAX_LEVEL) return false;
        if (withShards) {
            if (shards < Balance.SHARDS_PER_LEVEL) return false;
            shards -= Balance.SHARDS_PER_LEVEL;
        } else {
            if (spare(c) == 0) return false;
            copies.merge(c, -1, Integer::sum);
        }
        levels.put(c, level(c) + 1);
        return true;
    }

    /** One spare card becomes one shard. */
    public boolean dismantle(Card c) {
        if (spare(c) == 0) return false;
        copies.merge(c, -1, Integer::sum);
        shards++;
        return true;
    }

    /** Spare cards leave the collection to become items. Returns how many. */
    public int takeOut(Card c, int most) {
        int n = Math.min(spare(c), most);
        if (n > 0) copies.merge(c, -n, Integer::sum);
        return Math.max(0, n);
    }

    public boolean usesSecond(Card c) {
        return second.contains(c);
    }

    public boolean choose(Card c, boolean b) {
        if (!c.hasChoice() || level(c) < Balance.MAX_LEVEL) return false;
        return b ? second.add(c) : second.remove(c);
    }

    // ---- in use

    public boolean has(Card c) {
        for (Card s : slots) if (s == c) return true;
        return false;
    }

    public boolean has(Combo c) {
        return has(c.a) && has(c.b);
    }

    /** The level 3 upgrade A of an equipped card is active. */
    public boolean hasA(Card c) {
        return has(c) && level(c) >= Balance.MAX_LEVEL && !usesSecond(c);
    }

    public boolean hasB(Card c) {
        return has(c) && level(c) >= Balance.MAX_LEVEL && usesSecond(c);
    }

    /** Index into the per-level arrays of Balance. */
    private int i(Card c) {
        return Math.max(0, Math.min(level(c), Balance.MAX_LEVEL) - 1);
    }

    public double at(Card c, double[] perLevel) { return perLevel[i(c)]; }
    public float at(Card c, float[] perLevel) { return perLevel[i(c)]; }
    public int at(Card c, int[] perLevel) { return perLevel[i(c)]; }

    /** Puts an owned card into a slot (null empties it). A card is only ever in one slot. */
    public boolean equip(int slot, Card c) {
        if (slot < 0 || slot >= SLOTS || c != null && !owns(c)) return false;
        if (c != null) for (int i = 0; i < SLOTS; i++) if (slots[i] == c) slots[i] = null;
        slots[slot] = c;
        return true;
    }

    // ---- goals

    /** The ones that are reached now for the first time. */
    List<Goal> reach() {
        List<Goal> out = new ArrayList<>();
        for (Goal g : Goal.values()) if (!goals.contains(g) && g.progress(this) >= g.need) out.add(g);
        goals.addAll(out);
        return out;
    }

    public boolean mayShow(Cover c) {
        return c == Cover.PLAIN || goals.contains(Goal.byCover(c));
    }

    // ---- saved sets

    /** What is in the three slots, with null for the empty ones. */
    private List<Card> worn() {
        return new ArrayList<>(java.util.Arrays.asList(slots));
    }

    /** Keeps the cards in use. Not when there are none. The name stays. */
    public boolean keep(int i) {
        if (i < 0 || i >= LOADOUTS || worn().stream().allMatch(java.util.Objects::isNull)) return false;
        loadouts[i] = new Loadout(loadouts[i] == null ? "" : loadouts[i].name, worn());
        return true;
    }

    public boolean rename(int i, String name) {
        if (i < 0 || i >= LOADOUTS || loadouts[i] == null) return false;
        String s = net.minecraft.SharedConstants.filterText(name).strip();
        // not in the middle of a character that is made of two
        if (s.length() > NAME_LENGTH) s = s.substring(0, Character.isHighSurrogate(s.charAt(NAME_LENGTH - 1)) ? NAME_LENGTH - 1 : NAME_LENGTH);
        loadouts[i] = new Loadout(s, loadouts[i].cards);
        return true;
    }

    public boolean forget(int i) {
        if (i < 0 || i >= LOADOUTS || loadouts[i] == null) return false;
        loadouts[i] = null;
        return true;
    }

    /** The cards in use are the ones of this set, in whatever slots. */
    public boolean wears(int i) {
        return i >= 0 && i < LOADOUTS && loadouts[i] != null && new HashSet<>(worn()).equals(new HashSet<>(padded(loadouts[i].cards)));
    }

    private static List<Card> padded(List<Card> cards) {
        List<Card> out = new ArrayList<>(cards);
        while (out.size() < SLOTS) out.add(null);
        return out;
    }

    /** Puts all cards of the set on at once. Returns false if that changes nothing. */
    public boolean wear(int i) {
        if (i < 0 || i >= LOADOUTS || loadouts[i] == null || wears(i)) return false;
        List<Card> cards = padded(loadouts[i].cards);
        for (int s = 0; s < SLOTS; s++) slots[s] = cards.get(s) != null && owns(cards.get(s)) ? cards.get(s) : null;
        return true;
    }

    /** The next kept set after the one in use (or the first one), -1 if there is none to change into. */
    public int nextLoadout() {
        int now = -1;
        for (int i = 0; i < LOADOUTS; i++) if (wears(i)) now = i;
        for (int n = 1; n <= LOADOUTS; n++) {
            int i = (now + n) % LOADOUTS;
            if (loadouts[i] != null && !wears(i)) return i;
        }
        return -1;
    }

    /** How much blood fits in. */
    public int bloodMax() {
        return hasB(Card.MOSQUITO) ? Balance.BLOOD_SHOT * 2 : Balance.BLOOD_SHOT;
    }

    public boolean bloodFull() {
        return has(Card.MOSQUITO) && blood >= bloodMax();
    }

    /** What a card has stored is lost when it is taken off. */
    void unequipped() {
        live.until.clear();
        live.counts.clear();
        live.loaded = 0;
        biteUntil = 0;
        swords = 0;
        live.roundId = live.circledId = -1;
        live.round = 0;
        live.beats = 0;
        live.forgetStored();
        if (!has(Card.CREEPER)) fuse = 0;
        if (!has(Card.MOSQUITO)) blood = 0;
        if (!has(Card.QUEEN)) egg = false;
    }

    // ---- limits

    public int cooldown(String skill, long now) {
        Cooldown c = cooldowns.get(skill);
        return c == null ? 0 : (int) Math.max(0, c.ready - now);
    }

    /** How long the current cooldown is in total. */
    public int cooldownLength(String skill) {
        Cooldown c = cooldowns.get(skill);
        return c == null ? 1 : Math.max(1, c.length);
    }

    public void startCooldown(String skill, long now, int ticks) {
        if (cooldowns.size() > 40) cooldowns.values().removeIf(c -> c.ready < now);
        cooldowns.put(skill, new Cooldown(now + ticks, ticks));
    }

    /** Ready sooner: only this part of the waiting time is left. */
    void hasten(String skill, long now, double part) {
        Cooldown c = cooldowns.get(skill);
        if (c != null && c.ready > now) cooldowns.put(skill, new Cooldown(now + Math.round((c.ready - now) * part), c.length));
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

    // ---- saving

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.put("copies", ints(copies));
        t.put("levels", ints(levels));
        t.put("kills", ints(kills));
        t.put("second", names(second));
        t.put("rainbow", names(rainbow));
        t.put("favourites", names(favourites));
        t.put("unseen", names(unseen));
        CompoundTag gained = new CompoundTag();
        since.forEach((c, at) -> gained.putLong(c.id, at));
        t.put("since", gained);
        t.putInt("shards", shards);
        t.putInt("given", given);
        ListTag reached = new ListTag();
        for (Goal g : goals) reached.add(StringTag.valueOf(g.id));
        t.put("goals", reached);
        if (title != null) t.putString("title", title.id);
        t.putString("cover", cover.name());
        ListTag sets = new ListTag();
        for (int i = 0; i < LOADOUTS; i++) if (loadouts[i] != null) {
            CompoundTag s = new CompoundTag();
            s.putInt("at", i);
            s.putString("name", loadouts[i].name);
            for (int k = 0; k < SLOTS; k++) if (loadouts[i].cards.get(k) != null) s.putString("card" + k, loadouts[i].cards.get(k).id);
            sets.add(s);
        }
        t.put("loadouts", sets);
        cooldowns(t);
        for (int i = 0; i < SLOTS; i++) if (slots[i] != null) t.putString("slot" + i, slots[i].id);
        ListTag found = new ListTag();
        for (Combo c : combos) found.add(StringTag.valueOf(c.id));
        t.put("combos", found);
        t.putBoolean("enemyStarter", enemyStarter);
        t.putBoolean("animalStarter", animalStarter);
        t.putBoolean("fishStarter", fishStarter);
        ListTag swallowed = new ListTag();
        for (ItemStack s : belly) swallowed.add(s.save(new CompoundTag()));
        t.put("belly", swallowed);
        t.putInt("standing", standing);
        saveVanilla(t);
        return t;
    }

    /** Only what changes all the time: waiting times and what is stored. With over 400 cards the rest is too much to send at every hit. */
    public CompoundTag state(long now) {
        CompoundTag t = new CompoundTag();
        cooldowns(t);
        t.putInt("blood", blood);
        t.putBoolean("egg", egg);
        t.putInt("plates", live.plates);
        t.putInt("loaded", live.loaded);
        t.putInt("belly", belly.size());
        t.putInt("swords", swords);
        CompoundTag numbers = new CompoundTag();
        shown.forEach(numbers::putInt);
        t.put("shown", numbers);
        t.putLong("fly", live.until.getOrDefault("fly", 0L));
        t.putLong("bite", biteUntil);
        return t;
    }

    /** Client: how much there is of something the HUD shows. */
    public int plates, loaded, bellySize;
    /** Envioker: swords in the air, waiting. On both sides. */
    public int swords;
    public long flyUntil;
    /** Vampire bat: the second jump works until then. On both sides. */
    public long biteUntil;
    /** Zombie vindicator: ticks it still stands although it should be dead, 0 = not at all. Saved: logging out is no way out. */
    int standing;
    net.minecraft.world.damagesource.DamageSource standingFor;

    public void loadState(CompoundTag t) {
        loadCooldowns(t);
        blood = t.getInt("blood");
        egg = t.getBoolean("egg");
        plates = t.getInt("plates");
        loaded = t.getInt("loaded");
        bellySize = t.getInt("belly");
        swords = t.getInt("swords");
        shown.clear();
        for (String k : t.getCompound("shown").getAllKeys()) shown.put(k, t.getCompound("shown").getInt(k));
        grownTo = shown.getOrDefault("grown", 0);
        flyUntil = t.getLong("fly");
        biteUntil = t.getLong("bite");
    }

    private void cooldowns(CompoundTag t) {
        CompoundTag ready = new CompoundTag(), length = new CompoundTag();
        cooldowns.forEach((k, c) -> {
            ready.putLong(k, c.ready);
            length.putInt(k, c.length);
        });
        t.put("ready", ready);
        t.put("length", length);
    }

    private void loadCooldowns(CompoundTag t) {
        cooldowns.clear();
        CompoundTag ready = t.getCompound("ready"), length = t.getCompound("length");
        for (String k : ready.getAllKeys()) cooldowns.put(k, new Cooldown(ready.getLong(k), length.getInt(k)));
    }

    public void load(CompoundTag t) {
        blood = 0;
        egg = false;
        read(t.getCompound("copies"), copies);
        read(t.getCompound("levels"), levels);
        read(t.getCompound("kills"), kills);
        read(t.getList("second", Tag.TAG_STRING), second);
        read(t.getList("rainbow", Tag.TAG_STRING), rainbow);
        read(t.getList("favourites", Tag.TAG_STRING), favourites);
        read(t.getList("unseen", Tag.TAG_STRING), unseen);
        since.clear();
        CompoundTag gained = t.getCompound("since");
        for (String k : gained.getAllKeys()) if (Card.byId(k) != null) since.put(Card.byId(k), gained.getLong(k));
        revision++;
        shards = t.getInt("shards");
        given = t.getInt("given");
        goals.clear();
        for (Tag g : t.getList("goals", Tag.TAG_STRING)) if (Goal.byId(g.getAsString()) != null) goals.add(Goal.byId(g.getAsString()));
        title = Goal.byId(t.getString("title"));
        cover = Cover.PLAIN;
        for (Cover c : Cover.values()) if (c.name().equals(t.getString("cover"))) cover = c;
        java.util.Arrays.fill(loadouts, null);
        for (Tag s : t.getList("loadouts", Tag.TAG_COMPOUND)) {
            CompoundTag set = (CompoundTag) s;
            List<Card> cards = new ArrayList<>();
            for (int k = 0; k < SLOTS; k++) cards.add(Card.byId(set.getString("card" + k)));
            if (set.getInt("at") >= 0 && set.getInt("at") < LOADOUTS) loadouts[set.getInt("at")] = new Loadout(set.getString("name"), cards);
        }
        loadCooldowns(t);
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
        fishStarter = t.getBoolean("fishStarter");
        standing = t.getInt("standing");
        loadVanilla(t);
        belly.clear();
        for (Tag s : t.getList("belly", Tag.TAG_COMPOUND)) belly.add(ItemStack.of((CompoundTag) s));
    }

    private static CompoundTag ints(Map<Card, Integer> m) {
        CompoundTag t = new CompoundTag();
        m.forEach((c, n) -> t.putInt(c.id, n));
        return t;
    }

    private static ListTag names(Set<Card> s) {
        ListTag t = new ListTag();
        for (Card c : s) t.add(StringTag.valueOf(c.id));
        return t;
    }

    private static void read(CompoundTag t, Map<Card, Integer> m) {
        m.clear();
        for (String k : t.getAllKeys()) {
            Card c = Card.byId(k);
            if (c != null) m.put(c, t.getInt(k));
        }
    }

    private static void read(ListTag t, Set<Card> s) {
        s.clear();
        for (Tag n : t) {
            Card c = Card.byId(n.getAsString());
            if (c != null) s.add(c);
        }
    }
}
