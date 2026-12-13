package com.bmaster.createrns.compat.jei;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.RNSRecipeTypes;
import com.bmaster.createrns.compat.Mods;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.Yield;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.FlexibleLayoutHelper;
import com.bmaster.createrns.util.ResourceStack;
import com.bmaster.createrns.util.Utils;
import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.systems.RenderSystem;
import com.simibubi.create.compat.jei.EmptyBackground;
import com.simibubi.create.compat.jei.ItemIcon;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotRichTooltipCallback;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MiningRecipeCategory extends CreateRecipeCategory<MiningRecipe> {
    public static final List<Supplier<? extends ItemStack>> CATALYSTS = List.of(
            () -> new ItemStack(RNSBlocks.MINER_BEARING.get()),
            () -> new ItemStack(RNSBlocks.MINE_HEAD.get()),
            () -> new ItemStack(RNSBlocks.RESONATOR.get()),
            () -> new ItemStack(RNSBlocks.SHATTERING_RESONATOR.get()),
            () -> new ItemStack(RNSBlocks.STABILIZING_RESONATOR.get())
    );

    private static final boolean EMI_LOADED = Mods.EMI.isLoaded();

    private static final AnimatedMiner MINER = new AnimatedMiner();

    private static final String SCROLL_GROUP = "miner_yields";
    private static final int YIELD_ROWS = 5;

    private static Info<MiningRecipe> getInfo(RecipeType<RecipeHolder<MiningRecipe>> recipeType) {
        return new Info<>(
                recipeType, CreateRNS.translatable("jei.title." + recipeType.getUid().getPath()),
                EMI_LOADED ? new EmptyBackground(177, 100)
                        : new EmptyBackground(CatalystPreviewWidget.RECIPE_WIDTH, CatalystPreviewWidget.RECIPE_HEIGHT),
                new ItemIcon(() -> new ItemStack(RNSBlocks.MINER_BEARING)),
                (() -> {
                    var level = Minecraft.getInstance().level;
                    if (level == null) return List.of();
                    return level.getRecipeManager().getAllRecipesFor(RNSRecipeTypes.MINING_RECIPE_TYPE.get());
                }),
                CATALYSTS
        );
    }

    protected static IRecipeSlotRichTooltipCallback addStochasticTooltip(MinerOutput output) {
        return (view, tooltip) -> {
            for (var crs : output.crsList) {
                var key = crs.value().optional ? "jei.catalyst.optional" : "jei.catalyst.required";
                tooltip.add(CreateRNS.translatable(key, CatalystRequirementSet.getNameComponent(crs)));
            }
            if (output.chance * output.weightRatio == 1) return;

            tooltip.add(CreateRNS.lang()
                    .translate("jei.chance", Utils.fancyChanceArg(output.chance * output.weightRatio))
                    .style(ChatFormatting.GOLD).component());
        };
    }

    final IDrawable SLOT;

    private final IJeiHelpers helpers;
    // JEI creates the slot builder before the preview widget. Each live widget owns its output callbacks.
    private final Map<IRecipeSlotView, IRecipeSlotRichTooltipCallback> outputTooltips =
            new MapMaker().weakKeys().weakValues().makeMap();

    public MiningRecipeCategory(IJeiHelpers helpers, RecipeType<RecipeHolder<MiningRecipe>> recipeType) {
        super(getInfo(recipeType));
        this.helpers = helpers;
        SLOT = helpers.getGuiHelper().getSlotDrawable();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MiningRecipe recipe, IFocusGroup focuses) {
        var conn = Minecraft.getInstance().getConnection();

        recipe.initialize((conn != null) ? conn.registryAccess() : RegistryAccess.EMPTY);

        // Mined deposit block
        builder.addSlot(RecipeIngredientRole.INPUT, 28, 7) // Y=5 is level with the top of the yield grid
                .setBackground(SLOT, -1, -1)
                .addItemStack(new ItemStack(recipe.getDepositBlock().asItem()));

        if (EMI_LOADED) {
            var slots = recipe.getYields().stream()
                    .flatMap(y -> y.options.stream().map(option -> new MinerOutput(y, option.stack(), option.weight))).toList();
            var slotBGs = new Int2ObjectOpenHashMap<TintedDrawable>();
            var layout = new FlexibleLayoutHelper(
                    slots.size(), YIELD_ROWS, 18, 18, 0,
                    FlexibleLayoutHelper.Anchor.CENTER, FlexibleLayoutHelper.Anchor.START);

            for (var slot : slots) {
                var output = builder.addSlot(RecipeIngredientRole.OUTPUT, 124 + layout.getX(), 6 + layout.getY())
                        .setBackground(slotBGs.computeIfAbsent(slot.bgColor, c -> new TintedDrawable(SLOT, c)), -1, -1)
                        .addRichTooltipCallback(addStochasticTooltip(slot));
                slot.stack.ifItem(output::addItemStack).ifFluid(fluid -> output.addIngredient(NeoForgeTypes.FLUID_STACK, fluid));
                layout.next();
            }
            return;
        }

        for (var yield : recipe.getYields()) {
            var slot = builder.addSlot(RecipeIngredientRole.OUTPUT)
                    .setBackground(SLOT, -1, -1)
                    .setFluidRenderer(1, false, 16, 16) // Full icons with the actual amount in the tooltip.
                    .setSlotName(SCROLL_GROUP)
                    .addRichTooltipCallback((view, tooltip) -> {
                        var callback = outputTooltips.get(view);
                        if (callback != null) callback.onRichTooltip(view, tooltip);
                    });
            for (var outcome : CatalystPreviewWidget.weightsByStack(yield, 1d).keySet()) {
                slot.addTypedIngredient(outcome.typed(helpers.getIngredientManager()));
            }
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<MiningRecipe> recipe, IFocusGroup focuses) {
        if (EMI_LOADED) return;

        List<IRecipeSlotDrawable> scrollSlots = builder.getRecipeSlots().getSlots().stream()
                .filter(s -> s.getSlotName().filter(SCROLL_GROUP::equals).isPresent())
                .toList();
        if (scrollSlots.isEmpty()) return;

        var widget = new CatalystPreviewWidget(recipe.value().getYields(), scrollSlots, focuses, helpers, outputTooltips);
        builder.addSlottedWidget(widget, scrollSlots);
        builder.addInputHandler(widget);
    }

    @Override
    public void draw(MiningRecipe r, IRecipeSlotsView rsv, GuiGraphics gui, double mX, double mY) {
        MINER.draw(gui, 33, 50, r.getDepositBlock(), 13);
    }

    public static class TintedDrawable implements IDrawable {
        protected static final int BASE_COLOR = 0x8B8B8B;

        private final IDrawable delegate;
        private final float r, g, b;

        public TintedDrawable(IDrawable delegate, int targetColor) {
            this.delegate = delegate;

            float br = ((BASE_COLOR >>> 16) & 0xFF) / 255f;
            float bg = ((BASE_COLOR >>> 8) & 0xFF) / 255f;
            float bb = ((BASE_COLOR) & 0xFF) / 255f;

            if (targetColor == 0) {
                r = 1;
                g = 1;
                b = 1;
                return;
            }

            float cr = ((targetColor >>> 16) & 0xFF) / 255f;
            float cg = ((targetColor >>> 8) & 0xFF) / 255f;
            float cb = ((targetColor) & 0xFF) / 255f;

            float eps = 1e-6f;

            float tr = cr / (br > 0 ? br : eps);
            float tg = cg / (bg > 0 ? bg : eps);
            float tb = cb / (bb > 0 ? bb : eps);

            r = tr;
            g = tg;
            b = tb;
        }

        @Override
        public int getWidth() {
            return delegate.getWidth();
        }

        @Override
        public int getHeight() {
            return delegate.getHeight();
        }

        @Override
        public void draw(GuiGraphics gui, int xOffset, int yOffset) {
            RenderSystem.setShaderColor(r, g, b, 1);
            delegate.draw(gui, xOffset, yOffset);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    protected static class MinerOutput {
        public final ResourceStack stack;
        public final float weightRatio;
        public final float chance;
        public final int bgColor;
        public final List<Holder<CatalystRequirementSet>> crsList;

        public MinerOutput(Yield yield, ResourceStack stack, int weight) {
            this.stack = stack;
            this.weightRatio = (float) weight / yield.getTotalWeight();
            this.chance = yield.chance;
            this.bgColor = yield.emiSlotColor;
            this.crsList = yield.getCRSes();
        }
    }
}
