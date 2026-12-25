import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * Makes data/soulcards/cards.txt and the card texts out of tools/rules.txt and the list of mobs (names, personality,
 * skill name, effect and weakness as decided there). Usage: java tools/Cards.java ../mob-traits/mobs.json
 */
public class Cards {
    static final Map<String, String> SOURCE = Map.of("K", "KILL", "W", "WATCH", "F", "FISH", "B", "BOSS", "S", "SERVANT", "T", "TALK");
    static final String[][] FAMILY = {{"獣", "beast", "B98A5A"}, {"鳥", "bird", "E0B45C"}, {"虫", "bug", "9A6BB0"}, {"魚", "fish", "7FB2C8"}, {"水棲", "water", "4A9CC8"},
        {"死霊", "ghost", "7F8FC0"}, {"エンダー", "ender", "A05CD8"}, {"略奪者", "illager", "8A9A9A"}, {"ゾンビ", "zombie", "5E9A6A"}, {"骸骨", "skeleton", "C8C4B4"},
        {"邪教徒", "cultist", "B04A78"}, {"ゴーレム", "golem", "C0705A"}, {"爬虫類", "reptile", "7FA84E"}, {"植物", "plant", "5EB45E"}, {"不死鳥", "phoenix", "F08038"},
        {"ネザー", "nether", "D85A3A"}, {"魔法", "magic", "6E7CE8"}, {"精霊", "spirit", "8ED8D0"}, {"スライム", "slime", "6CC86C"}, {"竜", "dragon", "D0483C"},
        {"魔物", "monster", "8FA06A"}, {"人", "folk", "C89A78"}, {"異形", "weird", "9A5A8A"}, {"幻獣", "myth", "D8C878"}, {"巨人", "giant", "A88868"},
        {"両生類", "frog", "4AA890"}, {"クリーパー", "creeper", "5FBF4A"}};

    static String get(String line, String key) {
        Matcher m = Pattern.compile("\"" + key + "\": \"((?:[^\"\\\\]|\\\\.)*)\"").matcher(line);
        return m.find() ? m.group(1) : "";
    }

    static int shade(String hex, String id) {
        int c = Integer.parseInt(hex, 16);
        float[] h = java.awt.Color.RGBtoHSB(c >> 16, c >> 8 & 255, c & 255, null);
        Random r = new Random(id.hashCode());
        return java.awt.Color.HSBtoRGB(h[0] + (r.nextFloat() - 0.5F) * 0.09F, Math.min(1, Math.max(0, h[1] * (0.75F + r.nextFloat() * 0.5F))), Math.min(1, h[2] * (0.88F + r.nextFloat() * 0.24F))) & 0xFFFFFF;
    }

    public static void main(String[] a) throws Exception {
        Map<String, String> mobs = new HashMap<>();
        Map<String, Integer> names = new HashMap<>();
        for (String l : Files.readAllLines(Path.of(a[0]))) {
            if (!l.contains("\"id\"")) continue;
            mobs.put(get(l, "id"), l);
            if (!get(l, "ability").isEmpty()) names.merge(name(l), 1, Integer::sum);
        }
        StringBuilder cards = new StringBuilder("# Made by tools/Cards.java from tools/rules.txt: don't edit.\n");
        List<String> ja = new ArrayList<>(), en = new ArrayList<>();
        String mod = "";
        int n = 0;
        for (String l : Files.readAllLines(Path.of("tools/rules.txt"))) {
            if (l.startsWith("@")) mod = l.substring(1).trim();
            if (l.isBlank() || l.startsWith("#") || l.startsWith("@")) continue;
            String[] p = l.split("\\s*\\|\\s*");
            String id = mod + ":" + p[0].trim(), mob = mobs.get(id);
            if (mob == null) throw new IllegalStateException("not in the list: " + id);
            String[] family = Arrays.stream(FAMILY).filter(f -> f[0].equals(get(mob, "family"))).findFirst().orElseThrow(() -> new IllegalStateException(id + " " + get(mob, "family")));
            cards.append(String.join(" | ", id, SOURCE.get(p[1]), family[1], "%06X".formatted(shade(family[2], id)), p[2], p[3])).append("\n");
            String key = "card.soulcards." + id.replace(':', '.'), name = name(mob);
            // the same name twice: say which one it is
            if (names.get(name) > 1 && !mod.equals("minecraft")) {
                String full = name;
                String here = mod;
                long same = mobs.values().stream().filter(m -> !get(m, "ability").isEmpty() && name(m).equals(full) && get(m, "id").startsWith(here + ":")).count();
                if (same < 2) name += "（" + get(mob, "mod") + "）";
                else if (name.endsWith("の従者")) name += id.contains("variant") ? "（亜種）" : "";
                else name += p[1].equals("S") ? "（従者）" : "（野生）";
            }
            put(ja, key, name);
            if (name.codePoints().anyMatch(Character::isIdeographic)) put(ja, key + ".yomi", yomi(name));
            put(ja, key + ".skill", get(mob, "ability"));
            put(ja, key + ".personality", get(mob, "personality"));
            put(ja, key + ".ability", get(mob, "effect"));
            put(ja, key + ".weakness", "弱点：" + get(mob, "weakness"));
            put(en, key, get(mob, "en"));
            // the list is Japanese only: better to read that than nothing
            put(en, key + ".skill", get(mob, "ability"));
            put(en, key + ".personality", get(mob, "personality"));
            put(en, key + ".ability", get(mob, "effect"));
            put(en, key + ".weakness", "弱点：" + get(mob, "weakness"));
            n++;
        }
        Files.writeString(Path.of("src/main/resources/data/soulcards/cards.txt"), cards);
        Path data = Path.of(a[0]).resolveSibling("data");
        Files.writeString(Path.of("src/main/resources/data/soulcards/roles.txt"), roles(data.resolve("roles.tsv"), data.resolve("attacks.tsv")));
        lang("ja_jp", ja);
        lang("en_us", en);
        System.out.println(n + " cards");
    }

    static String name(String mob) {
        return get(mob, "ja").replace("（仮）", "").replace("（従者）", "の従者");
    }

    static final Map<String, String> ROLE = Map.of("攻撃", "ATTACK", "守り", "GUARD", "回復", "HEAL", "移動", "MOVE", "足止め", "HOLD", "仲間の強化", "ALLIES", "暮らし", "LIFE"),
        ATTACK = Map.of("殴る", "MELEE", "技の攻撃", "SKILL", "毒・炎", "POISON", "弓・投げ物", "BOW", "反撃", "COUNTER", "影・手下", "MINION");

    /** What each card is for, as decided in the list (mob-traits/役割の振り分け案.md): card | roles | kinds of attack. */
    static String roles(Path roles, Path attacks) throws Exception {
        Map<String, String> kinds = new HashMap<>();
        for (String l : Files.readAllLines(attacks)) kinds.put(l.split("\t")[0], translate(l.split("\t")[1], ATTACK));
        StringBuilder b = new StringBuilder("# Made by tools/Cards.java from the list of mobs: don't edit.\n");
        for (String l : Files.readAllLines(roles)) {
            String[] p = l.split("\t");
            String mine = translate(p[1], ROLE), kind = kinds.remove(p[0]);
            if (Arrays.asList(mine.split(",")).contains("ATTACK") != (kind != null)) throw new IllegalStateException("attack or not: " + p[0]);
            b.append(String.join(" | ", p[0], mine, kind == null ? "-" : kind)).append("\n");
        }
        if (!kinds.isEmpty()) throw new IllegalStateException("no such cards: " + kinds.keySet());
        return b.toString();
    }

    static String translate(String names, Map<String, String> to) {
        List<String> out = new ArrayList<>();
        for (String n : names.split(",")) out.add(Objects.requireNonNull(to.get(n), n));
        return String.join(",", out);
    }

    /** The name without kanji (tools/yomi.txt). */
    static String yomi(String name) throws Exception {
        List<String[]> words = new ArrayList<>();
        for (String l : Files.readAllLines(Path.of("tools/yomi.txt"))) if (l.contains("=")) words.add(l.strip().split("="));
        words.sort(Comparator.comparingInt(w -> -w[0].length()));
        String out = name;
        for (String[] w : words) out = out.replace(w[0], w[1]);
        if (out.codePoints().anyMatch(Character::isIdeographic)) throw new IllegalStateException("tools/yomi.txt doesn't know all of " + name + ": " + out);
        return out;
    }

    static void put(List<String> out, String key, String text) {
        out.add("  \"" + key + "\": \"" + text.replace("%", "%%") + "\"");
    }

    /** Replaces the texts of the listed cards, keeps the hand-written ones (they stand first). */
    static void lang(String file, List<String> lines) throws Exception {
        Path f = Path.of("src/main/resources/assets/soulcards/lang/" + file + ".json");
        List<String> keep = new ArrayList<>();
        for (String l : Files.readString(f).replace("\r\n", "\n").split("\n")) {
            String t = l.strip();
            if (t.equals("{") || t.equals("}") || t.matches("\"card\\.soulcards\\.[a-z]+\\.[a-z_]+(\\.(yomi|skill|personality|ability|weakness))?\".*") && isListed(t)) continue;
            keep.add(l.endsWith(",") ? l.substring(0, l.length() - 1) : l);
        }
        StringBuilder b = new StringBuilder("{\n");
        List<String> all = new ArrayList<>(keep);
        while (!all.isEmpty() && all.get(all.size() - 1).isBlank()) all.remove(all.size() - 1);
        all.addAll(lines);
        for (int i = 0; i < all.size(); i++) b.append(all.get(i)).append(i == all.size() - 1 || all.get(i).isBlank() ? "\n" : ",\n");
        Files.writeString(f, b.append("}\n"));
    }

    static boolean isListed(String line) {
        for (String m : new String[]{"alexsmobs", "goety", "iceandfire", "mutantmonsters", "farlanders", "exoticbirds", "aquaculture", "goblintraders", "aqupdcaracal", "gravestone", "minecraft"})
            if (line.startsWith("\"card.soulcards." + m + ".")) return true;
        return false;
    }
}
