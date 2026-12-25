<h1 align="center">CloudFishing</h1>

<p align="center">
  <img src="docs/assets/cloudfishing.png" width="680" alt="CloudFishing">
</p>

<p align="center"><strong>Fishing for Minecraft Java Edition · Server plugin · No client mod required</strong></p>

<p align="center">
  <img src="docs/assets/version.svg" alt="Version 0.1.47">
  <img src="docs/assets/minecraft.svg" alt="Minecraft 26.3">
  <img src="docs/assets/craftengine.svg" alt="CraftEngine 26.9.2">
  <img src="docs/assets/java.svg" alt="Java 25">
  <img src="docs/assets/waters.svg" alt="40 fishing areas">
  <img src="docs/assets/species.svg" alt="1,004 species">
</p>

<p align="center"><a href="README.md">简体中文</a> · <strong>English</strong></p>

**0.1.47** attaches all five special rods to the player arm pose. First-person left and right hands and third-person casting are calibrated separately. Seated casts now align the grip and the point where the line leaves the rod.

[Download source](https://github.com/CloudXmc/CloudFishing/archive/refs/heads/main.zip) · [Install](#installation-and-upgrades) · [First catch](#your-first-catch) · [Fish journal](#fish-journal) · [Commands](#commands) · [Changelog](CHANGELOG.md) · [Build](#build-from-source) · [Issues](https://github.com/CloudXmc/CloudFishing/issues)

Put a lure rod in your main hand and bait in your offhand. Right-click the water to cast. When a fish bites, wait for it to enter the green zone and right-click again. Once the gold bar fills, look up to land your catch. Open `/cf atlas` to check its weight and pick your next fishing spot.

<p align="center">
  <img src="docs/assets/tutorial.png" width="680" alt="Page 4 of the in-game tutorial highlights a fish inside the green hit zone">
</p>

<p align="center"><sub>Page 4 of the Chinese tutorial. Run <code>/cf tutorial practice</code> to practice. Two timed right-clicks take you to page 5.</sub></p>

## Your first catch

Accept the CraftEngine resource pack when you join and type `/cf` to open the menu. The tutorial advances automatically. Pause it to turn pages manually, or press <kbd>Esc</kbd> to leave. Practice costs no bait or durability and awards no fish, coins or career progress.

1. **Cast.** Hold a custom rod in your main hand and plugin bait in your offhand. Right-click an Overworld water surface. The biome where the hook lands determines the regular species available.
2. **Follow the fish.** With lure, iso and fly rods, right-click when the fish enters the green zone. With pole and surf rods, hold and release sneak to keep the green zone over the fish. Follow any special prompts as they appear.
3. **Land your catch.** When the gold bar fills, look up about 25°. **One bait is consumed only when the fish reaches your inventory.** Reeling in early, losing the fish or having a full inventory costs no bait. Rod wear is rolled separately when a cast succeeds.

Vanilla rods keep their normal behavior and work without plugin bait. [Rod controls, bait and catch rates (Chinese)](docs/operations.md#抛竿与鱼获)

## Fish journal

Explore **40 fishing areas** across five groups, from rivers and wetlands to the open ocean. Each species has its own first catch date, catch count, heaviest catch and longest catch. Filter by missing species to plan your next trip.

<p align="center">
  <img src="docs/assets/hidden-fish.png" width="680" alt="The four hidden fish, from left to right, are a rainbow fish, a golden fish, a cloud fish and a blue whale">
</p>

<p align="center"><sub>炫彩彩虹鱼　·　32K黄金鱼　·　云朵鱼　·　哦鲸鲸</sub></p>

In addition to 1,000 regular species, these four hidden fish can appear in any fishing area. By default each eligible bite has an independent **0.1%** chance to roll a hidden fish, split evenly among the four. You still have to finish the fight and pass the catch roll. Legendary and hidden fish make a sharp turn on every pass.

Catch **five different species** to claim your first 100 coins from the career menu. A glowing gold ingot marks a reward you can claim. [Rewards, leaderboards and announcements (Chinese)](docs/operations.md#生涯排行与广播)

## Commands

`/cf` is short for `/cloudfishing`. Press <kbd>Tab</kbd> for suggestions. Players have `cloudfishing.use` by default.

| Feature | Command | What it does |
| --- | --- | --- |
| Main menu | `/cf` or `/cf menu` | Open the fishing menu |
| Tutorial | `/cf tutorial` | Start autoplay, or use `/cf tutorial manual 4` to start on page 4 in manual mode |
| Journal | `/cf atlas` | Filter by area, rarity and collection status |
| Sell fish | `/cf sell` | Left-click a fish to select it or right-click to add all fish of that species |
| Career | `/cf career` | Claim rewards for unique species and first catches by rarity |
| Leaderboards | `/cf rank` | View the top ten by unique species, total catches and heaviest single fish |
| Rod details | `/cf info` | Check durability and catch bonus for your main-hand rod |
| Reel in | `/cf cancel` | End the current fishing session |
| Help | `/cf help` | Show command hints |

> **Select all includes hidden fish.** It scans all 36 main inventory and hotbar slots. Click a preview to remove a fish you want to keep. The price appears three seconds after your last change and remains valid for 30 seconds. Confirm the sale a second time to complete it.

## Installation and upgrades

Use **Java 25**, a **Minecraft 26.3** server and **CraftEngine**. Sales and coin rewards also require a Vault-compatible bridge and an economy provider. Casting and retrieval were tested with CraftEngine 26.9.2 on Paper 26.3-278 and Folia 26.3-31. The Folia test ran two simulated anglers in separate regions at the same time. [Validation notes (Chinese)](docs/validation.md)

1. [Build the installation ZIP](#build-from-source) from the [source archive](https://github.com/CloudXmc/CloudFishing/archive/refs/heads/main.zip). Stop the server and install the dependencies.
2. Merge the ZIP's `plugins/` directory into the server root. Start the server, wait for CraftEngine to finish initializing, then run `ce reload all` in the console.
3. Join after the resource pack has been generated and accept it. An admin can replace `Alex` with an online player’s name to give them a crystal lure rod and one feather fly.

```text
/cf give Alex lure crystal
/cf bait Alex feather_fly
```

**Back up before upgrading.** From 0.1.41 through 0.1.46, replace the Jar and `cloudx_fishing_rods` (2.7.9), restart the server, run `ce reload all` and have players accept the new pack. Existing rods keep their IDs. The plugin restores its item model on older rods. From 0.1.40, check the matching bait and tutorial resource instructions. Owners and admins can right-click old bait tins to recover the bait inside. The [upgrade guide](docs/operations.md#旧服升级), [audio settings](docs/operations.md#配置与声音) and [sales ledger guide](docs/operations.md#回收与核账) are available in Chinese.

## Build from source

Use JDK 25 and Gradle 9.9.3 at the repository root. Compile-time dependencies are listed in [lib](lib/DEPENDENCIES.md). Packaging the full distribution also requires Python 3.10 or later.

```sh
gradle --offline clean build
python package_release.py
```

| Output | Contents |
| --- | --- |
| `build/libs/CloudFishing-0.1.47.jar` | Plugin only, for servers that already have the matching assets |
| `build/distributions/CloudFishing-0.1.47.zip` | Plugin, seven CraftEngine resource directories and documentation |

## Casting and retrieval

<p align="center">
  <img src="docs/assets/rod-motion.webp" width="740" alt="A seated surf rod cast viewed from first person and the side.">
</p>

<p align="center"><sub>Four stages of a seated cast · first person on the top row · third-person side view on the bottom</sub></p>

All five rod types keep their length from the first swing through retrieval. The wrist leads the backswing, the rod flexes under load, and the line pays out on the forward stroke. Reel in early and the float carries its momentum into the return. The hook settles below the last guide.

The rendered hold pose is driven by the player item model, with separate transforms for first-person left and right hands. Turning the camera moves the rod with the arm and keeps the line attached. Boat seating uses the seated hand position. With the midpoint for standard and slim arm models, the calculated line-end difference stays within 0.015 blocks. [Validation details and limits](docs/validation.md#0147--手持姿态与坐姿出线)

Read the [changelog](CHANGELOG.md), [validation notes](docs/validation.md) and [server guide](docs/operations.md) in Chinese.

## Contributors

| Plugin author | Contributions |
| --- | --- |
| [xiaota888](https://github.com/xiaota888) | Current development and refactoring, fishing mechanics, journal, career rewards, interactive tutorial and batch sales |
| [xWtree](https://github.com/xWtree) | Early development, source migration and initial documentation |

Maintained by [CloudXmc](https://github.com/CloudXmc). Fishing sound effects use CC0 samples by rubberduck.

[Credits and licensing](docs/contributors.md) · [Contributing](docs/organization/CONTRIBUTING.zh-CN.md) · [Migration history](docs/organization/MIGRATION.md)
