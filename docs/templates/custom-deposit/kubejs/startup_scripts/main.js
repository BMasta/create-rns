// Deposit blocks go here.
StartupEvents.registry('block', event => {
  event.create('mymod:netherite_deposit', 'create_rns:deposit')
    .displayName('Netherite Deposit')
})

// Deposit structures go here. Multiple structures can use the same block.
StartupEvents.rnsDepositStructures(event => {
  event.create('mymod:deposit_netherite')
    .block('mymod:netherite_deposit')
    .displayName('Netherite Deposit')
    .preset('nether_rare')
//    .preset('nether_uncommon')
//    .preset('nether_common')
//    .preset('overworld_rare')
//    .preset('overworld_uncommon')
//    .preset('overworld_common')
//    .preset('end_rare')
//    .preset('end_uncommon')
//    .preset('end_common')
    .scannerIcon('minecraft:netherite_scrap')
    .mapIcon('minecraft:ancient_debris')
})

StartupEvents.rnsEnableDeposits(event => {
  event.overworld()
    // Keep the deposits you want.
    .deposit('create_rns:deposit_coal', d => d.enableWorldgen())
    .deposit('create_rns:deposit_iron', d => d.enableWorldgen())
    .deposit('create_rns:deposit_copper', d => d.enableWorldgen())
    .deposit('create_rns:deposit_zinc', d => d.enableWorldgen())
    .deposit('create_rns:deposit_gold', d => d.enableWorldgen())
    .deposit('create_rns:deposit_lapis', d => d.enableWorldgen())
    .deposit('create_rns:deposit_redstone', d => d.enableWorldgen())
    .deposit('create_rns:deposit_tin', d => d.enableWorldgen())
    .deposit('create_rns:deposit_osmium', d => d.enableWorldgen())
    .deposit('create_rns:deposit_lead', d => d.enableWorldgen())
    .deposit('create_rns:deposit_nickel', d => d.enableWorldgen())
    .deposit('create_rns:deposit_silver', d => d.enableWorldgen())
    .deposit('create_rns:deposit_platinum', d => d.enableWorldgen())
    .deposit('create_rns:deposit_uranium', d => d.enableWorldgen())
    .deposit('create_rns:deposit_thorium', d => d.enableWorldgen())
    // Average distance between deposits in chunks
    .spacing(24)
    // Minimum distance between deposits in chunks
    .separation(4)

  event.nether()
    .deposit('create_rns:deposit_nether_gold', d => d.enableWorldgen())
    .deposit('create_rns:deposit_nether_quartz', d => d.enableWorldgen())
    .deposit('create_rns:deposit_nether_cobalt', d => d.enableWorldgen())
    .deposit('create_rns:deposit_nether_wolframite', d => d.enableWorldgen())
    .deposit('mymod:deposit_netherite', d => d.enableWorldgen())
    .spacing(8)
    .separation(2)

  // For a custom dimension (don't forget to remove it from the nether selection):
//  event.dimension('mymod:moon')
//    .biome('#mymod:lunar_biomes')
//    .biome('mymod:lunar_caves')
//    .deposit('mymod:deposit_netherite', d => d.enableWorldgen())
//    .jeiMiningTitle('Lunar Mining')
})
