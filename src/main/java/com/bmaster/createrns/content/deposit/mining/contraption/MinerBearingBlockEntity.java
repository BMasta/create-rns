package com.bmaster.createrns.content.deposit.mining.contraption;

import com.bmaster.createrns.content.deposit.mining.IDepositMiner;
import com.bmaster.createrns.content.deposit.mining.IHaveAdaptiveGoggleInformation;
import com.bmaster.createrns.content.deposit.mining.IMinerHolderBE;
import com.bmaster.createrns.content.deposit.mining.behaviour.CrossSublevelLayerBreakingBehaviour;
import com.bmaster.createrns.util.GoggleTooltipModifiers;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.function.BiFunction;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MinerBearingBlockEntity extends MechanicalBearingBlockEntity
        implements IHaveAdaptiveGoggleInformation, IMinerHolderBE {
    public ContraptionMiningBehaviour miningBehaviour;
    public CrossSublevelLayerBreakingBehaviour crossSublevelLayerBreakingBehaviour;

    public MinerBearingBlockEntity(BlockEntityType<MinerBearingBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void assembleNextTick() {
        assembleNextTick = true;
    }

    @Override
    public void assemble() {
        assert level != null;
        if (!(level.getBlockState(worldPosition).getBlock() instanceof BearingBlock))
            return;

        var direction = getBlockState().getValue(BearingBlock.FACING);
        var contraption = new MinerContraption(false, direction);

        try {
            if (!contraption.assemble(level, worldPosition)) return;
            lastException = null;
        } catch (AssemblyException e) {
            lastException = e;
            sendData();
            return;
        }

        contraption.removeBlocksFromWorld(level, BlockPos.ZERO);
        movedContraption = ControlledContraptionEntity.create(level, this, contraption);
        BlockPos anchor = worldPosition.relative(direction);
        movedContraption.setPos(anchor.getX(), anchor.getY(), anchor.getZ());
        movedContraption.setRotationAxis(direction.getAxis());
        level.addFreshEntity(movedContraption);

        AllSoundEvents.CONTRAPTION_ASSEMBLE.playOnServer(level, worldPosition);

        running = true;
        angle = 0;
        miningBehaviour.stats.start();
        sendData();
        updateGeneratedRotation();

        if (running) miningBehaviour.refresh();
    }

    @Override
    public void disassemble() {
        super.disassemble();
        if (running) return;

        miningBehaviour.refresh();
        crossSublevelLayerBreakingBehaviour.reset();
        miningBehaviour.stats.reset();
        sendData();
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        miningBehaviour = new ContraptionMiningBehaviour(this);
        behaviours.add(miningBehaviour);
        crossSublevelLayerBreakingBehaviour = new CrossSublevelLayerBreakingBehaviour(this);
        behaviours.add(crossSublevelLayerBreakingBehaviour);
    }

    @Override
    public BlockEntity getTargetBlockEntity() {
        return this;
    }

    @Override
    public List<BiFunction<Context, List<Component>, Boolean>> getPrimarySections() {
        return List.of(GoggleTooltipModifiers::addMinerInfoToGoggleTooltip);
    }

    @Override
    public List<BiFunction<Context, List<Component>, Boolean>> getSecondarySections() {
        return List.of(GoggleTooltipModifiers::addRatesToGoggleTooltip, GoggleTooltipModifiers::addUsesToGoggleTooltip);
    }

    @Override
    public List<BiFunction<Context, List<Component>, Boolean>> getMandatoryBottomSections() {
        return List.of(GoggleTooltipModifiers::addKineticsToGoggleTooltip);
    }

    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        return IHaveAdaptiveGoggleInformation.super.addToGoggleTooltip(tooltip, isPlayerSneaking);
    }

    @Override
    public IDepositMiner getMiner() {
        return getBehaviour(ContraptionMiningBehaviour.BEHAVIOUR_TYPE);
    }
}


