package com.dragon.soulcards;

import com.dragon.soulcards.client.Codex;
import com.dragon.soulcards.game.Card;
import com.dragon.soulcards.game.SoulCardItem;
import com.dragon.soulcards.network.Net;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mod(SoulCards.MODID)
public class SoulCards {
    public static final String MODID = "soulcards";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    private static final Map<Card, RegistryObject<Item>> CARD_ITEMS = new HashMap<>();

    /** One item for all listed cards: 386 more items would only fill up other mods' lists. */
    public static final RegistryObject<Item> ANY_CARD = ITEMS.register("card", () -> new SoulCardItem(null));

    static {
        for (Card c : Card.values()) if (c.byHand()) CARD_ITEMS.put(c, ITEMS.register("card_" + c.id, () -> new SoulCardItem(c)));
        TABS.register("cards", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.soulcards"))
                .icon(() -> stack(Card.CREEPER))
                .displayItems((params, out) -> { for (Card c : Card.available()) out.accept(stack(c)); })
                .build());
    }

    /** config/soulcards-common.toml */
    public static final ForgeConfigSpec.BooleanValue ANNOUNCE_COMBO, ANNOUNCE_RAINBOW;
    /** config/soulcards-client.toml */
    public static final ForgeConfigSpec.BooleanValue SHOW_HUD, INVENTORY_CARDS;
    /** How the codex was left. */
    public static final ForgeConfigSpec.EnumValue<Codex.Order> CODEX_ORDER;
    public static final ForgeConfigSpec.BooleanValue CODEX_REVERSE, CODEX_OWNED_FIRST, CODEX_EQUIPPED_FIRST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CODEX_FILTERS, CODEX_FOLDED;
    public static final ForgeConfigSpec COMMON, CLIENT;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ANNOUNCE_COMBO = b.comment("Tell everyone when a player finds a hidden combo (the recipe is never shown)").define("announceCombo", true);
        ANNOUNCE_RAINBOW = b.comment("Tell everyone when a player gets a rainbow card").define("announceRainbow", true);
        COMMON = b.build();
        b = new ForgeConfigSpec.Builder();
        SHOW_HUD = b.comment("Show the three equipped cards in the bottom left corner").define("showHud", true);
        INVENTORY_CARDS = b.comment("Show the card slots next to the inventory").define("inventoryCards", true);
        b.comment("How the codex was left. The game writes this itself.").push("codex");
        CODEX_ORDER = b.defineEnum("order", Codex.Order.MOD);
        CODEX_REVERSE = b.define("reverse", false);
        CODEX_OWNED_FIRST = b.define("ownedFirst", false);
        CODEX_EQUIPPED_FIRST = b.define("equippedFirst", false);
        CODEX_FILTERS = b.defineListAllowEmpty(List.of("filters"), List::of, o -> o instanceof String);
        CODEX_FOLDED = b.defineListAllowEmpty(List.of("folded"), List::of, o -> o instanceof String);
        b.pop();
        CLIENT = b.build();
    }

    public SoulCards() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, COMMON);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT);
        Net.register();
    }

    public static ItemStack stack(Card c) {
        if (c.byHand()) return new ItemStack(CARD_ITEMS.get(c).get());
        ItemStack s = new ItemStack(ANY_CARD.get());
        SoulCardItem.setCard(s, c);
        return s;
    }
}
