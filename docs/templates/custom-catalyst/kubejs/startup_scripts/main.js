StartupEvents.rnsCatalysts(event => {
  event.create('mymod:superheated_overclock')
    .displayName('Superheated Overclock')
    // A JEI tab with your description will be generated for the representative item.
    .representativeItem('minecraft:lava_bucket')
    .description('Describe how the catalyst can be achieved')
    // Multiply the chance of producing a yield by 1.5 while the catalyst is active.
    .chanceMultiplier(1.5)
    // Double the number of produced items while the catalyst is active.
    .countMultiplier(2)
    // The yield will not be disabled while the catalyst is not active.
    .optional()
    // Controls the order in which catalysts are displayed in the miner bearing tooltip and in JEI.
    // See the priorities for the default catalysts here:
    // src/main/resources/data/create_rns/create_rns/catalyst
    .displayPriority(1100)
    // Hides this catalyst in the miner bearing tooltip if the specified catalyst is also active.
    // Useful when having different tiers of catalysts.
//  .hideIfPresent('mymod:super_mega_heated_overclock')
    // Continuously plays the specified sound event when the catalyst is active.
    .playWhenActive('create_rns:mining_overclocked_accent')
    // Optional static textures overlaid onto the mine head texture.
    .mineHeadTexture('create_rns:block/mine_head_overclocked',
        'create_rns:block/mine_head_large_overclocked',
        'create_rns:block/mine_head_huge_overclocked',
        // Blend mode. Can be omitted.
        'overlay')
    // Consumes 40 mB of lava on every cycle.
    // Can be called multiple times to add more requirements.
    .fluid('minecraft:lava', 40)
    // Satisfied when at least 6 netherite blocks are attached to the mining contraption.
    // Can be called multiple times to add more requirements.
    // Referenced blocks or a tag are automatically added to #create_rns:miner_attachments.
    .attachment('minecraft:netherite_block', 6)
    // Requires mine head to be at least large (3x3 + mine head block).
    // One of: "small", "large", "huge".
    .mineHeadSize('large')
    // Satisfied when at least 5 iron or gold blocks are used as materials for the mine head.
    // Referenced blocks or a tag are automatically added to #create_rns:mine_head_materials.
    .mineHeadMaterial(['minecraft:iron_block', 'minecraft:gold_block'], 5)
})
