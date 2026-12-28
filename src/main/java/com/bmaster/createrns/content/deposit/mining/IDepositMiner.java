package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.content.deposit.claiming.IDepositClaimer;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;

import javax.annotation.Nullable;
import java.util.Set;

public interface IDepositMiner extends IDepositClaimer {
    @Nullable
    MinerSpec getSpec();

    @Nullable MiningProcess getProcess();

    @Nullable Set<Catalyst> getCatalysts();

    MiningStats getStats();

    boolean isMining();

    int getCurrentProgressIncrement();

    record MinerSpec(
            OperatingDimensions miningDimensions,
            DetectionDimensions crossSublevelMiningDimensions,
            double miningSpeed
    ) {}
}
