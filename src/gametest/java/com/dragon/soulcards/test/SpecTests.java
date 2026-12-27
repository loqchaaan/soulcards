package com.dragon.soulcards.test;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Probe;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Card by card: does it do what the list says, and is its weakness there? */
@GameTestHolder(SoulCards.MODID)
@PrefixGameTestTemplate(false)
public class SpecTests {
    @BeforeBatch(batch = "spec")
    public static void before(ServerLevel level) {
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        GameRules g = level.getGameRules();
        g.getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, level.getServer());
        g.getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        g.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
        g.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        g.getRule(GameRules.RULE_DOMOBLOOT).set(true, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(60000, 0, false, false);
        Probe.watch(r -> Spec.DID.add(r.card().id + " " + r.trigger()));
    }

    /** By themselves: they need day and night, and the others go on at the same time. */
    @BeforeBatch(batch = "combos")
    public static void beforeCombos(ServerLevel level) {
        before(level);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "combos")
    public static void afterCombos(ServerLevel level) {
        after(level);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "spec")
    public static void after(ServerLevel level) {
        level.getServer().setDifficulty(Difficulty.EASY, true);
        level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(60000, 0, false, false);
        level.setRainLevel(0);
        level.setThunderLevel(0);
    }

    /** The other tests count on an easy world, whatever the last run has left behind. */
    @BeforeBatch(batch = "defaultBatch")
    public static void beforeOthers(ServerLevel level) {
        after(level);
    }

    static void run(GameTestHelper h, Spec s, int want) {
        int[] rest = {80};
        h.onEachTick(() -> {
            if (rest[0] == -100 || rest[0]-- > 0) return;
            if (rest[0] > -2 || !s.tick()) {
                rest[0] = Math.max(rest[0], -5);
                return;
            }
            rest[0] = -100;
            String r = s.result();
            System.out.println("SPEC " + s.getClass().getSimpleName() + ": " + s.covered.size() + " cards, " + s.checks() + " checks" + (r.isEmpty() ? ", all as in the list" : "\n" + r));
            SoulTests.check(h, new java.util.HashSet<>(s.covered).size() == want, s.covered.size() + " cards instead of " + want);
            SoulTests.check(h, r.isEmpty(), "not as in the list, see SPEC in the log: " + r.split("\n")[0]);
            SoulTests.done(h, s.p);
        });
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 40000)
    public static void alexsMobs(GameTestHelper h) {
        run(h, new SpecAlex(h, SoulTests.player(h), 0), 76);
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 60000)
    public static void daylightRainAndCaves(GameTestHelper h) {
        run(h, new SpecSky(h, SoulTests.player(h), 1), 40);
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 60000)
    public static void goety(GameTestHelper h) {
        run(h, new SpecGoety(h, SoulTests.player(h), 3), 168);
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 40000)
    public static void iceFireAndOthers(GameTestHelper h) {
        run(h, new SpecOthers(h, SoulTests.player(h), 4), 49);
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 60000)
    public static void vanilla(GameTestHelper h) {
        run(h, new SpecVanilla(h, SoulTests.player(h), 5), 65);
    }

    /** By itself: it changes day and night as well. */
    @BeforeBatch(batch = "weak")
    public static void beforeWeak(ServerLevel level) {
        before(level);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "weak")
    public static void afterWeak(ServerLevel level) {
        after(level);
    }

    @GameTest(template = "empty", batch = "weak", timeoutTicks = 40000)
    public static void weaknesses(GameTestHelper h) {
        SpecWeak s = new SpecWeak(h, SoulTests.player(h));
        run(h, s, new java.util.HashSet<>(s.covered).size());
    }

    @GameTest(template = "empty", batch = "combos", timeoutTicks = 40000)
    public static void combosAndResonances(GameTestHelper h) {
        SpecCombos s = new SpecCombos(h, SoulTests.player(h), 6);
        run(h, s, new java.util.HashSet<>(s.covered).size());
    }

    @GameTest(template = "empty", batch = "spec", timeoutTicks = 40000)
    public static void birdsAndFish(GameTestHelper h) {
        run(h, new SpecBirds(h, SoulTests.player(h), 2), 57);
    }
}
