package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystHandler;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystRequirement;
import com.bmaster.createrns.util.CodecHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;

import java.util.List;
import java.util.Set;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class CatalystRequirementSetCodecTest {
    @GameTest(template = "empty16x16")
    public void parsesRequirementSetWithRepresentativeItems(GameTestHelper helper) {
        var requirementSet = CodecHelper.assertParses(helper, CatalystRequirementSet.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "chance_multiplier": 2.0,
                          "count_multiplier": 1.5,
                          "optional": true,
                          "display_priority": 1004,
                          "representative_items": ["minecraft:lava_bucket"],
                          "hide_if_present": ["create_rns:resonance"],
                          "requirements": [
                            {
                              "type": "fluid",
                              "fluid": "minecraft:lava",
                              "amount": 20
                            }
                          ]
                        }
                        """, "catalyst requirement set");

        CodecHelper.assertFloat(helper, requirementSet.chanceMult, 2.0f, "chance multiplier");
        CodecHelper.assertValueEqual(helper, requirementSet.countMult, 1.5, "count multiplier");
        helper.assertTrue(requirementSet.optional, "Requirement set should preserve the optional flag");
        CodecHelper.assertValueEqual(helper, requirementSet.displayPriority, 1004, "display priority");
        CodecHelper.assertValueEqual(helper, requirementSet.representativeItems.size(), 1, "representative item count");
        CodecHelper.assertSame(helper, Items.LAVA_BUCKET, requirementSet.representativeItems.get(0),
                "representative item");
        CodecHelper.assertValueEqual(helper, requirementSet.hideIfPresent.size(), 1, "hidden catalyst count");
        CodecHelper.assertValueEqual(helper, requirementSet.hideIfPresent.get(0), CreateRNS.asResource("resonance"),
                "hidden catalyst id");
        CodecHelper.assertValueEqual(helper, requirementSet.requirements.size(), 1, "requirement count");

        var fluidRequirement = CodecHelper.assertInstanceOf(helper, FluidCatalystRequirement.class,
                requirementSet.requirements.get(0), "parsed catalyst requirement");
        CodecHelper.assertSame(helper, Fluids.LAVA, fluidRequirement.fluids.get(0).value(),
                "representative fluid requirement fluid");
        CodecHelper.assertValueEqual(helper, fluidRequirement.amount, 20,
                "representative fluid requirement amount");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void networkCodecFlattensAttachmentTags(GameTestHelper helper) {
        var requirementSet = CodecHelper.assertParses(helper, CatalystRequirementSet.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "name": "resonance",
                          "requirements": [
                            {
                              "type": "attachment",
                              "attachment": "#minecraft:planks",
                              "count": 2
                            }
                          ]
                        }
                        """, "tag-backed catalyst requirement set");

        var encodedResult = CatalystRequirementSet.STREAM_CODEC.encodeStart(CodecHelper.registries(helper), requirementSet);
        var error = encodedResult.error().orElse(null);
        helper.assertTrue(error == null,
                "Expected catalyst requirement set network encode success, got: "
                        + ((error != null) ? error.message() : "unknown codec error"));
        var encoded = encodedResult.result().orElse(null);
        helper.assertTrue(encoded != null, "Expected catalyst requirement set network encode result");

        var attachment = encoded.getAsJsonObject()
                .getAsJsonArray("requirements").get(0).getAsJsonObject()
                .get("attachment");
        helper.assertTrue(attachment.isJsonArray(),
                "Network-encoded attachment requirement should flatten tags into direct block ids");

        var restoredResult = CatalystRequirementSet.STREAM_CODEC.parse(CodecHelper.registries(helper), encoded);
        var restoredError = restoredResult.error().orElse(null);
        helper.assertTrue(restoredError == null,
                "Expected catalyst requirement set network decode success, got: "
                        + ((restoredError != null) ? restoredError.message() : "unknown codec error"));
        var restored = restoredResult.result().orElse(null);
        helper.assertTrue(restored != null, "Expected restored catalyst requirement set");
        CodecHelper.assertValueEqual(helper, restored.requirements.size(), 1, "restored requirement count");

        var attachmentRequirement = CodecHelper.assertInstanceOf(helper, AttachmentCatalystRequirement.class,
                restored.requirements.get(0), "restored network catalyst requirement");
        helper.assertTrue(attachmentRequirement.attachment.unwrapKey().isEmpty(),
                "Network-decoded attachment requirement should not require a live tag binding");
        helper.assertTrue(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.OAK_PLANKS, 2))),
                "Flattened network attachment requirement should still match tag members");
        helper.assertFalse(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.STONE, 2))),
                "Flattened network attachment requirement should still reject non-members");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void countMultipliersApplyOnlyToMatchingActiveYields(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "minecraft:stone",
                  "yields": [
                    {"options": [{"item": "diamond", "count": 3}], "catalysts": ["create_rns_test:water_count", "create_rns_test:lava_count"]},
                    {"options": [{"item": "diamond", "count": 50}], "catalysts": ["create_rns_test:water_count"]},
                    {"options": [{"item": "diamond"}], "catalysts": ["create_rns_test:water_count"]},
                    {"options": [{"item": "diamond", "count": 50}], "catalysts": ["create_rns_test:lava_count"]},
                    {"options": [{"item": "diamond", "count": 3}]}
                  ]
                }
                """, "recipe with count multipliers").toRecipe(CreateRNS.asResource("test_catalyst_effects"));
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe should initialize");
        var water = new FluidTank(1);
        var lava = new FluidTank(1);
        var handler = new CatalystHandler(recipe, Set.of(new FluidCatalyst(water), new FluidCatalyst(lava)));
        var combined = recipe.getYields().get(0);
        var random = helper.getLevel().random;

        water.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE);
        var preview = handler.reserve(new CatalystReservations());
        CodecHelper.assertValueEqual(helper, water.getFluidAmount(), 1, "Preview leaves water available");
        CodecHelper.assertValueEqual(helper, handler.getCurrentActiveCRSes(), Set.of(ResourceLocation.parse("create_rns_test:water_count")),
                "Only the available optional catalyst should be active");
        CodecHelper.assertValueEqual(helper, combined.roll(random, preview.get(0)).orElseThrow().item().orElseThrow().getCount(), 1,
                "An inactive optional catalyst contributes no multiplier");

        lava.fill(new FluidStack(Fluids.LAVA, 1), IFluidHandler.FluidAction.EXECUTE);
        var reservations = new CatalystReservations();
        handler.reserve(reservations);
        helper.assertTrue(handler.consume(reservations), "Shared catalysts should be consumed once per operation");
        CodecHelper.assertValueEqual(helper, water.getFluidAmount(), 0, "Consumed water");
        CodecHelper.assertValueEqual(helper, lava.getFluidAmount(), 0, "Consumed lava");
        var restored = new CatalystHandler(recipe, Set.of());
        restored.deserializeNBT(handler.serializeNBT());
        CodecHelper.assertValueEqual(helper, restored.getCurrentCatalystEffects(1).countMult(), 0.58d, "saved count multiplier precision");
        // Round once, preserve exact decimal boundaries, allow zero, cap at 99 and leave unrelated yields alone.
        var expected = List.of(5, 29, 0, 99, 3);
        for (int i = 0; i < expected.size(); i++) {
            var yield = recipe.getYields().get(i);
            var output = yield.roll(random, restored.getCurrentCatalystEffects(i));
            if (expected.get(i) == 0) {
                helper.assertTrue(output.isEmpty(), "Zero scaled count returns an empty optional");
            } else {
                CodecHelper.assertValueEqual(helper, output.orElseThrow().item().orElseThrow().getCount(),
                        expected.get(i), "rolled count for yield " + i);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void rejectsRequirementSetWithoutRequirements(GameTestHelper helper) {
        CodecHelper.assertFails(helper, CatalystRequirementSet.CODEC, CodecHelper.registries(helper),
                """
                        {
                          "requirements": []
                        }
                        """, "Catalyst must have at least one requirement");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void builtInOverclockRegistryEntryMatchesExpectedFields(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess().registryOrThrow(CatalystRequirementSet.REGISTRY_KEY);
        var overclock = registry.get(CreateRNS.asResource("overclock"));

        helper.assertTrue(overclock != null, "Game bootstrap should load the built-in overclock catalyst entry");
        CodecHelper.assertFloat(helper, overclock.chanceMult, 2.0f, "built-in overclock chance multiplier");
        CodecHelper.assertValueEqual(helper, overclock.countMult, 1d, "default count multiplier");
        helper.assertTrue(overclock.optional, "Built-in overclock should be optional");
        CodecHelper.assertValueEqual(helper, overclock.displayPriority, 1004, "built-in overclock display priority");
        CodecHelper.assertValueEqual(helper, overclock.representativeItems.size(), 1, "built-in representative item count");
        CodecHelper.assertSame(helper, Items.LAVA_BUCKET, overclock.representativeItems.get(0),
                "built-in overclock representative item");
        helper.assertTrue(overclock.hideIfPresent.isEmpty(),
                "Built-in overclock should not hide itself when other catalysts are present");
        CodecHelper.assertValueEqual(helper, overclock.requirements.size(), 1, "built-in requirement count");

        var fluidRequirement = CodecHelper.assertInstanceOf(helper, FluidCatalystRequirement.class,
                overclock.requirements.get(0), "built-in overclock requirement");
        CodecHelper.assertSame(helper, Fluids.LAVA, fluidRequirement.fluids.get(0).value(),
                "built-in overclock fluid");
        CodecHelper.assertValueEqual(helper, fluidRequirement.amount, 20, "built-in overclock fluid amount");
        helper.succeed();
    }
}
