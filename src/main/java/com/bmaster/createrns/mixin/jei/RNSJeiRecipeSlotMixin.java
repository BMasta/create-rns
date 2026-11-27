package com.bmaster.createrns.mixin.jei;

import com.bmaster.createrns.compat.jei.CatalystPreviewSlot;
import mezz.jei.library.gui.ingredients.RecipeSlot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@SuppressWarnings("NameDoesntMatchTargetClass")
@Mixin(value = RecipeSlot.class, remap = false)
public abstract class RNSJeiRecipeSlotMixin implements CatalystPreviewSlot {
    @Unique
    private @Nullable TooltipComponent create_rns$previewIcons;

    @Override
    public void create_rns$setPreviewIcons(@Nullable TooltipComponent previewIcons) {
        create_rns$previewIcons = previewIcons;
    }

    // JEI 15 adds the ingredient row after tooltip callbacks, so replace it when it is added.
    @ModifyArg(method = "addIngredientsToTooltip", at = @At(value = "INVOKE",
            target = "Lmezz/jei/api/gui/builder/ITooltipBuilder;add(Lnet/minecraft/world/inventory/tooltip/TooltipComponent;)V"),
            index = 0)
    private TooltipComponent create_rns$replacePreviewIcons(TooltipComponent original) {
        return create_rns$previewIcons == null ? original : create_rns$previewIcons;
    }
}
