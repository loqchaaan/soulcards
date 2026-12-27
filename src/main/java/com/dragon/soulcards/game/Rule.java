package com.dragon.soulcards.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One line of what a card does, read from data/soulcards/cards.txt (made from tools/rules.txt):
 * <pre>
 * speed:40 ?sand                      always on: +40% speed while on sand
 * hit/3s/25%: poison:4 me.heal:1 ?dark   when a melee hit lands, at most every 3 s, 25% chance
 * hit/x5: ...                         every fifth hit
 * near.6/3s: foes.slow:3              an enemy within 6 blocks
 * </pre>
 * Who gets it: nothing = the enemy, me, foes = enemies around, allies = friends and own pets around, splash = enemies
 * around the enemy. "any" picks one of the things that follow, "cycle" goes through them. A leading ! turns a condition round.
 * "~" instead of "?" is a condition it can do without: then it does half as much (its waiting time and its chance stay as they are).
 * "fade" on the weak side: this weakness is gone at level 3, the others are halved.
 * Conditions: {@link Conds}. Always-on values: {@link Perks}. Things that happen: {@link Acts}.
 */
public record Rule(Card card, int index, boolean weak, String trigger, double arg, int cooldown, double chance, int each,
                   List<Cond> conds, List<Cond> softs, boolean fades, List<Stat> stats, List<Act> acts, Mode mode) {
    public enum Mode { ALL, ANY, CYCLE }

    public record Cond(String name, boolean not) {}
    public record Stat(String name, double value) {}
    public record Act(String scope, String verb, String kind, double num, int count) {}

    private static final Set<String> SCOPES = Set.of("me", "foes", "allies", "splash");

    /** The cooldown everyone sees on the card: the skill key's, or that of a rare big effect. */
    boolean isMain() {
        return trigger.equals("key") || cooldown >= 400 && !card.active();
    }

    /** Name of the cooldown in SoulData. */
    String key() {
        return isMain() ? card.id : card.id + "#" + index;
    }

    static List<Rule> parse(Card card, String text, boolean weak, int first) {
        List<Rule> out = new ArrayList<>();
        for (String part : text.split(";")) {
            if (part.isBlank() || part.trim().equals("-")) continue;
            out.add(one(card, part.trim(), weak, first + out.size()));
        }
        return out;
    }

    private static Rule one(Card card, String text, boolean weak, int index) {
        String trigger = "";
        double arg = 0, chance = 1;
        int cooldown = 0, each = 1;
        Mode mode = Mode.ALL;
        List<Cond> conds = new ArrayList<>(), softs = new ArrayList<>();
        boolean fades = false;
        List<Stat> stats = new ArrayList<>();
        List<Act> acts = new ArrayList<>();
        for (String t : text.split("\\s+")) {
            if (t.endsWith(":")) {
                String[] p = t.substring(0, t.length() - 1).split("/");
                trigger = p[0];
                int dot = trigger.lastIndexOf('.');
                if (dot > 0 && Character.isDigit(trigger.charAt(dot + 1))) {
                    arg = Double.parseDouble(trigger.substring(dot + 1));
                    trigger = trigger.substring(0, dot);
                }
                for (int i = 1; i < p.length; i++) {
                    if (p[i].endsWith("%")) chance = Double.parseDouble(p[i].substring(0, p[i].length() - 1)) / 100;
                    else if (p[i].endsWith("s")) cooldown = (int) Math.round(Double.parseDouble(p[i].substring(0, p[i].length() - 1)) * 20);
                    else if (p[i].startsWith("x")) each = Integer.parseInt(p[i].substring(1));
                    else throw new IllegalArgumentException(card.id + ": " + t);
                }
            } else if (t.startsWith("?")) {
                conds(t, conds);
            } else if (t.startsWith("~")) {
                conds(t, softs);
            } else if (t.equals("fade")) {
                fades = true;
            } else if (t.equals("any")) {
                mode = Mode.ANY;
            } else if (t.equals("cycle")) {
                mode = Mode.CYCLE;
            } else if (trigger.isEmpty()) {
                String[] p = t.split(":");
                stats.add(new Stat(p[0], p.length > 1 ? Double.parseDouble(p[1]) : 1));
            } else {
                acts.add(act(t));
            }
        }
        return new Rule(card, index, weak, trigger, arg, cooldown, chance, each, List.copyOf(conds), List.copyOf(softs), fades, List.copyOf(stats), List.copyOf(acts), mode);
    }

    private static void conds(String t, List<Cond> to) {
        for (String c : t.substring(1).split(",")) to.add(new Cond(c.startsWith("!") ? c.substring(1) : c, c.startsWith("!")));
    }

    private static Act act(String t) {
        String[] p = t.split(":");
        String name = p[0], scope = "", kind = "";
        int dot = name.indexOf('.');
        if (dot > 0 && SCOPES.contains(name.substring(0, dot))) {
            scope = name.substring(0, dot);
            name = name.substring(dot + 1);
        }
        dot = name.indexOf('.');
        if (dot > 0) {
            kind = name.substring(dot + 1);
            name = name.substring(0, dot);
        }
        double num = 1;
        int count = 1;
        if (p.length > 1) {
            String[] n = p[1].split("x");
            num = Double.parseDouble(n[0]);
            if (n.length > 1) count = Integer.parseInt(n[1]);
        }
        return new Act(scope, name, kind, num, count);
    }

    // ---- levels: the good side grows, at level 3 the weakness is halved or gone

    private static final double[] POWER = {1, 1.25, 1.5};

    static double power(int level) {
        return POWER[Math.max(1, Math.min(level, 3)) - 1];
    }

    double scale(int level) {
        return weak ? level < Balance.MAX_LEVEL ? 1 : fades ? 0 : 0.5 : power(level);
    }
}
