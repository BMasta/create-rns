package com.bmaster.createrns.compat.jei;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSTextures;
import com.bmaster.createrns.content.deposit.mining.recipe.Yield;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.Resource;
import com.bmaster.createrns.util.Utils;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotRichTooltipCallback;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.gui.widgets.ISlottedRecipeWidget;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IIngredientVisibility;
import mezz.jei.common.Internal;
import mezz.jei.library.gui.ingredients.TagContentTooltipComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.ParametersAreNonnullByDefault;

import static com.bmaster.createrns.RNSTextures.*;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
final class CatalystPreviewWidget implements ISlottedRecipeWidget, IJeiInputHandler {
    private static final int SLOT = 18;
    private static final int BUTTON_SIZE = BUTTON_DISABLED.getWidth();
    private static final int ICON_INSET = (BUTTON_SIZE - 16) / 2;
    private static final int ROWS = 5;
    private static final int SCROLLBAR = SLIM_SCROLLBAR_BACKGROUND.getWidth();
    private static final int FRAME_PADDING = 2;
    private static final int OUTPUT_COLUMNS = 4;
    private static final ScreenPosition POSITION = new ScreenPosition(75, 5);
    private static final int HEIGHT = BUTTON_SIZE * ROWS;
    private static final int GRID_LEFT = BUTTON_SIZE + SCROLLBAR + FRAME_PADDING;
    private static final int GRID_RIGHT = GRID_LEFT + OUTPUT_COLUMNS * SLOT;
    private static final int OUTPUT_SCROLL_X = GRID_RIGHT + FRAME_PADDING;
    private static final ScreenRectangle AREA = new ScreenRectangle(POSITION, OUTPUT_SCROLL_X + SCROLLBAR, HEIGHT);
    static final int RECIPE_WIDTH = POSITION.x() + AREA.width() + POSITION.y();
    static final int RECIPE_HEIGHT = HEIGHT + 2 * POSITION.y();
    private static final int FRAME_SHADOW = 0xff373737;
    private static final int FRAME_HIGHLIGHT = 0xffffffff;
    private static final int DESCRIPTION_WIDTH = 200;
    private static final int LEFT_MOUSE = 0;
    private static final int SLOT_OVERLAY_Z = 200; // Same layer as JEI's recipe slot overlay.

    static Map<StackOutcome, Long> weightsByStack(Yield yield, double countMultiplier) {
        var weights = new LinkedHashMap<StackOutcome, Long>();
        for (var entry : yield.options) {
            int quantity = entry.scaledQuantity(countMultiplier);
            if (quantity > 0) weights.merge(new StackOutcome(entry.resource(), quantity), (long) entry.weight, Long::sum);
        }
        return weights;
    }

    private final List<Holder<CatalystRequirementSet>> catalysts;
    private final List<Output> outputs = new ArrayList<>();
    private final List<Output> visible = new ArrayList<>();
    private final Set<ResourceLocation> selected = new HashSet<>();
    private final Set<Item> focusedItems;
    private final Set<Fluid> focusedFluids;
    private final IIngredientManager ingredientManager;
    private final IIngredientRenderer<StackOutcome> outcomeRenderer;
    private final IIngredientVisibility ingredientVisibility;
    private final Scrollbar catalystScroll = new Scrollbar(BUTTON_SIZE);
    private final Scrollbar outputScroll = new Scrollbar(OUTPUT_SCROLL_X);
    private @Nullable Scrollbar dragged;
    private double grabOffset;

    CatalystPreviewWidget(List<Yield> yields, List<IRecipeSlotDrawable> slots, IFocusGroup focuses,
                          IJeiHelpers helpers, Map<IRecipeSlotView, IRecipeSlotRichTooltipCallback> outputTooltips) {
        ingredientManager = helpers.getIngredientManager();
        var itemRenderer = ingredientManager.getIngredientRenderer(VanillaTypes.ITEM_STACK);
        var fluidRenderer = ingredientManager.getIngredientRenderer(NeoForgeTypes.FLUID_STACK);
        outcomeRenderer = new IIngredientRenderer<>() {
            @Override
            public void render(GuiGraphics gui, StackOutcome outcome) {
                outcome.resource.ifItem(item -> itemRenderer.render(gui, new ItemStack(item, outcome.count)))
                        .ifFluid(fluid -> fluidRenderer.render(gui, new FluidStack(fluid, FluidType.BUCKET_VOLUME)));
            }

            @Override
            public List<Component> getTooltip(StackOutcome outcome, TooltipFlag flag) {
                return outcome.resource.map(item -> itemRenderer.getTooltip(new ItemStack(item, outcome.count), flag),
                        fluid -> fluidRenderer.getTooltip(new FluidStack(fluid, outcome.count), flag));
            }
        };
        ingredientVisibility = helpers.getIngredientVisibility();
        catalysts = yields.stream().flatMap(y -> y.getCRSes().stream()).distinct()
                .sorted(Comparator.comparingInt(c -> c.value().displayPriority)).toList();
        catalystScroll.max = Math.max(0, catalysts.size() - ROWS);

        // JEI supplies the output slots in the same order in which setRecipe added them.
        for (int i = 0; i < yields.size(); i++) {
            var output = new Output(yields.get(i), slots.get(i));
            outputs.add(output);
            outputTooltips.put(output.slot, output);
        }
        focusedItems = focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT)
                .map(f -> f.getTypedValue().getIngredient().getItem()).collect(Collectors.toSet());
        focusedFluids = focuses.getFocuses(NeoForgeTypes.FLUID_STACK, RecipeIngredientRole.OUTPUT)
                .map(f -> f.getTypedValue().getIngredient().getFluid()).collect(Collectors.toSet());
        var target = selectFocusedOutput();
        refreshOutputs();
        if (target != null) {
            outputScroll.set(visible.indexOf(target) / OUTPUT_COLUMNS);
            positionOutputs();
            for (int i = 0; i < catalysts.size(); i++) {
                if (selected.contains(CatalystRequirementSet.id(catalysts.get(i)))) {
                    catalystScroll.set(Math.max(0, i - ROWS + 1));
                    break;
                }
            }
        }
    }

    @Override
    public ScreenPosition getPosition() {
        return POSITION;
    }

    @Override
    public ScreenRectangle getArea() {
        return AREA;
    }

    @Override
    public void drawWidget(GuiGraphics gui, double mouseX, double mouseY) {
        int left = (catalysts.isEmpty() ? GRID_LEFT : 0) - FRAME_PADDING - 1;
        int right = (outputScroll.max > 0 ? AREA.width() : GRID_RIGHT) + FRAME_PADDING;
        int top = -FRAME_PADDING - 1;
        int bottom = HEIGHT + FRAME_PADDING;
        gui.hLine(left, right - 1, top, FRAME_SHADOW);
        gui.vLine(left, top, bottom, FRAME_SHADOW);
        gui.hLine(left + 1, right, bottom, FRAME_HIGHLIGHT);
        gui.vLine(right, top, bottom, FRAME_HIGHLIGHT);
        var font = Minecraft.getInstance().font;
        int hovered = buttonAt(mouseX, mouseY);
        for (int i = catalystScroll.row; i < Math.min(catalystScroll.row + ROWS, catalysts.size()); i++) {
            var holder = catalysts.get(i);
            boolean active = selected.contains(CatalystRequirementSet.id(holder));
            int y = (i - catalystScroll.row) * BUTTON_SIZE;
            var texture = active ? (i == hovered ? BUTTON_ENABLED_HIGHLIGHT : BUTTON_ENABLED)
                    : (i == hovered ? BUTTON_DISABLED_HIGHLIGHT : BUTTON_DISABLED);
            texture.render(gui, 0, y);
            var icons = holder.value().representativeItems;
            if (icons.isEmpty()) {
                gui.drawCenteredString(font, "?", BUTTON_SIZE / 2, y + (BUTTON_SIZE - font.lineHeight) / 2, 0xffffff);
            } else {
                gui.renderItem(icons.getFirst().getDefaultInstance(), ICON_INSET, y + ICON_INSET);
            }
        }
        int first = outputScroll.row * OUTPUT_COLUMNS;
        int end = Math.min(visible.size(), first + ROWS * OUTPUT_COLUMNS);
        for (int i = first; i < end; i++) {
            var output = visible.get(i);
            output.slot.draw(gui);
            if (output.overlay != null) {
                RenderSystem.enableBlend();
                gui.pose().pushPose();
                gui.pose().translate(0, 0, SLOT_OVERLAY_Z);
                output.overlay.render(gui, output.slotLeft, output.slotTop);
                gui.pose().popPose();
                RenderSystem.disableBlend();
            }
        }
        if (visible.isEmpty()) {
            gui.drawString(font, CreateRNS.translatable("jei.yields.no_outputs"), GRID_LEFT + 1, 4, 0x545454, false);
        }
        catalystScroll.draw(gui);
        outputScroll.draw(gui);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        int i = buttonAt(mouseX, mouseY);
        if (i < 0) return;
        var holder = catalysts.get(i);
        tooltip.add(CatalystRequirementSet.getNameComponent(holder));
        boolean active = selected.contains(CatalystRequirementSet.id(holder));
        tooltip.add(Component.translatable(active ? "options.on" : "options.off")
                .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        var catalyst = holder.value();
        if (catalyst.chanceMult != 1f) {
            tooltip.add(CreateRNS.translatable("jei.catalyst.chance_multiplier", catalyst.chanceMult)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (catalyst.countMult != 1d) {
            tooltip.add(CreateRNS.translatable("jei.catalyst.count_multiplier", catalyst.countMult)
                    .withStyle(ChatFormatting.GRAY));
        }
        var description = CatalystRequirementSet.getDescriptionComponent(holder).withStyle(ChatFormatting.DARK_GRAY);
        if (!description.getString().isBlank()) {
            var client = Minecraft.getInstance();
            int width = Math.min(DESCRIPTION_WIDTH, client.getWindow().getGuiScaledWidth() / 2);
            tooltip.addAll(client.font.getSplitter().splitLines(description, width, Style.EMPTY));
        }
    }

    @Override
    public Optional<RecipeSlotUnderMouse> getSlotUnderMouse(double mouseX, double mouseY) {
        if (mouseX < GRID_LEFT || mouseX >= GRID_RIGHT || mouseY < 0 || mouseY >= ROWS * SLOT) {
            return Optional.empty();
        }
        int index = (outputScroll.row + (int) mouseY / SLOT) * OUTPUT_COLUMNS + (int) (mouseX - GRID_LEFT) / SLOT;
        if (index >= visible.size()) return Optional.empty();
        var slot = visible.get(index).slot;
        return slot.isMouseOver(mouseX, mouseY) ? Optional.of(new RecipeSlotUnderMouse(slot, getPosition())) : Optional.empty();
    }

    @Override
    public boolean handleInput(double x, double y, IJeiUserInput input) {
        if (!input.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(LEFT_MOUSE))) return false;
        if (input.isSimulate()) {
            dragged = null;
            var bar = x < GRID_LEFT ? catalystScroll : outputScroll;
            if (bar.max > 0 && x >= bar.x && x < bar.x + SCROLLBAR) {
                dragged = bar;
                grabOffset = y - bar.thumbTop();
                if (grabOffset < 0 || grabOffset >= bar.thumbHeight()) {
                    grabOffset = bar.thumbHeight() / 2.0;
                    moveThumb(bar, y);
                }
                return true;
            }
        } else if (dragged != null) {
            dragged = null;
            return true;
        }
        int i = buttonAt(x, y);
        if (i >= 0) {
            if (!input.isSimulate()) {
                var id = CatalystRequirementSet.id(catalysts.get(i));
                if (!selected.remove(id)) selected.add(id);
                refreshOutputs();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean handleMouseDragged(double x, double y, InputConstants.Key key, double dx, double dy) {
        if (dragged == null || !key.equals(InputConstants.Type.MOUSE.getOrCreate(LEFT_MOUSE))) return false;
        moveThumb(dragged, y);
        return true;
    }

    private void moveThumb(Scrollbar bar, double y) {
        bar.set((int) Math.round((y - grabOffset - Scrollbar.INSET) * bar.max / bar.travel()));
        if (bar == outputScroll) positionOutputs();
    }

    @Override
    public boolean handleMouseScrolled(double x, double y, double deltaX, double deltaY) {
        var bar = !catalysts.isEmpty() && x < GRID_LEFT ? catalystScroll : outputScroll;
        if (bar.max == 0 || deltaY == 0) return false;
        bar.set(bar.row - (int) Math.signum(deltaY));
        if (bar == outputScroll) positionOutputs();
        return true;
    }

    private int buttonAt(double x, double y) {
        if (x < 0 || x >= BUTTON_SIZE || y < 0 || y >= HEIGHT) return -1;
        int i = catalystScroll.row + (int) y / BUTTON_SIZE;
        return i < catalysts.size() ? i : -1;
    }

    private @Nullable Output selectFocusedOutput() {
        if (focusedItems.isEmpty() && focusedFluids.isEmpty()) return null;
        for (var output : outputs) {
            var yield = output.yield;
            var required = yield.getCRSes().stream().filter(c -> !c.value().optional)
                    .map(CatalystRequirementSet::id).collect(Collectors.toSet());
            var effects = yield.effectsFrom(required);
            if (yield.chance * effects.chanceMult() <= 0) continue;
            if (weightsByStack(yield, effects.countMult()).keySet().stream()
                    .anyMatch(outcome -> outcome.resource.map(focusedItems::contains, focusedFluids::contains))) {
                selected.addAll(required);
                return output;
            }
        }
        return null;
    }

    private void refreshOutputs() {
        visible.clear();
        for (var output : outputs) {
            var effects = output.yield.effectsFrom(selected);
            output.chance = Math.min(1f, output.yield.chance * effects.chanceMult());
            output.slot.clearDisplayOverrides();
            output.previewIcons = null;
            if (output.chance <= 0) continue;
            output.weights = weightsByStack(output.yield, effects.countMult());
            if (output.weights.isEmpty()) continue;
            var stacks = new ArrayList<>(output.weights.keySet());
            // Match JEI's slot cycle: focus takes priority, and an all-hidden slot still shows its outcomes.
            var displayed = stacks.stream().filter(stack ->
                    stack.resource.map(focusedItems::contains, focusedFluids::contains)).toList();
            if (displayed.isEmpty()) {
                displayed = stacks.stream().filter(stack -> stack.resource.map(
                        item -> ingredientVisibility.isIngredientVisible(VanillaTypes.ITEM_STACK, new ItemStack(item, stack.count)),
                        fluid -> ingredientVisibility.isIngredientVisible(NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, stack.count)))).toList();
                if (displayed.isEmpty()) displayed = stacks;
            }
            if (effects.countMult() != 1d) {
                output.slot.createDisplayOverrides().addTypedIngredients(displayed.stream()
                        .<ITypedIngredient<?>>map(stack -> stack.typed(ingredientManager)).toList());
            }
            if (displayed.size() > 1) {
                output.previewIcons = new TagContentTooltipComponent<>(outcomeRenderer, displayed);
            }
            boolean buffed = effects.chanceMult() > 1 || effects.countMult() > 1;
            boolean debuffed = effects.chanceMult() < 1 || effects.countMult() < 1;
            if (buffed && debuffed) output.overlay = SLOT_INFLUENCED;
            else if (buffed) output.overlay = SLOT_BUFFED;
            else if (debuffed) output.overlay = SLOT_DEBUFFED;
            else output.overlay = null;
            visible.add(output);
        }
        outputScroll.max = Math.max(0, Math.ceilDiv(visible.size(), OUTPUT_COLUMNS) - ROWS);
        outputScroll.set(0);
        positionOutputs();
    }

    private void positionOutputs() {
        int first = outputScroll.row * OUTPUT_COLUMNS;
        int end = Math.min(visible.size(), first + ROWS * OUTPUT_COLUMNS);
        for (int i = first; i < end; i++) {
            var output = visible.get(i);
            output.slotLeft = GRID_LEFT + i % OUTPUT_COLUMNS * SLOT;
            output.slotTop = (i / OUTPUT_COLUMNS - outputScroll.row) * SLOT;
            output.slot.setPosition(output.slotLeft + 1, output.slotTop + 1);
        }
    }

    private static final class Scrollbar {
        private static final int INSET = (SCROLLBAR - SLIM_SCROLLBAR_MARKER.getWidth()) / 2;
        private static final int TRACK_HEIGHT = HEIGHT - 2 * INSET;
        private static final int MIN_MARKER_HEIGHT = 14;
        final int x;
        int row;
        int max;

        Scrollbar(int x) {
            this.x = x;
        }

        void set(int row) {
            this.row = Math.clamp(row, 0, max);
        }

        int thumbHeight() {
            return Math.max(MIN_MARKER_HEIGHT, Math.round(TRACK_HEIGHT * (ROWS / (float) (ROWS + max))));
        }

        int travel() {
            return TRACK_HEIGHT - thumbHeight();
        }

        int thumbTop() {
            return INSET + (int) Math.round((double) row / max * travel());
        }

        void draw(GuiGraphics gui) {
            if (max == 0) return;
            SLIM_SCROLLBAR_BACKGROUND.renderWithVerticalCaps(gui, x, 0, HEIGHT, 1);
            SLIM_SCROLLBAR_MARKER.renderWithVerticalCaps(gui, x + INSET, thumbTop(), thumbHeight(), 2);
        }
    }

    record StackOutcome(Resource resource, int count) {
        ITypedIngredient<?> typed(IIngredientManager manager) {
            return resource.<ITypedIngredient<?>>map(
                    item -> manager.createTypedIngredient(VanillaTypes.ITEM_STACK, new ItemStack(item, count), false).orElseThrow(),
                    fluid -> manager.createTypedIngredient(NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, count), false).orElseThrow());
        }
    }

    private static final class Output implements IRecipeSlotRichTooltipCallback {
        final Yield yield;
        final IRecipeSlotDrawable slot;
        int slotLeft;
        int slotTop;
        float chance;
        @Nullable RNSTextures overlay;
        @Nullable TagContentTooltipComponent<StackOutcome> previewIcons;
        Map<StackOutcome, Long> weights = Map.of();

        Output(Yield yield, IRecipeSlotDrawable slot) {
            this.yield = yield;
            this.slot = slot;
        }

        @Override
        public void onRichTooltip(IRecipeSlotView view, ITooltipBuilder tooltip) {
            // JEI's row only includes the current ingredient type and ignores display overrides.
            // Supply our combined row even when JEI omits it (e.g. one item and one fluid).
            tooltip.getLines().removeIf(line -> line.right().orElse(null) instanceof TagContentTooltipComponent<?>);
            if (previewIcons != null && Internal.getJeiClientConfigs().getClientConfig().isTagContentTooltipEnabled()) {
                tooltip.add(previewIcons);
            }

            // A zero-count outcome still takes its share of the roll, even though JEI cannot display it.
            boolean singleOutcome = weights.size() == 1 && weights.values().iterator().next() == yield.getTotalWeight();
            tooltip.add(CreateRNS.lang().translate(singleOutcome ? "jei.chance" : "jei.yield_chance", Utils.fancyChanceArg(chance))
                    .style(ChatFormatting.GOLD).component());
            if (singleOutcome) return;

            view.getDisplayedIngredient().ifPresent(ingredient -> {
                StackOutcome outcome;
                boolean fluidOutput = false;
                if (ingredient.getIngredient() instanceof ItemStack stack) {
                    outcome = new StackOutcome(Resource.of(stack.getItem()), stack.getCount());
                } else if (ingredient.getIngredient() instanceof FluidStack stack) {
                    outcome = new StackOutcome(Resource.of(stack.getFluid()), stack.getAmount());
                    fluidOutput = true;
                } else return;
                long weight = weights.getOrDefault(outcome, 0L);
                float itemChance = chance * ((float) weight / yield.getTotalWeight());
                tooltip.add(CreateRNS.lang().translate(fluidOutput ? "jei.fluid_chance" : "jei.item_chance", Utils.fancyChanceArg(itemChance))
                        .style(ChatFormatting.GOLD).component());
            });
        }
    }
}
