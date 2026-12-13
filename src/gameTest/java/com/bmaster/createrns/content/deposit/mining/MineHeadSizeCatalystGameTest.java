package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementType;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalystRequirement;
import com.bmaster.createrns.util.CodecHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MineHeadSizeCatalystGameTest {
    @GameTest(template = "empty16x16")
    public void allSizeMinimumsAndMissingCatalysts(GameTestHelper helper) {
        for (var minimum : MineHeadSize.values()) {
            var accepted = switch (minimum) {
                case SMALL -> Set.of(MineHeadSize.SMALL, MineHeadSize.LARGE, MineHeadSize.HUGE);
                case LARGE -> Set.of(MineHeadSize.LARGE, MineHeadSize.HUGE);
                case HUGE -> Set.of(MineHeadSize.HUGE);
            };
            var requirement = new MineHeadSizeCatalystRequirement(minimum);
            for (var actual : MineHeadSize.values()) {
                var catalysts = List.<Catalyst>of(MineHeadSizeCatalyst.fromSize(actual));
                CodecHelper.assertValueEqual(helper, requirement.isSatisfiedBy(catalysts), accepted.contains(actual),
                        actual + " satisfies minimum " + minimum);
                CodecHelper.assertValueEqual(helper, requirement.reserve(catalysts, new CatalystReservations()), accepted.contains(actual),
                        actual + " reserves minimum " + minimum);
            }
            helper.assertFalse(requirement.isSatisfiedBy(List.of()), "Even small requires a mine head catalyst");
            helper.assertFalse(requirement.reserve(List.of(), new CatalystReservations()), "Missing catalyst cannot reserve");
            helper.assertFalse(requirement.isSatisfiedBy(List.of(new AttachmentCatalyst(Blocks.IRON_BLOCK, 99))),
                    "Attached blocks cannot satisfy a size requirement");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void sizeRequirementsRoundTripThroughDispatch(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        for (var size : List.of("small", "large", "huge")) {
            var json = """
                    {"type": "mine_head_size", "size": "%s"}
                    """.formatted(size);
            var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, ops, json, "size requirement");
            CodecHelper.assertInstanceOf(helper, MineHeadSizeCatalystRequirement.class, requirement, "Dispatched requirement");
            CodecHelper.assertSame(helper, CatalystRequirementType.MINE_HEAD_SIZE, requirement.type(), "Requirement type");
            var encoded = CatalystRequirement.CODEC.encodeStart(ops, requirement).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, encoded, CodecHelper.parseJson(json), "Type and lowercase size survive encoding");
            var decoded = CatalystRequirement.CODEC.parse(ops, encoded).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, CatalystRequirement.CODEC.encodeStart(ops, decoded).getOrThrow(false, helper::fail), encoded,
                    "Size requirement survives another round trip");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void sizeCodecRejectsMissingAndInvalidSizes(GameTestHelper helper) {
        for (var json : List.of(
                """
                {"type": "mine_head_size"}
                """,
                """
                {"type": "mine_head_size", "size": "medium"}
                """,
                """
                {"type": "mine_head_size", "size": "LARGE"}
                """,
                """
                {"type": "mine_head_size", "size": ""}
                """,
                """
                {"type": "mine_head_size", "size": null}
                """,
                """
                {"type": "mine_head_size", "size": 1}
                """)) {
            helper.assertTrue(CodecHelper.parse(CatalystRequirement.CODEC, CodecHelper.registries(helper), json)
                    .error().isPresent(), "Invalid size must fail decoding: " + json);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void combinedRequirementsAndCopiesDoNotConsumeSize(GameTestHelper helper) {
        var crs = CodecHelper.assertParses(helper, CatalystRequirementSet.CODEC, CodecHelper.registries(helper), """
                {"requirements": [
                  {"type": "mine_head_size", "size": "large"},
                  {"type": "mine_head_size", "size": "huge"},
                  {"type": "attachment", "attachment": "minecraft:stone", "count": 2}
                ]}
                """, "multiple size minimums and attachment requirement");
        var attachment = new AttachmentCatalyst(Blocks.STONE, 2);
        var large = MineHeadSizeCatalyst.fromSize(MineHeadSize.LARGE);
        var huge = MineHeadSizeCatalyst.fromSize(MineHeadSize.HUGE);
        helper.assertFalse(crs.isSatisfiableOrOptional(Set.of(large, attachment)), "Largest specified minimum applies");
        helper.assertFalse(crs.reserve(List.of(large, attachment), new CatalystReservations()), "Large cannot reserve huge");
        helper.assertFalse(crs.reserve(List.of(huge), new CatalystReservations()), "Size does not bypass other requirements");
        var catalysts = List.<Catalyst>of(huge, attachment);
        var reservations = new CatalystReservations();
        helper.assertTrue(crs.isSatisfiableOrOptional(Set.of(huge, attachment)), "All requirements are satisfied together");
        helper.assertTrue(crs.reserve(catalysts, reservations), "Huge satisfies both size minimums");
        var copy = reservations.copy();
        helper.assertTrue(reservations.consume(catalysts), "Original reservation consumes successfully");
        helper.assertTrue(copy.consume(catalysts), "Copied reservation consumes successfully");
        CodecHelper.assertValueEqual(helper, huge.size, MineHeadSize.HUGE, "Size is not consumed or modified");
        CodecHelper.assertValueEqual(helper, attachment.count, 2, "Attachment count is unchanged");
        helper.assertTrue(crs.reserve(catalysts, reservations), "Size can be reused by another operation");
        helper.succeed();
    }
}
