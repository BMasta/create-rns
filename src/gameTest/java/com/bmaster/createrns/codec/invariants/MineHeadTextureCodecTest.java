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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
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
        var parsed = CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow();
        var textures = parsed.mineHeadTexture.orElseThrow();
        helper.assertValueEqual(textures.blendMode(), BlendMode.NORMAL, "Missing blend mode defaults to normal");
        for (var size : MineHeadSize.values()) {
            helper.assertValueEqual(textures.forSize(size),
                    new TextureLayer(CreateRNS.asResource("block/test_" + size.getSerializedName()), BlendMode.NORMAL),
                    "Texture for " + size);
            var missing = json.deepCopy();
            missing.getAsJsonObject("mine_head_texture").remove(size.getSerializedName());
            helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, missing).error().isPresent(),
                    "A present texture field requires " + size);
        }
        var encoded = CatalystRequirementSet.CODEC.encodeStart(ops, parsed).getOrThrow();
        helper.assertValueEqual(encoded.getAsJsonObject().get("mine_head_texture"), json.get("mine_head_texture"),
                "Texture IDs survive encoding");
        var restored = CatalystRequirementSet.CODEC.parse(ops, encoded).getOrThrow();
        helper.assertValueEqual(restored.mineHeadTexture, parsed.mineHeadTexture, "Texture codec round trip");

        var invalid = json.deepCopy();
        invalid.getAsJsonObject("mine_head_texture").addProperty("small", "INVALID TEXTURE");
        helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, invalid).error().isPresent(), "Invalid sprite IDs fail");
        json.remove("mine_head_texture");
        helper.assertTrue(CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow().mineHeadTexture.isEmpty(),
                "Existing catalysts need no texture field");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void textureBlendModesRoundTripAndRejectUnknownNames(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        for (var mode : BlendMode.values()) {
            var json = CodecHelper.parseJson(CATALYST_JSON).getAsJsonObject();
            json.getAsJsonObject("mine_head_texture").addProperty("blend_mode", mode.getSerializedName());
            var catalyst = CatalystRequirementSet.CODEC.parse(ops, json).getOrThrow();
            var encoded = CatalystRequirementSet.CODEC.encodeStart(ops, catalyst).getOrThrow();
            var restored = CatalystRequirementSet.CODEC.parse(ops, encoded).getOrThrow().mineHeadTexture.orElseThrow();
            helper.assertValueEqual(restored.blendMode(), mode, "Blend mode survives codec round trip");
            for (var size : MineHeadSize.values()) {
                var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                        RNSBlocks.MINE_HEAD.getDefaultState().setValue(MineHeadBlock.SIZE, size));
                var registry = new MappedRegistry<>(CatalystRequirementSet.REGISTRY_KEY, Lifecycle.stable());
                var holder = Registry.registerForHolder(registry, CreateRNS.asResource("test_blend"), catalyst);
                mineHead.updateActiveTextures(List.of(holder));
                helper.assertValueEqual(mineHead.activeTextures,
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
            var catalyst = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper), json).getOrThrow();
            catalysts.add(Registry.registerForHolder(registry, CreateRNS.asResource(name), catalyst));
        }
        for (var size : MineHeadSize.values()) {
            var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                    RNSBlocks.MINE_HEAD.getDefaultState().setValue(MineHeadBlock.SIZE, size));
            var expected = List.of("b_tie", "a_tie", "z_priority").stream()
                    .map(name -> new TextureLayer(CreateRNS.asResource("block/" + name + "_" + size.getSerializedName()),
                            name.equals("a_tie") ? BlendMode.OVERLAY : BlendMode.NORMAL)).toList();
            mineHead.updateActiveTextures(catalysts);
            helper.assertValueEqual(mineHead.activeTextures, expected,
                    "All overlays are retained, with the lowest priority and smallest ID on top");
            mineHead.updateActiveTextures(catalysts.reversed());
            helper.assertValueEqual(mineHead.activeTextures, expected,
                    "Layer order does not depend on the input order");
            mineHead.updateActiveTextures(catalysts.subList(1, 4));
            helper.assertValueEqual(mineHead.activeTextures,
                    expected.subList(0, 2), "Deactivating a catalyst removes only its overlay");
            var repeated = new ArrayList<>(catalysts);
            repeated.add(catalysts.getFirst());
            mineHead.updateActiveTextures(repeated);
            helper.assertValueEqual(mineHead.activeTextures, expected,
                    "A catalyst active for multiple deposits contributes only one overlay");
            mineHead.updateActiveTextures(List.of(catalysts.getLast()));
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
                CodecHelper.parseJson(CATALYST_JSON)).getOrThrow();
        var second = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper),
                CodecHelper.parseJson(CATALYST_JSON)).getOrThrow();
        var holders = List.of(
                Registry.registerForHolder(registry, CreateRNS.asResource("first"), first),
                Registry.registerForHolder(registry, CreateRNS.asResource("second"), second));
        var texture = new TextureLayer(CreateRNS.asResource("block/test_small"), BlendMode.NORMAL);
        var mineHead = new MineHeadBlockEntity(RNSBlockEntities.MINE_HEAD.get(), BlockPos.ZERO,
                RNSBlocks.MINE_HEAD.getDefaultState());
        mineHead.updateActiveTextures(new ArrayList<>(holders));
        helper.assertValueEqual(mineHead.activeTextures,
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
                """, "overclock recipe");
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
            client.deserializeNBT(access, server.serializeNBT(access));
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
                    helper.assertValueEqual(mineHead.activeTextures, List.of(new TextureLayer(texture, BlendMode.OVERLAY)),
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
        helper.assertValueEqual(Utils.blendColors(red, 0x0000ff00), red, "Transparent overlay preserves the base");
        helper.assertValueEqual(Utils.blendColors(halfGreen, red), red, "Opaque overlay replaces the base");
        helper.assertValueEqual(Utils.blendColors(0x00000000, halfGreen), halfGreen,
                "Transparent base preserves the overlay's color and alpha");
        helper.assertValueEqual(Utils.blendColors(red, halfGreen), 0xff00807f,
                "Partial alpha blends with an opaque base");
        helper.assertValueEqual(Utils.blendColors(halfGreen, halfBlue), 0xc0aa5500,
                "Two translucent layers preserve combined alpha and unpremultiplied color");
        helper.assertValueEqual(Utils.blendColors(Utils.blendColors(red, halfGreen), halfBlue), 0xff80403f,
                "The last overlay is on top");
        helper.assertValueEqual(Utils.blendColors(Utils.blendColors(red, halfBlue), halfGreen), 0xff40803f,
                "Reversing overlays changes the result");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void overlayBlendPreservesShadingAndRespectsBothAlphas(GameTestHelper helper) {
        helper.assertValueEqual(Utils.blendColors(0xff404040, 0xffc0c0c0, BlendMode.OVERLAY), 0xff606060,
                "Dark background channels use multiply");
        helper.assertValueEqual(Utils.blendColors(0xffc0c0c0, 0xff404040, BlendMode.OVERLAY), 0xffa1a1a1,
                "Light background channels use screen, so swapping layers changes the result");
        helper.assertValueEqual(Utils.blendColors(0xffc08040, 0xff40c0c0, BlendMode.OVERLAY), 0xffa1c060,
                "The blend formula is chosen independently for each color channel");
        helper.assertValueEqual(Utils.blendColors(0xff404040, 0x80c0c0c0, BlendMode.OVERLAY), 0xff505050,
                "Foreground opacity weakens the overlay effect");
        helper.assertValueEqual(Utils.blendColors(0x80404040, 0x80c0c0c0, BlendMode.OVERLAY), 0xc0757575,
                "Translucent backgrounds blend only their covered portion");
        helper.assertValueEqual(Utils.blendColors(0x00404040, 0x80c0c0c0, BlendMode.OVERLAY), 0x80c0c0c0,
                "A transparent background leaves the foreground unchanged");
        helper.assertValueEqual(Utils.blendColors(0x80404040, 0x00c0c0c0, BlendMode.OVERLAY), 0x80404040,
                "A transparent foreground leaves the background unchanged");
        for (int value = 0; value < 256; value++) {
            int gray = 0xff000000 | value << 16 | value << 8 | value;
            helper.assertValueEqual(Utils.blendColors(gray, 0xff808080, BlendMode.OVERLAY), gray,
                    "Mid-gray is neutral across both branches of the overlay formula");
        }
        int normalFirst = Utils.blendColors(0xff404040, 0x80c0c0c0, BlendMode.NORMAL);
        int overlayFirst = Utils.blendColors(0xff404040, 0xffc0c0c0, BlendMode.OVERLAY);
        helper.assertValueEqual(Utils.blendColors(normalFirst, 0xffc0c0c0, BlendMode.OVERLAY), 0xffc0c0c0,
                "Overlay blends against the accumulated composite");
        helper.assertValueEqual(Utils.blendColors(overlayFirst, 0x80c0c0c0, BlendMode.NORMAL), 0xff909090,
                "Normal and overlay layers preserve their configured order");
        helper.succeed();
    }
}
