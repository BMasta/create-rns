package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSDeposits;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.Yield;
import com.bmaster.createrns.content.deposit.mining.recipe.WeightedResourceStack;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalyst;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.MinerEquipmentManager;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.Resource;
import com.bmaster.createrns.util.MinerSetupBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class FluidYieldGameTest {
    @GameTest(template = "empty16x16")
    public void mixedOutputsShareWeightsAndRoundTrip(GameTestHelper helper) {
        var yield = parseYield(helper, """
                {"options":[{"item":"diamond","count":2,"weight":1500000000},{"fluid":"minecraft:water","amount":250,"weight":1500000000}]}
                """);
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 3_000_000_000L, "Items and fluids share a long weight total");
        var item = yield.roll(fixedRandom(0.25f), new CatalystEffects(1f, 2d)).orElseThrow();
        helper.assertTrue(item.fluid().isEmpty() && item.item().orElseThrow().is(Items.DIAMOND), "Exactly one item outcome");
        CodecHelper.assertValueEqual(helper, item.item().orElseThrow().getCount(), 4, "Item multiplier remains supported");
        var fluid = yield.roll(fixedRandom(0.75f), new CatalystEffects(1f, 2d)).orElseThrow();
        helper.assertTrue(fluid.item().isEmpty(), "Fluid outcome does not also produce an item");
        CodecHelper.assertValueEqual(helper, fluid.fluid().orElseThrow().getAmount(), 500, "Fluid amount receives the multiplier");

        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeNbt((CompoundTag) Yield.STREAM_CODEC.encodeStart(NbtOps.INSTANCE, yield).getOrThrow(false, helper::fail));
            var restored = Yield.STREAM_CODEC.parse(NbtOps.INSTANCE, buffer.readNbt()).getOrThrow(false, helper::fail);
            helper.assertTrue(restored.initialize(helper.getLevel().registryAccess()), "Mixed network yield initializes");
            CodecHelper.assertValueEqual(helper, restored.options.get(restored.options.size() - 1).resource().fluid().orElseThrow(), Fluids.WATER, "Fluid survives network serialization");
            CodecHelper.assertValueEqual(helper, restored.options.get(restored.options.size() - 1).quantity, 250, "Amount survives network serialization");
            CodecHelper.assertValueEqual(helper, restored.getTotalWeight(), yield.getTotalWeight(), "Combined weights survive network serialization");
            CodecHelper.assertValueEqual(helper, buffer.readableBytes(), 0, "Decoder consumes the entire yield");
        } finally {
            buffer.release();
        }
        var ops = CodecHelper.registries(helper);
        var json = Yield.CODEC.encodeStart(ops, yield).result().orElseThrow();
        CodecHelper.assertValueEqual(helper, json.getAsJsonObject().getAsJsonArray("options").size(), 2,
                "Items and fluids serialize into one options list");
        helper.assertFalse(json.getAsJsonObject().has("items") || json.getAsJsonObject().has("fluids"),
                "Separate output lists are not serialized");
        var restored = Yield.CODEC.parse(ops, json).result().orElseThrow();
        CodecHelper.assertValueEqual(helper, Yield.CODEC.encodeStart(ops, restored).result().orElseThrow(), json, "Fluid JSON round trip");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void rollAppliesChanceAndCountMultipliers(GameTestHelper helper) {
        for (var option : List.of(
                "{\"item\":\"diamond\",\"count\":2}",
                "{\"fluid\":\"minecraft:water\",\"amount\":250}")) {
            var yield = parseYield(helper, "{\"chance\":0.25,\"options\":[" + option + "]}");
            var unmodified = new CatalystEffects(1f, 1d);
            var boosted = new CatalystEffects(2f, 2d);
            helper.assertTrue(yield.roll(fixedRandom(0.49f), unmodified).isEmpty(),
                    "A failed chance roll returns no output");
            var output = yield.roll(fixedRandom(0.49f), boosted).orElseThrow();
            output.ifItem(stack -> CodecHelper.assertValueEqual(helper, stack.getCount(), 4, "Successful item roll scales count"))
                    .ifFluid(stack -> CodecHelper.assertValueEqual(helper, stack.getAmount(), 500, "Successful fluid roll scales mB"));
            helper.assertTrue(yield.roll(fixedRandom(0.5f), boosted).isEmpty(),
                    "A roll at the effective chance boundary fails");
            helper.assertTrue(yield.roll(fixedRandom(0.125f), unmodified).isPresent(),
                    "Roll succeeds below the base chance");
            helper.assertTrue(yield.roll(fixedRandom(0.125f), new CatalystEffects(0.5f, 1d)).isEmpty(),
                    "A chance debuff lowers the success threshold");
            helper.assertTrue(yield.roll(fixedRandom(Math.nextDown(1f)), new CatalystEffects(8f, 1d)).isPresent(),
                    "Chance above 100% is guaranteed");
            helper.assertTrue(yield.roll(fixedRandom(0f), CatalystEffects.DISABLE).isEmpty(),
                    "Disabled effects never produce an output");
            helper.assertTrue(yield.roll(fixedRandom(0f), new CatalystEffects(1f, 0d)).isEmpty(),
                    "A successful chance roll with zero scaled quantity still returns no output");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void optionsRequireAnItemOrFluid(GameTestHelper helper) {
        for (var option : List.of(
                "{}",
                "{\"weight\":1}",
                "{\"item\":\"minecraft:diamond\",\"fluid\":\"minecraft:water\",\"amount\":250}")) {
            helper.assertTrue(CodecHelper.parse(Yield.CODEC, CodecHelper.registries(helper),
                    "{\"options\":[" + option + "]}").error().isPresent(), "Reject missing or ambiguous option type");
        }
        var yield = parseYield(helper, """
                {"options":[{"fluid":"minecraft:water","amount":250},{"item":"diamond"}]}
                """);
        helper.assertTrue(yield.options.get(0).resource().isFluid(), "Fluid-first order is preserved");
        helper.assertTrue(yield.options.get(yield.options.size() - 1).resource().isItem(), "Item option follows the fluid");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidAmountsRoundScaleAndClamp(GameTestHelper helper) {
        var fluid = CodecHelper.assertParses(helper, WeightedResourceStack.CODEC, CodecHelper.json(),
                """
                {"fluid":"minecraft:water","amount":2}
                """, "weighted fluid");
        CodecHelper.assertValueEqual(helper, fluid.scaledQuantity(2.4945), 4, "4.989 rounds down");
        CodecHelper.assertValueEqual(helper, fluid.scaledQuantity(2.495), 5, "4.99 rounds up within tolerance");
        CodecHelper.assertValueEqual(helper, fluid.scaledQuantity(250d), 500, "Fluids are not capped to the item limit");
        CodecHelper.assertValueEqual(helper, fluid.scaledQuantity(Double.POSITIVE_INFINITY), Integer.MAX_VALUE, "Multiplication cannot overflow");
        var yield = parseYield(helper, """
                {"options":[{"fluid":"minecraft:water","amount":1}]}
                """);
        helper.assertTrue(yield.roll(RandomSource.create(0), new CatalystEffects(1f, 0.5d)).isEmpty(),
                "Zero scaled mB returns an empty optional");
        CodecHelper.assertValueEqual(helper, yield.roll(fixedRandom(Math.nextDown(1f)), new CatalystEffects(1f, 1d))
                .orElseThrow().fluid().orElseThrow().getAmount(), 1, "Guaranteed fluid selection covers the upper boundary");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidCodecRejectsInvalidEntries(GameTestHelper helper) {
        for (var json : List.of(
                "{\"fluid\":\"minecraft:empty\",\"amount\":1}",
                "{\"fluid\":\"create_rns:missing_fluid\",\"amount\":1}",
                "{\"fluid\":[],\"amount\":1}",
                "{\"fluid\":\"minecraft:water\"}",
                "{\"fluid\":\"minecraft:water\",\"amount\":0}",
                "{\"fluid\":\"minecraft:water\",\"amount\":-1}",
                "{\"fluid\":\"minecraft:water\",\"amount\":1,\"weight\":0}")) {
            helper.assertTrue(WeightedResourceStack.CODEC.parse(CodecHelper.json(), JsonParser.parseString(json))
                    .error().isPresent(), "Reject invalid fluid entry: " + json);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidSurvivesUnresolvedCompatItems(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {"options":[{"item":"create_rns:missing_item","compat":true,"weight":7},{"fluid":"minecraft:water","amount":250,"weight":3}]}
                """, "compat item and fluid yield");
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 10L, "Weight can be queried before initialization");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()), "Resolvable fluid keeps yield active");
        helper.assertTrue(yield.options.stream().noneMatch(option -> option.resource().isItem()), "Missing compat entry is removed");
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 3L, "Initialization invalidates cached weights");
        helper.succeed();
    }

    @GameTest(template = "empty16x16", timeoutTicks = 100)
    public void fluidOverflowIsDiscardedWithoutBuffering(GameTestHelper helper) {
        var miner = MinerSetupBuilder.create(helper).bearing(3, 5, 3).head(3, 3, 3)
                .part(Blocks.BARREL.defaultBlockState(), 3, 4, 3)
                .part(AllBlocks.FLUID_TANK.getDefaultState(), 2, 4, 3).deposit(3, 2, 3).place();
        var dryMiner = MinerSetupBuilder.create(helper).bearing(11, 5, 3).head(11, 3, 3)
                .part(Blocks.BARREL.defaultBlockState(), 11, 4, 3).deposit(11, 2, 3).place();
        miner.assemble(128);
        dryMiner.assemble(128);
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(miner.isRunning() && dryMiner.isRunning(), "Both miners have assembled");
        }).thenExecute(() -> {
            var equipment = MinerEquipmentManager.from((BearingContraption) miner.bearing().getMovedContraption().getContraption());
            var dryEquipment = MinerEquipmentManager.from((BearingContraption) dryMiner.bearing().getMovedContraption().getContraption());
            var tank = miner.storage().getFluids();
            CodecHelper.assertValueEqual(helper, tank.getTanks(), 1, "One mounted tank");
            int capacity = tank.getTankCapacity(0);
            tank.fill(new FluidStack(Fluids.WATER, capacity - 100), FluidAction.EXECUTE);
            var output = new FluidStack(Fluids.WATER, 750);
            equipment.storeFluid(output);
            CodecHelper.assertValueEqual(helper, tank.getFluidInTank(0).getAmount(), capacity, "Only available capacity is filled");
            CodecHelper.assertValueEqual(helper, output.getAmount(), 750, "Filling does not mutate rolled output");

            tank.drain(new FluidStack(Fluids.WATER, capacity), FluidAction.EXECUTE);
            tank.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE);
            equipment.storeFluid(output);
            CodecHelper.assertValueEqual(helper, tank.getFluidInTank(0).getAmount(), 100, "Incompatible fluid is discarded");
            helper.assertTrue(tank.getFluidInTank(0).getFluid() == Fluids.LAVA, "Stored fluid remains lava");
            CodecHelper.assertValueEqual(helper, dryMiner.storage().getFluids().getTanks(), 0, "Second miner has no fluid storage");
            dryEquipment.storeFluid(output);
        }).thenSucceed();
    }

    @GameTest(template = "empty16x16")
    public void fluidSelectorsResolveAndRoundTrip(GameTestHelper helper) {
        for (var selector : List.of(
                "\"minecraft:water\"",
                "\"#minecraft:water\"",
                "[\"create_rns:missing_fluid\",\"#create_rns:missing_tag\",\"#minecraft:water\",\"minecraft:lava\"]")) {
            var json = JsonParser.parseString("{\"fluid\":" + selector + ",\"amount\":250,\"weight\":3,\"compat\":true}");
            var entry = WeightedResourceStack.CODEC.parse(CodecHelper.json(), json).result().orElseThrow();
            CodecHelper.assertValueEqual(helper, entry.resource().fluid().orElseThrow(), Fluids.EMPTY, "Fluid remains unresolved until initialization");
            helper.assertTrue(entry.initialize(helper.getLevel().registryAccess()), "Fluid selector resolves");
            helper.assertTrue(entry.resource().fluid().orElseThrow().builtInRegistryHolder().is(FluidTags.WATER),
                    "First resolvable candidate wins over the lava fallback");
            CodecHelper.assertValueEqual(helper, WeightedResourceStack.CODEC.encodeStart(CodecHelper.json(), entry).result().orElseThrow(),
                    json, "JSON preserves selector shape, fallbacks, amount, weight and compat");

            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                buffer.writeNbt((CompoundTag) WeightedResourceStack.STREAM_CODEC.encodeStart(NbtOps.INSTANCE, entry).getOrThrow(false, helper::fail));
                var restored = WeightedResourceStack.STREAM_CODEC.parse(NbtOps.INSTANCE, buffer.readNbt()).getOrThrow(false, helper::fail);
                helper.assertTrue(restored.initialize(helper.getLevel().registryAccess()), "Network option initializes");
                CodecHelper.assertValueEqual(helper, restored.resource().fluid().orElseThrow(), entry.resource().fluid().orElseThrow(), "Network keeps resolved fluid");
                CodecHelper.assertValueEqual(helper, restored.stack().fluid().orElseThrow().getAmount(), 250, "Network keeps stack amount");
                CodecHelper.assertValueEqual(helper, WeightedResourceStack.CODEC.encodeStart(CodecHelper.json(), restored).result().orElseThrow(),
                        json, "Network keeps original selectors and compat");
                CodecHelper.assertValueEqual(helper, buffer.readableBytes(), 0, "Entire entry is decoded");
            } finally {
                buffer.release();
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unresolvedFluidOptionsAreFilteredLikeItems(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {"options":[
                  {"fluid":"create_rns:missing_fluid","amount":250,"weight":7,"compat":true},
                  {"fluid":[],"amount":100,"weight":5,"compat":true},
                  {"fluid":"#create_rns:missing_tag","amount":100,"weight":2,"compat":true},
                  {"item":"diamond","weight":3}]}
                """, "unresolved fluids and a valid item");
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 17L, "Initial weight includes unresolved entries");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()), "The item keeps the yield active");
        helper.assertTrue(yield.options.stream().noneMatch(option -> option.resource().isFluid()), "Unresolved fluid options are removed");
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 3L, "Removed options no longer affect weights");

        var empty = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {"options":[{"fluid":"create_rns:missing_fluid","amount":250,"compat":true}]}
                """, "optional fluid-only yield");
        helper.assertTrue(empty.initialize(helper.getLevel().registryAccess()), "Missing compat fluid is not a validation failure");
        helper.assertTrue(empty.options.isEmpty(), "An empty compat yield can be skipped by the recipe");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidOnlyOperationConsumesCatalysts(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {"deposit_block":"create_rns:iron_deposit_block",
                 "yields":[{"options":[{"fluid":"minecraft:lava","amount":100}],
                            "catalysts":["create_rns_test:water_count"]}]}
                """, "fluid-only mining recipe").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Fluid-only recipes initialize");
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, RNSDeposits.IRON_DEPOSIT.get());
        var tank = new FluidTank(1);
        tank.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE);
        var inner = new InnerProcess(helper.getLevel(), List.of(helper.absolutePos(pos)), recipe, 1,
                Set.of(new FluidCatalyst(tank)));
        var process = new MiningProcess(helper.getLevel(), Set.of(), Set.of(), null, null);
        process.innerProcesses.add(inner);
        var stats = new MiningStats();
        stats.start();
        inner.advance(1);
        var output = process.collect(stats);
        CodecHelper.assertValueEqual(helper, output.size(), 1, "Exactly one output collected");
        helper.assertTrue(output.get(0).item().isEmpty(), "No item output required to complete mining");
        CodecHelper.assertValueEqual(helper, output.get(0).fluid().orElseThrow().getAmount(), 58, "Catalyst scales the fluid amount");
        helper.assertTrue(tank.isEmpty(), "Fluid output consumes its catalyst");
        CodecHelper.assertValueEqual(helper, inner.progress, 0, "The operation finished");
        CodecHelper.assertValueEqual(helper, stats.minedResources, 1L, "Fluid-only operation is counted");
        CodecHelper.assertValueEqual(helper, stats.minedFluids.getLong(Fluids.LAVA), 58L, "Produced mB are counted before storage");
        for (boolean clientPacket : new boolean[]{false, true}) {
            var restored = new MiningStats();
            restored.deserializeNBT(stats.serializeNBT(clientPacket), clientPacket);
            CodecHelper.assertValueEqual(helper, restored.minedFluids.getLong(Fluids.LAVA), 58L, "Fluid statistics survive disk and client sync");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void collectionChecksYieldChanceAndCatalystChanceMultiplier(GameTestHelper helper) {
        for (float chance : new float[]{0f, 1f}) {
            var catalyst = chance == 0f ? "water_count" : "zero_chance";
            var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                    {"deposit_block":"create_rns:iron_deposit_block","yields":[{
                      "chance":%s,"options":[{"item":"diamond","count":3},{"fluid":"minecraft:lava","amount":100}],
                      "catalysts":["create_rns_test:%s"]}]}
                    """.formatted(chance, catalyst), "suppressed yield").toRecipe(CreateRNS.asResource("test_fluid_yields"));
            helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe initializes");
            var tank = new FluidTank(1);
            tank.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE);
            var process = new InnerProcess(helper.getLevel(), List.of(), recipe, 1, Set.of(new FluidCatalyst(tank)));
            process.advance(1);
            helper.assertTrue(process.collect(new MiningStats()).isEmpty(),
                    "Collection respects zero base chance and zero catalyst chance multiplier");
            CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 1, "Suppressed output does not consume reserved catalyst fluid");
            CodecHelper.assertValueEqual(helper, process.progress, 0, "The operation finished without producing output");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void collectionRetainsRepeatedItemAndFluidOutputs(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {"deposit_block":"create_rns:iron_deposit_block","yields":[
                  {"options":[{"item":"diamond","count":2}]},
                  {"options":[{"item":"diamond","count":2}]},
                  {"options":[{"fluid":"minecraft:water","amount":250}]},
                  {"options":[{"fluid":"minecraft:water","amount":250}]}]}
                """, "repeated outputs").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe initializes");
        var process = new MiningProcess(helper.getLevel(), Set.of(), Set.of(), null, null);
        for (int x : new int[]{1, 2}) {
            var pos = new BlockPos(x, 1, 1);
            helper.setBlock(pos, RNSDeposits.IRON_DEPOSIT.get());
            process.innerProcesses.add(new InnerProcess(helper.getLevel(), List.of(helper.absolutePos(pos)), recipe, 1, Set.of()));
        }
        var stats = new MiningStats();
        stats.start();
        process.advance(1);
        var outputs = process.collect(stats);
        CodecHelper.assertValueEqual(helper, outputs.size(), 8, "All outputs from both inner processes are retained");
        CodecHelper.assertValueEqual(helper, outputs.stream().flatMap(output -> output.item().stream()).count(), 4L,
                "Repeated item outputs remain separate");
        CodecHelper.assertValueEqual(helper, outputs.stream().flatMap(output -> output.fluid().stream()).count(), 4L,
                "Repeated fluid outputs remain separate");
        CodecHelper.assertValueEqual(helper, stats.minedItems.getLong(Items.DIAMOND), 8L, "Every item stack contributes to statistics");
        CodecHelper.assertValueEqual(helper, stats.minedFluids.getLong(Fluids.WATER), 1000L, "Every fluid stack contributes to statistics");
        CodecHelper.assertValueEqual(helper, stats.minedResources, 2L, "Resource usage is counted per operation");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidAndItemRatesUseTheCombinedPool(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {"deposit_block":"create_rns:iron_deposit_block","yields":[{
                  "options":[{"item":"diamond","weight":3},{"fluid":"minecraft:water","amount":1000}]}]}
                """, "mixed rates").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        recipe.initialize(helper.getLevel().registryAccess());
        var process = new MiningProcess(helper.getLevel(), Set.of(), Set.of(), null, null);
        process.innerProcesses.add(new InnerProcess(helper.getLevel(), List.of(), recipe, 72000, Set.of()));
        var stats = new MiningStats();
        var rates = stats.getEstimatedRates(process, 1);
        CodecHelper.assertFloat(helper, rates.get(Resource.of(Items.DIAMOND)), 0.75f, "Item share per hour");
        CodecHelper.assertFloat(helper, rates.get(Resource.of(Fluids.WATER)), 250f, "Fluid share in mB per hour");
        CodecHelper.assertValueEqual(helper, List.copyOf(rates.keySet()),
                List.of(Resource.of(Items.DIAMOND), Resource.of(Fluids.WATER)), "Items precede higher-rate fluids");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unifiedRatesAggregateAndOrderItemsBeforeFluids(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {"deposit_block":"create_rns:iron_deposit_block","yields":[
                  {"options":[{"fluid":"minecraft:lava","amount":2000}]},
                  {"options":[{"item":"iron_ingot"}]},
                  {"options":[{"fluid":"minecraft:water","amount":1000}]},
                  {"options":[{"item":"diamond"}]},
                  {"options":[{"item":"cobblestone","count":3}]},
                  {"options":[{"item":"diamond","count":2}]},
                  {"options":[{"fluid":"minecraft:lava","amount":1000}]}]}
                """, "combined rates").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe initializes");
        var process = new MiningProcess(helper.getLevel(), Set.of(), Set.of(), null, null);
        process.innerProcesses.add(new InnerProcess(helper.getLevel(), List.of(), recipe, 72000, Set.of()));
        var stats = new MiningStats();
        var rates = stats.getEstimatedRates(process, 1);
        var order = List.of(Resource.of(Items.COBBLESTONE), Resource.of(Items.DIAMOND), Resource.of(Items.IRON_INGOT),
                Resource.of(Fluids.LAVA), Resource.of(Fluids.WATER));
        CodecHelper.assertValueEqual(helper, List.copyOf(rates.keySet()), order,
                "Items precede fluids, each group sorts by descending rate and then resource ID");
        CodecHelper.assertFloat(helper, rates.get(Resource.of(Items.DIAMOND)), 3f, "Repeated item outputs aggregate");
        CodecHelper.assertFloat(helper, rates.get(Resource.of(Fluids.LAVA)), 3000f, "Repeated fluid outputs aggregate");
        helper.assertTrue(stats.getRates(process).values().stream().allMatch(rate -> rate == 0f),
                "Actual rates start at zero before any uptime is sampled");

        stats.start();
        for (int i = 0; i < MiningStats.UPTIME_GRACE_PERIOD_TICKS; i++) stats.updateUptime(true);
        stats.updateUptime(true);
        stats.minedItems.put(Items.DIAMOND, 5L);
        stats.minedFluids.put(Fluids.WATER, 10L);
        var actualRates = stats.getRates(process);
        CodecHelper.assertValueEqual(helper, List.copyOf(actualRates.keySet()), order, "Actual rates preserve the same display order");
        CodecHelper.assertFloat(helper, actualRates.get(Resource.of(Items.DIAMOND)), 360000f, "Actual item rate uses item counts");
        CodecHelper.assertFloat(helper, actualRates.get(Resource.of(Fluids.WATER)), 720000f, "Actual fluid rate uses mB counts");
        helper.succeed();
    }

    private static Yield parseYield(GameTestHelper helper, String json) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), json, "fluid yield");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()), "Yield initializes");
        return yield;
    }

    private static RandomSource fixedRandom(float value) {
        return new LegacyRandomSource(0L) {
            @Override
            public float nextFloat() {
                return value;
            }
        };
    }
}
