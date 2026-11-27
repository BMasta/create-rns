package com.bmaster.createrns;

import net.createmod.catnip.gui.element.ScreenElement;
import net.createmod.catnip.render.BindableTexture;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public enum RNSTextures implements ScreenElement, BindableTexture {
    DEPOSIT_MAP_TOGGLE_BG("gui/widgets", 0, 0, 14, 14),
    BUTTON_DISABLED("gui/widgets", 0, 16, 18, 18),
    BUTTON_DISABLED_HIGHLIGHT("gui/widgets", 18, 16, 18, 18),
    BUTTON_ENABLED("gui/widgets", 36, 16, 18, 18),
    BUTTON_ENABLED_HIGHLIGHT("gui/widgets", 54, 16, 18, 18),
    SLOT_BUFFED("gui/widgets", 72, 16, 18, 18),
    SLOT_DEBUFFED("gui/widgets", 90, 16, 18, 18),
    SLOT_INFLUENCED("gui/widgets", 108, 16, 18, 18),
    SLIM_SCROLLBAR_MARKER("gui/widgets", 128, 0, 6, 15),
    SLIM_SCROLLBAR_BACKGROUND("gui/widgets", 128, 16, 8, 50),
    BLOCKFACE_TINTED("special/tinted", 0, 0, 16, 16);

    public final ResourceLocation location;
    private final int width;
    private final int height;
    private final int startX;
    private final int startY;

    RNSTextures(String location, int width, int height) {
        this(location, 0, 0, width, height);
    }

    RNSTextures(String location, int startX, int startY, int width, int height) {
        this(CreateRNS.ID, location, startX, startY, width, height);
    }

    RNSTextures(String namespace, String location, int startX, int startY, int width, int height) {
        this.location = ResourceLocation.fromNamespaceAndPath(namespace, "textures/" + location + ".png");
        this.width = width;
        this.height = height;
        this.startX = startX;
        this.startY = startY;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @OnlyIn(Dist.CLIENT)
    public void render(GuiGraphics graphics, int x, int y) {
        graphics.blit(location, x, y, startX, startY, width, height);
    }

    /** Tile the middle upwards from the one-pixel bottom edge, cropping the last tile at the top. */
    @OnlyIn(Dist.CLIENT)
    public void renderWithVerticalCaps(GuiGraphics graphics, int x, int y, int drawHeight, int topCapHeight) {
        if (drawHeight <= 0) return;
        if (topCapHeight < 1 || topCapHeight >= height - 1) {
            throw new IllegalArgumentException("Top cap must leave space for a tile and a bottom edge");
        }
        graphics.blit(location, x, y, startX, startY, width, Math.min(drawHeight, topCapHeight));
        if (drawHeight <= topCapHeight) return;

        int tileHeight = height - topCapHeight - 1;
        for (int bottom = drawHeight - 1; bottom > topCapHeight; bottom -= tileHeight) {
            int rows = Math.min(tileHeight, bottom - topCapHeight);
            graphics.blit(location, x, y + bottom - rows, startX, startY + height - 1 - rows, width, rows);
        }
        graphics.blit(location, x, y + drawHeight - 1, startX, startY + height - 1, width, 1);
    }

    @Override
    public ResourceLocation getLocation() {
        return this.location;
    }
}
