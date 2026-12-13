package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize;

import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MineHeadSizeCatalyst extends Catalyst {
    public static MineHeadSizeCatalyst fromSize(MineHeadSize size) {
        return new MineHeadSizeCatalyst(size);
    }

    public final MineHeadSize size;

    private MineHeadSizeCatalyst(MineHeadSize size) {
        this.size = size;
    }
}
