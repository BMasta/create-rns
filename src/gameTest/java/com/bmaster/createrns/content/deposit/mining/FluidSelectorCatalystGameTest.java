package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementType;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystRequirement;
import com.bmaster.createrns.util.CodecHelper;
import com.simibubi.create.foundation.fluid.CombinedTankWrapper;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class FluidSelectorCatalystGameTest {
    @GameTest(template = "empty16x16")
    public void fluidAlternativesCombineAmountsAndConsumeOnlyThePlan(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, CodecHelper.registries(helper), """
                {"type": "fluid", "fluid": ["minecraft:water", "minecraft:lava"], "amount": 90}
                """, "fluid alternatives");
        var water = new FluidTank(100);
        var lava = new FluidTank(100);
        water.fill(new FluidStack(Fluids.WATER, 40), FluidAction.EXECUTE);
        lava.fill(new FluidStack(Fluids.LAVA, 60), FluidAction.EXECUTE);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(water), new FluidCatalyst(lava));
        var reservations = new CatalystReservations();
        helper.assertTrue(requirement.reserve(catalysts, reservations), "Different fluids jointly satisfy the amount");
        helper.assertValueEqual(water.getFluidAmount() + lava.getFluidAmount(), 100, "Reservation does not drain tanks");
        helper.assertTrue(reservations.consume(catalysts), "Reserved combination can be consumed");
        helper.assertValueEqual(water.getFluidAmount(), 0, "First listed fluid is used first");
        helper.assertValueEqual(lava.getFluidAmount(), 10, "Only the remaining amount is taken from the second fluid");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void combinedHandlerDoesNotDoubleCountVariantsAndConsumesOnlyReservations(GameTestHelper helper) {
        var water = new FluidStack(Fluids.WATER, 40);
        var namedWater = water.copyWithAmount(20);
        namedWater.set(DataComponents.CUSTOM_NAME, Component.literal("Catalyst fuel"));
        var lava = new FluidStack(Fluids.LAVA, 60);
        var firstWaterTank = new FluidTank(100);
        var secondWaterTank = new FluidTank(100);
        var namedWaterTank = new FluidTank(100);
        var lavaTank = new FluidTank(100);
        firstWaterTank.fill(water, FluidAction.EXECUTE);
        secondWaterTank.fill(water.copyWithAmount(30), FluidAction.EXECUTE);
        namedWaterTank.fill(namedWater, FluidAction.EXECUTE);
        lavaTank.fill(lava, FluidAction.EXECUTE);

        // All four tanks are accessed through one handler, as they are on a mining contraption.
        var handler = new CombinedTankWrapper(firstWaterTank, secondWaterTank, namedWaterTank, lavaTank);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(handler));
        var reservations = new CatalystReservations();
        var fluids = HolderSet.direct(water.getFluidHolder(), lava.getFluidHolder());
        helper.assertTrue(new FluidCatalystRequirement(water.copyWithAmount(20)).reserve(catalysts, reservations),
                "An earlier requirement reserves 20 mB of water");
        helper.assertFalse(new FluidCatalystRequirement(fluids, 131).reserve(catalysts, reservations),
                "Only 130 mB remains; identical water in two tanks must not be counted twice");
        helper.assertTrue(new FluidCatalystRequirement(fluids, 110).reserve(catalysts, reservations),
                "Failed reservation leaves 70 mB of water and 40 mB of lava available for this requirement");

        helper.assertValueEqual(firstWaterTank.getFluidAmount(), 40, "First tank is unchanged by simulation");
        helper.assertValueEqual(secondWaterTank.getFluidAmount(), 30, "Duplicate variant tank is unchanged by simulation");
        helper.assertValueEqual(namedWaterTank.getFluidAmount(), 20, "Named variant is unchanged by simulation");
        helper.assertValueEqual(lavaTank.getFluidAmount(), 60, "Lava is unchanged by simulation");
        helper.assertTrue(reservations.consume(catalysts), "Combined handler consumes every reserved variant");
        helper.assertTrue(firstWaterTank.isEmpty() && secondWaterTank.isEmpty() && namedWaterTank.isEmpty(),
                "All 90 mB of water is consumed, including both identical stacks and the named variant");
        helper.assertValueEqual(lavaTank.getFluidAmount(), 20, "Only the reserved 40 mB of lava is consumed");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void fluidTagsCombineAmountsAcrossDifferentFluids(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, CodecHelper.registries(helper), """
                {"type": "fluid", "fluid": "#create_rns_test:catalyst_fluids", "amount": 100}
                """, "fluid tag");
        var water = new FluidTank(100);
        var lava = new FluidTank(100);
        water.fill(new FluidStack(Fluids.WATER, 40), FluidAction.EXECUTE);
        lava.fill(new FluidStack(Fluids.LAVA, 60), FluidAction.EXECUTE);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(water), new FluidCatalyst(lava));
        var reservations = new CatalystReservations();
        helper.assertTrue(requirement.reserve(catalysts, reservations), "Tag members can contribute together");
        helper.assertTrue(reservations.consume(catalysts), "Tag-backed reservation consumes successfully");
        helper.assertTrue(water.isEmpty() && lava.isEmpty(), "Exactly the combined amount is consumed");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void failedAlternativesDoNotLeakReservationsOrCountDuplicates(GameTestHelper helper) {
        var requirement = CodecHelper.assertParses(helper, CatalystRequirement.CODEC, CodecHelper.registries(helper), """
                {"type": "fluid", "fluid": ["minecraft:water", "minecraft:lava", "minecraft:water"], "amount": 100}
                """, "fluid alternatives with a duplicate");
        var water = new FluidTank(100);
        var lava = new FluidTank(100);
        water.fill(new FluidStack(Fluids.WATER, 50), FluidAction.EXECUTE);
        lava.fill(new FluidStack(Fluids.LAVA, 30), FluidAction.EXECUTE);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(water), new FluidCatalyst(lava));
        var reservations = new CatalystReservations();
        helper.assertTrue(new FluidCatalystRequirement(new FluidStack(Fluids.WATER, 10)).reserve(catalysts, reservations),
                "Earlier requirement reserves some water");
        helper.assertFalse(requirement.reserve(catalysts, reservations), "A duplicate fluid cannot supply additional resources");
        var state = reservations.getForType(CatalystRequirementType.FLUID);
        helper.assertValueEqual(state.getMatchingFluidStack(new FluidStack(Fluids.WATER, 1)).orElseThrow().getAmount(),
                10, "Failed requirement preserves the earlier reservation");
        helper.assertTrue(state.getMatchingFluidStack(new FluidStack(Fluids.LAVA, 1)).isEmpty(),
                "Failed requirement does not reserve part of its lava");
        helper.assertTrue(new FluidCatalystRequirement(new FluidStack(Fluids.WATER, 40)).reserve(catalysts, reservations),
                "All remaining water is still available");
        helper.assertTrue(new FluidCatalystRequirement(new FluidStack(Fluids.LAVA, 30)).reserve(catalysts, reservations),
                "All lava is still available");
        helper.assertTrue(reservations.consume(catalysts), "Only successful reservations are consumed");
        helper.assertTrue(water.isEmpty() && lava.isEmpty(), "Successful reservations use the exact balance");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void alternativesAcceptAllComponentVariants(GameTestHelper helper) {
        var namedWater = new FluidStack(Fluids.WATER, 40);
        namedWater.set(DataComponents.CUSTOM_NAME, Component.literal("Catalyst fuel"));
        var namedLava = new FluidStack(Fluids.LAVA, 30);
        namedLava.set(DataComponents.CUSTOM_NAME, Component.literal("Catalyst fuel"));
        var water = new FluidTank(100);
        var plain = new FluidTank(100);
        var lava = new FluidTank(100);
        water.fill(namedWater, FluidAction.EXECUTE);
        plain.fill(new FluidStack(Fluids.LAVA, 60), FluidAction.EXECUTE);
        lava.fill(namedLava, FluidAction.EXECUTE);
        var requirement = new FluidCatalystRequirement(
                HolderSet.direct(namedWater.getFluidHolder(), namedLava.getFluidHolder()), 130);
        var encoded = CatalystRequirement.CODEC.encodeStart(CodecHelper.registries(helper), requirement).getOrThrow();
        helper.assertFalse(encoded.getAsJsonObject().has("components"), "Codec only describes fluid selectors and amount");
        var decoded = CatalystRequirement.CODEC.parse(CodecHelper.registries(helper), encoded).getOrThrow();
        var catalysts = List.<Catalyst>of(new FluidCatalyst(water), new FluidCatalyst(plain), new FluidCatalyst(lava));
        var reservations = new CatalystReservations();
        helper.assertTrue(decoded.reserve(catalysts, reservations), "All matching fluid variants contribute together");
        helper.assertValueEqual(water.getFluidAmount() + plain.getFluidAmount() + lava.getFluidAmount(), 130,
                "Reservation leaves the tanks untouched");
        helper.assertTrue(reservations.consume(catalysts), "Drain requests retain the actual components of each variant");
        helper.assertTrue(water.isEmpty() && lava.isEmpty() && plain.isEmpty(), "All variants are consumed");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void alternativesRespectTankExtractionRules(GameTestHelper helper) {
        var locked = new FluidTank(100) {
            @Override
            public FluidStack drain(FluidStack resource, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
        locked.fill(new FluidStack(Fluids.WATER, 100), FluidAction.EXECUTE);
        var requirement = new FluidCatalystRequirement(new FluidStack(Fluids.WATER, 1));
        helper.assertFalse(requirement.reserve(List.of(new FluidCatalyst(locked)), new CatalystReservations()),
                "Visible contents cannot be reserved when the handler denies extraction");
        helper.assertValueEqual(locked.getFluidAmount(), 100, "Denied extraction preserves the contents");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void accumulatedReservationsDoNotOverflow(GameTestHelper helper) {
        var tank = new FluidTank(Integer.MAX_VALUE);
        tank.fill(new FluidStack(Fluids.WATER, Integer.MAX_VALUE), FluidAction.EXECUTE);
        var catalysts = List.<Catalyst>of(new FluidCatalyst(tank));
        var reservations = new CatalystReservations();
        helper.assertTrue(new FluidCatalystRequirement(new FluidStack(Fluids.WATER, Integer.MAX_VALUE - 10))
                .reserve(catalysts, reservations), "Large initial reservation fits");
        helper.assertFalse(new FluidCatalystRequirement(new FluidStack(Fluids.WATER, 20))
                .reserve(catalysts, reservations), "Overflow must not make an oversized reservation succeed");
        helper.assertTrue(new FluidCatalystRequirement(new FluidStack(Fluids.WATER, 10))
                .reserve(catalysts, reservations), "Exact remaining capacity is reservable");
        helper.assertTrue(reservations.consume(catalysts), "Maximum representable reservation can be consumed");
        helper.assertTrue(tank.isEmpty(), "The tank is emptied exactly");
        helper.succeed();
    }
}
