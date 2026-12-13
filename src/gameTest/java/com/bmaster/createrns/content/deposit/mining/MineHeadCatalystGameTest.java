package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.MinerEquipmentManager;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlockEntity;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystHandler;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial.MineHeadMaterialsCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial.MineHeadMaterialCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalyst;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.MineHeadTestHelper;
import com.bmaster.createrns.util.MinerSetupBuilder;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MineHeadCatalystGameTest {
    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void materialRequirementChecksMinimumCount(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var expected = new HashMap<Block, Integer>();
            MineHeadTestHelper.materials(MineHeadSize.LARGE, Direction.DOWN).values()
                    .forEach(state -> expected.merge(state.getBlock(), 1, Integer::sum));
            CodecHelper.assertValueEqual(helper, catalyst.materials, expected,
                    "Captured counts include the controller and combine different log states");
            CodecHelper.assertValueEqual(helper, catalyst.materials.get(Blocks.DIAMOND_BLOCK), 1,
                    "The controller's original diamond block is counted once");
            var diamonds = HolderSet.direct(Blocks.DIAMOND_BLOCK.builtInRegistryHolder());
            var requirement = new MineHeadMaterialCatalystRequirement(diamonds, 1);
            var catalysts = List.<Catalyst>of(catalyst);
            helper.assertTrue(requirement.isSatisfiedBy(catalysts), "Exact material count satisfies the minimum");
            helper.assertTrue(new MineHeadMaterialCatalystRequirement(HolderSet.direct(Blocks.OAK_LOG.builtInRegistryHolder()), 1)
                    .isSatisfiedBy(catalysts), "Extra materials and counts are allowed");
            helper.assertFalse(new MineHeadMaterialCatalystRequirement(diamonds, 2)
                    .isSatisfiedBy(catalysts), "Too few blocks fails");
            helper.assertFalse(new MineHeadMaterialCatalystRequirement(diamonds, 2)
                    .reserve(catalysts, new CatalystReservations()), "Too few blocks cannot be reserved");
            helper.assertFalse(new MineHeadMaterialCatalystRequirement(HolderSet.direct(Blocks.EMERALD_BLOCK.builtInRegistryHolder()), 1)
                    .isSatisfiedBy(catalysts), "Unrelated materials do not count");
            helper.assertFalse(requirement.isSatisfiedBy(List.of()), "No material catalyst cannot satisfy a requirement");
            helper.assertFalse(requirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.DIAMOND_BLOCK, 99))),
                    "Attachments cannot substitute for mine head materials");
            helper.assertFalse(requirement.reserve(List.of(), new CatalystReservations()),
                    "Missing material catalyst also fails reservation");
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void materialListsSumAlternativesWithoutDoubleCounting(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var catalysts = List.<Catalyst>of(catalyst);
            // The fixture has two iron and two gold blocks. Neither material alone reaches four.
            for (int count : new int[]{4, 5}) {
                var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                        CodecHelper.registries(helper), """
                        {"type": "mine_head_material", "material": ["minecraft:iron_block", "minecraft:gold_block",
                          "minecraft:iron_block", "minecraft:emerald_block"], "count": %d}
                        """.formatted(count), "alternative materials with a repeated entry");
                CodecHelper.assertValueEqual(helper, requirement.isSatisfiedBy(catalysts), count == 4,
                        "Only matching physical blocks count toward the combined minimum of " + count);
                CodecHelper.assertValueEqual(helper, requirement.reserve(catalysts, new CatalystReservations()), count == 4,
                        "Reservation uses the same combined minimum");
            }
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void materialTagsMatchAllLogStatesAndDefaultCountIsOne(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var catalysts = List.<Catalyst>of(catalyst);
            // Four oak logs in the fixture have differing axis states.
            for (int count : new int[]{4, 5}) {
                var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                        CodecHelper.registries(helper), """
                        {"type": "mine_head_material", "material": "#minecraft:logs", "count": %d}
                        """.formatted(count), "tag-backed material requirement");
                CodecHelper.assertValueEqual(helper, requirement.isSatisfiedBy(catalysts), count == 4,
                        "Log tag counts all log states but excludes metal blocks");

                var ops = CodecHelper.registries(helper);
                var encoded = CatalystRequirement.STREAM_CODEC.encodeStart(ops, requirement)
                        .getOrThrow(false, helper::fail);
                helper.assertTrue(encoded.getAsJsonObject().get("material").isJsonArray(),
                        "Network material selectors expand tags into block ids");
                var restored = CatalystRequirement.STREAM_CODEC.parse(ops, encoded).getOrThrow(false, helper::fail);
                CodecHelper.assertValueEqual(helper, restored.isSatisfiedBy(catalysts), count == 4,
                        "Network round trip preserves matching blocks and the minimum count");
            }
            for (var block : List.of("diamond_block", "emerald_block")) {
                var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                        CodecHelper.registries(helper), """
                        {"type": "mine_head_material", "material": "minecraft:%s"}
                        """.formatted(block), "default material count");
                CodecHelper.assertValueEqual(helper, requirement.isSatisfiedBy(catalysts), block.equals("diamond_block"),
                        "Omitted count requires at least one matching block");
            }
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void separateMaterialRequirementsMustAllBeSatisfied(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var crs = CodecHelper.assertParses(helper, CatalystRequirementSet.CODEC, CodecHelper.registries(helper), """
                    {"requirements": [
                      {"type": "mine_head_material", "material": "minecraft:diamond_block"},
                      {"type": "mine_head_material", "material": "minecraft:emerald_block"}
                    ]}
                    """, "separate material minima");
            helper.assertFalse(crs.isSatisfiableOrOptional(Set.of(catalyst)),
                    "A matching diamond requirement does not bypass the missing emerald requirement");
            helper.assertFalse(crs.reserve(List.of(catalyst), new CatalystReservations()),
                    "Every material requirement must reserve successfully");
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void mixedRequirementsAndReservationCopiesDoNotConsumeMaterials(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var crs = CodecHelper.assertParses(helper, CatalystRequirementSet.CODEC, CodecHelper.registries(helper), """
                    {"requirements": [
                      {"type": "attachment", "attachment": "minecraft:stone", "count": 2},
                      {"type": "mine_head_material", "material": "minecraft:diamond_block"}
                    ]}
                    """, "mixed attachment and material requirement set");
            var attachment = new AttachmentCatalyst(Blocks.STONE, 2);
            var reservations = new CatalystReservations();
            helper.assertFalse(crs.isSatisfiableOrOptional(Set.of(attachment)), "Attachments alone do not enable the yield");
            helper.assertFalse(crs.reserve(List.of(attachment), reservations),
                    "A nonempty catalyst list must not bypass the missing material requirement");
            helper.assertFalse(crs.reserve(List.of(catalyst), reservations), "Materials alone do not supply attachments");
            var catalysts = List.<Catalyst>of(attachment, catalyst);
            var original = Map.copyOf(catalyst.materials);
            helper.assertTrue(crs.reserve(catalysts, reservations), "Both requirements are satisfied together");
            var copy = reservations.copy();
            helper.assertTrue(crs.reserve(catalysts, copy), "Another CRS can reuse the same nonconsumable materials");
            reservations.update(copy);
            helper.assertTrue(reservations.consume(catalysts), "Committing the original reservation succeeds");
            helper.assertTrue(copy.consume(catalysts), "Committing its copy succeeds independently");
            CodecHelper.assertValueEqual(helper, catalyst.materials, original, "Reservation and consumption preserve material counts");
            CodecHelper.assertValueEqual(helper, attachment.count, 2, "Attachment singleton does not consume attachments");
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void materialCatalystsGateYieldsAndApplyEffectsWithoutConsumption(GameTestHelper helper) {
        withCatalyst(helper, catalyst -> {
            var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                    {"deposit_block": "minecraft:stone", "yields": [
                      {"options": [{"item": "diamond"}], "catalysts": ["create_rns_test:required_mine_head"]},
                      {"options": [{"item": "emerald"}], "catalysts": ["create_rns_test:optional_mine_head"]},
                      {"options": [{"item": "iron_ingot"}], "catalysts": ["create_rns_test:required_mine_head"]}
                    ]}
                    """, "required and optional mine head catalyst yields")
                    .toRecipe(CreateRNS.asResource("test_mine_head_catalyst_effects"));
            helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe should initialize");
            var missing = new CatalystHandler(recipe, Set.of());
            var withoutMaterials = missing.reserve(new CatalystReservations());
            CodecHelper.assertValueEqual(helper, withoutMaterials.get(0), CatalystEffects.DISABLE, "Required yield is disabled");
            CodecHelper.assertValueEqual(helper, withoutMaterials.get(1), new CatalystEffects(1f, 1d), "Optional yield remains unboosted");
            helper.assertTrue(missing.getCurrentActiveCRSes().isEmpty(), "Neither catalyst activates without materials");
            var handler = new CatalystHandler(recipe, Set.of(catalyst));
            var reservations = new CatalystReservations();
            for (int operation = 0; operation < 2; operation++) {
                var effects = handler.reserve(reservations);
                CodecHelper.assertValueEqual(helper, effects.get(0), new CatalystEffects(2f, 3d), "Required catalyst effects");
                CodecHelper.assertValueEqual(helper, effects.get(1), new CatalystEffects(1f, 2d), "Optional catalyst effects");
                CodecHelper.assertValueEqual(helper, effects.get(2), effects.get(0), "Shared catalyst applies to both yields");
                CodecHelper.assertValueEqual(helper, handler.getCurrentActiveCRSes(), Set.of(
                        ResourceLocation.parse("create_rns_test:required_mine_head"),
                        ResourceLocation.parse("create_rns_test:optional_mine_head")), "Both material catalysts activate");
                helper.assertTrue(handler.consume(reservations), "Material requirements can be reused each operation");
            }
        });
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void smallHeadDoesNotProvideMaterialCatalyst(GameTestHelper helper) {
        var miner = MinerSetupBuilder.create(helper).bearing(8, 8, 8)
                .part(Blocks.IRON_BLOCK.defaultBlockState(), 8, 7, 8).head(8, 6, 8).deposit(8, 1, 8).place();
        miner.assemble(1);
        helper.runAtTickTime(1, () -> {
            helper.assertTrue(miner.isRunning(), "Small head miner assembled");
            var contraption = (BearingContraption) miner.bearing().getMovedContraption().getContraption();
            helper.assertTrue(MineHeadMaterialsCatalyst.fromContraption(contraption) == null,
                    "Nearby iron is not a material of the small head");
            var equipment = MinerEquipmentManager.from(contraption);
            helper.assertFalse(equipment.catalysts.stream().anyMatch(MineHeadMaterialsCatalyst.class::isInstance),
                    "Small head equipment has no material catalyst");
            var sizeCatalysts = equipment.catalysts.stream().filter(MineHeadSizeCatalyst.class::isInstance)
                    .map(MineHeadSizeCatalyst.class::cast).toList();
            CodecHelper.assertValueEqual(helper, sizeCatalysts.size(), 1, "Equipment supplies exactly one size catalyst");
            CodecHelper.assertValueEqual(helper, sizeCatalysts.get(0).size, MineHeadSize.SMALL,
                    "Size catalyst reflects the assembled mine head");
            miner.bearing().disassemble();
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x16")
    public void legacyMaterialDataDefaultsToIronByHeadSize(GameTestHelper helper) {
        for (var size : List.of(MineHeadSize.LARGE, MineHeadSize.HUGE)) {
            CodecHelper.assertValueEqual(helper, MineHeadBlockEntity.materialsFromNBT(helper.getLevel().registryAccess(),
                    new CompoundTag(), size), Map.of(Blocks.IRON_BLOCK, size.materialCount), "Legacy material counts for " + size);
        }
        helper.assertTrue(MineHeadBlockEntity.materialsFromNBT(helper.getLevel().registryAccess(),
                new CompoundTag(), MineHeadSize.SMALL).isEmpty(), "Small head has no legacy materials");
        helper.succeed();
    }

    private static void withCatalyst(GameTestHelper helper, Consumer<MineHeadMaterialsCatalyst> assertions) {
        var miner = MineHeadTestHelper.miner(helper, MineHeadSize.LARGE);
        miner.assemble(1);
        helper.runAtTickTime(1, () -> {
            helper.assertTrue(miner.isRunning(), "Mixed-material miner assembled");
            var contraption = (BearingContraption) miner.bearing().getMovedContraption().getContraption();
            var catalyst = MineHeadMaterialsCatalyst.fromContraption(contraption);
            helper.assertTrue(catalyst != null, "Contraption exposes its material catalyst");
            var equipment = MinerEquipmentManager.from(contraption);
            CodecHelper.assertValueEqual(helper, equipment.catalysts.stream().filter(MineHeadMaterialsCatalyst.class::isInstance).count(),
                    1L, "Equipment contains exactly one material catalyst");
            assertions.accept(catalyst);
            miner.bearing().disassemble();
            helper.succeed();
        });
    }
}
