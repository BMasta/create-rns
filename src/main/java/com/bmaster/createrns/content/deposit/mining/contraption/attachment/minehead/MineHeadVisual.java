package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.DynamicVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.ModelUtil;
import dev.engine_room.flywheel.lib.model.baked.BakedModelBuilder;
import dev.engine_room.flywheel.lib.model.baked.SinglePosVirtualBlockGetter;
import dev.engine_room.flywheel.lib.util.RendererReloadCache;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.SimpleDynamicVisual;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.world.inventory.InventoryMenu;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Consumer;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MineHeadVisual extends AbstractBlockEntityVisual<MineHeadBlockEntity> implements SimpleDynamicVisual {
    private static final RendererReloadCache<MineHeadModels.ModelVariant, Model> MODELS =
            new RendererReloadCache<>(MineHeadVisual::createModel);

    public static void clearModels() {
        MODELS.clear();
    }

    private static Model createModel(MineHeadModels.ModelVariant variant) {
        var level = SinglePosVirtualBlockGetter.createFullDark().blockState(variant.state());
        var builder = new BakedModelBuilder(variant.model()).level(level);
        if (!variant.texture().equals(InventoryMenu.BLOCK_ATLAS)) {
            builder.materialFunc((renderType, shaded, ambientOcclusion) -> {
                var material = ModelUtil.getMaterial(renderType, shaded, ambientOcclusion);
                return material == null ? null : SimpleMaterial.builderOf(material)
                        .texture(variant.texture()).mipmap(false).build();
            });
        }
        return builder.build();
    }

    protected final TransformedInstance mineHead;
    private MineHeadModels.ModelVariant model;

    public MineHeadVisual(VisualizationContext ctx, MineHeadBlockEntity blockEntity, float partialTick) {
        super(ctx, blockEntity, partialTick);

        model = MineHeadModels.get(new MineHeadModels.ModelVariantKey(blockState, blockEntity.activeTextures));
        mineHead = instancerProvider()
                .instancer(InstanceTypes.TRANSFORMED, MODELS.get(model))
                .createInstance();

        var transform = mineHead.setIdentityTransform().translate(getVisualPosition());
        MineHeadRenderer.applyLocalTransforms(transform, blockState).setChanged();
    }

    @Override
    public void beginFrame(DynamicVisual.Context context) {
        var variant = MineHeadModels.get(new MineHeadModels.ModelVariantKey(blockState, blockEntity.activeTextures));
        if (variant.equals(model)) return;
        instancerProvider().instancer(InstanceTypes.TRANSFORMED, MODELS.get(variant)).stealInstance(mineHead);
        model = variant;
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(mineHead);
    }

    @Override
    public void updateLight(float partialTick) {
        relight(mineHead);
    }

    @Override
    protected void _delete() {
        mineHead.delete();
    }
}
