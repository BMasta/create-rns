package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSDeposits;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystHandler;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystHandler.CatalystEffects;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.FluidCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.FluidCatalystRequirement;
import com.bmaster.createrns.util.CodecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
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
public class CatalystReservationGameTest {
    @GameTest(template = "empty16x16")
    public void emptyRollLeavesReservedFluidInTank(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "create_rns:iron_deposit_block",
                  "yields": [{"items": [{"item": "diamond"}], "catalysts": ["create_rns_test:water_count"]}]
                }
                """, "one item scaled below one by the active water catalyst").toRecipe(CreateRNS.asResource("test_catalyst_reservation"));
        var level = helper.getLevel();
        helper.assertTrue(recipe.initialize(level.registryAccess()), "Diamond yield resolves");
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, RNSDeposits.IRON_DEPOSIT.get());
        var tank = new FluidTank(1);
        tank.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE);
        var process = new InnerProcess(level, List.of(helper.absolutePos(pos)), recipe, 1, Set.of(new FluidCatalyst(tank)));
        process.advance(1);

        helper.assertTrue(process.collect(new MiningStats()).isEmpty(), "A scaled count of zero produces no items");
        CodecHelper.assertValueEqual(helper, process.catalystHandler.getCurrentCatalystEffects(0).countMult(), 0.58d,
                "The water catalyst applied to the roll");
        CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 1, "An empty mining operation leaves its reserved water available");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void reservationsDistinguishFluidTagsAndCombineMatchingTanks(GameTestHelper helper) {
        var plain = new FluidStack(Fluids.WATER, 1);
        var named = plain.copy();
        named.getOrCreateTag().putString("name", "Test water");
        var first = new FluidTank(1);
        var second = new FluidTank(1);
        var third = new FluidTank(1);
        first.fill(named.copy(), FluidAction.EXECUTE);
        second.fill(plain.copy(), FluidAction.EXECUTE);
        third.fill(named.copy(), FluidAction.EXECUTE);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(first), new FluidCatalyst(second), new FluidCatalyst(third));

        var reservations = new CatalystReservations();
        var namedRequirement = new FluidCatalystRequirement(new FluidStack(named, 2));
        helper.assertTrue(namedRequirement.reserve(catalysts, reservations), "Matching water spans two tanks");
        helper.assertFalse(new FluidCatalystRequirement(named).reserve(catalysts, reservations),
                "Plain water cannot pay for another unit of named water");
        helper.assertTrue(new FluidCatalystRequirement(plain).reserve(catalysts, reservations),
                "Plain water has its own reservation");
        CodecHelper.assertValueEqual(helper, first.getFluidAmount() + second.getFluidAmount() + third.getFluidAmount(), 3,
                "Planning leaves all three units in their tanks");
        helper.assertTrue(reservations.consume(catalysts), "Both fluid variants can be consumed together");
        helper.assertTrue(first.isEmpty() && second.isEmpty() && third.isEmpty(), "Every reserved unit was drained");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void earlierOptionalCatalystTakesPriorityAndSharedIdsArePaidOnce(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "minecraft:stone",
                  "yields": [
                    {"items": [{"item": "diamond"}], "catalysts": ["create_rns_test:water_count", "create_rns_test:water_count"]},
                    {"items": [{"item": "iron_ingot"}], "catalysts": ["create_rns_test:required_water"]},
                    {"items": [{"item": "emerald"}], "catalysts": ["create_rns_test:water_count"]}
                  ]
                }
                """, "yields competing for the last water").toRecipe(CreateRNS.asResource("test_catalyst_reservation"));
        var tank = new FluidTank(1);
        tank.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE);
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe should initialize");
        var handler = new CatalystHandler(recipe, Set.of(new FluidCatalyst(tank)));
        var reservations = new CatalystReservations();
        var effects = handler.reserve(reservations);
        CodecHelper.assertValueEqual(helper, effects.get(0).countMult(), 0.58d, "Duplicate ID applies the multiplier once");
        CodecHelper.assertValueEqual(helper, effects.get(1), CatalystEffects.DISABLE, "Later required water is unavailable");
        CodecHelper.assertValueEqual(helper, effects.get(2), effects.get(0), "Later yield reuses the active catalyst");
        CodecHelper.assertValueEqual(helper, handler.getCurrentActiveCRSes(), Set.of(ResourceLocation.parse("create_rns_test:water_count")),
                "Only the earlier optional catalyst is active");
        CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 1, "Planning preserves the last unit");
        helper.assertTrue(handler.consume(reservations), "One unit pays for the shared catalyst");
        helper.assertTrue(tank.isEmpty(), "Exactly the reserved water was consumed");

        var next = handler.reserve(new CatalystReservations());
        CodecHelper.assertValueEqual(helper, next.get(0), new CatalystEffects(1f, 1d), "Optional yield still works with an empty tank");
        helper.assertTrue(handler.getCurrentActiveCRSes().isEmpty(), "New operation clears earlier active catalysts");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void failedYieldReleasesPartialFluidReservations(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "minecraft:stone",
                  "yields": [
                    {"items": [{"item": "diamond"}], "catalysts": ["create_rns_test:required_water", "create_rns_test:required_water_and_lava"]},
                    {"items": [{"item": "emerald"}], "catalysts": ["create_rns_test:required_water", "create_rns_test:water_count"]}
                  ]
                }
                """, "unavailable lava after reserving water").toRecipe(CreateRNS.asResource("test_catalyst_reservation"));
        var tank = new FluidTank(2);
        tank.fill(new FluidStack(Fluids.WATER, 2), FluidAction.EXECUTE);
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()), "Recipe should initialize");
        var handler = new CatalystHandler(recipe, Set.of(new FluidCatalyst(tank)));
        var reservations = new CatalystReservations();
        var effects = handler.reserve(reservations);
        CodecHelper.assertValueEqual(helper, effects.get(0), CatalystEffects.DISABLE, "Missing required lava disables the first yield");
        CodecHelper.assertValueEqual(helper, effects.get(1), new CatalystEffects(1f, 0.58d),
                "Both units of water remain available for the second yield");
        CodecHelper.assertValueEqual(helper, tank.getFluidAmount(), 2, "Failed and successful reservations leave the tank intact");
        helper.assertTrue(handler.consume(reservations), "Distinct catalysts can spend the exact combined balance");
        helper.assertTrue(tank.isEmpty(), "Two distinct water reservations are both paid");
        helper.succeed();
    }
}
