package com.bmaster.createrns.util;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.data.DumpSafeOverrides;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.text.DecimalFormat;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class Utils {
    protected static final DecimalFormat df = new DecimalFormat("0.##");
    private static final Supplier<Set<ResourceLocation>> VANILLA_BIOMES = Suppliers.memoize(() ->
            VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElementIds()
                    .map(ResourceKey::location).collect(Collectors.toUnmodifiableSet()));

    public static boolean isPosInChunk(BlockPos pos, ChunkPos chunkPos) {
        return (pos.getX() >> 4) == chunkPos.x && (pos.getZ() >> 4) == chunkPos.z;
    }

    public static float easeInOut(float val, float deg) {
        return (float) ((val < 0.5) ? (Math.pow(2, deg - 1) * Math.pow(val, deg)) : (1 - Math.pow(-2 * val + 2, deg) / 2));
    }

    public static float easeInOutBack(float val) {
        float c1 = 1.70158f;
        float c2 = c1 * 1.525f;

        return val < 0.5
                ? (float) (Math.pow(2 * val, 2) * ((c2 + 1) * 2 * val - c2)) / 2
                : (float) (Math.pow(2 * val - 2, 2) * ((c2 + 1) * (val * 2 - 2) + c2) + 2) / 2;
    }

    public static float easeOut(float val, float deg) {
        return 1 - (float) Math.pow(1 - val, deg);
    }

    public static int colorFromObject(Object object, float saturation, float value) {
        var hash = (int) murmur64(object.hashCode());
        var hue = (float) (Integer.toUnsignedLong(hash) / (double) (1L << Integer.SIZE));
        return Mth.hsvToRgb(hue, saturation, value);
    }

    public static long longClamp(long val, long min, long max) {
        return Math.max(Math.min(val, max), min);
    }

    public static int blendColors(int background, int foreground) {
        return blendColors(background, foreground, BlendMode.NORMAL);
    }

    public static int blendColors(int background, int foreground, BlendMode mode) {
        int alpha = foreground >>> 24;
        if (alpha == 0) return background;
        int backgroundAlpha = background >>> 24;
        if (backgroundAlpha == 0 || (alpha == 255 && mode == BlendMode.NORMAL)) return foreground;

        int retainedAlpha = backgroundAlpha * (255 - alpha);
        int combinedAlpha = alpha * 255 + retainedAlpha;
        int result = ((combinedAlpha + 127) / 255) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            int source = (foreground >>> shift) & 255;
            int target = (background >>> shift) & 255;
            double blended = switch (mode) {
                case NORMAL -> source;
                case OVERLAY -> target < 128
                        ? 2d * target * source / 255
                        : 255 - 2d * (255 - target) * (255 - source) / 255;
            };
            // The blend mode affects only the portion covered by the background.
            double mixedSource = source + (blended - source) * backgroundAlpha / 255;
            int channel = (int) Math.round((mixedSource * alpha * 255 + target * retainedAlpha) / combinedAlpha);
            result |= channel << shift;
        }
        return result;
    }

    public static Codec<Long> longRangeCodec(long minInclusive, long maxInclusive) {
        final Function<Long, DataResult<Long>> checker = value -> {
            if (value.compareTo(minInclusive) >= 0 && value.compareTo(maxInclusive) <= 0) {
                return DataResult.success(value);
            }
            return DataResult.error(() -> "Value " + value + " outside of range [" + minInclusive + ":" + maxInclusive + "]");
        };
        return Codec.LONG.flatXmap(checker, checker);
    }

    /// Flips non-zero vector components to zero, and zero components to either -1 or 1
    public static Vec3i normalVecFlip(Direction dir, boolean positive) {
        var n = dir.getNormal();
        var flipVal = (positive ? 1 : -1);
        Function<Integer, Integer> flip = v -> v == 0 ? flipVal : 0;
        return new Vec3i(flip.apply(n.getX()), flip.apply(n.getY()), flip.apply(n.getZ()));
    }

    public static int dot(Vec3i a, Vec3i b) {
        return a.getX() * b.getX() + a.getY() * b.getY() + a.getZ() * b.getZ();
    }

    public static long murmur64(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return h;
    }

    public static LangBuilder fancyArg(Object arg) {
        return CreateRNS.lang().text("" + arg);
    }

    public static LangBuilder fancyChanceArg(float c) {
        return fancyArg(df.format(Math.min(c * 100, 100)) + "%");
    }

    public static <T> @Nullable T registryEntryFromString(IForgeRegistry<T> registry, String idString) {
        var id = ResourceLocation.tryParse(idString);
        if (id == null) return null;
        return registry.containsKey(id) ? registry.getValue(id) : null;
    }

    public static <T> ResourceLocation resourceFileLocation(ResourceKey<Registry<T>> registry, ResourceLocation resourceId) {
        return resourceFileLocation(registry.location(), resourceId);
    }

    public static ResourceLocation resourceFileLocation(ResourceLocation registryId, ResourceLocation resourceId) {
        var registryPath = registryId.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)
                ? registryId.getPath()
                : registryId.getNamespace() + "/" + registryId.getPath();
        return ResourceLocation.fromNamespaceAndPath(resourceId.getNamespace(), registryPath + "/" + resourceId.getPath());
    }

    public static <T> ResourceLocation tagFileLocation(ResourceKey<Registry<T>> registry, ResourceLocation tagId) {
        return tagFileLocation(registry.location(), tagId);
    }

    public static ResourceLocation tagFileLocation(ResourceLocation registryId, ResourceLocation tagId) {
        var directory = DumpSafeOverrides.TAG_DIRECTORIES.get(registryId);
        if (directory != null) return tagId.withPrefix(directory + "/");
        return resourceFileLocation(registryId, tagId).withPrefix("tags/");
    }

    public static ResourceLocation parseDimension(String id) {
        var location = ResourceLocation.parse(id);
        if (location.getPath().isEmpty()) throw new IllegalArgumentException("Dimension id must have a path");
        return location;
    }

    public static ResourceOrTagLocation parseBiome(String input) {
        if (input.isBlank()) throw new IllegalArgumentException("Biome or biome tag id cannot be blank");
        var selector = ResourceOrTagLocation.tryParse(input);
        if (selector == null || selector.getPath().isEmpty()) {
            throw new IllegalArgumentException("Invalid biome or biome tag id: " + input);
        }
        if (!selector.isTag() && selector.getNamespace().equals("minecraft")
                && !VANILLA_BIOMES.get().contains(selector.id())) {
            throw new IllegalArgumentException("Unknown vanilla biome: " + selector.id());
        }
        return selector;
    }
}
