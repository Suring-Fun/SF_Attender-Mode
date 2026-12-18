# Technical Domain Specification: SF_Attender Mode (Minecraft 26.3 Fabric)

## Naming & Architecture Mapping
- **Codebase Entity Name:** `Attender` (referred to as "Drone" in user-facing English docs and "Трутень" in Russian).
- **Target Platform:** Minecraft 26.3, Fabric Loader >= 0.20.1, Java >= 25, TerraBlender API.
- **Root Package:** `com.suring_fun.attender`

## 1. Attender (Drone) Variants & Mechanics
- **Base `AttenderMob` (Overworld):** Flying `TNT` block. Opens closed doors, fence gates, and trapdoors mid-flight; dies "from cringe" if it slams/toggles doors too many times consecutively. Eats Redstone Blocks, Redstone Ore (regular/deepslate), and `TNT`. Drops XP, Gunpowder, Redstone Dust.
- **`NetherAttenderMob` (The Nether):** Flying `Gilded Blackstone` block with flame particles. Immune to fire/lava; explosions set fire to surroundings. Eats Gold Blocks, Raw Gold Blocks, Gilded Blackstone, Nether Gold Ore. Drops XP, Gold Nuggets, Gold Ingots.
- **`EndAttenderMob` (The End):** Flying `Purpur Block` with portal particles. Fastest aerial mount. Teleports directly behind target's back right before detonating. Eats Chorus Flowers, Chorus Plants, Purpur Blocks. Drops XP, Ender Pearls, Chorus Fruit.
- **`WaterAttenderMob` (Oceans/Rivers):** Underwater `Prismarine Bricks` block with bubble trail. Explosion acts as a depth charge (damages entities without breaking terrain blocks). Suffocates/dries out after 10 seconds on land without rain. Eats Sea Lanterns, Wet Sponges, Prismarine, Prismarine Bricks. Drops XP, Prismarine Shards/Crystals, rare Nautilus Shell.

## 2. Shared Attender Lifecycle & Flight Physics
- **Taming & Riding:** Right-clicking with a `Saddle` pacifies and tames any Attender (`Mouse+W` steer, `Space` ascend, `Ctrl` descend, `Shift` dismount).
- **Baby Flight ("Flappy Bird" Physics):** Rideable babies fatigue under player weight; player must rhythmically tap `Space` to stay airborne, otherwise the baby squishes and explodes on ground impact. Babies mature into adults mid-flight after 20 minutes.
- **Multiplication:** Adults split into 2 babies every 5–10 minutes naturally, or immediately when fed `Gunpowder` or consuming their diet block. Offspring of saddled parents spawn pre-saddled.
- **Lethal Damage ("Falling Brick"):** Instead of instant death, drops like a heavy block and detonates after 1 second. Adult explosions have a 15% chance to spawn 2 babies.
- **`AttenderSpawnerBlock` / `AttenderSpawnerBlockEntity`:** Gravity-affected explosive spawner block; detonates immediately upon projectile hit or lava contact.

## 3. Biome: Blasted Wastes (`blasted_wastes`)
- **Surface & Environment:** Bleak mangrove swamp under a pitch-black sky with exposed resource blocks (Redstone, Gold, Emerald, Ancient Debris), ruined villages, and skeletons wearing iron helmets.
- **`BlastedWastesRegenHandler`:** Gradually regenerates explosion craters back to original terrain and pushes buried `AttenderSpawnerBlock` instances back up to the surface.
- **Underworld:** Deep caverns with lava lakes, crimson forests, and Nether ores.

## 4. Underground Structures & Cave Villagers
- **`CaveVillager` (`cave_villager`):** Subterranean villagers capable of climbing ladders, jumping gaps, closing doors behind them, trading, interacting with ambient blocks (bells, note blocks, chests), and fighting with Tridents and Bows.
- **Cursed Houses & Militia System (`MilitiaNode`, `FollowArmedMilitiaGoal`, `LivingEntityMilitiaMixin`):** ~40% of underground houses have cobwebs and iron-bar roof cages containing hostile villagers named `"Patient #XXXXX"`. When a player holds a sword or axe in either hand, nearby "Patients" pacify and form a marching militia column (up to 20 fighters) following and defending the player.
- **`UndergroundHouseFeature`:** 3-to-10-story towers (Crimson Planks + Polished Blackstone). Chests contain village loot, 20% chance for Elytra, 10% chance for End Portal Frames & Blaze Powder.
- **`UndergroundRailBridgeFeature`:** 6-tier Glowstone and Blackstone railway network spawning regular, Chest, and TNT Minecarts.
- **`WoodenSpiralTowerFeature`:** Spiral staircase shafts extending from surface to bedrock (transitioning to fireproof crimson wood underground) with a loot chest at the summit.

## 5. Items
- **`BlastedCompassItem`:** Points to the nearest `blasted_wastes` biome (crafted from Compass, Redstone, and Gunpowder; 25% loot chance in vanilla structures).

