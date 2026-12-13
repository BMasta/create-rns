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
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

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
        var yield = Yield.CODEC.parse(ops, json).getOrThrow();
        helper.assertValueEqual(Yield.CODEC.encodeStart(ops, yield).getOrThrow(), json,
                "JSON preserves interleaved order and unresolved selectors");

        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        try {
            Yield.STREAM_CODEC.encode(buffer, yield);
            var restored = Yield.STREAM_CODEC.decode(buffer);
            helper.assertValueEqual(buffer.readableBytes(), 0, "Entire mixed list is decoded");
            helper.assertValueEqual(Yield.CODEC.encodeStart(ops, restored).getOrThrow(), json,
                    "Network preserves fallback lists, quantities and compatibility flags");
            helper.assertTrue(restored.initialize(helper.getLevel().registryAccess()), "Both resource types resolve");
            helper.assertTrue(restored.options.getFirst().resource().isFluid(), "Fluid remains first after initialization");
            helper.assertTrue(restored.options.get(1).resource().isItem(), "Item remains second after initialization");
            helper.assertValueEqual(restored.options.get(2).scaledQuantity(2d), Integer.MAX_VALUE, "Fluid amount caps safely");
            helper.assertValueEqual(restored.options.getLast().scaledQuantity(2d), 99, "Item count retains its separate cap");
            var zero = new LegacyRandomSource(0L) {
                @Override
                public float nextFloat() {
                    return 0f;
                }
            };
            helper.assertTrue(restored.roll(zero, new CatalystEffects(1f, 1d)).orElseThrow().isFluid(),
                    "Selection follows the original mixed order");
            helper.assertValueEqual(restored.getTotalWeight(), 7L, "Weights include both resource types");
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
        helper.assertValueEqual(quantities.size(), 2, "Equal wrappers group together without mixing resource types");
        helper.assertValueEqual(quantities.get(Resource.of(Items.DIAMOND)), 5, "Repeated item key is found");
        helper.assertValueEqual(quantities.get(Resource.of(Fluids.WATER)), 750, "Repeated fluid key is found");
        helper.assertTrue(Resource.of(Items.DIAMOND).stack(2).item().orElseThrow().is(Items.DIAMOND),
                "Item resource creates an item stack");
        helper.assertValueEqual(Resource.of(Fluids.WATER).stack(250).fluid().orElseThrow().getAmount(), 250,
                "Fluid resource creates a fluid stack with mB quantity");
        helper.succeed();
    }
}
