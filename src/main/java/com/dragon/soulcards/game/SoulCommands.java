package com.dragon.soulcards.game;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /soulcards give CARD|all, /soulcards reset (operators only, for trying things out) */
final class SoulCommands {
    private SoulCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var give = Commands.literal("give").then(Commands.literal("all").executes(c -> give(c, Card.values())));
        for (Card card : Card.values()) give.then(Commands.literal(card.id).executes(c -> give(c, card)));
        dispatcher.register(Commands.literal("soulcards").requires(s -> s.hasPermission(2))
                .then(give)
                .then(Commands.literal("reset").executes(SoulCommands::reset)));
    }

    private static int give(CommandContext<CommandSourceStack> c, Card... cards) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        for (Card card : cards) Souls.grant(p, card);
        return cards.length;
    }

    private static int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SoulStore.get(p).load(new SoulData().save());
        Souls.sync(p);
        c.getSource().sendSuccess(() -> Component.translatable("message.soulcards.reset"), false);
        return 1;
    }
}
