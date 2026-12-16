package com.bmaster.createrns.compat.kubejs.deposit.catalysts;

import com.bmaster.createrns.compat.kubejs.util.JSMethod;
import com.bmaster.createrns.compat.kubejs.util.StartupKubeBuilder;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.MineHeadTextures;
import com.bmaster.createrns.data.deposit.DepositResources;
import com.bmaster.createrns.util.BlendMode;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.function.Predicate;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class CatalystKubeBuilder extends StartupKubeBuilder {
    private static final int DEFAULT_BLOCK_COUNT = 1;

    private final ResourceLocation id;
    private final Predicate<ResourceLocation> isUnknownCatalyst;
    private final LinkedHashSet<ResourceOrTagLocation> attachmentBlocks = new LinkedHashSet<>();
    private final LinkedHashSet<ResourceOrTagLocation> mineHeadMaterialBlocks = new LinkedHashSet<>();
    private final List<ResourceLocation> representativeItems = new ArrayList<>();
    private final List<ResourceLocation> hideIfPresent = new ArrayList<>();
    private final List<DepositResources.CatalystRequirement> requirements = new ArrayList<>();

    private float chanceMultiplier = 1;
    private double countMultiplier = 1;
    private boolean optional;
    private Integer displayPriority;
    private ResourceLocation playWhenActive;
    private @Nullable MineHeadTextures mineHeadTexture;
    private String displayName;
    private String description;

    public CatalystKubeBuilder(ResourceLocation id, Predicate<ResourceLocation> isUnknownCatalyst) {
        super("rnsCatalysts", "create");
        this.id = id;
        this.isUnknownCatalyst = isUnknownCatalyst;
    }

    @Info("""
            Generates the catalyst name lang entry used in JEI/EMI and miner tooltips.
            If omitted, make sure to supply the matching `<namespace>.catalyst.<path>.name` lang entry yourself.
            """)
    @JSMethod
    public CatalystKubeBuilder displayName(String name) {
        displayName = name;
        return this;
    }

    @Info("""
            Generates the lang entry displayed on the catalyst info page.
            If omitted, make sure to supply the matching `<namespace>.catalyst.<path>.description` lang entry yourself.
            """)
    @JSMethod
    public CatalystKubeBuilder description(String text) {
        description = text;
        return this;
    }

    @Info("Sets the chance multiplier applied while this catalyst is active.")
    @JSMethod
    public CatalystKubeBuilder chanceMultiplier(float value) {
        if (value < 0) {
            error("Catalyst chance multiplier must be non-negative", true);
            return this;
        }

        chanceMultiplier = value;
        return this;
    }

    @Info("Multiplies item counts and fluid amounts produced by a successful yield while this catalyst is active.")
    @JSMethod
    public CatalystKubeBuilder countMultiplier(double value) {
        if (!Double.isFinite(value) || value < 0) {
            error("Catalyst count multiplier must be finite and non-negative", true);
            return this;
        }
        countMultiplier = value;
        return this;
    }

    @Info("Allows the yield to roll even when this catalyst is inactive.")
    @JSMethod
    public CatalystKubeBuilder optional() {
        optional = true;
        return this;
    }

    @Info("""
            Defines the order in which the catalysts are shown in the miner bearing tooltip and JEI/EMI.
            Highest priority catalysts are shown at the bottom. The order will not be stable unless each catalyst has a unique priority.
            """)
    @JSMethod
    public CatalystKubeBuilder displayPriority(int value) {
        displayPriority = value;
        return this;
    }

    @Info("""
            Attaches a JEI/EMI info page to the specified item with the catalyst description.
            Call multiple times to attach the same description to more than one item.
            """)
    @JSMethod
    public CatalystKubeBuilder representativeItem(String itemId) {
        var parsed = registeredId(itemId, ForgeRegistries.ITEMS, "item");
        if (parsed == null) return this;
        representativeItems.add(parsed);
        return this;
    }

    @Info("""
            Hides this catalyst from the miner bearing tooltip while the specified catalyst is active.
            Useful when you have multiple tiers of catalysts. Can be called multiple times to add more catalysts.
            """)
    @JSMethod
    public CatalystKubeBuilder hideIfPresent(String catalystId) {
        if (catalystId.isBlank()) {
            error("Catalyst id cannot be blank", true);
            return this;
        }

        var parsedId = ResourceLocation.tryParse(catalystId);
        if (parsedId == null) {
            error("Invalid catalyst id: " + catalystId, true);
            return this;
        }

        hideIfPresent.add(parsedId);
        return this;
    }

    @Info("""
            Adds an overlay to the mine head texture while this catalyst is active.
            All three textures are required.
            Overlays from all active catalysts are blended onto the base texture.
            Catalysts with the lowest `display_priority` are blended last, overriding previous layers.
            Textures must be static PNGs in a client resource pack under `assets/<namespace>/textures/block`.
            They must match the dimensions of the base textures.
            """)
    @JSMethod
    public CatalystKubeBuilder mineHeadTexture(String small, String large, String huge) {
        return mineHeadTexture(small, large, huge, BlendMode.NORMAL.getSerializedName());
    }

    @Info("""
            Adds an overlay to the mine head texture while this catalyst is active.
            All three textures are required.
            Overlays from all active catalysts are blended onto the base texture.
            Catalysts with the lowest `display_priority` are blended last, overriding previous layers.
            Textures must be static PNGs in a client resource pack under `assets/<namespace>/textures/block`.
            They must match the dimensions of the base textures.
            """)
    @JSMethod
    public CatalystKubeBuilder mineHeadTexture(String small, String large, String huge, @Nullable String blendMode) {
        for (var mode : BlendMode.values()) {
            if (!mode.getSerializedName().equals(blendMode)) continue;
            mineHeadTexture = new MineHeadTextures(ResourceLocation.parse(small), ResourceLocation.parse(large),
                    ResourceLocation.parse(huge), mode);
            return this;
        }
        error("Unknown mine head texture blend mode: \"" + blendMode + "\". Expected \"normal\" or \"overlay\"", true);
        return this;
    }

    @Info("The specified sound event will be continuously played while the catalyst is active.")
    @JSMethod
    public CatalystKubeBuilder playWhenActive(String soundId) {
        var parsed = registeredId(soundId, ForgeRegistries.SOUND_EVENTS, "sound event");
        if (parsed == null) return this;
        playWhenActive = parsed;
        return this;
    }

    @Info("""
            Adds a requirement for a block to be attached to a miner contraption.
            Accepts a block id, a list of block ids, or a block tag.
            Referenced blocks and tags are automatically added to #create_rns:miner_attachments.
            Can be called multiple times to add more independent requirements.
            """)
    @JSMethod
    public CatalystKubeBuilder attachment(Object blockOrTagIdOrBlockIds) {
        return attachment(blockOrTagIdOrBlockIds, DEFAULT_BLOCK_COUNT);
    }

    @Info("""
            Adds a requirement for a number of blocks to be attached to a miner contraption.
            Accepts a block id, a list of block ids, or a block tag.
            All matching attachment blocks can contribute towards the required count.
            Referenced blocks and tags are automatically added to #create_rns:miner_attachments.
            Can be called multiple times to add more independent requirements.
            """)
    @JSMethod
    public CatalystKubeBuilder attachment(Object blockOrTagIdOrBlockIds, int count) {
        if (count <= 0) {
            error("Catalyst attachment count must be positive", true);
            return this;
        }
        var attachment = resourceSelector(blockOrTagIdOrBlockIds, ForgeRegistries.BLOCKS, "Attachment", "block");
        if (attachment == null) return this;
        requirements.add(new DepositResources.AttachmentRequirement(attachment, count));
        attachmentBlocks.addAll(attachment);
        return this;
    }

    @Info("""
            Adds a requirement for a block to be used as material for the mine head.
            Accepts a block id, a list of block ids, or a block tag.
            Referenced blocks and tags are automatically added to #create_rns:mine_head_materials.
            Can be called multiple times to add independent requirements.
            """)
    @JSMethod
    public CatalystKubeBuilder mineHeadMaterial(Object blockIdOrBlockIds) {
        return mineHeadMaterial(blockIdOrBlockIds, DEFAULT_BLOCK_COUNT);
    }

    @Info("""
            Adds a requirement for a number of blocks to be used as materials for the mine head.
            Accepts a block id, a list of block ids, or a block tag.
            All matching material blocks can contribute towards the required count.
            Referenced blocks and tags are automatically added to #create_rns:mine_head_materials.
            Can be called multiple times to add independent requirements.
            """)
    @JSMethod
    public CatalystKubeBuilder mineHeadMaterial(Object blockIdOrBlockIds, int count) {
        if (count <= 0) {
            error("Catalyst mine head material count must be positive", true);
            return this;
        }
        var material = resourceSelector(blockIdOrBlockIds, ForgeRegistries.BLOCKS, "Mine head material", "block");
        if (material == null) return this;
        for (var blockId : material) {
            if (blockId.isTag()) continue;
            var block = Objects.requireNonNull(ForgeRegistries.BLOCKS.getValue(blockId.id()));
            if (block.defaultBlockState().hasBlockEntity()) {
                error("Mine head materials cannot have block entities: " + blockId, true);
                return this;
            }
        }
        requirements.add(new DepositResources.MineHeadMaterialRequirement(material, count));
        mineHeadMaterialBlocks.addAll(material);
        return this;
    }

    @Info("""
            Adds a fluid consumption requirement.
            Accepts a fluid id, a list of fluid ids, or a fluid tag.
            All matching fluids can contribute towards the required amount regardless of components.
            Fluids are consumed in the order they are specified.
            Can be called multiple times to add more independent requirements.
            """)
    @JSMethod
    public CatalystKubeBuilder fluid(Object fluidIdOrTagOrList, int amount) {
        if (amount <= 0) {
            error("Catalyst fluid amount must be positive", true);
            return this;
        }
        var fluids = resourceSelector(fluidIdOrTagOrList, ForgeRegistries.FLUIDS, "Fluid", "fluid");
        if (fluids == null) return this;
        for (var fluid : fluids) {
            if (!fluid.isTag() && ForgeRegistries.FLUIDS.getValue(fluid.id()) == Fluids.EMPTY) {
                error("Fluid must not be minecraft:empty", true);
                return this;
            }
        }
        requirements.add(new DepositResources.FluidRequirement(fluids, amount));
        return this;
    }

    @Info("Adds a minimum mine head size requirement. Supported sizes: \"small\", \"large\", \"huge\".")
    @JSMethod
    public CatalystKubeBuilder mineHeadSize(@Nullable String sizeName) {
        for (var size : MineHeadSize.values()) {
            if (!size.getSerializedName().equals(sizeName)) continue;
            requirements.add(new DepositResources.MineHeadSizeRequirement(size));
            return this;
        }
        error("Unknown mine head size: \"" + sizeName + "\". Expected \"small\", \"large\", or \"huge\"", true);
        return this;
    }

    public void gatherResources(DepositResources resources) {
        if (!isValid()) return;
        resources.catalysts.add(new DepositResources.Catalyst(id, chanceMultiplier, countMultiplier, optional, displayPriority,
                representativeItems, hideIfPresent, playWhenActive, mineHeadTexture, requirements));
        if (displayName != null) {
            resources.langEntries.add(new DepositResources.LangEntry(
                    id.getNamespace(), DepositResources.catalystLangKey(id, "name"), displayName));
        }
        if (description != null) {
            resources.langEntries.add(new DepositResources.LangEntry(
                    id.getNamespace(), DepositResources.catalystLangKey(id, "description"), description));
        }
    }

    public List<ResourceOrTagLocation> attachmentBlocks() {
        return List.copyOf(attachmentBlocks);
    }

    public List<ResourceOrTagLocation> mineHeadMaterialBlocks() {
        return List.copyOf(mineHeadMaterialBlocks);
    }

    public ResourceLocation id() {
        return id;
    }

    @Override
    protected void assertValid() {
        for (var reference : hideIfPresent) {
            if (isUnknownCatalyst.test(reference)) {
                error("Unknown catalyst in hideIfPresent: " + reference, true);
            }
        }
        if (requirements.isEmpty()) {
            error("Catalyst " + id + " must define at least one requirement", true);
        }
    }

    @Nullable
    private List<ResourceOrTagLocation> resourceSelector(Object value, IForgeRegistry<?> registry,
                                                        String requirementName, String resourceType) {
        if (value instanceof String selector) {
            if (selector.startsWith("#")) {
                var tag = ResourceOrTagLocation.tryParse(selector);
                if (tag == null || tag.getPath().isEmpty()) {
                    error("Invalid " + resourceType + " tag: " + selector, true);
                    return null;
                }
                return List.of(tag);
            }
            var id = registeredId(selector, registry, resourceType);
            return id == null ? null : List.of(ResourceOrTagLocation.ofResource(id));
        }
        Collection<?> inputs;
        if (value instanceof Collection<?> ids) {
            inputs = ids;
        } else if (value instanceof Object[] ids) {
            inputs = Arrays.asList(ids);
        } else {
            inputs = null;
        }
        if (inputs == null) {
            error(requirementName + " must be a " + resourceType + " id or list of " + resourceType +
                    " ids, or a single " + resourceType + " tag", true);
            return null;
        }
        if (inputs.isEmpty()) {
            error(requirementName + " " + resourceType + " id list cannot be empty", true);
            return null;
        }
        var resources = new ArrayList<ResourceOrTagLocation>(inputs.size());
        for (var input : inputs) {
            if (!(input instanceof String resourceId)) {
                error(requirementName + " " + resourceType + " id lists must contain only strings", true);
                return null;
            }
            if (resourceId.isBlank()) {
                error(requirementName + " " + resourceType + " id cannot be blank", true);
                return null;
            }
            if (resourceId.startsWith("#")) {
                error("Tags must be supplied as a single string, not inside a " + resourceType + " id list: " + resourceId, true);
                return null;
            }
            var parsed = registeredId(resourceId, registry, resourceType);
            if (parsed == null) return null;
            resources.add(ResourceOrTagLocation.ofResource(parsed));
        }
        return resources;
    }

    @Nullable
    private ResourceLocation registeredId(String id, IForgeRegistry<?> registry, String type) {
        if (id.isBlank()) {
            error("Id cannot be blank", true);
            return null;
        }
        var resourceId = ResourceLocation.tryParse(id);
        if (resourceId == null) {
            error("Invalid id: " + id, true);
            return null;
        }
        if (!registry.containsKey(resourceId)) {
            error("Unknown " + type + ": " + resourceId, true);
            return null;
        }
        return resourceId;
    }
}
