package com.bmaster.createrns.mixin.jei;

import com.bmaster.createrns.compat.jei.CatalystPreviewSlot;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.common.Internal;
import mezz.jei.library.gui.ingredients.RecipeSlot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SuppressWarnings("NameDoesntMatchTargetClass")
@Mixin(value = RecipeSlot.class, remap = false)
public abstract class RNSJeiRecipeSlotMixin implements CatalystPreviewSlot {
    @Unique
    private @Nullable TooltipComponent create_rns$previewIcons;

    @Override
    public void create_rns$setPreviewIcons(@Nullable TooltipComponent previewIcons) {
        create_rns$previewIcons = previewIcons;
    }

    // JEI 15 builds this row after tooltip callbacks and can omit it for mixed item/fluid outputs.
    @Inject(method = "addIngredientsToTooltip", at = @At("HEAD"), cancellable = true)
    private void create_rns$replacePreviewIcons(
            ITooltipBuilder tooltip, ITypedIngredient<?> displayed, CallbackInfo ci
    ) {
        if (create_rns$previewIcons == null) return;
        if (Internal.getJeiClientConfigs().getClientConfig().isTagContentTooltipEnabled()) {
            tooltip.add(create_rns$previewIcons);
        }
        ci.cancel();
    }
}
