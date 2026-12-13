package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservation;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MineHeadSizeCatalystReservation extends CatalystReservation {
    public static final MineHeadSizeCatalystReservation INSTANCE = new MineHeadSizeCatalystReservation();

    @Override
    public CatalystReservation copy() {
        return INSTANCE;
    }

    @Override
    public boolean consume(Collection<Catalyst> catalysts) {
        return true;
    }

    private MineHeadSizeCatalystReservation() {
    }
}
