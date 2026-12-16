package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.util.TextureLayer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.createmod.catnip.render.SuperBufferFactory;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createmod.catnip.render.SuperByteBufferCache;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.textures.UnitTextureAtlasSprite;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public final class MineHeadModels {
    private static final ConcurrentHashMap<ModelVariantKey, CompletableFuture<ModelVariant>> MODELS = new ConcurrentHashMap<>();
    private static final SuperByteBufferCache.Compartment<ModelVariant> BUFFERS = new SuperByteBufferCache.Compartment<>();
    private static final AtomicInteger GENERATION = new AtomicInteger();

    static {
        SuperByteBufferCache.getInstance().registerCompartment(BUFFERS);
    }

    public static ModelVariant get(ModelVariantKey key) {
        var future = MODELS.computeIfAbsent(key, requested -> {
            var minecraft = Minecraft.getInstance();
            if (requested.overlays().isEmpty()) {
                return CompletableFuture.completedFuture(new ModelVariant(requested.state(),
                        minecraft.getBlockRenderer().getBlockModel(requested.state()),
                        InventoryMenu.BLOCK_ATLAS, RenderType.solid()));
            }

            // Flywheel can request models on a worker thread. Never wait there for a render-thread upload.
            int requestedGeneration = GENERATION.get();
            var pending = new CompletableFuture<ModelVariant>();
            minecraft.execute(() -> {
                if (requestedGeneration != GENERATION.get()) return;
                try {
                    pending.complete(create(requested));
                } catch (RuntimeException e) {
                    CreateRNS.LOGGER.warn("Cannot composite mine head overlays {}; using the default", requested.overlays(), e);
                    pending.complete(new ModelVariant(requested.state(),
                            minecraft.getBlockRenderer().getBlockModel(requested.state()),
                            InventoryMenu.BLOCK_ATLAS, RenderType.solid()));
                }
            });
            return pending;
        });
        var model = future.getNow(null);
        return model != null ? model : get(new ModelVariantKey(key.state(), List.of()));
    }

    public static SuperByteBuffer getBuffer(ModelVariant variant) {
        return SuperByteBufferCache.getInstance().get(BUFFERS, variant,
                () -> SuperBufferFactory.getInstance().createForBlock(variant.model(), variant.state()));
    }

    public static void clear() {
        GENERATION.incrementAndGet();
        MODELS.clear();
        SuperByteBufferCache.getInstance().invalidate(BUFFERS);
        MineHeadVisual.clearModels();
        MineHeadTextureCache.clear();
    }

    private static ModelVariant create(ModelVariantKey key) {
        var minecraft = Minecraft.getInstance();
        var original = minecraft.getBlockRenderer().getBlockModel(key.state());
        var fallback = new ModelVariant(key.state(), original, InventoryMenu.BLOCK_ATLAS, RenderType.solid());

        var size = key.state().getValue(MineHeadBlock.SIZE);
        var base = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(size.texture);
        if (base.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
            CreateRNS.LOGGER.warn("Base mine head texture {} is missing, using the default model", size.texture);
            return fallback;
        }
        var texture = MineHeadTextureCache.get(base, key.overlays()).orElse(null);
        if (texture == null) return fallback;

        // SuperByteBuffer already applies diffuse lighting; use the same shader as the default model.
        var renderType = RenderType.create("create_rns_mine_head", DefaultVertexFormat.BLOCK,
                VertexFormat.Mode.QUADS, RenderType.SMALL_BUFFER_SIZE, true, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeSolidShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setLightmapState(new RenderStateShard.LightmapStateShard(true))
                        .createCompositeState(false));
        return new ModelVariant(key.state(), new RetexturedModel(original), texture, renderType);
    }

    private MineHeadModels() {
    }

    public record ModelVariantKey(BlockState state, List<TextureLayer> overlays) {
        public ModelVariantKey {
            overlays = List.copyOf(overlays);
        }
    }

    public record ModelVariant(BlockState state, BakedModel model, ResourceLocation texture, RenderType renderType) {}

    private static class RetexturedModel extends BakedModelWrapper<BakedModel> {
        private RetexturedModel(BakedModel original) {
            super(original);
        }

        @Override
        @Deprecated
        public List<BakedQuad> getQuads(
                @Nullable BlockState state, @Nullable Direction side, RandomSource random
        ) {
            return getQuads(state, side, random, ModelData.EMPTY, null);
        }

        @Override
        public List<BakedQuad> getQuads(
                @Nullable BlockState state, @Nullable Direction side, RandomSource random,
                ModelData data, @Nullable RenderType renderType
        ) {
            return retexture(originalModel.getQuads(state, side, random, data, renderType));
        }

        private List<BakedQuad> retexture(List<BakedQuad> quads) {
            return quads.stream().map(quad -> {
                var source = quad.getSprite();
                var vertices = quad.getVertices().clone();
                // The composite is a standalone texture: convert atlas UVs to coordinates in [0, 1].
                for (int vertex = 0; vertex < 4; vertex++) {
                    int uOffset = IQuadTransformer.UV0 + vertex * IQuadTransformer.STRIDE;
                    int vOffset = uOffset + 1;
                    float u = (Float.intBitsToFloat(vertices[uOffset]) - source.getU0()) / (source.getU1() - source.getU0());
                    float v = (Float.intBitsToFloat(vertices[vOffset]) - source.getV0()) / (source.getV1() - source.getV0());
                    vertices[uOffset] = Float.floatToRawIntBits(u);
                    vertices[vOffset] = Float.floatToRawIntBits(v);
                }
                return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), UnitTextureAtlasSprite.INSTANCE,
                        quad.isShade(), quad.hasAmbientOcclusion());
            }).toList();
        }
    }
}
