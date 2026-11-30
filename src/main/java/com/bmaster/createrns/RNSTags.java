package com.bmaster.createrns;

import com.tterrag.registrate.providers.ProviderType;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSTags {
    public static class RNSBlockTags {
        public static final TagKey<Block> DEPOSIT_BLOCKS = TagKey.create(Registries.BLOCK,
                CreateRNS.asResource("deposit_blocks"));
        public static final TagKey<Block> MINER_ATTACHMENTS = TagKey.create(Registries.BLOCK,
                CreateRNS.asResource("miner_attachments"));
        public static final TagKey<Block> RESONATOR_ATTACHMENTS = TagKey.create(Registries.BLOCK,
                CreateRNS.asResource("resonator_attachments"));
        public static final TagKey<Block> RES_BUFFER_ATTACHMENTS = TagKey.create(Registries.BLOCK,
                CreateRNS.asResource("resonance_buffer_attachments"));
        public static final TagKey<Block> MINE_HEAD_MATERIALS = TagKey.create(Registries.BLOCK,
                CreateRNS.asResource("mine_head_materials"));
    }

    public static class RNSStructureTags {
        public static final TagKey<Structure> DEPOSITS =
                TagKey.create(Registries.STRUCTURE, CreateRNS.asResource("deposits"));
    }

    @SuppressWarnings("EmptyMethod")
    public static void register() {
        CreateRNS.REGISTRATE.addDataGenerator(ProviderType.BLOCK_TAGS, provider -> {
            provider.addTag(RNSBlockTags.DEPOSIT_BLOCKS);
            provider.addTag(RNSBlockTags.MINER_ATTACHMENTS);
            provider.addTag(RNSBlockTags.RESONATOR_ATTACHMENTS);
            provider.addTag(RNSBlockTags.RES_BUFFER_ATTACHMENTS);
            provider.addTag(RNSBlockTags.MINE_HEAD_MATERIALS)
                    .add(Blocks.IRON_BLOCK)
                    .add(Blocks.GOLD_BLOCK)
                    .add(Blocks.DIAMOND_BLOCK);
        });
    }
}
