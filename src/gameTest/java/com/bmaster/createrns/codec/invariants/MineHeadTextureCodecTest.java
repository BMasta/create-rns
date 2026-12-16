package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSBlockEntities;
import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlock;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlockEntity;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystHandler;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalyst;
import com.bmaster.createrns.util.BlendMode;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.TextureLayer;
import com.bmaster.createrns.util.Utils;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MineHeadTextureCodecTest {
    private static final String CATALYST_JSON = """
            {
              "mine_head_texture": {
                "small": "create_rns:block/test_small",
                "large": "create_rns:block/test_large",
                "huge": "create_rns:block/test_huge"
              },
              "requirements": [{"type": "fluid", "fluid": "minecraft:lava", "amount": 20}]
            }
            """;

    @GameTest(template = "empty16x16")
    public void textureFieldIsOptionalButRequiresEverySizeWhenPresent(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        var json = CodecHelper.parseJson(CATALYST_JSON).getAsJsonObject();
        var parsed = CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow(false, helper::fail);
        var textures = parsed.mineHeadTexture.orElseThrow();
        CodecHelper.assertValueEqual(helper, textures.blendMode(), BlendMode.NORMAL, "Missing blend mode defaults to normal");
        for (var size : MineHeadSize.values()) {
            CodecHelper.assertValueEqual(helper, textures.forSize(size),
                    new TextureLayer(CreateRNS.asResource("block/test_" + size.getSerializedName()), BlendMode.NORMAL),
                    "Texture for " + size);
            var missing = json.deepCopy();
            missing.getAsJsonObject("mine_head_texture").remove(size.getSerializedName());
            helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, missing).error().isPresent(),
                    "A present texture field requires " + size);
        }
        var encoded = CatalystRequirementSet.CODEC.encodeStart(ops, parsed).getOrThrow(false, helper::fail);
        CodecHelper.assertValueEqual(helper, encoded.getAsJsonObject().get("mine_head_texture"), json.get("mine_head_texture"),
                "Texture IDs survive encoding");
        var restored = CatalystRequirementSet.CODEC.parse(ops, encoded).getOrThrow(false, helper::fail);
        CodecHelper.assertValueEqual(helper, restored.mineHeadTexture, parsed.mineHeadTexture, "Texture codec round trip");

        var invalid = json.deepCopy();
        invalid.getAsJsonObject("mine_head_texture").addProperty("small", "INVALID TEXTURE");
        helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, invalid).error().isPresent(), "Invalid sprite IDs fail");
        json.remove("mine_head_texture");
        helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow(false, helper::fail).mineHeadTexture.isEmpty(),
                "Existing catalysts need no texture field");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void textureBlendModesRoundTripAndRejectUnknownNames(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        for (var mode : BlendMode.values()) {
            var json = CodecHelper.parseJson(CATALYST_JSON).getAsJsonObject();
            json.getAsJsonObject("mine_head_texture").addProperty("blend_mode", mode.getSerializedName());
            var catalyst = CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow(false, helper::fail);
            var synced = CatalystRequirementSet.STREAM_CODEC.encodeStart(ops, catalyst).getOrThrow(false, helper::fail);
            var client = CatalystRequirementSet.STREAM_CODEC.parse(ops, synced).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, client.mineHeadTexture, catalyst.mineHeadTexture,
                    "Catalyst sync retains texture IDs and blend mode");
            var encoded = CatalystRequirementSet.CODEC.encodeStart(ops, catalyst).getOrThrow(false, helper::fail);
            var restored = CatalystRequirementSet.CODEC.parse(ops, encoded).getOrThrow(false, helper::fail).mineHeadTexture.orElseThrow();
            CodecHelper.assertValueEqual(helper, restored.blendMode(), mode, "Blend mode survives codec round trip");
            for (var size : MineHeadSize.values()) {
                var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                        RNSBlocks.MINE_HEAD.getDefaultState().setValue(MineHeadBlock.SIZE, size));
                var registry = new MappedRegistry<>(CatalystRequirementSet.REGISTRY_KEY, Lifecycle.stable());
                var holder = Registry.registerForHolder(registry, CreateRNS.asResource("test_blend"), catalyst);
                mineHead.updateActiveTextures(List.of(holder));
                CodecHelper.assertValueEqual(helper, mineHead.activeTextures,
                        List.of(new TextureLayer(CreateRNS.asResource("block/test_" + size.getSerializedName()), mode)),
                        "Selected layer retains its texture and blend mode for " + size);
            }
        }
        for (var mode : List.of("multiply", "OVERLAY", "")) {
            var json = CodecHelper.parseJson(CATALYST_JSON).getAsJsonObject();
            json.getAsJsonObject("mine_head_texture").addProperty("blend_mode", mode);
            helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, json).error().isPresent(),
                    "Unknown blend mode must fail: " + mode);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void activeTextureLayersUsePriorityThenCatalystId(GameTestHelper helper) {
        var registry = new MappedRegistry<>(CatalystRequirementSet.REGISTRY_KEY, Lifecycle.stable());
        var catalysts = new ArrayList<Holder<CatalystRequirementSet>>();
        for (var name : List.of("z_priority", "b_tie", "a_tie", "no_texture")) {
            var json = CodecHelper.parseJson(CATALYST_JSON).getAsJsonObject();
            json.addProperty("display_priority", name.equals("z_priority") ? -1 : name.equals("no_texture") ? -2 : 0);
            if (name.equals("no_texture")) {
                json.remove("mine_head_texture");
            } else {
                json.getAsJsonObject("mine_head_texture").addProperty("blend_mode",
                        name.equals("a_tie") ? "overlay" : "normal");
                for (var size : MineHeadSize.values()) {
                    json.getAsJsonObject("mine_head_texture").addProperty(size.getSerializedName(),
                            CreateRNS.asResource("block/" + name + "_" + size.getSerializedName()).toString());
                }
            }
            var catalyst = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper), json).getOrThrow(false, helper::fail);
            catalysts.add(Registry.registerForHolder(registry, CreateRNS.asResource(name), catalyst));
        }
        for (var size : MineHeadSize.values()) {
            var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                    RNSBlocks.MINE_HEAD.getDefaultState().setValue(MineHeadBlock.SIZE, size));
            var expected = List.of("b_tie", "a_tie", "z_priority").stream()
                    .map(name -> new TextureLayer(CreateRNS.asResource("block/" + name + "_" + size.getSerializedName()),
                            name.equals("a_tie") ? BlendMode.OVERLAY : BlendMode.NORMAL)).toList();
            mineHead.updateActiveTextures(catalysts);
            CodecHelper.assertValueEqual(helper, mineHead.activeTextures, expected,
                    "All overlays are retained, with the lowest priority and smallest ID on top");
            var reversed = new ArrayList<>(catalysts);
            Collections.reverse(reversed);
            mineHead.updateActiveTextures(reversed);
            CodecHelper.assertValueEqual(helper, mineHead.activeTextures, expected,
                    "Layer order does not depend on the input order");
            mineHead.updateActiveTextures(catalysts.subList(1, 4));
            CodecHelper.assertValueEqual(helper, mineHead.activeTextures,
                    expected.subList(0, 2), "Deactivating a catalyst removes only its overlay");
            var repeated = new ArrayList<>(catalysts);
            repeated.add(catalysts.get(0));
            mineHead.updateActiveTextures(repeated);
            CodecHelper.assertValueEqual(helper, mineHead.activeTextures, expected,
                    "A catalyst active for multiple deposits contributes only one overlay");
            mineHead.updateActiveTextures(List.of(catalysts.get(catalysts.size() - 1)));
            helper.assertTrue(mineHead.activeTextures.isEmpty(),
                    "Textureless catalysts leave the default model intact");
            mineHead.updateActiveTextures(catalysts);
            mineHead.updateActiveTextures(List.of());
            helper.assertTrue(mineHead.activeTextures.isEmpty(),
                    "No active catalysts means the default model");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void differentCatalystsCanApplyTheSameOverlay(GameTestHelper helper) {
        var registry = new MappedRegistry<>(CatalystRequirementSet.REGISTRY_KEY, Lifecycle.stable());
        var first = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper),
                CodecHelper.parseJson(CATALYST_JSON)).getOrThrow(false, helper::fail);
        var second = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper),
                CodecHelper.parseJson(CATALYST_JSON)).getOrThrow(false, helper::fail);
        var holders = List.of(
                Registry.registerForHolder(registry, CreateRNS.asResource("first"), first),
                Registry.registerForHolder(registry, CreateRNS.asResource("second"), second));
        var texture = new TextureLayer(CreateRNS.asResource("block/test_small"), BlendMode.NORMAL);
        var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                RNSBlocks.MINE_HEAD.getDefaultState());
        mineHead.updateActiveTextures(new ArrayList<>(holders));
        CodecHelper.assertValueEqual(helper, mineHead.activeTextures,
                List.of(texture, texture), "Distinct catalysts using the same image still contribute separate layers");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void overclockTextureFollowsSyncedCatalystActivity(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "minecraft:stone",
                  "yields": [{"options": [{"item": "minecraft:diamond"}], "catalysts": ["create_rns:overclock"]}]
                }
                """, "overclock recipe").toRecipe(CreateRNS.asResource("test_overclock_texture"));
        helper.assertTrue(recipe.initialize(access), "Recipe initializes");
        var tank = new FluidTank(20);
        var server = new CatalystHandler(recipe, Set.of(new FluidCatalyst(tank)));
        var client = new CatalystHandler(recipe, Set.of());
        var mineHeads = new ArrayList<MineHeadBlockEntity>();
        for (var size : MineHeadSize.values()) {
            mineHeads.add(new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                    RNSBlocks.MINE_HEAD.getDefaultState().setValue(MineHeadBlock.SIZE, size)));
        }
        for (boolean active : List.of(false, true, false)) {
            if (active) tank.fill(new FluidStack(Fluids.LAVA, 20), FluidAction.EXECUTE);
            else tank.drain(20, FluidAction.EXECUTE);
            server.reserve(new CatalystReservations());
            client.deserializeNBT(server.serializeNBT());
            var activeCRSes = client.getCurrentActiveCRSes().stream().map(id -> CatalystRequirementSet.get(access, id)).toList();
            for (var mineHead : mineHeads) {
                mineHead.updateActiveTextures(activeCRSes);
                var size = mineHead.getBlockState().getValue(MineHeadBlock.SIZE);
                if (active) {
                    var texture = CreateRNS.asResource(switch (size) {
                        case SMALL -> "block/mine_head_overclocked";
                        case LARGE -> "block/mine_head_large_overclocked";
                        case HUGE -> "block/mine_head_huge_overclocked";
                    });
                    CodecHelper.assertValueEqual(helper, mineHead.activeTextures, List.of(new TextureLayer(texture, BlendMode.OVERLAY)),
                            "Synced overclock uses its texture for " + size);
                } else {
                    helper.assertTrue(mineHead.activeTextures.isEmpty(), "Inactive overclock restores the default texture");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void normalBlendingPreservesTransparencyAndLayerOrder(GameTestHelper helper) {
        // NativeImage pixels use ABGR; alpha is the highest byte.
        int red = 0xff0000ff;
        int halfGreen = 0x8000ff00;
        int halfBlue = 0x80ff0000;
        CodecHelper.assertValueEqual(helper, Utils.blendColors(red, 0x0000ff00), red, "Transparent overlay preserves the base");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(halfGreen, red), red, "Opaque overlay replaces the base");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0x00000000, halfGreen), halfGreen,
                "Transparent base preserves the overlay's color and alpha");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(red, halfGreen), 0xff00807f,
                "Partial alpha blends with an opaque base");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(halfGreen, halfBlue), 0xc0aa5500,
                "Two translucent layers preserve combined alpha and unpremultiplied color");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(Utils.blendColors(red, halfGreen), halfBlue), 0xff80403f,
                "The last overlay is on top");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(Utils.blendColors(red, halfBlue), halfGreen), 0xff40803f,
                "Reversing overlays changes the result");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void overlayBlendPreservesShadingAndRespectsBothAlphas(GameTestHelper helper) {
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0xff404040, 0xffc0c0c0, BlendMode.OVERLAY), 0xff606060,
                "Dark background channels use multiply");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0xffc0c0c0, 0xff404040, BlendMode.OVERLAY), 0xffa1a1a1,
                "Light background channels use screen, so swapping layers changes the result");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0xffc08040, 0xff40c0c0, BlendMode.OVERLAY), 0xffa1c060,
                "The blend formula is chosen independently for each color channel");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0xff404040, 0x80c0c0c0, BlendMode.OVERLAY), 0xff505050,
                "Foreground opacity weakens the overlay effect");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0x80404040, 0x80c0c0c0, BlendMode.OVERLAY), 0xc0757575,
                "Translucent backgrounds blend only their covered portion");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0x00404040, 0x80c0c0c0, BlendMode.OVERLAY), 0x80c0c0c0,
                "A transparent background leaves the foreground unchanged");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(0x80404040, 0x00c0c0c0, BlendMode.OVERLAY), 0x80404040,
                "A transparent foreground leaves the background unchanged");
        for (int value = 0; value < 256; value++) {
            int gray = 0xff000000 | value << 16 | value << 8 | value;
            CodecHelper.assertValueEqual(helper, Utils.blendColors(gray, 0xff808080, BlendMode.OVERLAY), gray,
                    "Mid-gray is neutral across both branches of the overlay formula");
        }
        int normalFirst = Utils.blendColors(0xff404040, 0x80c0c0c0, BlendMode.NORMAL);
        int overlayFirst = Utils.blendColors(0xff404040, 0xffc0c0c0, BlendMode.OVERLAY);
        CodecHelper.assertValueEqual(helper, Utils.blendColors(normalFirst, 0xffc0c0c0, BlendMode.OVERLAY), 0xffc0c0c0,
                "Overlay blends against the accumulated composite");
        CodecHelper.assertValueEqual(helper, Utils.blendColors(overlayFirst, 0x80c0c0c0, BlendMode.NORMAL), 0xff909090,
                "Normal and overlay layers preserve their configured order");
        helper.succeed();
    }
}
