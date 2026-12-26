package com.dragon.soulcards.game;

import net.minecraft.network.chat.Component;

/** How the codex looks: a colour for the page and its frame, and what is drawn on it. Given for goals ({@link Goal}). */
public enum Cover {
    /** The one everybody has. */
    PLAIN(0x161420, 0x4A4460, 0),
    LEATHER(0x24170F, 0x8A5A34, 0xC08A50), OLD_BOOK(0x231F16, 0x8F7F58, 0xD8C48C), GOLD(0x221A08, 0xD0A030, 0xFFD860), FOREST(0x0F1E13, 0x3F7F48, 0x78C070),
    SKY(0x122036, 0x5A9AD8, 0xD8ECFF), SEA(0x0A1C2A, 0x2F7FA0, 0x60C8E0), NIGHT(0x0B0C1C, 0x4A4F90, 0xE8E8FF), END(0x17101F, 0x8A5AB0, 0xE0D8A0),
    HELLFIRE(0x260E0A, 0xB03A1C, 0xFF9040), DRAGON(0x1C0C14, 0x9A2A4A, 0xE06070), RAINBOW(0x18141F, 0xB070D0, 0xFFFFFF);

    /** Page, frame, and the signs on the page (RGB). */
    public final int page, frame, sign;

    Cover(int page, int frame, int sign) {
        this.page = page;
        this.frame = frame;
        this.sign = sign;
    }

    public Component title() {
        return Component.translatable("cover.soulcards." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
