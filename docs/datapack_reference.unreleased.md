# Datapack Reference - UNRELEASED
## THIS DOCUMENT IS FOR AN UNRELEASED VERSION OF THE MOD
## GO TO THE MAIN PAGE AND SELECT THE RIGHT VERSION

## Notes
* You can look at the mod resources for reference. The manually-written resources are [here](../src/main/resources) and the auto-generated resource are [here](../src/generated/resources).
* Some resources are dynamically generated depending on the presence of other mods. Despite it being dynamic,
There are two examples you can look at: when no compatible mods are present ([here](../src/generated/builtin_packs/default)),
and when all compatible mods are present ([here](../src/generated/builtin_packs/with_compat)).

## Mining Recipe

Path: `data/create_rns/recipe/your_pack_tin_deposit_block.json`

See [default recipes](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/recipe) for reference.

Default mining recipes shipped by the mod are authored in code and emitted into the mod's main built-in datapack.
The runtime format is still the same JSON shown below, and datapacks can override the recipe by providing a file with the same recipe id.

```json5
{
  "type": "create_rns:mining",
  // Required. Recipes whose block is not tagged with #create_rns:deposit_blocks are rejected.
  // Only one recipe with the same deposit block and dimension is allowed.
  "deposit_block": "your_pack:tin_deposit_block",
  // Optional (default "minecraft:overworld")
  // This recipe will be prioritized by deposits in specified dimension.
  // Additionally, it will show in a special dimension-specific tab in JEI.
  "dimension": "minecraft:the_nether",
  // Optional (default minecraft:air).
  // When finite deposits are enabled and the deposit block runs out of resources, it will be
  // replaced with this block. This block does not have to be tagged as a deposit block.
  "replace_when_depleted": "create_rns:depleted_deposit_block",
  // Optional (default infinite).
  // When finite deposits are enabled, how many times can a miner mine this block
  // before it gets depleted.
  "durability": {
    // How many resources will be assigned to center blocks on average.
    "core": 120000,
    // How many resources will be assigned to outer blocks on average.
    "edge": 45000,
    // How much can the value deviate from the average. 0.2 is 20%.
    "random_spread": 0.2
  },
  // Each yield has a chance of being successful every time a miner finishes mining.
  // When a yield succeeds, one item stack or fluid stack is selected from its combined weighted pool.
  "yields": [
    // Yield cobblestone on every mine.
    {
      "options": [
        { "item": "minecraft:cobblestone" }
      ]
    },
    {
      // Optional (default 100%).
      "chance": 0.35,
      "options": [
        {
          "item": "your_pack:raw_tin",
          // Optional (default 1, max 99)
          // Stack size when selected.
          "count": 3,
          // Optional (default 1)
          // Will be selected 6/(6+2+1+1)*100% = 60% of the time.
          "weight": 6
        },
        {
          // When tag is specified, the first item in the tag in selected.
          "item": "#c:raw_materials/raw_tin",
          "weight": 2
        },
        {
          // Optional (default false).
          // Skip this option without invalidating the recipe if none of its candidates resolve.
          // Useful for compat items that may or may not be present.
          "compat":  true,
          // Can also be a list of items and item tags. The item is resolved in the order the entries are specified.
          "item": ["your_pack:raw_tin", "#c:raw_rich_tin", "minecraft:raw_iron"],
          "weight": 1
        },
        {
          // Fluids can be mixed with items in the same option pool.
          "fluid": ["your_pack:distilled_water", "#minecraft:water"],
          "compat":  true,
          "amount": 250,
          "weight": 1
        }
      ],
      // Optional (default none).
      // Catalysts are specific requirements needed to mine this yield.
      // In some cases, each mine of a yield will consume a resource like lava.
      // Catalysts are defined separately (see example later in the doc) and are referenced by id.
      // Every referenced catalyst must exist or the mining recipe is rejected while loading.
      "catalysts": ["create_rns:overclock", "create_rns:faint_resonance"],
      // Optional (default is standard background).
      // Only needed for the legacy mining recipe style used in EMI!
      // All items that belong to this yield will have this background color in the mining recipe.
      // The number can be obtained by converting an ARGB hex color into a decimal number.
      // Even though the expected value is ARGB, the alpha channel will be ignored.
      "emi_slot_color": -6910797
    }
  ]
}
```

## Catalyst

Path: `data/create_rns/create_rns/catalyst/ultimate_resonance.json`

See [default catalysts](../src/main/resources/data/create_rns/create_rns/catalyst) for reference.

```json5
{
  // Optional (default 1, i.e. no change).
  // While the catalyst is active, the chance to mine a yield will be multiplied by this value.
  "chance_multiplier": 2.5,
  // Optional (default 1, i.e. no change).
  // While active, multiplies item counts and fluid amounts (rounded down with 0.01 tolerance towards the next integer).
  "count_multiplier": 1.5,
  // Optional (default false).
  "optional": true,
  // Optional (will be shown last by default).
  // Used to sort catalysts. Lower values appear first.
  "display_priority": 1004,
  // Optional (default none).
  // Bind specified items to this catalyst on the catalyst info JEI tab.
  "representative_items": ["minecraft:netherite_block", "minecraft:lava_bucket"],
  // If any catalyst specified here is active, this catalyst will be hidden
  // in the goggle tooltip of the miner bearing.
  "hide_if_present": ["your_pack:i_am_ultra_rich"],
  // Optional (default none).
  // Specified sound will play on top of other mining sounds when this catalyst is active.
  "play_when_active": {"sound_id": "create_rns:mining_overclocked_accent"},
  // Optional. If present, all three sizes are required.
  // Static textures overlaid onto the mine head texture when this catalyst is active.
  // Overlays from all active catalysts are blended onto the base texture.
  // Catalysts with the lowest `display_priority` are blended last.
  // Textures must be static PNGs in a client resource pack under
  // assets/ <namespace>/textures/block. They must match the dimensions of the base textures.
  "mine_head_texture": {
    "small": "create_rns:block/mine_head_overclocked",
    "large": "create_rns:block/mine_head_large_overclocked",
    "huge": "create_rns:block/mine_head_huge_overclocked",
    // Optional (default "normal", one of "normal", "overlay"). Applies to all three sizes.
    // See here for more info on blend modes: https://www.w3.org/TR/compositing-1/#blendingseparable
    "blend_mode": "overlay"
  },
  // List of requirements that must be met to activate this catalyst.
  // Must contain at least one entry.
  "requirements": [
    {
      "type": "fluid",
      // Can be a fluid, a list of fluids, or a fluid tag.
      // Each fluid specified here will count towards the total fluid amount regardless of components.
      // Fluids are consumed in the order they are specified.
      "fluid": ["minecraft:lava", "minecraft:water"],
      // Amount in mB consumed per mining operation.
      "amount": 40
    },
    {
      // Requires a number of blocks to be attached to a miner contraption.
      "type": "attachment",
      // Can be a block, a list of blocks, or a block tag.
      // Each block must be tagged with create_rns:miner_attachments to work properly.
      // Each block specified here will count towards the total attachment count.
      "attachment": "minecraft:netherite_block",
      // Optional (default 1).
      // The minimum number of attachment blocks that activates this catalyst.
      "count": 16
    },
    {
      // Requires a number of blocks to be used as materials for the mine head.
      // Only relevant for larger mine head sizes that form a multiblock structure.
      "type": "mine_head_material",
      // Can be a block, a list of blocks, or a block tag.
      // Each block must be tagged with create_rns:mine_head_materials to be used as a mine head material.
      // Each block specified here will count towards the total material count.
      "material": ["minecraft:iron_block", "minecraft:gold_block"],
      // Optional (default 1).
      // The minimum number of material blocks that activates this catalyst.
      "count": 5
    },
    {
      // Requires a minimum mine head size.
      "type": "mine_head_size",
      // Supported values: "small", "large", "huge".
      "size": "large"
    }
  ]
}
```

## Adding a New Deposit Structure
 This process is a lot easier with KubeJS. Please refer to [this example](templates/custom-deposit/kubejs).
 However, if you want to know how the sausage is made, below is the recipe for doing it manually.

### 1. Deposit Spec

Path: `data/create_rns/create_rns/deposit_spec/tin.json`

See [default deposit specs](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/create_rns/deposit_spec) for reference.

```json5
{
  // Binds this spec to a structure id.
  // Lang entry your_pack.structure.deposit_tin is used as the structure name.
  "structure": "your_pack:deposit_tin",
  // Optional (default minecraft:overworld)
  // Should match the dimension of the deposit structure.
  "dimension": "minecraft:the_nether",
  // Optional (default true)
  // If false, this deposit does not appear in the deposit scanner selection wheel.
  "scannable": false,
  // Item/Block to render when this deposit structure is selected in deposit scanner.
  "scanner_icon_item": "your_pack:raw_tin",
  // ..or (first item in this tag is picked)
  "scanner_icon_item": "#c:raw_materials/tin",
  // ..or (first existing item is picked)
  "scanner_icon_item": ["your_pack:raw_tin", "#c:raw_materials/tin", "your_pack:tin_ore"],
  // Item/block to render on a map for found deposits (if a map mod is installed).
  "map_icon_item": "your_pack:tin_deposit_block",
}
```

### 2. Structure

Path: `data/your_pack/worldgen/structure/deposit_tin.json`.

See [default structures](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/worldgen/structure) for reference.

```json5
{
  "type": "create_rns:deposit",
  // This mod ships three biome tags: "has_deposit", "has_deposit_nether", and "has_deposit_end", but any biome or biome tag is accepted.
  "biomes": "#create_rns:has_deposit",
  // Accepts "default" or "nether". The default strategy measures height from the surface
  // and skips the deposit if its center is over the void. Edges may overhang.
  "placement_strategy": "default",
  // Y offset from the surface block to the top of the deposit bounding box.
  "height": -8,
  // or..
  "height": {
    "max": -8,
    "min": -12,
  },
  // List of structure NBTs.
  "structures": [
    {
      "id": "create_rns:ore_deposit_medium",
      "weight": 70,
      // Deposit NBTs shipped with this mod are generic.
      // Processors allow you to replace the placeholder block to your deposit block of choice.
      // If your custom deposit already uses the desired blocks, the processor can be skipped.
      "processor": "your_pack:replace_with_your_pack_tin_deposit_block"
    },
    {
      "id": "create_rns:ore_deposit_large",
      "weight": 30,
      "processor": "create_rns:replace_with_your_pack_tin_deposit_block"
    }
  ],
  // Optional (default none)
  // Place deposits at specified positions.
  // IMPORTANT: These positions require a manual structure set (see "Manual structure sets" below).
  // Only one deposit per chunk is allowed.
  // Deposits will not spawn over void.
  // Nether has additional rules that may invalidate a position, so use it there at your own risk!
  "manual_placements": [
    // Picks an NBT template from the pool above.
    { "x": 1200, "z": -800 },
    // Uses a specific NBT template.
    { "x": 2400, "z": 600, "template": "create_rns:ore_deposit_large" }
  ]
}
```

### 3. Processor
The deposit nbt's contain deposits made of end stone.
To convert it to your deposit blocks of choice, a custom processor is needed.

***IMPORTANT!*** The block of your choice has to be tagged with `#create_rns:deposit_blocks` to work properly.

Path: `data/create_rns/worldgen/processor_list/replace_with_your_pack_tin_deposit_block.json`

See [default processors](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/worldgen/processor_list) for reference.


### 4. Structure Set

Path: `data/create_rns/worldgen/structure_set/deposits.json`.

The `deposits` structure set contains all deposit structures so they share the same distribution logic.
`structure_set` files do not support partial appends (`replace: false` style behavior).

There are 2 ways to define structure sets for custom deposits:

1. Override `create_rns:deposits` (recommended for modpacks).
Copy the default file and add all extra deposit structures from your modpack to its `structures` array.

2. Create your own structure set (recommended when pack priority is uncertain).
If other datapacks may also override `create_rns:deposits`, define a separate structure set in your own namespace/path and put your custom deposits there.

See [default structure sets](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/worldgen/structure_set/deposits.json)
for the default set.

#### Manual structure sets

To generate deposits at the coordinates specified in `manual_placements`, create a separate manual structure set for each
deposit structure where the field is defined.

Path: `data/your_pack/worldgen/structure_set/manual/deposit_tin.json`.

```json
{
  "structures": [
    { "structure": "your_pack:deposit_tin", "weight": 1 }
  ],
  "placement": {
    "type": "create_rns:manual_deposit",
    "structure": "your_pack:deposit_tin"
  }
}
```

Do not change anything aside from the two structure ID strings in the snippet above!

### 5. Structure Tag

Path: `data/create_rns/tags/worldgen/structure/deposits.json`

See [default structure tag](../src/generated/builtin_packs/with_compat/create_rns_dynamic_data/data/create_rns/tags/worldgen/structure/deposits.json) for reference.

```json5
{
  "replace": false,
  "values": [
    // Name of your structure
    "your_pack:deposit_tin"
  ]
}
```
