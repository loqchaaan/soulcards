package com.dragon.soulcards.game;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** For trying things out, operators only: /soulcards give CARD|all, rainbow CARD|all, shards N, reset */
final class SoulCommands {
    private SoulCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("soulcards").requires(s -> s.hasPermission(2))
                .then(cards("give", false))
                .then(cards("rainbow", true))
                .then(Commands.literal("shards").then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000)).executes(SoulCommands::shards)))
                .then(Commands.literal("reset").executes(SoulCommands::reset)));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> cards(String name, boolean rainbow) {
        var out = Commands.literal(name).then(Commands.literal("all").executes(c -> give(c, Card.available(), rainbow)));
        for (Card card : Card.available()) out.then(Commands.literal(card.id).executes(c -> give(c, List.of(card), rainbow)));
        return out;
    }

    private static int give(CommandContext<CommandSourceStack> c, List<Card> cards, boolean rainbow) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        for (Card card : cards) Souls.grant(p, card, rainbow);
        return cards.size();
    }

    private static int shards(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SoulStore.get(p).shards += IntegerArgumentType.getInteger(c, "amount");
        Souls.sync(p);
        return SoulStore.get(p).shards;
    }

    private static int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SoulStore.get(p).load(new SoulData().save());
        p.refreshTabListName();
        Souls.sync(p);
        c.getSource().sendSuccess(() -> Component.translatable("message.soulcards.reset"), false);
        return 1;
    }
}
