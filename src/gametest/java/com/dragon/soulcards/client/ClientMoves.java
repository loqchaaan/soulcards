package com.dragon.soulcards.client;

import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.network.EquipPacket;
import com.dragon.soulcards.network.Net;
import com.dragon.soulcards.network.UseSkillPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/** Dev only, part of ClientSmoke: presses the keys and measures how the player moves, without and with each card. */
final class ClientMoves {
    private record Step(int pause, Runnable what) {}

    private final Minecraft mc = Minecraft.getInstance();
    private final List<Step> steps = new ArrayList<>();
    private final Map<String, Double> measured = new HashMap<>();
    private final List<String> wrong = new ArrayList<>();
    private int at, wait, checks;
    private double top, startX, startY, startZ;
    private Runnable each = () -> {};

    /** Height of the grass of the flat world. */
    private static final int G = -60;

    private LocalPlayer p() {
        return mc.player;
    }

    private void step(int wait, Runnable what) {
        steps.add(new Step(wait, what));
    }

    private void cmd(String s) {
        p().connection.sendCommand(s);
    }

    private void keys(boolean up, boolean sprint, boolean jump, boolean sneak) {
        mc.options.keyUp.setDown(up);
        mc.options.keySprint.setDown(sprint);
        mc.options.keyJump.setDown(jump);
        mc.options.keyShift.setDown(sneak);
    }

    private void yes(boolean ok, String what) {
        checks++;
        if (!ok) wrong.add(what);
    }

    private double round(double d) {
        return Math.round(d * 100) / 100.0;
    }

    /**
     * Once without a card (id "") and once with each of these: go to the start, do it, measure.
     * The check gets the value without a card and the value with it.
     */
    private void compare(String name, Runnable start, int settle, Runnable act, int time, DoubleSupplier value, java.util.function.BiPredicate<Double, Double> good, String... ids) {
        // -Ponly=text runs just the comparisons with this in their name
        if (!name.contains(System.getProperty("soulcards.only", ""))) return;
        List<String> all = new ArrayList<>(List.of(""));
        all.addAll(List.of(ids));
        for (String id : all) {
            step(0, () -> {
                keys(false, false, false, false);
                each = () -> {};
                for (int i = 0; i < 3; i++) Net.CHANNEL.sendToServer(new EquipPacket(i, -1));
                if (!id.isEmpty()) Net.CHANNEL.sendToServer(new EquipPacket(0, Card.byId(id).ordinal()));
                cmd("effect clear @s");
                cmd("effect give @s minecraft:resistance 1000 4 true");
                cmd("effect give @s minecraft:fire_resistance 1000 0 true");
                start.run();
            });
            step(settle, () -> {
                startX = p().getX();
                startY = p().getY();
                startZ = p().getZ();
                top = startY;
                act.run();
            });
            step(time, () -> {
                double v = value.getAsDouble();
                keys(false, false, false, false);
                if (id.isEmpty()) {
                    measured.put(name, v);
                    return;
                }
                double plain = measured.get(name);
                yes(good.test(plain, v), id + " " + name + ": without " + round(plain) + ", with " + round(v));
            });
        }
    }

    private void place(double x, double y, double z, float yaw, float pitch) {
        cmd("tp @s %.2f %.2f %.2f %.1f %.1f".formatted(x, y, z, yaw, pitch));
    }

    private double gone() {
        return Math.hypot(p().getX() - startX, p().getZ() - startZ);
    }

    ClientMoves() {
        step(0, () -> {
            cmd("gamemode survival");
            cmd("gamerule doDaylightCycle false");
            cmd("gamerule doMobSpawning false");
            cmd("time set midnight");
            cmd("kill @e[type=!player]");
            cmd("tp @s 200 -60 200");
        });
        step(60, () -> {
            cmd("fill 190 -60 190 230 -45 210 air");
            // a wall to climb, a pool of water, one of lava, a stream
            cmd("fill 205 -60 196 205 -45 204 stone");
            cmd("fill 190 -64 220 212 -61 236 stone");
            cmd("fill 191 -63 221 211 -61 235 water");
            cmd("fill 190 -64 245 212 -61 261 stone");
            cmd("fill 191 -62 246 211 -61 260 lava");
        });
        step(40, () -> {
            cmd("fill 225 -61 225 245 -58 229 stone");
            cmd("fill 226 -60 226 244 -58 228 air");
            cmd("fill 226 -60 226 226 -60 228 water");
        });

        Runnable field = () -> place(200, G, 200, 90, 0);
        Runnable hop = () -> {
            keys(false, false, true, false);
            each = () -> {
                top = Math.max(top, p().getY());
                if (!p().onGround()) mc.options.keyJump.setDown(false);
            };
        };
        DoubleSupplier height = () -> top - startY;
        compare("jump height", field, 15, hop, 20, height, (a, b) -> b > a * 1.1, "alexsmobs:kangaroo", "goety:slime_servant", "goety:magma_cube_servant");
        // still high enough for one block
        compare("low jump", field, 15, hop, 20, height, (a, b) -> b < a * 0.95 && b > 1.01, "alexsmobs:rain_frog", "kiwi");
        compare("running jump", field, 15, () -> {
            keys(true, true, false, false);
            each = () -> {
                if (gone() > 2) mc.options.keyJump.setDown(p().onGround());
            };
        }, 40, this::gone, (a, b) -> b > a * 1.05, "alexsmobs:jerboa");
        compare("wall", () -> place(203.5, G, 200, -90, 0), 15, () -> keys(true, false, false, false), 60, () -> p().getY() - startY, (a, b) -> a < 1 && b > 4,
                "alexsmobs:centipede_head", "alexsmobs:banana_slug", "goety:brood_mother_servant", "goety:mountaineer_servant", "iceandfire:dread_scuttler", "spider");
        compare("held jump", field, 15, () -> {
            keys(false, false, true, false);
            each = () -> top = Math.max(top, p().getY());
        }, 60, height, (a, b) -> a < 1.5 && b > 3, "alexsmobs:endergrade");
        // jump, let go, jump again at the top
        compare("second jump", field, 15, () -> {
            keys(false, false, true, false);
            int[] t = {0};
            each = () -> {
                t[0]++;
                top = Math.max(top, p().getY());
                mc.options.keyJump.setDown(t[0] < 3 || t[0] > 7 && t[0] < 10);
            };
        }, 30, height, (a, b) -> a < 1.5 && b > 2.8, "iceandfire:hippogryph");
        compare("second jump", field, 15, () -> {
            keys(false, false, true, false);
            int[] t = {0};
            each = () -> {
                t[0]++;
                top = Math.max(top, p().getY());
                mc.options.keyJump.setDown(t[0] < 3 || t[0] > 7 && t[0] < 10);
            };
        }, 30, height, (a, b) -> a < 1.5 && b > 1.8, "chicken");
        compare("second jump after a bite", () -> {
            field.run();
            cmd("kill @e[type=husk]");
            cmd("summon husk 198 -60 200 {NoAI:1b,Silent:1b,Health:20f}");
        }, 15, () -> {
            var e = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p().getBoundingBox().inflate(6), h -> h.isAlive());
            if (!e.isEmpty()) mc.gameMode.attack(p(), e.get(0));
            int[] t = {0};
            each = () -> {
                t[0]++;
                top = Math.max(top, p().getY());
                mc.options.keyJump.setDown(t[0] > 5 && t[0] < 8 || t[0] > 12 && t[0] < 15);
            };
        }, 35, height, (a, b) -> a < 1.5 && b > 1.8, "goety:vampire_bat");
        step(0, () -> cmd("kill @e[type=husk]"));
        compare("flight", field, 15, () -> {
            keys(false, false, true, false);
            Net.CHANNEL.sendToServer(new UseSkillPacket(Card.byId("iceandfire:myrmex_royal").ordinal()));
            each = () -> top = Math.max(top, p().getY());
        }, 70, height, (a, b) -> a < 1.5 && b > 6, "iceandfire:myrmex_royal");
        compare("on water", () -> place(201, -60, 233, 180, 0), 20, () -> keys(true, false, false, false), 40, () -> p().getY() + 60, (a, b) -> a < -0.3 && b > -0.25, "exoticbirds:duck");
        compare("way over water", () -> place(201, -60, 233, 180, 0), 20, () -> keys(true, false, false, false), 40, this::gone, (a, b) -> b > a * 1.3, "exoticbirds:duck");
        compare("on lava", () -> place(201, -60, 258, 180, 0), 20, () -> keys(true, false, false, false), 40, () -> p().getY() + 60, (a, b) -> a < -0.3 && b > -0.25, "alexsmobs:straddler", "goety:magma_cube_servant");
        // off a tower with a run-up, then turning round in the air: how far back?
        compare("turn in the air", () -> place(200, -40, 200, 90, 0), 0, () -> {
            keys(true, false, false, false);
            int[] t = {0};
            each = () -> {
                if (t[0]++ == 12) {
                    p().setYRot(-90);
                    startX = p().getX();
                }
            };
        }, 24, () -> p().getX() - startX, (a, b) -> b > a + 0.4, "goety:bound_wind_caller");
        compare("turn in water", () -> place(201, -62.5, 234, 180, 0), 5, () -> {
            keys(true, true, false, false);
            int[] t = {0};
            each = () -> {
                if (t[0]++ == 25) {
                    p().setYRot(90);
                    startX = p().getX();
                }
            };
        }, 36, () -> startX - p().getX(), (a, b) -> b > a * 1.1, "aquaculture:perch");
        compare("drifting", () -> place(228.5, -60, 227.5, 0, 0), 15, () -> {}, 40, this::gone, (a, b) -> a > 0.5 && b < a * 0.4, "aquaculture:brown_trout");
        compare("boat", () -> {
            cmd("kill @e[type=boat]");
            place(201, -60, 234, 180, 0);
            cmd("summon boat 201 -60.4 234 {Rotation:[180f,0f]}");
        }, 25, () -> {
            cmd("ride @s mount @e[type=boat,limit=1,sort=nearest]");
            int[] t = {0};
            each = () -> {
                if (++t[0] == 8) startZ = p().getZ();
                mc.options.keyUp.setDown(t[0] >= 8);
            };
        }, 40, () -> startZ - p().getZ(), (a, b) -> a > 1 && b > a * 1.08, "aquaculture:capitaine");
        step(5, () -> {
            cmd("ride @s dismount");
            cmd("kill @e[type=boat]");
        });
        compare("through a crowd", () -> {
            cmd("kill @e[type=cow]");
            place(200, G, 200, 90, 0);
            for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) cmd("summon cow " + (197 - i) + " -60 " + (199.4 + k * 0.6) + " {NoAI:1b,Silent:1b}");
        }, 20, () -> keys(true, true, false, false), 30, this::gone, (a, b) -> b > a * 0.98, "iceandfire:ghost"); // mobs don't stop a running player anyway
        step(5, () -> {
            cmd("kill @e[type=cow]");
            cmd("give @s fishing_rod");
        });
        night();
        // someone else's rod (here one of our own, hooked to ourselves) tugs once
        compare("tug of a fishing rod", field, 15, () -> {
            try {
                FishingHook k = new FishingHook(p(), mc.level, 0, 0);
                k.setPos(p().getX() + 3, p().getY() + 1, p().getZ());
                // by its type: outside of the workshop the field has another name
                var f = java.util.Arrays.stream(FishingHook.class.getDeclaredFields()).filter(o -> o.getType() == net.minecraft.world.entity.Entity.class).findFirst().orElseThrow();
                f.setAccessible(true);
                f.set(k, p());
                top = 0;
                // between two ticks, like the message from the server that does it in the game
                mc.tell(() -> {
                    mc.level.putNonPlayerEntity(987654, k);
                    p().setDeltaMovement(p().getDeltaMovement().add(0.6, 0, 0));
                });
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            each = () -> top = Math.max(top, p().getX() - startX);
        }, 12, () -> top, (a, b) -> a > 0.3 && b < a * 0.75, "aquaculture:smallmouth_bass");
    }

    /** A whole night in a real bed, then one that is left early. */
    private void night() {
        if (!"night in bed".contains(System.getProperty("soulcards.only", ""))) return;
        for (boolean stay : new boolean[]{true, false}) {
            step(0, () -> {
                keys(false, false, false, false);
                each = () -> {};
                Net.CHANNEL.sendToServer(new EquipPacket(0, Card.byId("aqupdcaracal:caracal").ordinal()));
                cmd("kill @e[type=item]");
                cmd("clear @s");
                cmd("effect clear @s");
                cmd("gamerule doDaylightCycle true");
                cmd("time set 14000");
                place(200, G, 200, 0, 0);
                cmd("setblock 200 -60 202 red_bed[part=foot,facing=south]");
                cmd("setblock 200 -60 203 red_bed[part=head,facing=south]");
            });
            step(25, () -> {
                var at = new net.minecraft.core.BlockPos(200, -60, 202);
                mc.gameMode.useItemOn(p(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
            });
            step(40, () -> {
                yes(p().isSleeping(), "aqupdcaracal:caracal: can't fall asleep");
                if (!stay) p().connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(p(), net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.STOP_SLEEPING));
            });
            step(110, () -> {
                int n = p().getInventory().items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
                for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p().getBoundingBox().inflate(6))) n += e.getItem().getCount();
                yes(!p().isSleeping() && n == (stay ? 1 : 0), "aqupdcaracal:caracal " + (stay ? "in the morning" : "up again in the night") + ": " + n + " presents, asleep " + p().isSleeping());
                cmd("gamerule doDaylightCycle false");
                cmd("time set midnight");
                cmd("setblock 200 -60 202 air");
                cmd("kill @e[type=item]");
                cmd("give @s fishing_rod");
            });
        }
    }

    /** One client tick. Returns true when finished. */
    boolean tick() {
        if (p() == null) return false;
        mc.setScreen(null);
        each.run();
        while (wait-- <= 0) {
            if (at >= steps.size()) {
                System.out.println("SMOKE moves: " + checks + " checks, " + (wrong.isEmpty() ? "all as in the list" : wrong.size() + " wrong"));
                for (String w : wrong) System.out.println("SMOKE   " + w);
                keys(false, false, false, false);
                return true;
            }
            Step s = steps.get(at++);
            s.what.run();
            wait = at < steps.size() ? steps.get(at).pause : 0;
        }
        return false;
    }
}
