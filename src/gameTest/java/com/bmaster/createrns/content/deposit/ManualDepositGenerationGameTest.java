package com.bmaster.createrns.content.deposit;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.mixin.ChunkMapAccessor;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.content.deposit.info.ServerDepositLocation;
import com.bmaster.createrns.content.deposit.info.StructureServerDepositLocation;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class ManualDepositGenerationGameTest {
    private static final ResourceKey<Structure> DEPOSIT = ResourceKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath("create_rns_test", "manual_deposit"));
    private static final TagKey<Structure> TAG = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath("create_rns_test", "manual_deposits"));
    private static final BlockPos SEARCH_POSITION = new BlockPos(0, 64, 0);
    private static final ChunkPos UNLOADED_MANUAL_ORIGIN = new ChunkPos(10_000, 10_000);
    private static final ChunkPos EMPTY_ORIGIN = new ChunkPos(20_000, -20_000);
    private static final int SEARCH_RADIUS = 4;

    private static ChunkAccess prepareStructureStarts(ServerLevel level, ChunkPos origin) {
        // GameTestServer disables automatic structure generation. Prepare fixtures through the native generator.
        var chunk = level.getChunk(origin.x, origin.z, ChunkStatus.STRUCTURE_STARTS);
        if (chunk instanceof ImposterProtoChunk imposter) chunk = imposter.getWrapped();
        var source = level.getChunkSource();
        source.getGenerator().createStructures(level.registryAccess(), source.getGeneratorState(),
                level.structureManager(), chunk, level.getStructureManager());
        level.onStructureStartsAvailable(chunk);
        return chunk;
    }

    @GameTest(template = "empty16x16")
    public void nativeManualStartsAreFoundByScannerAndCommand(GameTestHelper helper) throws CommandSyntaxException {
        var level = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(level != null, "Expected the End dimension");
        var first = new StructureServerDepositLocation(level, DEPOSIT, new ChunkPos(0, 0));
        var second = new StructureServerDepositLocation(level, DEPOSIT, new ChunkPos(2, 0));
        boolean firstWasFound = first.isFound(level);
        boolean secondWasFound = second.isFound(level);
        try {
            first.setFound(level, false);
            second.setFound(level, false);
            prepareStructureStarts(level, first.getOrigin());
            prepareStructureStarts(level, second.getOrigin());
            var nearest = ServerDepositLocation.getNearest(level, DEPOSIT, SEARCH_POSITION, true, SEARCH_RADIUS);
            helper.assertTrue(nearest != null, "Scanner locates a native start without random generation");
            CodecHelper.assertValueEqual(helper, nearest.getOrigin(), first.getOrigin(), "Nearest start by structure ID");
            CodecHelper.assertValueEqual(helper, nearest.getLocation().getX(), 0, "Exact manual X center");
            CodecHelper.assertValueEqual(helper, nearest.getLocation().getZ(), 0, "Exact manual Z center");
            var tagged = ServerDepositLocation.getNearest(level, TAG, SEARCH_POSITION, true, SEARCH_RADIUS);
            helper.assertTrue(tagged != null, "Scanner also locates manual starts by tag");
            CodecHelper.assertValueEqual(helper, tagged.getOrigin(), first.getOrigin(), "Nearest tagged start");

            first.setFound(level, true);
            var undiscovered = ServerDepositLocation.getNearest(level, TAG, SEARCH_POSITION, false, SEARCH_RADIUS);
            helper.assertTrue(undiscovered != null, "An undiscovered manual start remains");
            CodecHelper.assertValueEqual(helper, undiscovered.getOrigin(), second.getOrigin(), "Found starts are skipped");
            helper.assertTrue(ServerDepositLocation.getNearest(level, DEPOSIT, SEARCH_POSITION, false, 0) == null,
                    "Manual candidates respect the search radius");

            var messages = new ArrayList<Component>();
            var receiver = new CommandSource() {
                @Override public void sendSystemMessage(Component message) { messages.add(message); }
                @Override public boolean acceptsSuccess() { return true; }
                @Override public boolean acceptsFailure() { return true; }
                @Override public boolean shouldInformAdmins() { return false; }
            };
            // The command requires an entity caller, but this stand need not be spawned into the world.
            var caller = new ArmorStand(level, SEARCH_POSITION.getX(), SEARCH_POSITION.getY(), SEARCH_POSITION.getZ());
            var source = caller.createCommandSourceStack().withSource(receiver).withPermission(2);
            var dispatcher = level.getServer().getCommands().getDispatcher();
            for (var command : new String[]{
                    "rns scanner locate any create_rns_test:manual_deposit",
                    "rns scanner locate undiscovered #create_rns_test:manual_deposits"
            }) {
                messages.clear();
                dispatcher.execute(command, source);
                helper.assertTrue(messages.stream().anyMatch(message ->
                                message.getContents() instanceof TranslatableContents contents
                                        && contents.getKey().endsWith(".found_at")),
                        "Locate command reports a result: " + command);
            }

            helper.assertTrue(ServerDepositLocation.getNearest(helper.getLevel(), DEPOSIT, SEARCH_POSITION,
                    true, SEARCH_RADIUS) == null, "Incompatible biome source does not generate manual starts");
        } finally {
            first.setFound(level, firstWasFound);
            second.setFound(level, secondWasFound);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unresolvedManualSearchDoesNotLoadChunks(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(level != null, "Expected the End dimension");
        var chunkMap = (ChunkMapAccessor) level.getChunkSource().chunkMap;
        helper.assertTrue(chunkMap.create_rns$getVisibleChunkIfPresent(UNLOADED_MANUAL_ORIGIN.toLong()) == null,
                "Remote manual origin must start unloaded");
        var location = new StructureServerDepositLocation(level, DEPOSIT, UNLOADED_MANUAL_ORIGIN);
        boolean generationEnabled = level.getServer().getWorldData().worldGenOptions().generateStructures();
        helper.assertTrue(!location.computePreciseLocation(), "An unloaded start has no precise center");
        CodecHelper.assertValueEqual(helper, location.isValid(), generationEnabled,
                "Unresolved starts are candidates only when structure generation is enabled");
        helper.assertTrue(!location.serialize().contains("center"), "Unresolved centers are not serialized");

        var pos = UNLOADED_MANUAL_ORIGIN.getMiddleBlockPosition(SEARCH_POSITION.getY());
        var nearest = ServerDepositLocation.getNearest(level, DEPOSIT, pos, true, 0);
        var tagged = ServerDepositLocation.getNearest(level, TAG, pos, true, 0);
        if (generationEnabled) {
            helper.assertTrue(nearest != null, "Scanner finds an unloaded manual origin by ID");
            CodecHelper.assertValueEqual(helper, nearest.getOrigin(), UNLOADED_MANUAL_ORIGIN, "Unloaded manual origin");
            helper.assertTrue(tagged != null, "Scanner finds an unloaded manual origin by tag");
            CodecHelper.assertValueEqual(helper, tagged.getOrigin(), UNLOADED_MANUAL_ORIGIN, "Unloaded tagged origin");
        } else {
            helper.assertTrue(nearest == null, "ID search rejects unresolved starts when generation is disabled");
            helper.assertTrue(tagged == null, "Tag search rejects unresolved starts when generation is disabled");
        }
        helper.assertTrue(chunkMap.create_rns$getVisibleChunkIfPresent(UNLOADED_MANUAL_ORIGIN.toLong()) == null,
                "Precision, validity and manual searches must not load the origin chunk");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void availableStartsResolvePrecisionAndValidity(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(level != null, "Expected the End dimension");
        var location = new StructureServerDepositLocation(level, DEPOSIT, new ChunkPos(0, 0));
        var chunk = prepareStructureStarts(level, location.getOrigin());
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(DEPOSIT);
        var start = chunk.getStartForStructure(structure);
        helper.assertTrue(start != null && start.isValid(), "Expected a generated manual start");
        helper.assertTrue(location.isValid(), "Available start is valid before computing its center");
        helper.assertTrue(location.computePreciseLocation(), "Already available starts resolve precision");
        CodecHelper.assertValueEqual(helper, location.getLocation(), start.getBoundingBox().getCenter(), "Computed center");

        var restored = ServerDepositLocation.of(level, location.serialize());
        helper.assertTrue(restored instanceof StructureServerDepositLocation,
                "A saved center does not change the deposit type to custom");
        helper.assertTrue(restored.equals(location), "Center serialization preserves deposit identity");
        CodecHelper.assertValueEqual(helper, restored.getLocation(), location.getLocation(), "Restored precise center");
        helper.assertTrue(restored.computePreciseLocation(), "Restored center retains precision");

        // Pick an unloaded chunk even when rerunning this test in the same world.
        var emptyOrigin = EMPTY_ORIGIN;
        while (((ChunkMapAccessor) level.getChunkSource().chunkMap).create_rns$getVisibleChunkIfPresent(emptyOrigin.toLong()) != null) {
            emptyOrigin = new ChunkPos(emptyOrigin.x + 1, emptyOrigin.z);
        }
        var empty = new StructureServerDepositLocation(level, DEPOSIT, emptyOrigin);
        CodecHelper.assertValueEqual(helper, empty.isValid(), level.getServer().getWorldData().worldGenOptions().generateStructures(),
                "Unresolved validity follows the world generation setting");
        helper.assertTrue(!empty.computePreciseLocation(), "Unavailable starts have no precise center");
        level.getChunk(emptyOrigin.x, emptyOrigin.z, ChunkStatus.STRUCTURE_STARTS);
        helper.assertTrue(!empty.isValid(), "An available chunk without a start is invalid");
        helper.assertTrue(!empty.computePreciseLocation(), "An invalid start has no precise center");
        helper.succeed();
    }
}
