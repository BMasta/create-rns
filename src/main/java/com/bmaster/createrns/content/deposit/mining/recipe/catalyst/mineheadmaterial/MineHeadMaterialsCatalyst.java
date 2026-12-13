package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial;

import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlock;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlockEntity;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public class MineHeadMaterialsCatalyst extends Catalyst {

    public static @Nullable MineHeadMaterialsCatalyst fromContraption(BearingContraption contraption) {
        for (var info : contraption.getBlocks().values()) {
            var bs = info.state();
            if (!bs.is(RNSBlocks.MINE_HEAD.get())) continue;
            var tag = info.nbt();
            if (tag == null) return null;
            var materials = MineHeadBlockEntity.materialsFromNBT(contraption.entity.level().registryAccess(),
                    tag, bs.getValue(MineHeadBlock.SIZE));
            if (materials.isEmpty()) return null;
            return new MineHeadMaterialsCatalyst(materials);
        }
        return null;
    }

    public final Map<Block, Integer> materials;

    private MineHeadMaterialsCatalyst(Map<Block, Integer> materials) {
        this.materials = materials;
    }
}
