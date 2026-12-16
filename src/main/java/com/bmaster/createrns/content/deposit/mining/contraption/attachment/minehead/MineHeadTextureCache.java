package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.util.TextureLayer;
import com.bmaster.createrns.util.Utils;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// Owns the source images and uploaded composites. Accessed only on the render thread.
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
final class MineHeadTextureCache {
    private static final Map<TextureKey, Optional<ResourceLocation>> COMPOSITES = new HashMap<>();
    private static final Map<OverlayKey, Optional<NativeImage>> OVERLAYS = new HashMap<>();

    public static Optional<ResourceLocation> get(TextureAtlasSprite base, List<TextureLayer> overlays) {
        RenderSystem.assertOnRenderThread();
        var key = new TextureKey(base.contents().name(), List.copyOf(overlays));
        return COMPOSITES.computeIfAbsent(key, unused -> create(base, overlays));
    }

    static void clear() {
        RenderSystem.assertOnRenderThread();
        var manager = Minecraft.getInstance().getTextureManager();
        COMPOSITES.values().forEach(texture -> texture.ifPresent(manager::release));
        COMPOSITES.clear();
        OVERLAYS.values().forEach(image -> image.ifPresent(NativeImage::close));
        OVERLAYS.clear();
    }

    private static Optional<ResourceLocation> create(TextureAtlasSprite base, List<TextureLayer> overlays) {
        var contents = base.contents();
        // SpriteContents does not retain resource metadata in 1.20.1.
        var path = contents.name().withPath(pathString -> "textures/" + pathString + ".png");
        var resource = Minecraft.getInstance().getResourceManager().getResource(path).orElse(null);
        try {
            if (resource != null && resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent()) {
                CreateRNS.LOGGER.warn("Cannot overlay animated mine head base texture {}; using the default", contents.name());
                return Optional.empty();
            }
        } catch (IOException e) {
            CreateRNS.LOGGER.warn("Cannot read mine head base texture metadata {}; using the default", contents.name(), e);
            return Optional.empty();
        }

        NativeImage composite = null;
        try {
            for (var layer : overlays) {
                var key = new OverlayKey(layer.texture(), contents.width(), contents.height());
                var overlay = OVERLAYS.computeIfAbsent(key, MineHeadTextureCache::loadOverlay).orElse(null);
                if (overlay == null) continue;
                if (composite == null) {
                    composite = new NativeImage(contents.width(), contents.height(), false);
                    composite.copyFrom(contents.getOriginalImage());
                }
                for (int y = 0; y < composite.getHeight(); y++) {
                    for (int x = 0; x < composite.getWidth(); x++) {
                        composite.setPixelRGBA(x, y, Utils.blendColors(
                                composite.getPixelRGBA(x, y), overlay.getPixelRGBA(x, y), layer.blendMode()));
                    }
                }
            }
            if (composite == null) return Optional.empty();

            var texture = new DynamicTexture(composite);
            composite = null; // DynamicTexture now owns the image
            try {
                return Optional.of(Minecraft.getInstance().getTextureManager().register("create_rns/mine_head", texture));
            } catch (RuntimeException e) {
                texture.close();
                throw e;
            }
        } finally {
            if (composite != null) composite.close();
        }
    }

    private static Optional<NativeImage> loadOverlay(OverlayKey key) {
        var path = key.id().withPath(pathString -> "textures/" + pathString + ".png");
        var resource = Minecraft.getInstance().getResourceManager().getResource(path).orElse(null);
        if (resource == null) {
            CreateRNS.LOGGER.warn("Mine head overlay {} is missing; skipping it", key.id());
            return Optional.empty();
        }
        try {
            if (resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent()) {
                CreateRNS.LOGGER.warn("Mine head overlay {} has animation metadata; skipping it", key.id());
                return Optional.empty();
            }
            try (var stream = resource.open()) {
                var image = NativeImage.read(NativeImage.Format.RGBA, stream);
                if (image.getWidth() == key.width() && image.getHeight() == key.height()) return Optional.of(image);
                CreateRNS.LOGGER.warn("Mine head overlay {} is {}x{}, but the base texture is {}x{}; skipping it",
                        key.id(), image.getWidth(), image.getHeight(), key.width(), key.height());
                image.close();
            }
        } catch (IOException | RuntimeException e) {
            CreateRNS.LOGGER.warn("Cannot load mine head overlay {}; skipping it", key.id(), e);
        }
        return Optional.empty();
    }

    private MineHeadTextureCache() {
    }

    private record TextureKey(ResourceLocation base, List<TextureLayer> overlays) {}

    private record OverlayKey(ResourceLocation id, int width, int height) {}
}
