package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.*;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial.MineHeadMaterialCatalystRequirement;
import com.bmaster.createrns.util.CodecHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class CatalystRequirementCodecTest {
    @GameTest(template = "empty16x16")
    public void mineHeadRequirementRoundTripsThroughDispatch(GameTestHelper helper) {
        var json = """
                {"type": "mine_head_material", "material": ["minecraft:iron_block", "minecraft:diamond_block"], "count": 5}
                """;
        var ops = CodecHelper.registries(helper);
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, ops, json,
                "mine head material requirement");
        CodecHelper.assertInstanceOf(helper, MineHeadMaterialCatalystRequirement.class, requirement,
                "Dispatched mine head requirement");
        CodecHelper.assertSame(helper, CatalystRequirementType.MINE_HEAD_MATERIAL, requirement.type(), "Requirement type");
        var encoded = CatalystRequirement.CODEC.encodeStart(ops, requirement).getOrThrow(false, helper::fail);
        CodecHelper.assertValueEqual(helper, encoded, CodecHelper.parseJson(json),
                "Accepted block list and combined count survive encoding");
        var decoded = CatalystRequirement.CODEC.parse(ops, encoded).getOrThrow(false, helper::fail);
        var reencoded = CatalystRequirement.CODEC.encodeStart(ops, decoded).getOrThrow(false, helper::fail);
        CodecHelper.assertValueEqual(helper, reencoded, encoded,
                "Requirement survives a second codec round trip");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void mineHeadRequirementRejectsNonpositiveCounts(GameTestHelper helper) {
        for (int count : new int[]{0, -1}) {
            var result = CodecHelper.parse(CatalystRequirement.CODEC, CodecHelper.registries(helper),
                    """
                    {"type": "mine_head_material", "material": "minecraft:iron_block", "count": %d}
                    """.formatted(count));
            helper.assertTrue(result.error().isPresent(), "Material count " + count + " must fail decoding");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void mineHeadRequirementRejectsUnknownBlocksAndMissingMaterial(GameTestHelper helper) {
        for (var json : List.of(
                """
                {"type": "mine_head_material", "material": "create_rns_test:missing_material_block"}
                """,
                """
                {"type": "mine_head_material"}
                """,
                """
                {"type": "mine_head_material", "materials": {"minecraft:iron_block": 1}}
                """)) {
            var result = CodecHelper.parse(CatalystRequirement.CODEC, CodecHelper.registries(helper), json);
            helper.assertTrue(result.error().isPresent(), "Invalid material requirement must fail: " + json);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void mineHeadRequirementPreservesTagAndDefaultCount(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        for (var material : List.of("minecraft:iron_block", "#minecraft:logs")) {
            var json = """
                    {"type": "mine_head_material", "material": "%s"}
                    """.formatted(material);
            var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, ops, json,
                    "single block or tag with default count");
            var encoded = CatalystRequirement.CODEC.encodeStart(ops, requirement).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, encoded, CodecHelper.parseJson(json),
                    "Selector is preserved and the default count is omitted");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void attachmentRequirementRejectsNonpositiveCounts(GameTestHelper helper) {
        for (int count : new int[]{0, -1}) {
            var result = CodecHelper.parse(CatalystRequirement.CODEC, CodecHelper.registries(helper),
                    """
                    {"type": "attachment", "attachment": "minecraft:stone", "count": %d}
                    """.formatted(count));
            helper.assertTrue(result.error().isPresent(), "Attachment count " + count + " must fail decoding");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void attachmentRequirementDefaultsToOne(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, CodecHelper.registries(helper),
                """
                {"type": "attachment", "attachment": "minecraft:stone"}
                """, "attachment requirement with omitted count");
        var attachment = CodecHelper.assertInstanceOf(helper, AttachmentCatalystRequirement.class,
                requirement, "attachment requirement");
        CodecHelper.assertValueEqual(helper, attachment.count, 1, "Default attachment count");
        helper.assertTrue(attachment.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.STONE, 1))),
                "One matching attachment satisfies the default count");
        helper.assertFalse(attachment.isSatisfiedBy(List.of()), "An attachment is still required");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void attachmentRequirementParsesSingleBlock(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "type": "attachment",
                          "attachment": "minecraft:stone",
                          "count": 3
                        }
                        """, "single-block attachment requirement");

        var attachmentRequirement = CodecHelper.assertInstanceOf(helper, AttachmentCatalystRequirement.class,
                requirement, "parsed catalyst requirement");
        CodecHelper.assertValueEqual(helper, attachmentRequirement.count, 3, "attachment count");
        CodecHelper.assertValueEqual(helper, attachmentRequirement.attachment.size(), 1, "attachment block count");
        CodecHelper.assertSame(helper, Blocks.STONE, attachmentRequirement.attachment.get(0).value(),
                "single attachment block");
        helper.assertTrue(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.STONE, 3))),
                "Stone attachments with the required count should satisfy the requirement");
        helper.assertFalse(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.STONE, 2))),
                "Too few matching attachments should not satisfy the requirement");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void attachmentRequirementParsesBlockList(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "type": "attachment",
                          "attachment": ["minecraft:stone", "minecraft:dirt"],
                          "count": 3
                        }
                        """, "multi-block attachment requirement");

        var attachmentRequirement = CodecHelper.assertInstanceOf(helper, AttachmentCatalystRequirement.class,
                requirement, "parsed catalyst requirement");
        CodecHelper.assertValueEqual(helper, attachmentRequirement.count, 3, "attachment count");
        CodecHelper.assertValueEqual(helper, attachmentRequirement.attachment.size(), 2, "attachment block count");
        CodecHelper.assertSame(helper, Blocks.STONE, attachmentRequirement.attachment.get(0).value(),
                "first attachment block");
        CodecHelper.assertSame(helper, Blocks.DIRT, attachmentRequirement.attachment.get(1).value(),
                "second attachment block");
        helper.assertTrue(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.DIRT, 3))),
                "Any listed attachment block should satisfy the requirement");
        helper.assertFalse(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.GRASS_BLOCK, 3))),
                "Blocks outside the attachment list should not satisfy the requirement");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void attachmentRequirementParsesBlockTag(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "type": "attachment",
                          "attachment": "#minecraft:planks",
                          "count": 2
                        }
                        """, "block-tag attachment requirement");

        var attachmentRequirement = CodecHelper.assertInstanceOf(helper, AttachmentCatalystRequirement.class,
                requirement, "parsed catalyst requirement");
        CodecHelper.assertValueEqual(helper, attachmentRequirement.count, 2, "attachment count");
        var tagKey = attachmentRequirement.attachment.unwrapKey().orElse(null);
        helper.assertTrue(tagKey != null, "Tag-backed attachment requirement should retain its block tag key");
        CodecHelper.assertValueEqual(helper, tagKey.location(), BlockTags.PLANKS.location(), "attachment tag key");
        helper.assertTrue(Blocks.OAK_PLANKS.defaultBlockState().is(attachmentRequirement.attachment),
                "Oak planks should resolve through the live planks block tag");
        helper.assertTrue(Blocks.BIRCH_PLANKS.defaultBlockState().is(attachmentRequirement.attachment),
                "Birch planks should resolve through the live planks block tag");
        helper.assertFalse(Blocks.STONE.defaultBlockState().is(attachmentRequirement.attachment),
                "Stone should not resolve through the planks block tag");
        helper.assertTrue(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.OAK_PLANKS, 2))),
                "Tag-backed attachment requirements should accept matching tagged blocks");
        helper.assertFalse(attachmentRequirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.STONE, 2))),
                "Tag-backed attachment requirements should reject non-tagged blocks");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unknownRequirementTypeReportsStableError(GameTestHelper helper) {
        CodecHelper.assertFails(helper, CatalystRequirement.CODEC, CodecHelper.json(), """
                        {
                          "type": "definitely_missing"
                        }
                        """, "Unknown catalyst requirement type: definitely_missing");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidRequirementParsesSingleFluid(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC,
                CodecHelper.registries(helper), """
                        {
                          "type": "fluid",
                          "fluid": "minecraft:lava",
                          "amount": 20
                        }
                        """, "fluid catalyst requirement");

        var fluidRequirement = CodecHelper.assertInstanceOf(helper, FluidCatalystRequirement.class, requirement,
                "parsed catalyst requirement");
        CodecHelper.assertSame(helper, Fluids.LAVA, fluidRequirement.fluids.get(0).value(),
                "required catalyst fluid");
        CodecHelper.assertValueEqual(helper, fluidRequirement.amount, 20, "required fluid amount");

        var tank = new FluidTank(1000);
        tank.fill(new FluidStack(Fluids.LAVA, 40), IFluidHandler.FluidAction.EXECUTE);
        var catalyst = new FluidCatalyst(tank);

        helper.assertTrue(fluidRequirement.isSatisfiedBy(List.of(catalyst)),
                "A fluid catalyst should satisfy the requirement type check");
        var reservations = new CatalystReservations();
        helper.assertTrue(fluidRequirement.reserve(List.of(catalyst), reservations),
                "Simulated catalyst usage should succeed when enough fluid is present");
        CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 40, "fluid amount after simulated catalyst usage");
        helper.assertTrue(reservations.consume(List.of(catalyst)),
                "Executing catalyst usage should succeed when enough fluid is present");
        CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 20, "fluid amount after executing catalyst usage");

        var insufficientTank = new FluidTank(1000);
        insufficientTank.fill(new FluidStack(Fluids.LAVA, 10), IFluidHandler.FluidAction.EXECUTE);
        helper.assertFalse(fluidRequirement.reserve(List.of(new FluidCatalyst(insufficientTank)), new CatalystReservations()),
                "Catalyst usage should fail when the tank contains too little fluid");

        var wrongFluidTank = new FluidTank(1000);
        wrongFluidTank.fill(new FluidStack(Fluids.WATER, 40), IFluidHandler.FluidAction.EXECUTE);
        helper.assertFalse(fluidRequirement.reserve(List.of(new FluidCatalyst(wrongFluidTank)), new CatalystReservations()),
                "Catalyst usage should fail when the tank contains the wrong fluid");
        helper.assertTrue(wrongFluidTank.getFluidAmount() == 40,
                "Wrong fluid amount after failed catalyst usage");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidSelectorsRoundTrip(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        for (var selector : List.of("\"minecraft:water\"", "[\"minecraft:water\", \"minecraft:lava\"]",
                "\"#create_rns_test:catalyst_fluids\"")) {
            var json = "{\"type\":\"fluid\",\"fluid\":" + selector + ",\"amount\":100}";
            var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, ops, json, "fluid selector");
            var encoded = CatalystRequirement.CODEC.encodeStart(ops, requirement).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, encoded, CodecHelper.parseJson(json), "Selector and amount survive encoding");
            var decoded = CatalystRequirement.CODEC.parse(ops, encoded).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, CatalystRequirement.CODEC.encodeStart(ops, decoded).getOrThrow(false, helper::fail), encoded,
                    "Selector survives a second round trip");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidRequirementsRejectInvalidInputs(GameTestHelper helper) {
        for (var json : List.of(
                """
                {"type":"fluid", "fluid":"minecraft:water", "amount":0}
                """,
                """
                {"type":"fluid", "fluid":"minecraft:water", "amount":-1}
                """,
                """
                {"type":"fluid", "fluid":"minecraft:empty", "amount":1}
                """,
                """
                {"type":"fluid", "fluid":["minecraft:water", "minecraft:empty"], "amount":1}
                """,
                """
                {"type":"fluid", "fluid":"create_rns_test:missing_fluid", "amount":1}
                """,
                """
                {"type":"fluid", "fluid":"minecraft:water"}
                """,
                """
                {"type":"fluid", "amount":1}
                """,
                """
                {"type":"fluid", "fluid":["minecraft:water", "#minecraft:water"], "amount":1}
                """)) {
            helper.assertTrue(CodecHelper.parse(CatalystRequirement.CODEC, CodecHelper.registries(helper), json)
                    .error().isPresent(), "Invalid fluid requirement must fail: " + json);
        }
        helper.succeed();
    }
}
