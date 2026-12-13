package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.WeightedResourceStack;
import com.bmaster.createrns.content.deposit.mining.recipe.Yield;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.Resource;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class WeightedResourceStackCodecTest {
    @GameTest(template = "empty16x16")
    public void mixedOptionsRetainOrderAndFallbacksAcrossCodecs(GameTestHelper helper) {
        var json = JsonParser.parseString("""
                {"options":[
                  {"fluid":["create_rns:missing_fluid","#minecraft:water"],"amount":250,"weight":3,"compat":true},
                  {"item":["create_rns:missing_item","#minecraft:planks"],"count":4,"weight":2,"compat":true},
                  {"fluid":"minecraft:lava","amount":2147483647},
                  {"item":"minecraft:diamond","count":99}]}
                """);
        var ops = CodecHelper.registries(helper);
        var yield = Yield.CODEC.parse(ops, json).result().orElseThrow();
        CodecHelper.assertValueEqual(helper, Yield.CODEC.encodeStart(ops, yield).result().orElseThrow(), json,
                "JSON preserves interleaved order and unresolved selectors");

        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeNbt((CompoundTag) Yield.STREAM_CODEC.encodeStart(NbtOps.INSTANCE, yield).getOrThrow(false, helper::fail));
            var restored = Yield.STREAM_CODEC.parse(NbtOps.INSTANCE, buffer.readNbt()).getOrThrow(false, helper::fail);
            CodecHelper.assertValueEqual(helper, buffer.readableBytes(), 0, "Entire mixed list is decoded");
            CodecHelper.assertValueEqual(helper, Yield.CODEC.encodeStart(ops, restored).result().orElseThrow(), json,
                    "Network preserves fallback lists, quantities and compatibility flags");
            helper.assertTrue(restored.initialize(helper.getLevel().registryAccess()), "Both resource types resolve");
            helper.assertTrue(restored.options.get(0).resource().isFluid(), "Fluid remains first after initialization");
            helper.assertTrue(restored.options.get(1).resource().isItem(), "Item remains second after initialization");
            CodecHelper.assertValueEqual(helper, restored.options.get(2).scaledQuantity(2d), Integer.MAX_VALUE, "Fluid amount caps safely");
            CodecHelper.assertValueEqual(helper, restored.options.get(restored.options.size() - 1).scaledQuantity(2d), 99, "Item count retains its separate cap");
            var zero = new LegacyRandomSource(0L) {
                @Override
                public float nextFloat() {
                    return 0f;
                }
            };
            helper.assertTrue(restored.roll(zero, new CatalystEffects(1f, 1d)).orElseThrow().isFluid(),
                    "Selection follows the original mixed order");
            CodecHelper.assertValueEqual(helper, restored.getTotalWeight(), 7L, "Weights include both resource types");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unifiedCodecRetainsTypedQuantityValidation(GameTestHelper helper) {
        for (var json : List.of(
                "{\"item\":\"minecraft:diamond\",\"count\":100}",
                "{\"fluid\":\"minecraft:water\",\"amount\":0}",
                "{\"fluid\":\"minecraft:water\"}",
                "{\"item\":\"minecraft:diamond\",\"weight\":0}")) {
            helper.assertTrue(WeightedResourceStack.CODEC.parse(CodecHelper.json(), JsonParser.parseString(json))
                    .error().isPresent(), "Reject invalid option: " + json);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void resourceIdentityWorksAsAnAggregationKey(GameTestHelper helper) {
        var quantities = new HashMap<Resource, Integer>();
        quantities.merge(Resource.of(Items.DIAMOND), 2, Integer::sum);
        quantities.merge(Resource.of(Items.DIAMOND), 3, Integer::sum);
        quantities.merge(Resource.of(Fluids.WATER), 250, Integer::sum);
        quantities.merge(Resource.of(Fluids.WATER), 500, Integer::sum);
        CodecHelper.assertValueEqual(helper, quantities.size(), 2, "Equal wrappers group together without mixing resource types");
        CodecHelper.assertValueEqual(helper, quantities.get(Resource.of(Items.DIAMOND)), 5, "Repeated item key is found");
        CodecHelper.assertValueEqual(helper, quantities.get(Resource.of(Fluids.WATER)), 750, "Repeated fluid key is found");
        helper.assertTrue(Resource.of(Items.DIAMOND).stack(2).item().orElseThrow().is(Items.DIAMOND),
                "Item resource creates an item stack");
        CodecHelper.assertValueEqual(helper, Resource.of(Fluids.WATER).stack(250).fluid().orElseThrow().getAmount(), 250,
                "Fluid resource creates a fluid stack with mB quantity");
        helper.succeed();
    }
}
