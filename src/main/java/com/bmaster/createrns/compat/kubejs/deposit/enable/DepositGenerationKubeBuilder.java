package com.bmaster.createrns.compat.kubejs.deposit.enable;

import com.bmaster.createrns.compat.kubejs.util.JSMethod;
import com.bmaster.createrns.compat.kubejs.util.StartupKubeBuilder;
import com.bmaster.createrns.content.deposit.worldgen.ManualDepositPlacement;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class DepositGenerationKubeBuilder extends StartupKubeBuilder {
    private final List<ManualDepositPlacement> placements = new ArrayList<>();
    private @Nullable Integer weight;
    private boolean worldgen;

    DepositGenerationKubeBuilder() {
        super("rnsEnableDeposits", "deposit");
    }

    @Info("Enables random world generation (weight must be configured on the structure itself).")
    @JSMethod
    public DepositGenerationKubeBuilder enableWorldgen() {
        worldgen = true;
        return this;
    }

    @Info("Enables random generation with the specified weight.")
    @JSMethod
    public DepositGenerationKubeBuilder enableWorldgen(int weight) {
        if (weight <= 0) {
            error("Structure set weight must be positive", true);
            return this;
        }
        this.weight = weight;
        worldgen = true;
        return this;
    }

    @Info("Adds a deposit centered at these X/Z coordinates.")
    @JSMethod
    public DepositGenerationKubeBuilder at(int x, int z) {
        return at(x, z, null);
    }

    @Info("Adds a deposit centered at these block X/Z coordinates using a specific NBT template.")
    @JSMethod
    public DepositGenerationKubeBuilder at(int x, int z, @Nullable String template) {
        if (x < -ManualDepositPlacement.MAX_COORDINATE || x > ManualDepositPlacement.MAX_COORDINATE
                || z < -ManualDepositPlacement.MAX_COORDINATE || z > ManualDepositPlacement.MAX_COORDINATE) {
            error("Deposit coordinates are outside the world bounds", true);
            return this;
        }
        var placement = new ManualDepositPlacement(x, z,
                Optional.ofNullable(template).map(ResourceLocation::parse));
        if (placements.stream().anyMatch(existing -> existing.chunkPos().equals(placement.chunkPos()))) {
            error("Only one manual deposit of the same structure type is allowed per chunk: " + placement.chunkPos(), true);
            return this;
        }
        placements.add(placement);
        return this;
    }

    public boolean worldgen() {
        return worldgen;
    }

    public @Nullable Integer weight() {
        return weight;
    }

    public List<ManualDepositPlacement> placements() {
        return List.copyOf(placements);
    }

    @Override
    protected void assertValid() {}
}
