/*
// Tweak deposit structure parameters. Deposit block cannot be changed.
StartupEvents.rnsDepositStructures(event => {
  event.tweak('create_rns:deposit_tin')
    .scannerIcon("some_mod:raw_tin")
    // common - iron, copper
    // uncommon - lead, nickel
    // rare - redstone, zinc
    .preset('overworld_rare')
    .preset('overworld_uncommon')
    .preset('overworld_common')
    .preset('nether_rare')
    .preset('nether_uncommon')
    .preset('nether_common')
    .biome("old_growth_birch_forest")
})
*/

StartupEvents.rnsEnableDeposits(event => {
  // Call overworld() without deposits to disable all overworld deposits.
  event.overworld()
    // Keep the deposits you want. Remove enableWorldgen() to disable worldgen while keeping deposits enabled.
    .deposit('create_rns:deposit_coal', d => d.enableWorldgen())
    // You can also pass weight to enableWorldgen().
    // Here, iron deposits will spawn twice as often as their default weight of 50 is overridden with 100.
    .deposit('create_rns:deposit_iron', d => d.enableWorldgen(100))
    // You can specify desired deposit locations manually.
    // Only one deposit per chunk is allowed.
    // Deposits will not spawn over void.
    // Nether has additional rules that may invalidate a position, so use it there at your own risk!
    .deposit('create_rns:deposit_copper', d => d
        .at(16, 48)
        .at(2000, 1600))
    // Worldgen can be combined with manual positions.
    .deposit('create_rns:deposit_zinc', d => d
        .at(32, 48)
        .at(2000, 1600)
        .enableWorldgen())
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
    .spacing(8)
    .separation(2)
})
