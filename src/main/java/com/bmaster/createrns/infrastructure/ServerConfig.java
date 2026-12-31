package com.bmaster.createrns.infrastructure;

import com.bmaster.createrns.content.deposit.scanning.DepositScannerServerHandler;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.neoforged.neoforge.common.ModConfigSpec;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class ServerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue MINER_BEARING_STRESS_IMPACT = BUILDER
            .comment("""
                     Stress impact of the Miner Bearing per RPM.\
                    """)
            .defineInRange("minerBearingStressImpact", 32.0, 0.0, Double.MAX_VALUE);

    public static final ModConfigSpec.IntValue MINING_SPEED = BUILDER
            .comment("""
                     How many mining operations a miner with no attachments can complete in one hour,
                     at 256 RPM, with one deposit block claimed.\
                    """)
            .defineInRange("miningSpeed", 45, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue SMALL_MINING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a small Mine Head can claim deposit blocks. Radius of 2 results
                     in a 5x5 square mining area with the Mine Head in the middle.
                     Warning: active miners have to be reassembled to apply this setting.\
                    """)
            .defineInRange("smallMiningRadius", 2, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue LARGE_MINING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a large Mine Head can claim deposit blocks. Radius of 3 results
                     in a 7x7 square mining area with the Mine Head in the middle.
                     Warning: active miners have to be reassembled to apply this setting.\
                    """)
            .defineInRange("largeMiningRadius", 3, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue HUGE_MINING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a huge Mine Head can claim deposit blocks. Radius of 4 results
                     in a 9x9 square mining area with the Mine Head in the middle.
                     Warning: active miners have to be reassembled to apply this setting.\
                    """)
            .defineInRange("hugeMiningRadius", 4, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue MINING_DEPTH = BUILDER
            .comment("""
                     How many blocks deep can a miner claim deposit blocks.
                     Warning: active miners have to be reassembled to apply this setting.\
                    """)
            .defineInRange("miningDepth", 10, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.BooleanValue INFINITE_DEPOSITS = BUILDER
            .comment("""
                     Whether deposits never run out of resources.\
                    """)
            .define("infiniteDeposits", true);

    public static final ModConfigSpec.BooleanValue MOVABLE_DEPOSITS = BUILDER
            .comment("""
                     Whether deposits can be attached to a contraption or moved by a piston.\
                    """)
            .define("movableDeposits", false);

    public static final ModConfigSpec.IntValue MAX_SCAN_DISTANCE = BUILDER
            .comment("""
                     Maximum scanning distance of the Deposit Scanner in chunks.\
                    """)
            .defineInRange("maxScanDistance", DepositScannerServerHandler.DEFAULT_SEARCH_RADIUS_CHUNKS,
                    0, Integer.MAX_VALUE);

    public static final ModConfigSpec.BooleanValue SHOW_FOUND_DEPOSITS_ON_MAP = BUILDER
            .comment("""
                     Whether found deposits are displayed on the map when a map mod is installed.
                     Requires a world restart to apply.\
                    """)
            .worldRestart()
            .define("showFoundDepositsOnMap", true);

    public static final ModConfigSpec.BooleanValue MINE_HEAD_BREAKS_BLOCKS = BUILDER
            .comment("""
                     Whether Mine Heads can break regular blocks.
                     Only works for miners in secondary sublevels (requires Create Aeronautics).\
                    """)
            .define("mineHeadsBreakBlocks", true);

    public static final ModConfigSpec.DoubleValue SMALL_BREAKING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a small Mine Head can break regular blocks. Fractional values
                     are supported. Only works for miners in secondary sublevels (requires Create Aeronautics).\
                    """)
            .defineInRange("smallBreakingRadius", 1.0, 0.0, Double.MAX_VALUE);

    public static final ModConfigSpec.DoubleValue LARGE_BREAKING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a large Mine Head can break regular blocks. Fractional values
                     are supported. Only works for miners in secondary sublevels (requires Create Aeronautics).\
                    """)
            .defineInRange("largeBreakingRadius", 2.0, 0.0, Double.MAX_VALUE);

    public static final ModConfigSpec.DoubleValue HUGE_BREAKING_RADIUS = BUILDER
            .comment("""
                     Radius in which a miner with a huge Mine Head can break regular blocks. Fractional values
                     are supported. Only works for miners in secondary sublevels (requires Create Aeronautics).\
                    """)
            .defineInRange("hugeBreakingRadius", 3.0, 0.0, Double.MAX_VALUE);

    public static final ModConfigSpec SPEC = BUILDER.build();
}
