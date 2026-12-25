package com.dragon.soulcards.client;

import com.dragon.soulcards.SoulCards;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.network.EquipPacket;
import com.dragon.soulcards.network.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.util.List;

/** Dev only: gradlew runClient -Pgametest -Psmoke starts the game, goes through all cards on every screen, and quits. Results are in the log. */
@Mod.EventBusSubscriber(modid = SoulCards.MODID, value = Dist.CLIENT)
public final class ClientSmoke {
    private static int step, wait;
    private static boolean started;

    private static void say(String s) {
        System.out.println("SMOKE " + s);
    }

    private static Field field(Class<?> c, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (!Boolean.getBoolean("soulcards.smoke") || e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (!started) {
                if (!(mc.screen instanceof TitleScreen) && !(mc.level == null && mc.screen != null && mc.getOverlay() == null) || mc.getOverlay() != null) return;
                started = true;
                say("title");
                mc.createWorldOpenFlows().createFreshLevel("smoke" + System.currentTimeMillis(), new LevelSettings("smoke", GameType.SURVIVAL, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
                return;
            }
            if (mc.player == null || mc.level == null || wait-- > 0) return;
            run(mc);
        } catch (Throwable t) {
            say("FAILED at step " + step + ": " + t);
            t.printStackTrace(System.out);
            mc.stop();
        }
    }

    private static List<Card> all;
    private static ClientMoves moves;
    private static ClientCodex codex;

    private static void run(Minecraft mc) throws ReflectiveOperationException {
        all = Card.available();
        if (moves != null) {
            if (!moves.tick()) return;
            moves = null;
            if (Boolean.getBoolean("soulcards.movesonly")) {
                say("OK");
                mc.stop();
                return;
            }
        }
        if (codex != null) {
            if (!codex.tick()) return;
            codex = null;
        }
        int s = step++;
        if (s == 0) {
            say("in the world, " + all.size() + " cards");
            mc.setScreen(null);
            wait = 60;
        } else if (s == 1) {
            mc.player.connection.sendCommand("soulcards give all");
            mc.player.connection.sendCommand("soulcards shards 1000");
            wait = 60;
        } else if (s == 2) {
            long owned = all.stream().filter(ClientSoul.DATA::owns).count();
            if (owned != all.size()) throw new IllegalStateException("the client knows of " + owned + " cards");
            ClientSoul.FANFARES.clear();
            codex = new ClientCodex();
        } else if (s == 3) {
            if (!Boolean.getBoolean("soulcards.codexonly")) moves = new ClientMoves();
        } else if (s == 4) {
            mc.setScreen(new SoulScreen(null));
        } else if (s < 5 + all.size()) {
            // the codex: this card on the right, and the page it is on
            if (!(mc.screen instanceof SoulScreen)) throw new IllegalStateException("the codex closed");
            ((SoulScreen) mc.screen).show(all.get(s - 5));
        } else if (s == 5 + all.size()) {
            say("still new after looking at all: " + all.stream().filter(ClientSoul.DATA::isNew).count());
            say("codex done, not drawn: " + field(SoulScreen.class, "BROKEN").get(null));
            mc.setScreen(new InventoryScreen(mc.player));
        } else if (s < 6 + all.size() + 70) {
            field(InventoryCards.class, "open").set(null, s % 3);
            field(InventoryCards.class, "scroll").set(null, s - 6 - all.size());
        } else if (s == 6 + all.size() + 70) {
            say("inventory done");
            mc.setScreen(null);
            if (Boolean.getBoolean("soulcards.codexonly")) {
                say("OK");
                mc.stop();
            }
        } else {
            // every card in use: running, jumping, sneaking, the skill key, a swing
            int n = s - 7 - all.size() - 70, card = n / 6, part = n % 6;
            if (card >= all.size()) {
                say("OK, walked with all cards");
                mc.stop();
                return;
            }
            Card c = all.get(card);
            if (part == 0) {
                Net.CHANNEL.sendToServer(new EquipPacket(card % 3, c.ordinal()));
                if (mc.player.isDeadOrDying()) mc.player.respawn();
                mc.setScreen(null);
            }
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            mc.options.keyJump.setDown(part == 2 || part == 4);
            mc.options.keyShift.setDown(part == 5);
            if (part == 3 && c.active()) Net.CHANNEL.sendToServer(new com.dragon.soulcards.network.UseSkillPacket(c.ordinal()));
            if (part == 4) Net.CHANNEL.sendToServer(new com.dragon.soulcards.network.SwingPacket());
        }
    }
}
