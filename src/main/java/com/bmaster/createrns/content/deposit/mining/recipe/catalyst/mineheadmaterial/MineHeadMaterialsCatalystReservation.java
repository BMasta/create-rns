package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservation;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MineHeadMaterialsCatalystReservation extends CatalystReservation {
    public static final MineHeadMaterialsCatalystReservation INSTANCE = new MineHeadMaterialsCatalystReservation();

    @Override
    public CatalystReservation copy() {
        return INSTANCE;
    }

    @Override
    public boolean consume(Collection<Catalyst> catalysts) {
        return true;
    }

    private MineHeadMaterialsCatalystReservation() {
    }
}
