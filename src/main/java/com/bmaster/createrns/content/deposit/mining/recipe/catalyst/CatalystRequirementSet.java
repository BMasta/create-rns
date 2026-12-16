package com.bmaster.createrns.content.deposit.mining.recipe.catalyst;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.util.BlendMode;
import com.bmaster.createrns.util.StrictOptionalField;
import com.bmaster.createrns.util.TextureLayer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class CatalystRequirementSet {
    public static final ResourceKey<Registry<CatalystRequirementSet>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(CreateRNS.asResource("catalyst"));

    public static final Codec<CatalystRequirementSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictOptionalField.of("chance_multiplier", Codec.floatRange(0f, Float.MAX_VALUE), 1f)
                    .forGetter(crs -> crs.chanceMult),
            StrictOptionalField.of("count_multiplier", Codec.doubleRange(0, Double.MAX_VALUE), 1d)
                    .forGetter(crs -> crs.countMult),
            StrictOptionalField.of("optional", Codec.BOOL, false)
                    .forGetter(crs -> crs.optional),
            StrictOptionalField.of("display_priority", Codec.INT, Integer.MAX_VALUE)
                    .forGetter(crs -> crs.displayPriority),
            StrictOptionalField.of("representative_items", ForgeRegistries.ITEMS.getCodec().listOf(), List.of())
                    .forGetter(crs -> crs.representativeItems),
            StrictOptionalField.of("hide_if_present", ResourceLocation.CODEC.listOf(), List.of())
                    .forGetter(crs -> crs.hideIfPresent),
            StrictOptionalField.of("play_when_active", SoundEvent.CODEC)
                    .forGetter(c -> c.soundHolder),
            StrictOptionalField.of("mine_head_texture", MineHeadTextures.CODEC)
                    .forGetter(c -> c.mineHeadTexture),
            CatalystRequirement.CODEC.listOf().fieldOf("requirements")
                    .forGetter(crs -> crs.requirements)
    ).apply(i, CatalystRequirementSet::new));
    public static final Codec<CatalystRequirementSet> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictOptionalField.of("chance_multiplier", Codec.FLOAT, 1f)
                    .forGetter(crs -> crs.chanceMult),
            StrictOptionalField.of("count_multiplier", Codec.DOUBLE, 1d)
                    .forGetter(crs -> crs.countMult),
            StrictOptionalField.of("optional", Codec.BOOL, false)
                    .forGetter(crs -> crs.optional),
            StrictOptionalField.of("display_priority", Codec.INT, Integer.MAX_VALUE)
                    .forGetter(crs -> crs.displayPriority),
            StrictOptionalField.of("representative_items", ForgeRegistries.ITEMS.getCodec().listOf(), List.of())
                    .forGetter(crs -> crs.representativeItems),
            StrictOptionalField.of("hide_if_present", ResourceLocation.CODEC.listOf(), List.of())
                    .forGetter(crs -> crs.hideIfPresent),
            StrictOptionalField.of("play_when_active", SoundEvent.CODEC)
                    .forGetter(c -> c.soundHolder),
            StrictOptionalField.of("mine_head_texture", MineHeadTextures.CODEC)
                    .forGetter(c -> c.mineHeadTexture),
            CatalystRequirement.STREAM_CODEC.listOf().fieldOf("requirements")
                    .forGetter(crs -> crs.requirements)
    ).apply(i, CatalystRequirementSet::new));

    public static ResourceLocation id(Holder<CatalystRequirementSet> holder) {
        return holder.unwrapKey()
                .orElseThrow(() -> new IllegalStateException("Unbound catalyst requirement set holder"))
                .location();
    }

    public static Holder<CatalystRequirementSet> get(RegistryAccess access, ResourceLocation id) {
        var registry = access.registryOrThrow(REGISTRY_KEY);
        return registry.getHolder(ResourceKey.create(REGISTRY_KEY, id))
                .orElseThrow(() -> new RuntimeException("Catalyst \"" + id + "\" does not exist"));
    }

    public final float chanceMult;
    public final double countMult;
    public final boolean optional;
    public final int displayPriority;
    public final List<Item> representativeItems;
    public final List<ResourceLocation> hideIfPresent;
    public final @Nullable SoundEvent sound;
    public final Optional<MineHeadTextures> mineHeadTexture;
    public final List<CatalystRequirement> requirements;

    protected final Optional<Holder<SoundEvent>> soundHolder;

    public CatalystRequirementSet(
            float chanceMult, boolean optional, int displayPriority, List<Item> representativeItems,
            List<ResourceLocation> hideIfPresent, Optional<Holder<SoundEvent>> soundHolder,
            List<CatalystRequirement> requirements
    ) {
        this(chanceMult, 1d, optional, displayPriority, representativeItems, hideIfPresent, soundHolder, requirements);
    }

    public CatalystRequirementSet(
            float chanceMult, double countMult, boolean optional, int displayPriority, List<Item> representativeItems,
            List<ResourceLocation> hideIfPresent, Optional<Holder<SoundEvent>> soundHolder,
            List<CatalystRequirement> requirements
    ) {
        this(chanceMult, countMult, optional, displayPriority, representativeItems, hideIfPresent, soundHolder,
                Optional.empty(), requirements);
    }

    public CatalystRequirementSet(
            float chanceMult, double countMult, boolean optional, int displayPriority, List<Item> representativeItems,
            List<ResourceLocation> hideIfPresent, Optional<Holder<SoundEvent>> soundHolder,
            Optional<MineHeadTextures> mineHeadTexture, List<CatalystRequirement> requirements
    ) {
        if (requirements.isEmpty()) throw new IllegalArgumentException("Catalyst must have at least one requirement");
        this.chanceMult = chanceMult;
        this.countMult = countMult;
        this.optional = optional;
        this.displayPriority = displayPriority;
        this.representativeItems = representativeItems;
        this.hideIfPresent = hideIfPresent;
        this.requirements = requirements;
        this.soundHolder = soundHolder;
        this.sound = soundHolder.map(h -> h.isBound() ? h.value() : null).orElse(null);
        this.mineHeadTexture = mineHeadTexture;
    }

    /// Returns a list of catalysts that satisfy any requirement in this set
    public Set<Catalyst> getRelevantCatalysts(Set<Catalyst> catalysts) {
        return catalysts.stream()
                .filter(c -> {
                    for (var cr : requirements) {
                        if (cr.relevantCatalystTypes().contains(c.getClass())) return true;
                    }
                    return false;
                }).collect(Collectors.toCollection(ObjectOpenHashSet::new));
    }

    /// True if it's possible for a yield that has this CRS to succeed (at all).
    /// This is the case if it can be feasibly satisfied with the provided catalysts or is optional.
    public boolean isSatisfiableOrOptional(Set<Catalyst> catalysts) {
        if (optional) return true;
        for (var cr : requirements) {
            if (!cr.isSatisfiedBy(catalysts)) return false;
        }
        return true;
    }

    public boolean reserve(List<Catalyst> catalysts, CatalystReservations reservations) {
        if (catalysts.isEmpty()) return false;
        var updatedRes = reservations.copy();

        boolean allSatisfied = true;
        for (var cr : requirements) {
            boolean satisfied = false;
            if (cr.reserve(catalysts, updatedRes)) {
                for (var ignored : catalysts) {
                    satisfied = true;
                    break;
                }
            }
            if (!satisfied) allSatisfied = false;
        }
        if (allSatisfied) reservations.update(updatedRes);
        return allSatisfied;
    }

    public static MutableComponent getNameComponent(Holder<CatalystRequirementSet> holder) {
        return Component.translatable(langKey(id(holder), "name"));
    }

    /// Returns null if at least one of CRSes configured in hideIfPresent is active
    public static @Nullable MutableComponent getNameComponent(
            Collection<Holder<CatalystRequirementSet>> activeCRSes, Holder<CatalystRequirementSet> self
    ) {
        for (var crs : activeCRSes) {
            if (self.value().hideIfPresent.contains(id(crs))) return null;
        }
        return getNameComponent(self);
    }

    public static MutableComponent getDescriptionComponent(Holder<CatalystRequirementSet> holder) {
        return Component.translatableWithFallback(langKey(id(holder), "description"), "");
    }

    private static String langKey(ResourceLocation id, String suffix) {
        return id.getNamespace() + ".catalyst." + id.getPath().replace('/', '.') + "." + suffix;
    }

    public record MineHeadTextures(
            ResourceLocation small, ResourceLocation large, ResourceLocation huge, BlendMode blendMode
    ) {
        public static final Codec<MineHeadTextures> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("small").forGetter(MineHeadTextures::small),
                ResourceLocation.CODEC.fieldOf("large").forGetter(MineHeadTextures::large),
                ResourceLocation.CODEC.fieldOf("huge").forGetter(MineHeadTextures::huge),
                StrictOptionalField.of("blend_mode", BlendMode.CODEC, BlendMode.NORMAL).forGetter(MineHeadTextures::blendMode)
        ).apply(i, MineHeadTextures::new));

        public TextureLayer forSize(MineHeadSize size) {
            var texture = switch (size) {
                case SMALL -> small;
                case LARGE -> large;
                case HUGE -> huge;
            };
            return new TextureLayer(texture, blendMode);
        }
    }

    public record CatalystEffects(float chanceMult, double countMult) {
        public static final CatalystEffects DISABLE = new CatalystEffects(0, 0);
    }

    public static class PerYieldCatalystEffects {
        private final Int2ObjectOpenHashMap<CatalystEffects> yieldIdxToEffects = new Int2ObjectOpenHashMap<>();

        public void set(int yieldIdx, CatalystEffects effects) {
            yieldIdxToEffects.put(yieldIdx, effects);
        }

        public CatalystEffects get(int yieldIdx) {
            return yieldIdxToEffects.getOrDefault(yieldIdx, CatalystEffects.DISABLE);
        }

        public Int2ObjectMap.FastEntrySet<CatalystEffects> entrySet() {
            return yieldIdxToEffects.int2ObjectEntrySet();
        }

        public void clear() {
            yieldIdxToEffects.clear();
        }
    }
}
