package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.content.deposit.claiming.IClaimerHolderBE;
import com.bmaster.createrns.content.deposit.claiming.IDepositClaimer;

public interface IMinerHolderBE extends IClaimerHolderBE {
    IDepositMiner getMiner();

    @Override
    default IDepositClaimer getClaimer() {
        return getMiner();
    }
}
