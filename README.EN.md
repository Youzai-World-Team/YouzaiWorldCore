# YouzaiWorldCore — Core Mod of Youzai World

<p align="center">
  <img src="https://mcyzw.top/images/banner.webp" alt="Banner">
</p>

<p align="center">
  <a href="https://github.com/Youzai-World-Team"><img src="https://img.shields.io/badge/Organization-Youzai_World_Team-blue?style=for-the-badge&logo=github" alt="Organization"></a>
  <a><img src="https://img.shields.io/badge/Minecraft-Java_26.3-brightgreen?style=for-the-badge&logo=minecraft" alt="Minecraft Version"></a>
  <a><img src="https://img.shields.io/badge/Mod_Loader-Fabric-orange?style=for-the-badge" alt="Mod Loader"></a>
  <a><img src="https://img.shields.io/badge/License-Apache_2.0-green?style=for-the-badge" alt="License"></a>
  <a href="https://nightly.link/Youzai-World-Team/YouzaiWorldCore/workflows/build/main/youzaiworldcore.zip"><img src="https://img.shields.io/badge/Download-Latest_Build-blue?style=for-the-badge&logo=githubactions" alt="Download Latest Build"></a>
</p>

<div align="center">

#### [**简体中文**](README.md) | **English**

</div>

## 📖 Project Overview

**YouzaiWorldCore** is the core gameplay mod for the **Youzai World** Minecraft multiplayer server, built on the **Fabric** framework with deep integration of **LuckPerms** permission system and **Placeholder API**. The mod provides a comprehensive infrastructure for the server, covering account authentication, GUI menus, the YZUI interface system (full inventory / HUD / recipe book restyle), custom items and blocks, sit interaction, dimension pools, teleport anchors & warp scrolls, mana system, AFK detection, invisibility management, adventure level & attribute growth, enchantment-level language patches, pickup display, world enhancement features (charged creepers / dragon elytra drop / end portal / warden loot / stonecutter damage / unlimited trial vault rewards, etc.), a pet system, item highlighting & borders, a mailbox, custom enchantments (12), trinket-slot integration with YZUI trinket interaction, music disc, meme paintings, Laowu Meme easter egg, Technoblade memorial crown, config import/export, beginner tutorial, chat box position optimization, and 40+ core features in total.

### Target Audience

| User Type                 | Description                                                                                                                                                        |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **Server Administrators** | Manage the system through commands and menus, configure dimension pools, account policies, pet backups, mail announcements, event toggles, etc.                    |
| **Survival Players**      | Use Youzai tools, advancement system, teleport anchors, sit interaction, mana staves, pets and attribute growth, the YZUI interface and trinket slots for gameplay |
| **Mod Developers**        | Understand the mod architecture, extend functionality, or contribute code                                                                                          |

> **Version note**: This mod targets Minecraft **Java 26.3**. From 26.1 onward Mojang adopted new naming/source conventions; the game jar is deobfuscated and can be decompiled directly for reference.

---

## ✨ Feature Overview

### 1. Account Authentication System

Complete password authentication for offline-mode servers, with Mixin-based restrictions on unauthenticated behavior.

- **Password Security**: The Api service uses salted PBKDF2-HMAC-SHA256; the mod never stores or verifies passwords, with a 5-attempt login limit
- **Login Cooldown/Lock**: Triggers after 5 failures, default 300s (5 min) cooldown; supports permanent lock, timed cooldown, and never-lock modes; admin unlock available
- **Connection Authentication**: Players must enter their password on every server join; the short-lived token after login is only validated for the current connection and is revoked on disconnect
- **Mojang UUID Login**: With `online-mode=false`, a genuine account using the modded client completes a Mojang session challenge during login; after verification, the player entity, account data, world saves, and other UUID-keyed state use Mojang's assigned UUID. Offline clients, clients without this mod, or unavailable Mojang services continue with the offline UUID. With `online-mode=true`, vanilla online authentication is used and this query is skipped
- **UUID Binding**: After successful Mojang verification, the Api account is fixed to the Mojang UUID. An account name already bound to a Mojang UUID cannot be entered by a different offline UUID, preventing identity data from oscillating. Cosmetics, mail references, per-player settings, and world data linked to the old offline UUID are not migrated automatically; back up and handle them manually before switching
- **Position Save/Restore**: Saves position on logout → teleports to End void; restores precisely on login
- **Login Hall**: Unauthenticated players confined to `youzaiworldcore:login_hall` custom dimension; Mixin blocks movement, interaction, attacking, and chat
- **Login/Register GUI**: On entering the login hall, the client auto-opens the register/login screens (`RegisterScreen` / `LoginScreen`, read-only pre-filled username, Enter to log in, Disconnect button), pushed by the server via `OpenAuthScreenPayload`. When the Api setting “email verification required for registration” is enabled, the flow automatically continues in `RegistrationEmailScreen` with code delivery, resend cooldown, and verification
- **Invisibility Integration**: Sensitive operations (logout, deactivate, password change) blocked while invisible
- **Account Deletion Integration**: Deactivating/deleting an account also clears its mailbox (`MailManager.onAccountDeleted`)
- **Custom Skins & Capes**: After authenticating, offline players can press Shift+F → My Account → Appearance Settings to see their saved player model and textures. Select Change Appearance to preview `skin.png` (wide), `skin_slim.png` or `skin_silm.png` (slim), and a 64×32 `cloak.png` from `yzwc/client/config/cosmetic_module/`. Apply saves to the Api service and syncs the appearance to other online players. Slots without local files keep their saved textures. For official accounts, Appearance Settings opens the Minecraft website.
- **Skin and Cape Preview**: Options → Interface appearance → “Skin and cape preview”, also available in Core's ModMenu settings, reads the local PNGs into a 3D model that walks in place and rotates automatically. Inspect front/back views, drag or use arrow keys to rotate, temporarily hide the cape, reload files, or open their folder. Previewing works without a server, with an official account, and with custom cosmetic sync disabled; it does not upload files. Missing skins use the current/default skin, invalid files are reported separately, legacy 64×32 skins use vanilla layout conversion, and preview textures are released when the page closes

### 2. GUI Menu System

The Shift+F menu and its subpages share a single full-screen overlay. Home cards show mail, level, and title status. You can read mail and manage titles within the menu.

| Menu ID        | Name         | Description                                                            |
| -------------- | ------------ | ---------------------------------------------------------------------- |
| `main`         | Main Menu    | Worlds, mail, map, player information, level, titles; settings and More in the footer |
| `switch_world` | Switch World | 8 dimension pool entries with server world information and confirmed results |
| `settings`     | Settings     | Chat colors, item highlighting, double doors, and damage numbers; links to client settings and interface appearance |
| `about_me`     | About Me     | 3D player model render, ID, join/playtime                              |

**Shortcut**: `Shift + F` to open the main menu.

**Management menu**. Administrators can open More → Management to see the online player count, compose and manage sent mail, look up dimension pools, teleport anchors, AFK players and the login cooldown, configure global events, and list player data backups. Server Maintenance → Global Events has nine switches and an Event Settings page for charged creeper spawn chance and Laowu cooldown. The GUI shows settings confirmed by the server. Dimension pool, teleport anchor, AFK, login cooldown, and backup queries use chat. Reloading the configuration requires confirmation. Access requires vanilla OP level 4 or the LuckPerms node `youzaiworldcore.admin.menu`. Each tool also checks its module permissions. Update both client and server to use this menu.

**Back and close**: Esc dismisses a popup or returns one level; at the main menu it returns to the game. × exits to the game. Mail edits require discard confirmation, and resizing preserves input. Update both client and server for the new world menu. See the [in-game menu guide](docs/YZUI_INGAME_MENU.md).

#### Title System

- Open **Shift+F → Titles** to see your current title and select another one. The list adjusts to the window height. Hover over a long title to read it in full. Use the controls at the bottom to remove your title or change pages. Press Esc to return to the home menu.
- **Registration default**: Accounts that complete registration after the feature is deployed automatically receive and equip "Newbie Plea." Existing accounts are not backfilled, and ordinary account updates do not restore a title after an administrator revokes it
- **Administrator titles**: LuckPerms nodes `youzaiworldcore.admin.junior`, `.middle`, and `.senior` map to junior, middle, and senior administrator titles. Only the highest matching tier is granted. Without LuckPerms, players with vanilla administrator permission receive all three tiers. Titles are cosmetic and never grant command permissions
- **Display positions**: Chat, the Tab list, entity nameplates and menus consistently display `{title}`, such as `{萌新求饶}`. No title is shown when unequipped. Chat and private messages place it after `Lv.level·` and before the account name. Tab places it before the AFK marker and player name. Entity nameplates use a separate line without creating or modifying a vanilla scoreboard objective
- **Text titles**: Titles use ordinary text with configurable color, bold and italic. Texture types, image identifiers, font glyphs and title PNG assets have been removed
- **Api-authoritative data**: The title catalog, per-player grant sources, and equipped selection are stored in the Api server's SQLite database. The Minecraft server synchronizes through HMAC endpoints on login, after registration, on manual refresh, and every 60 seconds. The "Player Titles" admin page can create/edit/enable/disable definitions, grant or revoke titles, and change equipped selections; registration, manual, and permission grants remain independent sources
- **Updating**: Api upgrades convert existing texture titles to text while preserving definitions, grants and equipped selections. Ordinary synchronization keeps a player's no-title choice. The text-title packet no longer carries image fields, so update the Minecraft client and server together

#### Chat Message Layout

- **YZUI chat**: A temporary message area supports fixed stacks or moving barrage messages, with backgrounds only behind text. Fixed stacks merge repeats and clear after two minutes without new messages. Vanilla chat/command bindings open a fullscreen two-column interface with global, world-pool, dimension, command and private conversations. Bubbles show avatars, names and subtle level/title metadata; system notices are centered. Player search, history search, empty-input recall, damage-close draft recovery, `<item>` vanilla tooltips and scoped `@player` alerts are included. Compact messages show names and content using soft solid colors by default. Keep 2,000 original messages per connection and continue asynchronous server archival to the API. See [controls, archival and checks](docs/YZUI_CHAT.md).

| Type | Display format |
| --- | --- |
| Player chat | `[聊天]\|Lv.16·{管理员}zxabinbina >> Hello World!` |
| `/tell`, `/msg`, `/w` | `[私信]\|Lv.16·{管理员}zxabinbina >> Hello World!` |
| `/say`, `/tellraw`, command feedback | `[游戏]\|Server >> Hello World!` |
| Mod notifications | `[模组]\|YouzaiWorldCore >> Hello World!` |
| Advancements, goals and challenges | `[成就]\|Lv.16·{管理员}zxabinbina >> Made the advancement [Diamonds!]` |
| Joining the server | `[加入]\|Lv.16·{管理员}zxabinbina >> Joined the server` |
| Death | `[死亡]\|Lv.16·{管理员}zxabinbina >> zxabinbina was shot by Skeleton` |
| Leaving the server | `[退出]\|Lv.16·{管理员}zxabinbina >> Left the server` |

- Levels come from the server's adventure-level system; unequipped titles are omitted while the `·` after the level remains. Both private-message views identify the sender. Command messages identify the current executor, including entities selected by `/execute as`
- **Soft solid colors** are the default for the new chat interface. Level/title metadata sits below names, and temporary messages show only names and content. Use `/yzwc chat_style gradient` for subtle gradients or `/yzwc chat_style plain` for solid colors; omit the name to query the current style. Original structured sources, player tooltips and message formatting are retained. Settings are stored in local `chat_style_module.style` without requiring OP permission
- Message text stays literal and preserves original colors and interactions in mod notifications, `/tellraw` text and translation arguments. Uncolored text uses the default body color; switching palettes recolors only the prefix. Consecutive identical messages with the same source, content and styling collapse to one visible entry, with `[!2]`, `[!3]` appended from the second occurrence. Original history and private-message recipients remain intact; chat protection removes signatures when enabled. When whisper targets include the sender, the extra outgoing echo is omitted so self-whispers count once per command
- Fabric metadata and merged-Mixin origins identify emitting mods. Unattributed system notifications use `Server`. Resizing preserves counts, clearing chat starts new counts, and action-bar messages are separate
- Game sources use orange or an orange-to-gold gradient; mod names use blue or a blue-to-purple gradient. Repeat counts use teal `#2DD4BF` in both styles
- Hovering over a player name shows their name, adventure level, level progress, equipped title and game mode at the time of sending. Chat, whispers, events, player game messages and whisper-receipt recipients support this card; palette changes, wrapping and history redraws preserve it
- `/tell`, `/msg` and `/w` add a chat confirmation naming the recipients, including self-whispers. Multiple recipients share one confirmation, which does not interrupt repeat counts for the private-message text
- Advancement, join, death and leave labels use gold, green, red and slate colors. First joins include a welcome message; renamed joins retain the old name. Advancement names keep their colors and hover descriptions, deaths keep the full vanilla description, and custom event body templates remain supported
- Layout is fixed; legacy chat/private-message templates are no longer read. `chat_format_module.enabled` controls all four event styles. Update both client and server for the new `youzaiworldcore:chat_line` type. See [implementation and checks](docs/CHAT_MESSAGES.md)

#### Sidebar and Tab list

- The sidebar uses a built-in mint-green template with alternating Chinese and English titles. It shows a greeting, dimension, server date and time, player count, TPS and MSPT, personal ping, and the server address.
- The Tab list has a rainbow header with the current player count and limit. The footer shows the chat group number, server address, `fabric 26.3`, TPS, and personal ping.
- Both server templates and their animation timing are fixed. The old `sidebar_module` and `tablist_module` sections can be removed from `global_settings.json`.

#### Chat Protection and Telemetry

- Chat signatures are removed on both client and server by default. Player chat packets, channels, whisper recipients, content filtering and server archives remain available.
- Both sides require compatible chat protection by default and verify connection capabilities. The client has no per-server exception that permits signing.
- Chat verification markers and warnings are hidden; chat reporting is hidden and disabled, and secure-only chat filtering is adapted. Mojang telemetry is independently disabled, with vanilla and YZUI telemetry entries hidden by default.
- See [configuration and validation](docs/CHAT_PRIVACY.md). The implementation references No Chat Reports without requiring that mod.

### 3. Title Screen Overhaul

Fully redesigned Minecraft main menu via `TitleScreenMixin`: a left panel with custom buttons (Join Server `play.mcyzw.top` / Options / Quit), a right panel with the announcement + update info block (title/version/date/content/download/ignore, fade-in animation), a gradient background (`GradientBackgroundUtil`), the Mojang logo replaced with custom assets, and a test page button in developer mode. Clicking "Join Server" while a forced update is pending intercepts and shows `ForcedUpdateScreen`.

- **Online announcement**: the API dashboard's **Core 公告** page (`/core-announcement`) edits the title, subtitle and plain-text paragraphs. The title screen fetches `https://api.mcyzw.top/api/announcement/core` asynchronously every 60 seconds without joining a server or using an API secret. Failures retain the last announcement fetched during the current client session; missing cached content or an explicit disabled response uses the built-in localized announcement. Pending updates take priority, and announcement fetching is independent of update-check settings. Disabling YZUI retains the vanilla title screen.
- **Scrolling and refresh**: paragraphs wrap automatically and support the mouse wheel and PageUp / PageDown / Home / End. Changed content resets scrolling; repeated identical responses preserve the reading position.
- **Startup with empty options**: when `options.txt` is missing or empty, the default language is Simplified Chinese (`zh_cn`) and the vanilla welcome screen is skipped. Existing language preferences are preserved, and the mod's own welcome guide still appears normally.

### 4. Window Customization

- **Custom Window Icon**: Loads `jar_icon.png` at runtime via Java ImageIO to replace taskbar and title bar icons
- **Custom Window Title**: `WindowTitleMixin` intercepts `Window.setTitle()`, replacing the title with `Youzai World Server · Wanderer v<version> | [Minecraft JAVA 26.3]`
- **Quit Confirmation**: `MinecraftQuitMixin` hijacks the window close event — clicking "Quit Game" on the title screen or the window X / Alt+F4 shows a confirmation dialog (`QuitConfirmationScreen`); the game only exits after confirmation
- **Respawn Here** costs 2 vanilla XP levels per use. Players respawn at the death location, keep their inventory and Heart of Guardianship, and gain Resistance V for 10 seconds. Each pool tracks successful uses separately. Legacy account counts are imported into the survival pool. Configure it in the `respawn_module` section of `yzwc/server/config/global_settings.json`. Only `survival_world_pool` is enabled by default.

### 5. Youzai Tools & Items

A new mineral and tool set equivalent to diamond tier (durability 1800, speed 8.0, enchantability 10).

| Item                      | Special Effect                                                                                                    |
| ------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| **YZ Shovel / Pickaxe**   | Sneak-mine to chain-break 6 blocks ahead                                                                          |
| **YZ Hoe**                | Sneak-use to till a 3×3 area                                                                                      |
| **YZ Sword**              | 4% crit chance for double damage                                                                                  |
| **YZ Axe**                | Jump-attack deals 50% sweeping damage in 3-block radius                                                           |
| **Heart of Guardianship** | Prevents item drop on death (Mixin); consumes 1 per death; warns at 10/5/3/2/1 remaining                          |
| **Void Staff**            | Right-click to toggle flight; consumes 1 durability/sec (max 600) and hunger every 5s; auto-disables on depletion |
| **Flame Staff** | Craft with 3 Flame Ingots and 2 Blaze Rods. Hold right-click for 3 ticks, then release to fire a beam. Each shot costs 10 mana and deals 2 base damage to each target in its path. Holding longer deals no extra damage. The beam does not ignite targets. |
| **Sky Star Staff**        | Craft with 1 Nether Star, 2 Amethyst Shards and 2 End Rods. Summon meteors to strike targets within a 10-block radius for 60 mana per use. |
| **GAY Staff**             | Right-click to fire the word `gay`. A hit gives a mob or player a rainbow hat and shirt, with `GAY` and a downward arrow overhead. The effect lasts 30 seconds and refreshes on each hit. The staff has a 0.5-second cooldown, costs no mana, deals no damage and leaves equipment intact. [Offline model preview](docs/images/gay-staff.png) |
| **67 Staff**              | Right-click to fire `67`. The target alternately lifts each hand, palms up, with a 6 and a 7 floating above them. The gesture lasts 6.7 seconds and refreshes on each hit. In first person, held items take the place of the digits. Entities without separate arms get a pair of magical hands. The staff has a 0.5-second cooldown, costs no mana, deals no damage and leaves controls intact. [Offline animation preview](docs/images/67-staff.gif) |
| **Teleport Stone**        | Right-click to open teleport list (shared GUI with anchors), costs XP/durability                                  |
| **Primogem / Sweet Madame** | Find Primogem (`primogem`) under Materials and Sweet Madame (`sweet_madame`) under Food. |
| **Cloud Genshin Music Disc** | Epic rarity, 47s promotional track, based on MC 26.2 `JUKEBOX_PLAYABLE` data component + `JukeboxSong` datapack registry |
| **Meme Paintings (×12)**  | 12 custom paintings (`meme_01`–`meme_12`), Uncommon rarity, in the "Youzai World → Paintings" group |

### 6. Custom Blocks

| Block                               | Properties                                                                                                         |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------------ |
| **YZ Ore / Deepslate Youzai Ore**   | Overworld generation, drops 2–5 XP, requires diamond pickaxe                                                       |
| **Flame Ore** | Replaces netherrack only in newly generated Nether chunks. Mine it with a diamond-tier pickaxe or better and smelt it in a furnace or blast furnace. A pickaxe with the Smelting enchantment drops the ingot directly. |
| **Meteorite** | A meteorite falls in the Overworld every 40–100 game days. Mine it with a diamond-tier pickaxe or better and blast each block into one Meteorite Ingot. |
| **Meteorite Repeller** | Prevents natural meteorite falls within a horizontal radius of 300 blocks as soon as it is placed. Works underground without redstone power. Mine it with a pickaxe to recover it and end the protection. |
| **Raw Youzai Block / Youzai Block** | Mineral storage blocks                                                                                             |
| **Decomposition Table**             | GUI block for decomposing items into raw materials                                                                 |
| **Fly Beacon**                      | Grants flight within 9.56-block radius, glows when active (light 12)                                               |
| **Teleport Anchor**                 | Right-click for teleport list after activation; supports naming/reordering/deleting/copying coordinates (light 15) |

**Meteorite falls** · The Overworld shares one countdown saved with the world. Skipping nights counts toward the next fall. Once due, a meteorite looks for open terrain in loaded chunks about 32–96 blocks from a living, non-spectating player. The entire impact site must be more than 300 blocks horizontally from every bed and Meteorite Repeller, including those underground or in unloaded chunks. This is checked before the descent and again on landing. If there is no safe site, the event waits and retries. The next interval starts after landing.

Look for a fiery trail and smoke. The impact causes no fire or blast damage. Players within 128 blocks receive coordinates. Each meteorite contains 40 blocks. With 35 ingots and 9 sticks you can craft all four armor pieces, a sword and four tools. Each armor piece gives diamond-equivalent protection, 2.5 toughness and 5% knockback resistance. Tools have 1,850 durability and mine at diamond tier. Repair any of the nine items on an anvil with Meteorite Ingots.

The mod includes labPBR maps for teleport anchors, fly beacons, magic tables, Youzai minerals, Flame Ore, Flame Ingots, and selected staves and accessories. In Complementary Reimagined, set `RP Support` to `labPBR` to use the localized emission, reflections, and surface detail. Effects vary by shader pack. The active fly beacon top also uses vanilla model lighting.

#### Youzai World dimension

Find **Cloud Gate Ruins** in newly generated Overworld plains, forests and other land biomes. Look into a nearby gate and the turquoise vortex will reveal the landscape on the other side. Move sideways to see around the frame. Walk through to arrive beside a return gate with a view back into the Overworld. You can also use **Shift+F → Switch World → Youzai World** or a Cloud Compass. Craft the compass with a compass in the centre, four amethyst shards in the corners and four Youzai Ingots along the edges. It stays in your original inventory. Use a Homeward Stone with an empty hand in any local landmark to return. The gate, compass and stone share a five-second cooldown.

Youzai World (`youzaiworldcore:youzai_world`) has terraced waterways, natural stone arches, floating rings and smaller islands above them. Climb a Cloud Vine to reach higher ground. The dimension has 12 biomes, 88 blocks and 36 structures, including 24 landmarks, three surface ruins, three dungeons, three cave ruins, two airships and a rare treehouse. Explore new chunks to find the new terrain and structures. The only underground ore is rare Youzai Ore. Veins start between Y=-48 and 32. The default survival pool for this dimension, `youzai_world_pool`, keeps its own inventory, ender chest and experience. Craft a Homeward Pickaxe and blast furnace with local rocks and Homeward Stones to start mining.

Use `/locate biome youzaiworldcore:cloud_sinkholes` in Youzai World to find a [Cloud Sinkhole](doc/youzai-caves.png). Look for the Vine Cistern in the Glowvine Grotto or the Crystal Oratory in the Rose Crystal Caves around Y=−23. The Ember Forge lies deeper in the Inkstone Depths, around Y=−46. Each ruin has two loot chests. Use `/locate structure youzaiworldcore:youzai/vine_cistern` or replace the last part with `crystal_oratory` or `ember_forge`.

Look for [solid clouds](doc/youzai-yunfu.png) around Y=196–236 in new chunks of the Drifting Isles. You can walk on them and collect Cloud Blocks by hand or with a shovel. Each cloud contains **3–6 Yunfu Ore blocks**. Follow the blue crystals on top with a stone pickaxe or better to collect **Yunfu** directly. No smelting is needed.

[Wild Star Millet](doc/youzai-millet.png) grows on grassy ground in all nine surface and sky biomes. Break it by hand for seeds or use shears to collect the whole plant. Till local sod or loam with a hoe and right-click the farmland with the seeds. When the heads turn fully gold, harvest the crop for edible Star Millet and seeds to replant.

Look for [Cloud Peaches, Jade Pears, Sun Oranges and Dusk Plums](doc/youzai-fruit.png) in newly generated chunks of Youzai World. Right-click ripe fruit under the leaves to pick it, then hold the use button to eat. The blossom grows another fruit in good light. Bone meal speeds up growth, and the leaves can drop saplings.

Feed a glowing plant to a Starbell Bud, Tidepearl Snail or Cloudsail Ray for regeneration, water breathing or slow falling. Splitmask Sentinels, Duskthorn Blooms and Wick Wraiths spawn at night and in dark places. Lighting up dungeon floors can suppress the spawners.

The [Dawnsail Freighter, Twin Moon Airship and Sunset Treehouse](doc/youzai-sky.png) each hold two loot chests. Look above the Drifting Isles for airships. The treehouse is rarer than a dungeon. Use `/locate structure youzaiworldcore:youzai/canopy_lodge` or replace the last part with `sun_freighter` or `twin_moon_airship`.

Find spawn eggs for all six mobs in the Creative inventory under **Spawn Eggs** or **Youzai World → Spawn Eggs**.

[Terrain comparison](doc/youzai-terrain.png) · [Wildlife](doc/youzai-fauna.png) · [Ruins and dungeons](doc/youzai-expeditions.png) · [Travel guide and recipes (Chinese)](doc/youzai-world.md) · [Cloud Gates](doc/youzai-gates.png) · [Biomes](doc/youzai-biomes.png) · [Lowland structures](doc/youzai-vales.png) · [Coastal and sky structures](doc/youzai-heights.png) · [Block atlas](doc/youzai-blocks.png)

#### Decorative landmarks

The [illustrated field guide](doc/README.md) covers all 36 new templates. Look for mills and wagons in temperate biomes, sundials in deserts and badlands, rib cages and hanging chimes on Nether ledges, and orreries and paper cranes on the outer End islands. These landmarks appear in newly generated chunks and contain no custom loot, spawners or mechanisms.

### 7. Sit Interaction System

Right-click any stair (StairBlock) or slab (SlabBlock) to sit — no commands or special items required.

- **Trigger**: Empty main hand + right-click a stair/slab (no sneaking needed)
- **Implementation**: Creates an invisible, non-collidable `SeatEntity` as a vehicle → player rides it (`startRiding`)
- **Y Positioning**: Bottom stair/bottom slab → seat at y+0.5; top stair/top slab/double slab → seat at y+1.0
- **Dismount**: Vanilla sneak-to-dismount mechanic (`removeVehicle`)
- **Self-Destruct**: Entity auto-removes when no passenger is riding

### 8. Mana System

A new mana energy system powering special staves.

- **Max Mana**: 100
- **Auto-Regen**: +1 every 20 ticks (1 second)
- **Client HUD**: `ManaHudRenderer` renders a mana bar
- **Network Sync**: `ManaSyncPayload` sent every 5 ticks
- **Consumption**: Flame Staff (10 mana/use), Sky Star Staff (60 mana/use)

### 9. Teleport Anchor System

Block-based player-owned teleport network — right-click to name, save, and remotely teleport.

- **Block**: `tp_anchor`, glows when active (light 15), managed by `TeleportAnchorBlockEntity`
- **Activation**: Right-click unactivated anchor → `TeleportAnchorNameScreen` (max 32 chars) → particles + sound
- **Teleport Flow**: Right-click activated anchor → `TeleportAnchorScreen` list (shows pool tag, dimension, coordinates) → select target → teleport
- **Cost & Cooldown**: 1 XP level same-dim / 2 XP cross-dim (free in Creative); 3-second global cooldown
- **Dimension Pool Isolation**: Records pool ID (`poolId`) on activation; validates pool membership on cross-pool teleport
- **Editing**: Rename, reorder (up/down), delete, one-click coordinate copy to clipboard
- **Persistence**: `SavedData`-based, survives server restarts
- **Rendering**: `TeleportAnchorBlockEntityRenderer` draws per-player textures via `RenderState` + programmatic custom geometry (`queue.submitCustomGeometry`); no external model files
- **Village Structure Injection**: `VillageStructureInjector` replaces `town_centers` template pools in 5 vanilla village types (plains/desert/savanna/snowy/taiga) with custom meeting point structures containing teleport anchors (based on vanilla Jigsaw / template-pool API)
- **Command**: `/yzwc teleport_anchor list [player]` with clickable teleport links

### 10. Dimension Pool System

Multi-world server management with independent state pools — players have separate inventories, health, effects, and game modes across pools.

- **8 Predefined Pools**: Survival World (Overworld, Nether and End), Youzai World, Main City, Gameplay, Creation, Building, Commands, Tutorial World
- **Pool configuration**: Loaded when the server starts. Configuration changes take effect after a restart.
- **Switching flow**: The server records recovery data and the source state before moving. It applies the destination's inventory, experience, and game mode after arrival. If the server process crashes during a switch, the source state is restored when the player reconnects.
- **Menu and command destinations**: Prefer the player's last position in the destination pool, then the pool's configured spawn, then `(0.5, 100, 0.5)` in the first loaded dimension in the pool. Youzai World searches for safe ground near the origin when neither a saved position nor a configured spawn is available. First visits use an independent initial state.
- **Personal respawn points**: Each player has one point per pool. Beds, respawn anchors, and `/spawnpoint` save the point in the pool containing its dimension. On upgrade, the existing personal respawn point is assigned to that pool.
- Players have separate **`/tag` tags, enchantment seeds, and last death locations** in each pool. Mana recovers independently in each pool and starts full when the server process restarts.
- Each pool has its own **scoreboard objectives, scores, teams, and display slots**. The original scoreboard belongs to the Overworld's pool. The console defaults to the Overworld. To manage another pool, use `/execute in <dimension> run scoreboard …` or `/execute in <dimension> run team …`.
- **Recovery** cancels the switch and preserves the original files if the destination player file is incomplete or its scoreboard cannot be read. A failure during a switch rolls back to the source pool. Pool backups include player files and scoreboards.
- **Respawning**: Outside the survival pool, the server uses a valid personal respawn point in the current pool first, then that pool's configured spawn. If neither is available, it restores the previous survival dimension, position, inventory, and game mode. Returning to survival uses no Heart of Guardianship, totem, or respawn anchor charge.
- **Cross-Pool Teleportation**: Supports dimension portals, commands, respawn events
- **Storage**: Pool config in `dimensional_inventories_module.pools` of `yzwc/server/config/global_settings.json`, player state in `<world_name>/data/yzwc/data/dimensional_inventories_module/<pool-id>/<uuid>.json`

### 10.1 Dynamic Dimension Management

- `/yzwc md` creates, renames, binds, resets, deletes and imports dimensions at runtime. Only dimensions created or imported by this feature are managed.
- Built-in Overworld, Nether, End, flat, void, glass and water templates accept vanilla seeds; custom templates use vanilla dimension JSON.
- Bindings have one level and do not change dimension pools. Nether travel uses an 8:1 ratio; End exits return to a valid parent-world respawn point. Return portals follow the terrain; dragon fights are disabled for managed dimensions.
- With Twilight Forest installed, `/yzwc md set <child-ID> as_twilight_forest <parent-ID>` adds a third binding type. Optional Mixins connect native pool activation and travel in both directions, retaining Twilight permissions and destination portal creation. Bindings persist across restarts and follow the same unbinding and online-player restrictions. See [Twilight portal support](docs/TWILIGHT_PORTALS.md) (Chinese).
- Changes other than renaming reject online players in affected dimensions. Deletion requires manual unbinding first.
- `/yzwc md import <save-folder> <source-ID> <target-ID> [importEntity]` imports one dimension from `import_saves/`. Entities default to false, the source save is retained, and child dimensions or bindings are not imported. Vanilla save upgrades run on a temporary copy.
- Configuration joins existing global backups; chunks and entities are excluded. See [dynamic dimension management](docs/DIMENSION_MANAGEMENT.md) for commands, templates, storage and isolated server validation.

### 11. Invisibility System

Creative-mode administrator invisibility uses server visibility checks and entity tracking to hide information from other players.

- **Command**: `/yzwc function invisibility [true|false]` (omit the argument to query; OP 4 or the permission node, with explicit LuckPerms denial taking priority; forwarded by the client through `InvisibilityPayload`)
- **Lifecycle**: Fake leave, tab removal and removal of other observers from entity tracking; a white boss bar remains visible to the owner. Revealing sends player information before native tracking restores complete entity synchronization. Real disconnects do not announce another leave. State is connection-local and does not add potion effects
- **Continuous filtering**: New joins, dimension changes and renewed tracking, player info updates and bundles, server status counts and samples, tab/sidebar counts, `/list`, player suggestions and selectors, shared map positions, automatic AFK/advancement announcements and music player candidates
- **Interactions**: Hidden openers do not change public chest/barrel/ender chest/shulker counts; private animations and sounds go only to the owner. Particle and pot effects use the actual caller. Passive pickup, pushing, block triggers, vibrations, ordinary hostile targeting, natural spawn activation and sleep counts exclude hidden players
- **Automatic cleanup**: Creative mode and permission checks every 10 ticks; manual disabling remains available after either changes. Explicit `false` can clear matching legacy infinite invisibility effects while preserving ordinary potion effects
- **Scope**: Common player-facing channels are hidden. Chatting, editing blocks, attacking, dropping items and interaction commands can reveal activity. Connections, chunk loading, logs and other mods/proxies/APIs still exist; this is not identical to being offline. See [implementation and validation](docs/INVISIBILITY.md)

### 12. Adventure Level & Attribute System

A player-behavior-based experience level system coupled with an allocatable attribute-growth system, sharing one progression framework.

- **Adventure Level (XP)**
  - **XP Sources**: Mine 50 blocks (+25), Place 50 blocks (+25), Death (+10), Guardian Heart protects (+50), Totem of Undying triggers (+500), Complete advancement (+50)
  - **Level Formula**: `C = 200 + 20 × log₁₀(2n)²⁰` (n = current level, n ≥ 1; ~200–220 at n ≤ 5, then grows rapidly by the log₁₀(2n)²⁰ power law — ≈ 4000 at n = 10, hitting the int cap at high levels)
  - **Network Sync**: `LevelExpSyncPayload` (S→C) synchronizes XP values
- **Attribute System**
  - Attribute points earned on level-up can be allocated via the `/yzwc` attribute menu (GUI element), mapped onto 10 vanilla attributes: `MAX_HEALTH`, `MOVEMENT_SPEED`, `JUMP_STRENGTH`, `LUCK`, `ATTACK_DAMAGE`, `BLOCK_BREAK_SPEED`, etc.
  - **Client HUD**: `AdventureLevelHudRenderer` renders level & attributes
  - **Network Sync**: `AttributeSyncPayload` (S→C) syncs attribute data; `AttributeUpgradePayload` (C→S) requests a point allocation
  - **Storage**: the `levels` and `attributes` blocks of `yzwc/server/data/skill_module/data.json` (keyed by player UUID)

### 13. Placeholder System

Integrates Placeholder API with `%luckperms_*%` namespace, providing **32 placeholders** (11 static + 21 dynamic with parameters): `prefix`, `suffix`, `meta`, `meta_all`, `prefix_element`, `suffix_element`, `context`, `groups`, `inherited_groups`, `primary_group_name`, `has_permission`, `inherits_permission`, `check_permission`, `in_group`, `inherits_group`, `on_track`, `has_groups_on_track`, `highest_group_by_weight`, `lowest_group_by_weight`, `highest_inherited_group_by_weight`, `lowest_inherited_group_by_weight`, `highest_group_weight`, `current_group_on_track`, `next_group_on_track`, `previous_group_on_track`, `first_group_on_tracks`, `last_group_on_tracks`, `expiry_time`, `inherited_expiry_time`, `group_expiry_time`, `inherited_group_expiry_time`, etc.

### 14. Permission System

Features using `LuckPermsHelper.checkPermission` honor explicit LuckPerms grants and denials. They use their vanilla permission defaults when a node is unset or LuckPerms is unavailable.

**Shift+F → More → Management → Players and Worlds → Permission management** opens the in-game editor. It requires LuckPerms on the server, a compatible client and server, and a level 4 vanilla operator who has passed the server's login checks.

1. Pick an online player or look up a player known to LuckPerms by exact name or UUID.
2. Select **Add permission** and expand a branch of the command directory to find common Core command nodes by task. You can also enter a node manually. Pick **Allow** or **Deny**, then save it permanently or for 1 hour, 1 day, 7 days, or 30 days.
3. Select an existing entry to edit its value or expiry, or confirm removal. New permissions are global and existing entries retain their contexts when edited.
4. **Check effective access** shows the LuckPerms result and matching node, including group inheritance. Online checks use the player's current context and offline checks use the server's static context.

### 15. Creative Mode Tabs

All mod items share **one "Youzai World" creative tab** (`youzaiworldcore:youzai_world`), with nine collapsible groups.

| Group | Contents |
| --- | --- |
| Blocks | Youzai ores, Flame Ore, Meteorite, functional blocks, redstone devices, large signs, Homeward Stone, cloud and Yunfu blocks, terrain, building blocks, vegetation and Star Millet Seeds |
| Tools & Weapons | 5 Youzai tools, 9 pieces of Meteorite gear and 5 staves |
| Materials | Raw Youzai, Youzai Ingots, Youzai Nuggets, Flame Ingots, Yunfu, Meteorite Ingots and Primogem |
| Food | Four fruits, Star Millet and Sweet Madame |
| Utilities | Heart of Guardianship, invisible item frames, Cloud Compass, teleport stone, warp/return scrolls, ink sac and music disc |
| Spawn Eggs | Eggs for three spirits and three nocturnal mobs |
| Paintings | 12 custom meme paintings (meme_01–meme_12) |
| Kits | 9 preset shulker boxes, retaining their names, colours and full contents |
| Enchanted Books | Every level of every enchantment in `ModEnchantments.ALL` |

These groups are generated from the tab's item list, so existing client settings need no reset. Custom rules targeting `youzaiworldcore:youzai_world` take priority; remaining items use the built-in groups. Disabling grouping shows all items in the same tab as a flat list.

#### Creative Item Groups

Collapsible groups inspired by Inventory Item Groups work in both vanilla and YZUI creative inventories. **103 editable default rules** cover vanilla categories, alongside the **9 built-in Youzai World groups** above and **4 Sophisticated Backpacks compatibility rules**. Click a `+` / `−` group header, or hover over it and press Enter or Space, to expand or collapse it. Expanded item entries retain normal creative pickup behavior.

Minecraft **26.3**'s 16 cushion colours share a **Cushions** group in Colored Blocks. This supplemental group also works with existing settings, with custom rules taking priority. New wool and concrete stairs and slabs join their respective Wool and Concrete groups; poplar items and shelf mushrooms use the existing matching categories. The default Ground Cover rule also includes red shrubs; existing rules can include `_shrub` or restore and save the defaults.

The Sophisticated Backpacks tab (`sophisticatedbackpacks:main`) groups items into **Backpacks, Upgraded Backpacks, Stack Upgrades and Stack Upgrade Conversions**. Dyed backpack variants are retained; stack upgrades exclude `_conversion` items, which match the separate conversion group. Existing settings need no reset, and custom rules take priority.

The Fabric 26.3 port **3.24.1.0** also places `stack_downgrade_tier_1/2/3` in the conversion group. Its creative tab and six backpack IDs remain compatible.

Expanding and collapsing use a **200 ms** scale and slide transition, with a subtle header pulse and a rotating plus/minus stroke. Clicking again reverses the current transition. Collapsing items remain visible but cannot be picked up; they are removed and the scroll range updates when the animation finishes.

Open **YouzaiWorldCore Settings → Interface appearance → Creative item groups** to enable groups, choose original or item ID order, cycle previews once per second, and add, edit, delete or reorder rules. Rules support creative tab IDs, exact item IDs, include fragments and exclude fragments. Settings are stored locally under `inventory_item_groups_module` in `yzwc/client/global_settings.json`. All potion, enchanted-book and other component variants are preserved; search results, saved hotbars and real inventory slots remain ungrouped. See the [analysis and configuration guide (Chinese)](docs/创造物品分组.md).

### 16. Preset Item System

Nine preset shulker boxes in the "Youzai World → Kits" creative group (`PresetItems.createPreset01`–`createPreset09`):

| Preset                | Color      | Contents                                                  |
| --------------------- | ---------- | --------------------------------------------------------- |
| Graduation Set        | Red        | Full enchanted netherite gear, tools/weapons, consumables |
| Graduation Supplement | Orange     | Utility tools, building materials, extra armor            |
| Totem Box             | Yellow     | 27 totems of undying                                      |
| Explosive Pack        | Gray       | 27 stacks × 64 TNT                                        |
| Firework Rockets      | Pink       | 27 stacks of firework rockets                             |
| Mace Set              | Light Blue | 3 maces with different enchantment loadouts               |
| Bottles o' Enchanting | Lime       | 27 stacks × 64 bottles o' enchanting                      |
| Ender Pearls          | Green      | 27 stacks × 64 ender pearls                               |
| Rainbow Arrows        | Light Gray | Arrows / spectral arrows / assorted tipped arrows         |

### 17. Advancement System

Two branches with **31** advancements (`data/youzaiworldcore/advancement/`):

- **Youzai World** (`youzaiworld/`, 21): Obtain Youzai materials (`have_raw_yz` / `have_yz_ore` / `have_yz_ingot` / `have_yz_block`), craft tools (`have_yz_series_tool` / `have_yz_series_all_tools`), use the decomposition table / fly beacon / heart of guardianship / void staff (`used_*` / `have_*`), discover teleport anchors and the teleport network (`discover_teleport_anchor` / `teleport_network` / `village_teleport_network`), explore the Cloud Genshin ruins and ancient ruins (`discover_cloud_genshin_ruins` / `ancient_ruins`), and complete all beginner tutorials (`complete_the_tutorials`)
- **Fun Little Challenges** (`fun_little_challenge/`, 10): `cake_is_a_lie` (The Cake Is a Lie), `foodie` (Foodie), `get_emerald_blocks`, `like_cows_and_pigs`, `max_luck` (Max Luck), `stuck_in_cobweb`, `tested_stonecutter` (I Became Building Material — died on a stonecutter), `way_home` (Way Home), `wearing_copper_armor`

### 18. Debug & Configuration

#### 18.1 File Layout (Server Side)

As of this version, every server-side config / data / backup / cache file lives under `yzwc/server/`
in the game root directory; anything that must travel with the save goes to `<world_name>/data/yzwc/`.
All paths are resolved through `config/ModPaths` — modules no longer hand-roll their own paths.

```
<game root>/yzwc/server/
├── config/
│   ├── global_settings.json                # Global config (world-independent), sectioned per module
│   └── user_settings/
│       └── <player UUID>.json              # Per-player config (created on register, deleted on deactivate)
├── data/
│   └── <module>/data.json                  # Per-module data files
├── backup/
│   └── <module>/*.zip                      # Per-module backup archives
└── temp/
    └── <module>/                           # Per-module cache / temp files (cleared on every server start)

<world folder>/data/yzwc/
├── config/ · data/<module>/ · backup/<module>/ · temp/<module>/
```

**JSON structure convention**: every config file classifies by *feature module* first, then writes
that module's settings:

```json
{
  "core_module": {
    "dev_mode_enabled": false,
    "log_level": 0
  },
  "afk_module": {
    "enabled": true,
    "threshold_seconds": 300
  }
}
```

**Generated on first run**: on a fresh server (file absent) the mod writes a complete
`global_settings.json` **containing every module's default values**, plus per-module data files, and
creates the `config/ data/ backup/ temp/` skeleton — you never have to boot
once just to discover which keys exist. A player's personal config file is created at registration,
likewise pre-filled with the defaults for every personal setting.

**Error handling**: there is no config migration and no silent fallback. As soon as a malformed or
wrongly-typed value is read, the mod:

1. renames the offending file aside to `<filename>.error` (timestamp appended if taken — an existing
   quarantined file is never overwritten);
2. **regenerates a default config** at the original path so you have a correctly-formatted reference;
3. prints *which file, which key, why, where it was quarantined, and what was regenerated*;
4. **crashes on purpose** — port your changes from the `.error` file into the new one and start again.

If step 1 fails (file locked, etc.) step 2 is skipped so the original is never clobbered.

#### 18.2 Configuration Overview

| Config                   | Location                                                                       | Contents                                                                                             |
| ------------------------ | ------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------- |
| Mod Core                 | `yzwc/server/config/global_settings.json` → `core_module`                      | `dev_mode_enabled`, `log_level` (0–3; server diagnostics only) |
| Api Bridge               | `global_settings.json` → `api_module`                                          | Api URL (production: `https://api.mcyzw.top`), HMAC shared key, request timeout (10 seconds by default) |
| Accounts & Authentication| Api-side SQLite `game_accounts` / `game_sessions`                              | Player name, password hash, UUID, sessions and login cooldown; the mod only keeps a runtime non-credential cache |
| Custom Cosmetics         | Api-side SQLite `game_cosmetics`                                               | Skin and cape bytes; no PNG files are stored on the Minecraft server                                 |
| Per-Player Config        | `yzwc/server/config/user_settings/<UUID>.json`                                 | `double_doors_module`, `function_module` (7 per-player toggles: ladder extend / crop XP / tool info / block animation / craft sound / item sparkle / damage numbers) |
| Client External Settings | `yzwc/client/global_settings.json` → `core_module` | `dev_mode_enabled`, `log_level` (0–3, immediate), `yzui_enabled`, `yzui_vanilla_layout`, `oppo_sans_enabled`, debug address/port |
| DebugLogger | `util/DebugLogger` | Independent SERVER/CLIENT channels, ordinary logs always visible, cumulative diagnostics 0–3 |
| Update Checker Settings  | `global_settings.json` → `update_module`                                       | `enabled` (toggles update checks, UpdateCheckerConfig)                                               |
| Trial Vault Settings     | `global_settings.json` → `trial_vault_module`                                  | `enabled` (unlimited-reward toggle, TrialVaultConfig, default true)                                  |
| Mail Settings            | `global_settings.json` → `mail_module`                                         | Expiry policy, permission node/level, attachment caps                                                |
| AFK Settings             | `global_settings.json` → `afk_module`                                          | Detection threshold, prefix/broadcast/invulnerable/auto_kick                                         |
| Laowu Meme Settings      | `global_settings.json` → `laowu_meme_module`                                   | Global toggle, cooldown                                                                              |
| Global Event Toggles     | `global_settings.json` → `event_module`                                        | Death sound / jukebox loop / baby zombie nerf / wither skull / trident void protect / crop XP        |
| Charged Creepers         | `global_settings.json` → `charged_creeper_module`                              | `enabled`, `chance`                                                                                  |
| End Portal               | `global_settings.json` → `end_portal_module`                                   | Silk-touch requirement / direct-to-inventory / dragon-egg message                                    |
| Respawn Here             | `global_settings.json` → `respawn_module`                                      | Enabled dimension pools and standalone dimensions                                                    |
| Dimension Pools          | `global_settings.json` → `dimensional_inventories_module`                      | `pools` pool definition list                                                                         |
| Adventure Level / Attrs  | `yzwc/server/data/skill_module/data.json`                                      | `levels` / `attributes` blocks, keyed by player UUID                                                 |
| Mail Data                | Api-side SQLite `game_mails` / `game_mail_refs`                                | Mail bodies (with attachments) + per-player inbox refs; no mail files on the Minecraft server        |
| Pet Backups              | `<world_name>/data/yzwc/backup/pet_module/backups/daily-YYYY-MM-DD.zip`         | Daily player data archive created at 04:00                                                          |
| Player Stats Data        | `<world_name>/data/yzwc/data/status_module/data.json` + Api `game_player_stats` | Local data resets monthly and keeps pending reset batches; first upload is a full snapshot, then only changed players and metrics are sent; Api keeps cumulative totals by game UUID |
| Dimension Pool State     | `<world_name>/data/yzwc/data/dimensional_inventories_module/<pool>/<uuid>.json`| Per-pool independent inventory and player state                                                      |

Logging configuration, file output and classification: [Logging](docs/LOGGING.md), [per-file audit](docs/LOGGING_AUDIT.md).


### 19. Enchantment Level Language Patch System

A capability-style system that patches the rendering of **enchantment levels** and **potion potencies** in Minecraft language files (vanilla, resource packs, and mods), allowing high levels to be displayed in a more readable form (e.g. Chinese numerals).

- **API (`EnchantmentLevelLangPatch`)**: `registerPatch` for general key-predicate patches; `registerEnchantmentPatch` / `registerPotionPatch` to register dedicated enchantment-level / potion-potency render hooks; `intToRoman` provides int-to-roman conversion (1–3998, table-based)
- **Chinese Numeral Patch (`ChineseExchange`)**: Renders level numbers as simplified Chinese (一二三…) or uppercase Chinese (壹贰叁…), with `NumResultCacheMap` caching and a `ValueTableHolder` value table for performance
- **Config Switching**: `EnchantmentLevelLangPatchConfig.setCurrentEnchantmentHooks` / `setCurrentPotionHooks` selects which patch to enable; `IndependentLangPatchRegistry` manages registrations by namespaced key (`NamespacedKey`)
- **Client Integration**: `EnchantmentLevelLangPatchMixin` injects the patch into the language-loading flow
- **Purpose**: Lets Chinese players read high-level enchantments as "十级" / "一百级" instead of long Roman numerals

### 20. Pickup Display & Damage Numbers

Immediate client-side feedback: pickups show obtained item/XP entries, while damaged entities display their actual damage at the hit position.

- **Pipeline**: `AddEntriesHandler` receives pickup events and enqueues them → `PendingPickupQueue` holds pending entries → `DrawEntriesHandler` renders them each frame
- **Entry Types**: `DisplayEntry` abstract base, with concrete `ItemDisplayEntry` (items, including count/stack info), `ExperienceDisplayEntry` (XP), and `SubtitleDisplayEntry` (subtitle text + direction indicator, captured by `SubtitleCaptureHandler` and rendered in the same region as pickup notifications)
- **Client Integration**: `PickUpNotifyMixin` intercepts pickup notifications to drive the display; `ClientNetworking` handles client-side network logic
- **Damage Numbers**: `DamageNumberLivingEntityMixin` compares health plus absorption before and after `LivingEntity#hurtServer`, yielding the actual loss after armor, enchantments, resistance, and shield processing. The server sends the hit position through `DamageNumberPayload` (S→C), and the client `DamageNumberRenderer` uses the 26.2 submit-based world rendering pipeline for red numbers that rise, drift, and fade
- **Per-Player Toggle**: `/yzwc function damage_numbers [true|false]` controls whether the executing player receives damage numbers; omitting the argument queries the current state. New players default to enabled, with UUID-keyed state persisted in the `function_module` section of `yzwc/server/config/user_settings/<UUID>.json`
- **Visibility & Performance**: Packets are sent only to enabled players tracking the target; invisible targets do not leak their location to unrelated observers. The client retains at most 256 numbers and renders only those within 64 blocks

### 21. World Enhancement Features

A set of native, dependency-free "world tweak" enhancements (inspired by classic community gameplay) covering mob behavior, drop collection, End mechanics, trial chambers, and farming automation:

- **Naturally Charged Creepers**: When a creeper enters the server world, it is marked charged with a configurable probability (`chance`, default 0.1 / 10%). The charge is written via the `DATA_IS_POWERED` entity data exposed through a Mixin, ensuring correct client-side lightning halo sync; a data tag dedups to avoid re-rolls on chunk reload. Config in the `charged_creeper_module` section of `global_settings.json` (`enabled` default true, `chance` default 0.1; values outside [0,1] abort startup with an error). Commands: `/yzwc event naturally_charged_creepers enable [true|false]` / `settings chance [double]`
- **Chorus Fruit Drops Nearby**: After a chorus plant is broken, its dropped chorus fruit is teleported to the nearest recently-broken chorus plant location (horizontal distance < 20 blocks within a 2-second window), preventing fruit from scattering everywhere
- **Dragon Drops Elytra**: When the Ender Dragon is slain, an extra elytra drops and a broadcast message is sent; kill attribution priority: direct player → projectile owner (bow/crossbow/trident) → nearest player within a 30-block radius
- **End Portal Enhancements**: ① End portal frames can be broken with a silk-touch pickaxe and drop (including embedded ender eyes) while clearing the activated portal blocks; ② An extra dragon egg is granted to nearby players when the Ender Dragon is slain; ③ New recipe `craftable_end_portal` (ender eyes + dragon egg + end stone → 12 end portal frames). Config in the `end_portal_module` section of `global_settings.json` with three toggles (silk-touch requirement / direct-to-inventory / dragon-egg message)
- **Warden Loot**: When a player kills a Warden, 300 XP is granted directly and bundle loot drops (sculk shrieker, random pools of netherite scrap / diamonds / gold / iron, ancient-city-style items, enchanted books — 50% Swift Sneak I–III / 50% Soul Speed I–III, boosted by Looting). Implemented by `WardenDeathHandler` (`ServerLivingEntityEvents.AFTER_DEATH`), replacing the fragile datapack tick-scan approach
- **Stonecutter Damage**: Standing on a stonecutter block deals continuous damage — an immediate 1-heart hit on first contact, then once every 1.5s (30 ticks) until you step off; death shows the custom message "attempted to test the sharpness of the stonecutter with their own body" and grants the "I Became Building Material" advancement. Creative/Spectator modes are immune. Implemented by `StonecutterDamageHandler` (time-sliced scan + per-player timer, performance-first)
- **Unlimited Trial Vault Rewards ★NEW**: Removes the vanilla "one reward per player per vault" limit, letting the same player insert keys and claim from the same vault repeatedly. Implemented by `VaultServerDataMixin` with precise injections into `VaultServerData#hasRewardedPlayer` (always returns false) and `#addToRewardedPlayers` (cancelled), rather than a wildcard Redirect. Config in the `trial_vault_module` section of `global_settings.json` (`enabled`, default true). Command: `/yzwc event trial_vault enable [true|false]`. Inspired by trial-chamber-time-removal, rewritten natively with no upstream dependency
- **Bone Meal Sugar Cane ★NEW**: Right-clicking sugar cane with bone meal grows it by one segment (up to 3 blocks tall); a **dispenser behavior** (`BoneMealSugarCaneDispenserBehavior`) is registered as well, so a dispenser loaded with bone meal can grow the sugar cane in front of it — useful for automated farms
- **Concrete Powder Solidify ★NEW**: Concrete powder in **dropped-item entity** form solidifies into the matching concrete item when it lands in water (vanilla only solidifies the block form). `ConcretePowderSolidifyHandler` scans once every 20 ticks (1 second) to bound the performance cost; the color mapping table is built from the registry at initialization
- **Baby Zombie Weakening ★NEW**: Reduces baby zombie spawn speed and max health via `ZombieFinalizeSpawnMixin` on entity finalization
- **Jukebox Loop ★NEW**: Jukebox auto-loops the current disc instead of ejecting it when playback ends. `JukeboxLoopMixin` injects the loop logic into `JukeboxBlockEntity` tick
- **Craft Sound ★NEW**: Plays a crafting sound when taking the result item from the output slot, replacing vanilla silent extraction. `ResultSlotOnTakeMixin` injects the sound on item pickup
- **Painting Drop ★NEW**: Breaking custom meme paintings drops the corresponding painting item (vanilla paintings don't drop when broken). `MemePaintingDropMixin` injects drop logic on entity removal
- **Experimental Warning Skip ★NEW**: Automatically skips the "Experimental Features" warning dialog when creating a world, improving dev/test efficiency. `ExperimentalWarningSkipMixin` intercepts the corresponding screen
- **Anvil Repair ★NEW**: Sneak right-click an anvil while holding an iron ingot to repair it one stage (severely damaged → damaged → normal), consuming 1 ingot and preserving orientation. Implemented by `AnvilRepairHandler` (`UseBlockCallback`)
- **Death Sound ★NEW**: On player death, a random global sound from 10 variants (player death / generic death / ender dragon / thunder / bell / warden / portal, etc.) plays on top of the vanilla death sound. Implemented by `DeathSoundHandler` (`ServerLivingEntityEvents.AFTER_DEATH`), toggleable in `event_module`

### 22. AFK Detection System

The server checks player activity every 20 ticks and marks players AFK after 300 seconds by default. State belongs to the current connection and is cleared on disconnect.

- **Detection modes**: `BOTH` prefers client input and falls back to position/view sampling after 100 ticks without a heartbeat. `SERVER` uses server sampling; `CLIENT` does not automatically mark players without a live heartbeat. Sent chat and commands count in every mode.
- **Consistent recovery**: Entry and recovery use the same channel. Water currents or minecarts do not cancel AFK while the client channel is live. Server fallback cannot distinguish voluntary movement from external movement.
- **Input**: New key presses, mouse presses/scrolls and actual mouse movement in the world count. Key repeat, releases, hovering over GUI screens, unsent chat text and mouse recapture do not. Inventory/chat opening, screenshots and perspective switching respect the player's key bindings.
- **Manual toggle**: Before `/yzwc afk` is sent, the client flushes its input sequence. Old heartbeats and releasing Enter cannot immediately cancel the new state; a new action can resume activity without a fixed grace period. Leaving AFK restarts the full idle timer.
- **Display**: `prefix` is shared by Tab and nameplates (default `"[AFK] "`, up to 64 characters, no line breaks). `tab_prefix_enabled` and `nametag_prefix_enabled` independently control visibility and default to true. Changes, joins and config reloads synchronize the display.
- **Invulnerability**: Disabled by default. When enabled, the server blocks damage to AFK players, including starvation, void and `/kill` damage, without adding/removing resistance effects. Leaving AFK or disabling the setting ends protection immediately.
- **Kick and broadcast**: Broadcasts default to enabled. `auto_kick_seconds` defaults to 0 (disabled) and starts **when AFK begins**. A 300-second idle threshold plus 900-second AFK timeout means about 20 minutes since the last action at 20 TPS. A positive kick timeout must be at least the idle threshold. Lower TPS increases real waiting time.
- **Commands**:
  - `/yzwc afk` — toggle your state; available to all players by default.
  - `/yzwc afk status` — query yourself; `status <player>` and `list` require admin permission.
  - `/yzwc afk settings <key> <value>` — change and save settings as an admin. `/yzwc reload` also reloads AFK settings and updates online players.
- **Config**: `yzwc/server/config/global_settings.json` → `afk_module`: `enabled`, `detect_mode`, `threshold_seconds`, `tab_prefix_enabled`, `nametag_prefix_enabled`, `prefix`, `broadcast_enabled`, `invulnerable_enabled`, `auto_kick_seconds`, `manual_toggle_enabled`. Commands accept full JSON keys as well as `threshold`, `tab_prefix`, `nametag_prefix`, `broadcast`, `invulnerable`, `auto_kick`, and `manual_toggle` aliases. The remaining text of a `prefix` command is stored literally; do not add quotes.
- **Updates and limits**: Update both client and server for the sequenced `afk_heartbeat_v2` and configurable-nameplate `afk_state_v2` channels. Sending checks peer support. Client activity is self-reported; this is not an anti-cheat guarantee.
- **Regression check**: `python3 tools/verify_afk.py --java-home <JDK25-path>` runs the state, configuration and input checks in a temporary directory. Multiplayer checks are listed in [AFK verification notes](docs/AFK.md).

### 23. Warp Scroll System ★NEW

Single-use consumable items: right-click and hold for 5 seconds to open the teleport list (shared GUI with teleport anchors); the entire scroll is consumed on successful teleport.

- **Items**: `warp_scroll` (Warp Scroll), `return_scroll` (Return Scroll), `stacksTo(16)`
- **Charge Interruption**: Taking damage during the 5s charge cancels it, handled by `TeleportStoneChargeHandler`
- **Warp Scroll**: 5s charge → opens teleport list → select target → teleport → consumes 1 scroll + 120s item cooldown, no XP/durability cost
- **Return Scroll**: 5s charge → auto-finds nearest active anchor in current dimension → teleport → consumes 1 scroll + 60s cooldown; action bar notice (no consumption) if no anchor available
- **Cooldown**: Item-level cooldown implemented via `ServerPlayerGameModeCooldownMixin`, sharing the framework with ender pearls

### 24. Magic Table ★NEW

A decorative block (`magic_table`) serving as a visual centerpiece for server lobbies and functional areas.

- **Appearance**: Custom textures on all 4 sides, emissive level 2 (`RenderShape.MODEL`)
- **Properties**: Hardness 5.0, blast resistance 1200 (matches vanilla enchanting table), requires pickaxe
- **Usage**: Purely decorative, no interactive GUI; listed in the "Youzai World → Blocks" creative group

### 25. Laowu Meme Easter Egg ★NEW

A server entertainment easter egg — two tamed cats trigger a nuzzling animation, custom sounds, and server-wide particle effects under certain conditions.

- **Trigger**: Two tamed cats (one named exactly "老吴") within 6 blocks, with a configurable random cooldown (default 180s)
- **Effects**: Geo skeletal animation, custom sounds (`laowu2.ogg` / `qiliang.ogg` / `zhanhou.ogg`, one of three chosen at random), server-wide particle broadcast; right-clicking either cat releases the pairing early (restores AI + enters cooldown)
- **Implementation**: `LaowuMemeHandler` scans every 10 ticks + `SoundBufferLibraryLaowuMixin` custom audio loading (incl. user-imported tracks in `config/youzaiworldcore/laowu_meme/sounds/`) + client Geo model renderer
- **Commands**: `/yzwc event laowu enable [true|false]` / `settings cd [seconds]` (global toggle & cooldown)
- **Config**: `global_settings.json` → `laowu_meme_module` (`LaowuMemeConfig`)

### 26. Double Doors System

A streamlined implementation that supports click-to-open only for "same-material wooden doors / fence gates", with a per-player independent toggle.

- **Trigger**: Right-click a door / fence gate with an empty hand; `DoorBlockMixin` / `FenceGateBlockMixin` calls `DoubleDoorsHandler.onDoorClick` after `useWithoutItem` performs the vanilla toggle; sneaking disables double-open, keeping only the vanilla single-open behavior
- **Pairing Rule**: Searches adjacent, same-type (both `DoorBlock` or both `FenceGateBlock`), same display-name (material) partner doors within a 3×3 horizontal area and synchronizes them to the clicked door's open/closed state; no recursion (adjacent pairs only)
- **Supported Scope**: Wooden doors (including double doors), fence gates (auto-aligned facing); iron doors (not hand-openable), trapdoors, redstone triggers, villager AI, and chain opening are out of scope
- **Per-Player Toggle**: `/yzwc function double_doors [true|false]` (**client command**) controls the player's own setting; omitting the argument queries the player's own status; new players enabled by default
- **Persistence**: the `double_doors_module` section of `yzwc/server/config/user_settings/<UUID>.json`, storing only players explicitly set via command (`DoubleDoorsState`; unset players fall back to the default enabled state)
- **Client Forwarding Architecture**: The `/yzwc` root command is registered on the client (for `/yzwc settings` and forwarding-type subcommands), so double doors and invisibility only parse and forward on the client; the authoritative state is held by the server via `DoubleDoorsTogglePayload` / `InvisibilityPayload` (C→S)

### 27. Pet System

The pet registry tracks vanilla animals after taming succeeds. Cats, parrots, horses, donkeys, mules, llamas, nautiluses, and their tameable variants can be listed, renamed, and highlighted. Registration keeps up to 32 characters of an existing name. After registration, use the pet menu or the pet command to rename an animal.

- **Core Data**: `PetEntry` records internal name (`internalName`), display name, behavior mode, owner UUID, trusted players, tame time, and entity UUID; global registry `PetGlobalState` persists all pets
- **Wolf behavior modes**. Switch between `hunting`, `companionship`, `attack`, and `guard` with `/yzwc pet set <internalName> mode`.
- **Other pet modes**. Stationary pets remain within five blocks of where the mode was set. Companion pets use vanilla behavior. Cats keep their vanilla behavior.
- **Ownership**. Owners of all registered pets can manage trust, transfer ownership, and confirm a release with `release_life true`. Trusted players can list and highlight the pet.
- Releasing or transferring a shoulder parrot immediately removes it from its former owner's shoulder. It reappears at that location once the chunk is ready, with the new owner after transfer or as a wild animal after release.
- **Rename and locate**. Use `rename` to change a pet's name. `highlight <internalName>` applies Glowing for five seconds to a loaded pet.
- When an owner leaves a dimension pool, eligible pets, including cats, and shoulder parrots are stored in the original pool and restored when the owner returns. Stationary, sitting, and unloaded pets stay where they are. Nautiluses wait for loaded water near their owner.
- The player data backup archives the pet registry. Administrators can use `/yzwc backup list pet_module` to list backup IDs and `/yzwc backup restore pet_module [backup_id]` to queue a restore.
- **Command Architecture**: `/yzwc pet` is a **client command** that forwards its full argument string via `PetCommandPayload` (C→S); the server-side `PetCommand` holds the complete Brigadier tree and permission checks

### 28. Item Highlight System

A purely client-side feature that renders an outline around the held or targeted item, helping players quickly locate items in the inventory / world (no server-side effect).

- **Controls**
  - **Keybinds**: `F10` toggles highlight (`key.youzaiworldcore.highlight.toggle`); cycling comparison mode is unbound by default (`key.youzaiworldcore.highlight.comparator`). Both appear under "Youzai Item Highlight" in vanilla Controls → Key Binds, where bindings can be changed, reset and saved. The 11 map bindings also appear under "Youzai Map". Changed defaults preserve players' saved bindings.
  - **Command**: `/yzwc settings highlight_item`
    - `toggle` —— enable/disable highlight
    - `color <name | custom r g b a>` —— preset color or custom RGBA (r/g/b 0–255, a 0.0–1.0)
    - `mode <comparator>` —— choose the item-matching rule that triggers highlight
  - **Settings Screen**: Client settings offer "Enable Highlight / Comparison Mode / Notification Preference" options
- **Comparison Modes**: `item_only`, `item_and_amount`, `item_and_nbt`, `item_and_nbt_and_amount`, `name_only`, `name_and_amount`, `namespace`
- **Notification Preference**: `none` (default) / `toast` / `chat` / `overlay`
- **Implementation**: `highlightitem` package (`HighlightItemClient` / `HighLightCommands` / `Configurator` / `Colors` / `ItemComparator`) injects the outline via a client-side Mixin on the render layer; keybinds and commands apply immediately

### 29. Stats System (Status)

Reads player behavior data from the vanilla `Stats` system, persists a latest local copy, and periodically uploads it to the Api service.

- **Entry**: `status/StatsManager`; the latest local copy is `<world>/data/yzwc/data/status_module/data.json` (corrupt files auto-backup to zip). At the first tick of each new month, the mod resets vanilla `stats` files, online player counters, and the local cache; the pre-reset snapshot is persisted as a retryable batch and accumulated server-side with an idempotent batch ID. Normal incremental uploads run every six hours, with records bound to `game_accounts` by game UUID. The admin page can trigger an immediate upload through MCSM.
- **Metrics**: **77 metrics** in total — play/world time, time since death/rest, sneaking, jumps, deaths, mob/player kills, damage dealt/taken/blocked by shield/absorbed/resisted, walking/crouching/sprinting/water-walking/underwater-walking/climbing/flying/swimming/elytra/minecart/boat/pig/happy ghast/horse/strider/nautilus/fall distance, fish caught, villager conversations and trades, items dropped, sleep-in-bed, enchantments, cauldron use, armor/banner/shulker-box cleaning, brewing stand/beacon/workstation and container interactions, note blocks and records, raid triggers and wins, target hits, animals bred, bell rings, cake eaten, and aggregated use of vanilla redstone-related items
- **Commands** (server-side):
  - `/yzwc status <player> list` — view a player's stats (perm `youzaiworldcore.command.status.query`)
  - `/yzwc status upload` — trigger one stats upload (server console only; used by MCSM)
- **Permissions**: `status.query` (default OP 4)

### 30. Mailbox

A one-way **admin → player** server mailbox / announcement box (not player-to-player), published by admins through a GUI and received by players in their mailbox (Shift+F → Mail).

- **Scope**: Senders are admins only (OP / LuckPerms `youzaiworldcore.mail` node); recipients are either-or — All Members / Specific Players (ticked from the account system's registered list)
- **Mail Types**: Announcement (ANNOUNCEMENT), Notice (NOTICE), Reward (REWARD)
- **Reward Carriers** (REWARD type): Items (up to 10 slots, copied from admin's inventory as templates, originals not consumed), Command (run as console, supports `%player%` / `%uuid%` placeholders), Vanilla XP, Vanilla Levels, this mod's Adventure XP, this mod's Adventure Level (all four selectable at once)
- **Expiry**: 1 day / 7 days / 30 days (default) / permanent; unstarred expired mail auto-purges (the server also deletes "expired and starred by nobody" mail on every startup), starred expired mail keeps text but disables claiming
- **GUI**
  - The inbox uses one or two columns depending on menu width. In the single-column view, Back or Esc returns to the list first, then to the menu. Standalone mail screens scale down only below 320×240 GUI units.
  - Both the menu and the standalone mailbox use `MailInbox` for filtering, reading, claiming, starring, and deleting mail. Players with permission can open Compose and Sent and return to the same selection and scroll position.
  - **Compose/Edit** (`MailComposeScreen`): recipients are either-or (specific players are ticked in a searchable "Pick Players" popup) + type + subject + body + attachments (≤10 item slots, rarity borders shown, filled via the "Pick From Inventory" button) + expiry dropdown; editing sent mail reuses this screen (`MailSentScreen`[Edit] → prefill → `MailAdminEditPayload`)
  - **Sent list** (`MailSentScreen`): expired mail no longer offers "Edit" / "Recall"
  - **Feedback**: claim / recall / permission results appear as a floating banner at the top of the screen (falls back to chat when no mail screen is open)
- **Commands** (**client command**, parse-and-forward; server-side authorization)
  - `/yzwc mail send_mail` —— open compose GUI
  - `/yzwc mail sent` —— open sent-mail management list
  - `/yzwc mail recall <mailId>` —— recall a sent mail (remove from repo + push removal to online recipients)
  - `/yzwc mail purge [player|all]` —— purge expired mail
  - `/yzwc mail list [player]` —— view a player's mailbox
- **Permission**: `youzaiworldcore.mail` (default OP 4); falls back to `mail_permission_level` when LuckPerms is absent
- **Storage**: Mail bodies and per-player inbox refs live in the Api server's SQLite (`game_mails` / `game_mail_refs`); only the settings stay local in `global_settings.json` → `mail_module`. The client keeps using the same packets — the Minecraft server checks permissions and then forwards to `/api/game/mail/*` (HMAC-signed), so both fetching and publishing are backed by Api data. Recipient resolution (needs LuckPerms) and reward granting stay on the mod side, and every Api call is async with results applied back on the server main thread. Cross-world consistent, bound to the account system (offline accounts also indexed, visible on login)
- **Network**: 18 dedicated packets (C→S `mail_compose_open` / `mail_open` / `mail_sent_list_request` / `mail_recall` / `mail_purge` / `mail_list_request` / `mail_fetch` / `mail_action` / `mail_admin_send` / `mail_admin_edit` / `mail_player_list_request`; S→C `open_mail_compose` / `mail_list` / `mail_sent_list` / `mail_update` / `mail_op_result` / `mail_unread_count` / `mail_player_list`)

### 31. Custom Enchantments

The mod registers **12 data-driven enchantments** (defined in `data/youzaiworldcore/enchantment/` JSON, registered by `ModEnchantments` ResourceKeys) -- 2 original enchantments plus 10 ported from Raiyon's More Enchantments (reimplemented natively, no external dependency).

#### Original Enchantments

- **Sun Repair (`sun_repair`)**: "Repairs tools in sunlight." `SunRepairHandler` checks online players every 5–10s (random interval); for damaged items carrying this enchantment that are in sunlight (sky light present, not raining/thundering, not night, unobstructed overhead), it restores 1 durability per tick. Covers main hand, offhand, armor slots, and the whole inventory.
- **Spirit Turbo Booster (`spirit_turbo`)**: "Enchanted on harnesses to increase spirit movement speed." `HappyGhastTurboHandler` checks all Happy Ghasts every 20 ticks; if its harness carries this enchantment, it adds +20% flying speed per level to the `FLYING_SPEED` attribute.

#### Ported Enchantments (Raiyon's More Enchantments)

| Enchantment             | ID              | Applies to | Effect                                                |
| ----------------------- | --------------- | ---------- | ----------------------------------------------------- |
| **Leeching**            | `leeching`      | Weapons    | Heal on kill                                          |
| **Poison Puff**         | `poison_puff`   | Trident    | Release poison cloud on attack (`post_attack` → `apply_mob_effect`, poison 60s×level) |
| **Fire Charge**         | `fire_charge`   | Crossbow   | Shoot fire charges (`projectile_spawned` → `ignite` 100 ticks) |
| **Sonic Charge**        | `sonic_charge`  | Crossbow   | Shoot warden sonic booms (`damage` → `add`, base 10 +2/level; recoil handled in Java) |
| **Cowardice**           | `cowardice`     | Leggings   | Speed boost at full health (Java-side)                |
| **Wind Charge**         | `wind_charge`   | Chest/Elytra | Continuous acceleration while elytra gliding (Java-side, cap 1.5 blocks/tick) |
| **Spikes**              | `spikes`        | Shield     | Reflect damage to attackers (`post_attack` → `damage_entity`, 3 dmg/level, 40%+30%/level chance) |
| **Bounce**              | `bounce`        | Shield     | Knock back attackers on block (Java-side)             |
| **Smelting**            | `smelting`      | Tools      | Auto-smelt mined blocks (Java-side)                   |
| **Meteor Smash**        | `meteor_smash`  | Mace       | Summon meteor on smash attack (Java-side, 3-block AoE ignite for 10s) |

> These 10 ported enchantments are inspired by Raiyon's More Enchantments, reimplemented natively with no external dependency.

### 32. Anvil Use-Count Display

A client-side tooltip enhancement (`anviluses` package). Shows how many times an item has been worked on an anvil and how many more repairs remain:

- **Anvil Uses**: Derived from `DataComponents.REPAIR_COST` (`floor(log2(repairCost+1))`)
- **Estimated Remaining Repairs**: Simulates vanilla `calculateIncreasedRepairCost` growth until the next repair cost hits the "too expensive" cap (40 levels); at 0 it shows "can no longer be repaired by an anvil"
- Inspired by Anvil Uses (Z1proW); independently rewritten against decompiled 26.2 `AnvilMenu`, no external dependency

### 33. Item Border System

A client-side visual enhancement (`itemborder` package, inspired by ItemBorders). Draws **rarity-gradient borders** on item slots, using pure native 26.2 APIs (GuiGraphicsExtractor pipeline + `ItemStack.getRarity`), no external dependency:

- **Behavior**: Hardcoded constants (master toggle, hotbar drawing, square corners, full border, extra glow, auto rarity coloring all on by default); common (white) rarity items are not bordered by default
- **Preset Rarity Assignment**: ~60 built-in items — UNCOMMON (yellow) 18, RARE (aqua) 19, EPIC (light purple) 22 (including Youzai ingot / tools / Heart of Guardianship)
- All settings are hardcoded constants; no user-editable config file

### 34. Trinkets Slot Integration

Declares 4 custom trinket slots for the **Trinkets** mod via `data/trinkets/` data packs (Trinkets is a hard dependency), letting specific items equip into trinket slots instead of the main inventory:

| Slot (slots)     | Item                  | Description                                             |
| ---------------- | --------------------- | ------------------------------------------------------- |
| `chest/elytra`   | Elytra                | Equip elytra in the chest trinket slot                  |
| `chest/backpack` | Backpack              | Equip backpack in the chest trinket slot                |
| `offhand/totem`  | Totem of Undying      | Equip totem in the offhand trinket slot                 |
| `offhand/heart`  | Heart of Guardianship | Equip Heart of Guardianship in the offhand trinket slot; both the item and slot support stacks of 99 |

Each slot has a custom icon and the `trinkets:default` validator; `order` controls sorting.

Trinkets 4.2 cosmetic slots are display-only. Heart of Guardianship death protection, counting, and consumption use active trinkets. Hiding an active slot preserves its effects, and consumption marks the inventory for synchronization.

**YZUI Trinket Interaction ★NEW**: The YZUI inventories (survival / creative) do not use the slots Trinkets injects. Instead they implement a **hover-indicator** interaction — hovering an equippable slot pops up the matching trinket slot indicator beside it, and clicking equips/unequips:

- **Server-authoritative**: All operations are submitted through the C→S packet `trinket_interact` (`TrinketInteractPayload`); the server mutates authoritative data via the Trinkets API, and the Trinkets network layer syncs it back to the client and persists it
- **Four actions**: `ACTION_PLACE` (cursor → slot, 0), `ACTION_TAKE` (slot → cursor, 1), `ACTION_SWAP` (2), `ACTION_QUICK_MOVE` (Shift + left click, slot → main inventory 0–35, 3)
- **Cursor validation**: The packet carries the client's current cursor stack (`cursor`). Survival trusts only the server's `containerMenu.getCarried()`, while creative may use its client-generated virtual cursor; slot state, stack limits, and validators always remain server-authoritative
- **Local preview**: The client previews the result locally before the server confirmation arrives, removing perceived interaction latency
- **Native slot suppression**: `SurvivalTrinketSlotYzuiMixin` forces Trinkets' `SurvivalTrinketSlot#isActive()` to return `false` while a YZUI screen is open, preventing its injected slots from rendering as "useless cells" beside the armor slots and from overlapping the YZUI indicator coordinates. With YZUI off nothing is intercepted, so the native Trinkets inventory behaves normally (the mixin targets `eu.pb4.trinkets.impl.slots.SurvivalTrinketSlot`, matching the implementation package in Trinkets 4.2.1+26.3)

Sophisticated Backpacks Fabric 26.3 **3.24.1.0** lacks a built-in Trinkets inventory handler, so Core supplies an optional bridge. **3.24.1.3** provides native integration; Core preserves its registration and uses `SophisticatedBackpackTrinketsMixin` to adapt slot reads, missing attachments and each player's inventory list. `SophisticatedBackpackTrinketTickMixin` prevents inactive slots from running upgrade ticks. Equipped backpacks retain the backpack mod's renderer. Hidden active slots remain functional and openable. Pseudo skips absent targets, and native handlers are never registered twice.

With YZUI enabled, backpack, nested backpack, settings and upgrade GUIs use the existing container theme. Crafting result popups, color pickers, tanks, batteries and GUI extensions retain their original dimensions, positions and drawing order. Disabling YZUI restores native rendering. See [Sophisticated Backpacks YZUI](docs/YZUI_SOPHISTICATED_BACKPACKS.md) for coverage, offline checks and the in-game acceptance checklist.

Cosmetic backpacks override the appearance of their corresponding active slot, including an empty active slot. Functional reads and upgrade ticks require an active slot; hiding also applies to cosmetics. The native inventory's cosmetic mode cannot open the active backpack at the same index. The B shortcut reads the author's handler name: `trinkets_updated` for the native integration and `trinkets` for the legacy bridge. Inventory lists refresh for the current player without sharing the author's cache across players.

Isolated regression: `node tools/verify-backpack-compat.mjs <backpack.jar> <JDK25-directory>`. Native checks use the author's actual registration, read and tick bytecode: they reproduce the original gaps, then apply production handler methods using the Mixin annotations. The tests do not start Fabric/Mixin services; injection and interaction still require in-game acceptance.

### 35. Config Import/Export

Select the “Export/Import Config” tab in YZUI settings. Based on 26.2 Headless limits (AWT/file dialogs unavailable), it uses automatic paths + backups instead of external file pickers:

- **Export**: Packages `config/youzaiworldcore/` and `options.txt` into a ZIP saved locally (manual path on PC; auto-saved to `config_backups` on Android, keeping the latest 5)
- ⚠️ **Client config only**: server-side config now lives under `yzwc/server/` and is deliberately out of scope here (this feature exists for players to back up their own UI/control settings)
- **Import**: Restores config from a ZIP; requires a client restart to take effect (auto-backs up current config to `config_backups` for rollback on failure)
- **Entry**: `screen.youzaiworldcore.settings.sidebar_config_io`; `ConfigIOManager` self-heals at client startup by detecting and restoring orphaned `config_bak_*` backups left from an interrupted import

### 36. Update Checker

Asynchronously detects new mod versions, prompting for online or forced updates.

- **Entry**: `update/UpdateChecker` (shared by client and server); fetches `https://mcyzw.top/yzwc/version.json` at runtime and compares via `SemanticVersion`
- **Config**: `global_settings.json` → `update_module` (`UpdateCheckerConfig`, toggleable)
- **Command** (server-side): `/yzwc update [check]` — trigger an immediate check and report result (normal/forced update notice + clickable download link); perm `youzaiworldcore.command.update` (OP 4)
- **Client**: `client/update/ClientUpdateState` + `client/screen/ForcedUpdateScreen` provide the forced-update screen

### Client dynamic lights

Disabled by default. Enable in **YouzaiWorldCore Settings → Interface appearance** or use `/yzwc function dynamic_lights [true|false]` (no argument shows the current state). Enabled clients see light carried by themselves and nearby tracked players, so two enabled players can see each other’s illuminated surroundings. Supports luminous block items in either hand or on the head, dropped light items, burning entities, and the Flame Staff. Rendering is local and does not affect server light levels or mob spawning. Keep disabled when using shaders or another dynamic lights mod. Implementation details and multiplayer acceptance steps: [dynamic lights](docs/DYNAMIC_LIGHTS.md).

### 37. YZUI Interface System ★NEW

With YZUI enabled, the Esc pause menu uses the same single-column list as Settings, with labels on the left and icons on the right. Account management sits between Options and Disconnect. Wide windows also show a player preview. Icons keep their proportions in square bounds; disconnect uses a door and arrow icon. Vanilla resume, advancements, statistics, options, and disconnect behavior are preserved. See [the pause screen notes](docs/YZUI_PAUSE.md).

Open **Esc → Statistics** to browse General, Items, and Mobs. Each tab remembers its search and scroll position. Click an item column header to cycle through descending, ascending, and default order. Disabling YZUI restores the vanilla statistics screen.

Enchanting tables, looms, cartography tables, stonecutters, grindstones, and beacons use matching themed cards, slots, choices, and a close icon at the top right, while preserving vanilla book animations, banner and map previews, and menu interactions. Beacons retain effect tiers, level II upgrades, and payment confirmation. Brewing stands keep their existing interface. See [the workstation interface notes and checks](docs/YZUI_WORKSTATIONS.md).

Under **Interface appearance → UI preference**, choose **New layout** (default), **Vanilla layout** (YZUI buttons only) or **Vanilla UI**. Click the checkmark that appears beside the dropdown to apply. Select the current value again to cancel.

**Use OPPO Sans** is off by default and works independently in all three modes. Enable it to use **OPPO Sans Bold** for regular text and **OPPO Sans Heavy** for bold text. When disabled, the game uses its default or resource pack font and the startup window uses the system font.

The new layout uses shadow-free Material Design 3 light and dark themes. Dialogs have opaque backgrounds, and controls share the bundled Material Design Icons library. The [startup window](docs/YZUI_TITLE_LOADING.md) fills its wave bar when mod loading finishes. The game window tracks resource loading separately. Startup, world loading and the music menu share a [seven-shape animation](docs/images/yzui-loading.gif). Switches, drop-downs and overlay scrollbars follow `picpony-front`. See the [control preview and checks](docs/YZUI_MD3.md).

In the new layout, vanilla notifications slide in and fade onto borderless rounded cards. Mail, titles, account management, cosmetics and music use the same notification queue for network errors. Buttons retain their press ripples. Switches, text fields and sliders do not play them.

[Settings](docs/YZUI_SETTINGS.md) and the standalone ModMenu page share a horizontal tab bar above grouped lists. Scroll or drag to browse tabs, or use Left and Right to move focus and Enter or Space to select. Search covers all tabs; clearing it restores the previous scroll position.

Choosing **Vanilla UI** restores vanilla rendering on Minecraft screens. The vanilla Options screen keeps a full-width YouzaiWorldCore settings button under the title. Master Volume and Music sliders sit below the FOV and Online Options row. The mod’s own screens keep their theme and controls. Page changes take effect immediately, and the saved animation preference resumes when YZUI is enabled again. To turn it back on, use Shift+F → Settings → Interface appearance or the YouzaiWorldCore settings in ModMenu. YZHUD has its own toggle.

#### 37.1 Inventory Screens

`InventoryScreenSwitchMixin` intercepts `Gui#setScreen` and swaps vanilla screens for custom implementations while YZUI is on (`InventoryScreen` → routed by game mode; `CreativeModeInventoryScreen` → YZUI creative screen):

- **`YzuInventoryScreen` (survival inventory)**: Keeps the vanilla `InventoryMenu` slot coordinates, changing only the look — translucent themed panel, rounded slot backgrounds (highlighted on hover), brown offhand slot tint. When the recipe book is open, a YZUI-styled recipe book panel renders on the left with its toggle button above the offhand slot
- **`YzuCreativeInventoryScreen` (creative inventory)**: A fully custom-drawn creative screen (356×168) using the complete item variants from the vanilla creative search tab, with category tabs, a remembered search box, a 9×7 item grid and scrollbar, plus a right column holding the 3D player model, 2×2 armor and offhand slots, the 3×9 survival inventory, and the hotbar
- **Mouse Tweaks gestures**: The survival inventory and the creative screen's right-side storage support right-drag distribution, left-drag collection of matching items, continuous Shift + left-drag quick-move (matching items only while holding a stack), and wheel-based single-item push/pull between the main inventory and hotbar
- **Vanilla creative controls**: The left item grid supports Q / Ctrl+Q drop, F to offhand, 1–9 to hotbar, and pick-item clone; the right-side real inventory uses creative slot synchronization so equipment and quick-move actions do not create ghost items

#### 37.2 HUD Components

`HealthBarMixin` cancels four vanilla renders — `Hud#extractPlayerHealth` / `extractFood` / `extractArmor` / `extractAirBubbles` — delegating to custom renderers under `client/hud/` that draw long progress bars; `HotbarMixin` cancels `extractItemHotbar` and delegates to `HotbarRenderer` for the YZUI hotbar (190×26 rounded panel + nine 18×18 rounded slots + number-key labels + smoothly animated selection highlight + brown offhand slot + attack-cooldown indicator; scroll direction is fed via `ScrollHotbarInputMixin` to support wraparound animation):

| Renderer            | Replaces          | Features                                                                                                                                                                                                               |
| ------------------- | ----------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `HealthBarRenderer` | Heart health bar  | 85×5 bar with "current/max" text; blinking estimated-restore overlay on the right when holding food; gold absorption overlay; poison (purple vertical stripes) / wither (dark gray horizontal stripes) status striping |
| `FoodBarRenderer`   | Hunger drumsticks | Bar form, reading exhaustion via `FoodDataExhaustionAccessor`                                                                                                                                                          |
| `ArmorBarRenderer`  | Armor icons       | Bar form                                                                                                                                                                                                               |
| `OxygenBarRenderer` | Air bubbles       | Bar form                                                                                                                                                                                                               |

The [YZHUD layout editor](docs/images/yzhud-editor.png) supports inventory, equipment, effects, the scoreboard, minimap, music, guidebook, and chat. Select a tab or click an element in the preview, then drag it to move it. The sliders control overall opacity, component scale, and component opacity. Reset changes the preview. Save commits it; Cancel or Esc restores the original layout.

With YZUI enabled, the scoreboard uses grouped rows and keeps vanilla objective selection, hidden entries, score ordering, team formatting, and number formats. Disabling YZUI restores the vanilla scoreboard and locks its position in the editor. Component positions use normalized offsets until a scale adjustment locks the component to pixel coordinates.

`InventoryHudMixin` also draws inventory, equipment, and status-effect panels in the lower-left corner. All three use the 640×360 GUI coordinate space produced by 1920×1080 at GUI scale 3 as their design baseline, then apply the smaller of the current GUI width and height ratios as one shared scale. This keeps panels, slots, items, icons, text, and spacing proportional across resolutions, window sizes, and GUI scales. The status-effect panel sits to the right of the equipment HUD and above the inventory HUD, and appears only while effects are active. Its bottom edge stays fixed while it grows upward, listing each effect's icon, name, Roman-numeral level, and remaining duration from oldest at the bottom to newest at the top; the corresponding full row or compact cell flashes during the final 10 seconds, and the panel replaces the vanilla top-right effect icons. The panel uses at most 13 rows. Beyond 13 effects, the bottom row is compressed to two, then three, then four compact cells before compression proceeds to the row above; newer effects appear to the left of older effects within each compact row. Compact cells omit names and levels and overlay the remaining duration on the icon's lower-right. Up to the newest 52 effects are shown so newly acquired effects remain visible.

The bottom of the equipment panel shows, in order, the total arrow count (normal, tipped, and spectral arrows), the total firework-rocket count (combining every flight duration and firework-effect component), and the number of empty inventory/hotbar slots.

All three panels provide continuous animation feedback: an item entering an empty slot fades in with a flash, while one leaving a slot shrinks and fades out; increases to item or indicator counts pulse the icon and text together; equipment and tools shake with increasing intensity at 10% durability or less. Newly acquired status effects stretch and fade in, removed effects contract and fade out, and position or width changes caused by additions, removals, or row compression slide smoothly. Additional feedback includes a green count-increase highlight, a cyan durability-repair pulse, and a red breathing warning at low durability.

#### 37.3 Contextual Bars & Recipe Book

- **`ContextualBarMixin`**: For the experience bar (`ExperienceBar`), locator bar (`LocatorBar`), and jumpable-vehicle bar (`JumpableVehicleBar`), cancels the vanilla sprite-sheet background and substitutes a YZUI rounded fill bar (width matches vanilla `ContextualBar#WIDTH` = 182) while preserving `LocatorBar`'s waypoint indicator rendering; the XP number is centered within the health/hunger bar area
- **Recipe book**: The new layout uses grouped categories like the main menu and spaces between recipe slots. Both YZUI layouts use a filter switch and book and page icons. The main panel and slots slide as the book opens or closes.
- **Brewing guide**: In the new layout, the guide opens and closes alongside the brewing stand panel, with the same page slide and fade as the settings list.

### 38. Invisible Item Frames ★NEW

Two custom items whose placed frame entity is invisible (only the displayed item shows), ideal for decoration and display walls:

| Item                                                        | Recipe                                         |
| ----------------------------------------------------------- | ---------------------------------------------- |
| **Invisible Item Frame** (`invisible_item_frame`)           | Item Frame + Phantom Membrane (shapeless)      |
| **Invisible Glow Item Frame** (`invisible_glow_item_frame`) | Glow Item Frame + Phantom Membrane (shapeless) |

`InvisibleItemFrameItem` / `InvisibleGlowItemFrameItem` override `useOn` to perform their own placement validation, attachment-face computation, and entity spawning, marking the entity invisible after spawn. Both appear in the "Youzai World → Utilities" creative group.

### 39. Technoblade Memorial Crown ★NEW

An easter egg: name a pig **`Technoblade`** and a crown renders on its head (separate adult / baby models and textures).

- **Implementation**: `TechnoCrownFeatureRenderer` is attached as a `RenderLayer` by `PigRendererMixin` at the tail of the `PigRenderer` constructor; `PigRenderStateMixin` + the `RenderCrownDuck` accessor compute crown visibility each frame from the custom name
- **Textures**: `assets/minecraft/textures/entity/pig/technocrown_adult.png` / `technocrown_baby.png`
- Adapted from technomodel by thecolonel63 (MIT License)

### 40. Music Disc System ★NEW

Music disc items implemented using MC 26.2's new `JUKEBOX_PLAYABLE` DataComponent + `JukeboxSong` datapack registry system.

- **Disc**: `music_disc_cloud_genshin` (Cloud Genshin promotional track), Epic rarity, ~47s duration
- **Implementation**: The item uses `Item.Properties.jukeboxPlayable(ResourceKey<JukeboxSong>)` to inject playback capability; the `JukeboxSong` is defined in `data/youzaiworldcore/jukebox_song/cloud_genshin.json`; the corresponding `SoundEvent` (`youzaiworldcore:cloud_genshin`) is registered by `ModSoundEvents` during mod init into `BuiltInRegistries.SOUND_EVENT`
- **Group**: Located under "Youzai World → Utilities" in the creative inventory

### 41. Meme Painting System ★NEW

12 custom paintings in the "Paintings" group of the shared Youzai World creative tab (`youzaiworldcore:youzai_world`).

- **Paintings**: `meme_01`–`meme_12`, Uncommon rarity, sizes from 1×1 to 4×4
- **Registration**: Defined via `PaintingVariant` in `data/youzaiworldcore/painting_variant/`, textures in `assets/youzaiworldcore/textures/painting/`
- **Drop**: Breaking custom paintings drops the corresponding item (vanilla paintings don't drop), implemented by `MemePaintingDropMixin`

### 42. Tool HUD Overlay ★NEW

Client-side HUD enhancement (`client/hud/ToolInfoOverlay`). Every 10 ticks (0.5s) it shows a line of tool info in the action bar, auto-refreshing with the held item:

- **Clock**: in-game time + day count
- **Compass**: 8-direction heading
- **Recovery Compass**: last death coordinates + dimension

Controlled by the `tool_info_overlay` per-player toggle (default on, server-authoritative, synced via `FunctionToggleSyncPayload`).

### 43. Per-Player Function Toggle System ★NEW

Server-authoritative per-player toggles for preference features. `FunctionToggleManager` persists UUID-keyed state in the `function_module` section of `yzwc/server/config/user_settings/<UUID>.json` — 7 keys total (all default on): `ladder_extend_downward` (sneak-place ladder extension), `crop_xp_drop` (crop XP), `tool_info_overlay` (tool info HUD), `block_animation` (block environment particles), `crafting_sound` (crafting sound), `item_sparkle` (item spark particles), `damage_numbers` (damage numbers). Client-rendered feature toggles are synchronized through `FunctionToggleSyncPayload` (S→C); damage numbers are filtered per recipient on the server, so disabled players no longer receive `DamageNumberPayload`. Command `/yzwc function <key> [true|false]` (omit to query); `damage_numbers` is self-service, the rest require `function.set` (OP 4).

---

### 44. Youzai Map (YZMAP)

An independent implementation based on Conflux Map's documented features, without its source, assets or dependencies.

- **Minimap and fullscreen map:** circular, square or rounded borders, rotation, zoom, panning, chunk grid, coordinates and biome information.
- **Fullscreen layout** — The map fills the window, with zoom and recenter controls on the left and explored floors on the right. Hover over the map to see the coordinates and biome under the pointer at the top centre. Both maps show player heads with facing arrows. The five bottom buttons open full-height panels from the right. Left-click a waypoint for details or right-click the map and choose New waypoint. The new waypoint form slides in from the right whether you use the map menu, the waypoint list, `N`, or `/yzwc map add`. Click the backdrop to close the panel or press Esc to go back one level.
- **Player sharing panel:** the right-hand Location sharing panel has four counted tabs: visible players, sharing list, requests and blocked players. Search by name or UUID, view heads and online status, locate/track visible players, and select online players in a dedicated picker. The scope selector explicitly offers sharing-list-only or everyone-except-blocked access; removing someone from the list does not stop sharing in open mode. Actions wait for server confirmation and show success, rejection or timeout; refreshes retain search and focus, and small windows use compact cards. Rules remain in player scopes in the server map SQLite database, with requests lasting until shutdown. The master sharing switch and server filtering still apply; map icon visibility does not change the management list.
- **Map controls:** the five bottom entries for settings, waypoints, players, radar and dimensions show an icon above the text. Each row uses the main menu’s connected button style and the vertical zoom slider matches Settings. Equal-width buttons are centred on each row and wrap for narrow windows or longer translations. The zoom and recenter controls move up to make room.
- **Waypoint list overlay:** the map button, `U`, and `/yzwc map waypoints` open the two-column waypoint manager on the right. Right-click a waypoint to open its action menu. Deleting a waypoint requires confirmation. Dimension/category filters, search, timestamps, coordinates and fixed selection actions remain available; moving to a custom group stays inside the overlay. Ordinary waypoint details add coordinate sharing, category editing and pencil/checkmark editing of private notes, with tracking at the bottom.
- **Right-hand map panels:** dimensions are grouped by server dimension pools in two columns; a target icon marks the player's current dimension. Create, rename, copy coordinates, select custom groups, and create-and-track waypoints inside the map. Multiline private descriptions are stored per save in client map SQLite records. Activated anchors support saving a private waypoint copy, renaming/removal through the existing anchor protocol, teleporting and navigation. Existing anchor costs and dimension restrictions apply. The backdrop blocks map input until the panel and backdrop have finished closing. The map session packet now carries dimension-pool metadata; update client and server together.
- **Quick map settings** — The right panel keeps the current map position and zoom. Scroll to change marker visibility or remember the last map position. Hidden markers cannot receive clicks. Open More settings at the bottom for the full settings page.
- **Waypoint management:** the dimension/group tree and waypoint cards share a two-column page with independent scrolling. Search, coordinates, timestamps, locating, navigation, ordering, visibility, chat coordinate sharing remain available. Players can create up to 64 custom groups, edit their names and icons, or delete them with a second confirmation. The built-in library offers eight icons; multiple groups may share an icon. All three waypoint editors use the same paginated group picker. The default death group cannot be edited or deleted, and death points are assigned automatically; other new points start ungrouped. Deleting a custom group moves its waypoints in all dimensions to Ungrouped while preserving locations and notes. Groups and private waypoints are stored locally per server save, shared across dimensions and independent of other players. The manager, search and tooltips use group names and icons; map and world markers use each waypoint's own colored dot independently of its group icon. The previous fixed groups are removed, with existing waypoints retained.
- **Explored floors:** actual underground visits unlock existing eight-block height bands in the visited chunk; server background captures and map browsing do not unlock them. Records are stored per save in the client SQLite `explored` table, flushed every ten seconds and before disconnect/save changes, with a 65,536-record limit. Previous exploration is not inferred from cached terrain. The waypoint snapshot packet now includes a separate owner-only anchor list; update both client and server together.
- **YZUI / YZHUD:** group icons use English filenames and white masks that preserve the original alpha channel, tinted live for light/dark themes and normal/selected/disabled states; maps and navigation use colored waypoint dots, with matching beacon beams. Live theme and visual-style colors, minimap placement controlled by the draggable HUD layout, and shared HUD opacity.
- **Simplified map settings:** the everyday panel has ten entries, with separate appearance, map-information and mob-category menus. Marker display offers Hidden, Icons, and Icons + labels. Tamed mobs belong to the friendly category; player heads, target highlights, labels below icons, lighting and server subscriptions use fixed behavior. Advanced settings group terrain diagnostics and navigation parameters without repeating everyday switches. Position sharing is a single switch in the player panel, reflecting server-confirmed state and preserving allowed/blocked lists when disabled. World-space navigation remains independent. Sharing state uses `map_social_v2`; update client and server together.
- **Layers:** surface, automatic caves, fixed height, top/Nether roof, biome colors and optional server chunk-load information. Automatic cave detection counts obstructing blocks above the player's head: up to 4 keeps the surface map, while 5 or more switches to caves. Air, leaves, glass and surface water do not count, and gaps do not reset the total. All dimensions and explored-floor recording use the same rule.
- **Waypoints:** only personal private points and activated anchors, search/groups; new private points receive an automatic color. Clicking the color edit control opens a color picker with click/drag selection, a live preview and optional RGB input. Death markers, Overworld/Nether 1:8 projection and in-world navigation positioned at the saved XYZ coordinates, with matching beacon beams extending upward and downward, three-dimensional distance and edge indicators. World markers and beams hide within 5 metres; reaching the target in its actual dimension automatically ends navigation. F10 toggles both world markers and beams.
- **Radar:** fullscreen Radar lists every enabled mob type in a textured icon grid, searchable by name or registry ID, including types with no nearby instances. Selecting a type continuously highlights matches within simulation range on the same actual layer as the player on both maps. Surface and underground mobs are separated; underground matches must share the same eight-block height band. Radar no longer displays found-mob counts. Offscreen matches on the same layer have edge indicators, and the panel can clear the selection or show the whole range. The server queries existing entity indexes to include mobs beyond vanilla client tracking range, bounded by the smaller client/server simulation distance without loading or generating chunks. Regular mob markers also use icons extracted from model heads and actual textures, including resource packs; non-cuboid models use vanilla GUI texture rendering. Player heads and category switches remain available.
- **Coordinate sharing:** copy coordinates or open a chat draft. Drawing, movement trails, all map data import/export (including native formats), and PNG export have been removed.
- **Server sharing:** persistent explored terrain, optional player position sharing and the recipient's activated anchors. Public waypoints and automatic structure markers are removed, including previously generated markers. Waypoint sharing opens a chat draft containing the name, coordinates and dimension; it never adds points to another player's map automatically. Map teleport is disabled by default and still checks authentication and permissions.

Default keys: `M` map, `H` minimap, `N` new waypoint, `U` waypoint list, `J` waypoint visibility, `Y` layer, `[`/`]` zoom, `,` settings, `F9` refresh, `F10` in-world waypoint visibility. All are rebindable.

Client display and layout settings, private records and terrain use `yzwc/client/map_module/map.db`. Server settings use `yzwc/server/data/map_module/map.db`, and world terrain uses `<world>/data/yzwc/data/map_module/map.db`. With in-game terrain sharing enabled, the server builds surface, roof and underground layers from saved chunks. The YZApi dashboard reads its map and live player locations from ElementsPanel. See the [map guide](docs/YZMAP.md).

---

### Guide book

Press the rebindable vanilla advancement key (default `L`) to open the YZUI guide tree. It supports routes, dragging and zooming, search, node details, JEI recipes, Wiki / image references, manual tracking, and pending rewards. Other vanilla and datapack advancements have a separate view. The guide HUD uses the existing layout editor and provides completion animation and sound.

The bundled Chinese guide contains **29 routes and 394 nodes** covering vanilla Minecraft, Create, Farmer's Delight and addons, Kaleidoscope, Twilight Forest, Sophisticated Backpacks, and Macaw's mods. Dependencies support AND / OR groups and merging branches; conditions achieved before unlocking are retained. Routes requiring missing mods are hidden. Experience points are automatic; items, levels, and timed effects require manual claiming, with red-dot reminders.

`/yzwc guide_book` shows personal status. Administrators can inspect, reset, modify completion or manual reward eligibility, and undo their own last modifying command once. Cancellation and undo retain issued reward history; reset clears it and permits rewards again. Issued rewards are not removed. Player records use `<world>/data/yzwc/data/guide_book_module/<UUID>.json`; definitions use `data/<namespace>/guide_book/{route,node}/` and vanilla `/reload`. See the [module guide (Chinese)](docs/GUIDE_BOOK.md) for commands, Java / MCFUNCTION conditions and validation, and the [coverage manifest](docs/GUIDE_BOOK_COVERAGE.json) for content versions.

---

### Daily player data backups

Backups start at 04:00 in the server's system time zone. A server started after 04:00 creates that day's backup if it is missing. A normal shutdown creates another backup after the final save. A crash that reaches the game's exception handler triggers a backup attempt. After a forced termination or power loss, the next startup archives data already saved to disk.

Each module writes to `<world>/data/yzwc/backup/<module>/backups/`. Daily archives use `daily-YYYY-MM-DD.zip`. Shutdown and crash archives use the `shutdown-` or `crash-` prefix followed by a timestamp with milliseconds. A completed batch can be restored together. Each world retains the 15 most recent backup runs across all three triggers. When the limit is exceeded, cleanup removes the oldest batch and its module archives.

| Module | Data |
| --- | --- |
| `pet_module` | Pet registry |
| `skill_module` | Adventure levels and player attributes |
| `dimensional_inventories_module` | Per-pool player files, recovery files, and active vanilla player data |
| `status_module` | Mod and vanilla player statistics |
| `double_doors_module` | Per-player double door preferences |
| `function_module` | Per-player feature preferences |
| `teleport_anchor_module` | Player teleport anchor lists |
| `map_module` | Player sharing rules and locally recorded positions |

Use `/yzwc backup list [module]` to see recent backup IDs. Omitting the module lists completed batches. Run `/yzwc backup restore <module|all> [backup_id]` to queue a restore. A daily archive can be selected by date, such as `2026-11-27`. For a shutdown or crash archive, use its full ID from the list, such as `shutdown-2026-11-27_20-30-00_000`. The default is the latest available backup.

The next server start restores every player's data for the selected modules and removes records created after the chosen backup. Skills, player preferences, and map sharing rules are shared across worlds in the same game directory.

Accounts, mail, skins, capes, and uploaded statistics are stored by the separate YouzaiWorldApi service. The daily archives cover Core's local server data.

## 📜 Command Tree

All commands use `/yzwc` as the root command. Gameplay subcommands marked **(client command)** parse arguments and forward them to the authoritative server-side packet receiver. Local display settings such as chat style are handled directly on the client.

```
/yzwc
├── guide_book  # Personal route status, available to everyone
│   ├── reset all | reset only <player>
│   ├── view node <node_id> | view player <player> [node_id]
│   ├── set all <node_id> <true|false> | set only <player> <node_id> <true|false>
│   ├── set reward all <node_id> <true|false> | set reward only <player> <node_id> <true|false>
│   ├── undo  # Undo own last modifying command once
│   └── criterion <players> <node_id> <criterion>  # Submit conditions from vanilla functions
│
├── backup list [module] | restore <module|all> [backup_id]  # Player data backups, admins
│
├── chat_style [plain|gradient]  # Local chat palette; defaults to plain, no name queries the current style
│
├── map [settings|waypoints|add|refresh]  # Local map UI
│   ├── position <show|hide>
│   ├── stats
│   └── upload  # Administrator upload to the dashboard
│
├── teleport_world <targets> <dimension> [x] [y] [z] [yRot] [xRot]
│   ├── Permission: youzaiworldcore.command.teleport_world (OP 4)
│   └── Example: /yzwc teleport_world @p minecraft:overworld 0 64 0
│
├── open_menu <menu_name> [target]
│   ├── Permission: youzaiworldcore.command.open_menu (OP 4)
│   ├── Valid menus: main / switch_world / settings / about_me
│   └── Example: /yzwc open_menu main
│
├── world_pool
│   ├── Permission: youzaiworldcore.command.world_pool (OP 4)
│   ├── teleport <targets> <pool_id>     → Teleport to dimension pool
│   └── list                             → List all dimension pools
│
├── teleport_anchor list [player]
│   ├── Permission: youzaiworldcore.command.teleport_anchor (OP 4)
│   └── List anchors with clickable teleport links
│
├── event
│   ├── naturally_charged_creepers
│   │   ├── enable [true|false]           → Enable/disable naturally charged creepers (omit to query)
│   │   └── settings chance [double]      → Set charge probability 0.0~1.0 (omit to query)
│   ├── trial_vault
│   │   └── enable [true|false]           → Enable/disable unlimited trial vault rewards (omit to query)
│   ├── laowu
│   │   ├── enable [true|false]           → Enable/disable Laowu Meme global toggle (omit to query)
│   │   └── settings cd [seconds]         → Set/query Laowu Meme cooldown (≥60s)
│   ├── death_sound enable [true|false]       → Death sound (omit to query)
│   ├── jukebox_loop enable [true|false]      → Jukebox loop (omit to query)
│   ├── baby_zombie_weak enable [true|false]  → Baby zombie nerf (omit to query)
│   ├── wither_skull_drop enable [true|false] → Wither skull guaranteed drop (omit to query)
│   ├── trident_void_protect enable [true|false] → Trident void protection (omit to query)
│   ├── crop_xp_drop enable [true|false]      → Crop XP drop (omit to query)
│   └── Permissions: .query (everyone) / .set (OP 4)
│
├── pet <args...>                         ← (client command, forwarded to server)
│   ├── list                                          → List own and trusted pets
│   ├── set <internalName> rename <newName>           → Rename (owner)
│   ├── set <internalName> mode <mode>                  → Switch to an available behavior mode
│   ├── set <internalName> trust add|remove <player> | trust list → Trust management
│   ├── set <internalName> release_life [force]       → Release (confirmation required)
│   ├── set <internalName> transfer <newOwner>        → Transfer ownership
│   └── highlight <internalName>                      → Highlight (Glowing 5s)
│
├── mail <args...>                         ← (client command, forwarded to server)
│   ├── send_mail                                    → Open compose GUI (requires mail permission)
│   ├── sent                                        → Open sent-mail management list
│   ├── recall <mailId>                             → Recall a sent mail
│   ├── purge [player|all]                          → Purge expired mail
│   └── list [player]                               → View a player's mailbox
│
├── function dynamic_lights [true|false]  ← Local dynamic lights, off by default; no argument queries
│
├── function invisibility <true/false>    ← (client command)
│   ├── Permission: youzaiworldcore.command.function.invisibility (OP 4)
│   └── Requires Creative mode
│
├── function double_doors <true/false>    ← (client command)
│   ├── Permission: youzaiworldcore.command.function.double_doors (self, everyone can run)
│   └── Omit to query own status; new players enabled by default; state persisted to double_doors_players.json
│
├── function ladder_extend_downward [true|false]  ← sneak-place ladder extension downward (per-player, default on)
├── function tool_info_overlay [true|false]       ← tool info HUD (clock/compass/recovery compass, default on)
├── function block_animation [true|false]         ← block environment particles (beacon/brewing/enchanting/dragon egg, default on)
├── function crafting_sound [true|false]          ← crafting sound (default on)
├── function item_sparkle [true|false]            ← item entity spark particles (default on)
│
├── function damage_numbers [true|false]
│   ├── Permission: youzaiworldcore.command.function.damage_numbers (self, everyone can run)
│   └── Omit to query own status; new players enabled by default; state persisted to function_toggles.json
│
├── reload
│   ├── Permission: youzaiworldcore.command.reload (OP 4)
│   └── Reload account data and config at runtime
│
├── afk                                     ← (server-side command)
│   ├── Permission: youzaiworldcore.command.function.afk (self toggle) / admin (status/list/settings)
│   ├── (no args)                          → Toggle AFK state
│   ├── status [player]                    → Query own/other's AFK status
│   ├── list                               → List all AFK players (admin)
│   └── settings <key> <value>             → Modify AFK config at runtime (admin)
│
├── account
    ├── 📋 Player Commands:
    │   ├── register <password> <confirm>           ← Register (4–128 chars)
    │   ├── login <password>                        ← Login (5 attempts, 5 min cooldown)
    │   ├── logout                                  ← Logout (blocked while invisible)
    │   ├── deactivate <password>                   ← Delete account
    │   └── change_password <old> <new> <confirm>   ← Change password
    │
    └── 🔧 Admin Commands (OP 4):
        ├── mgr create <player> <pass> <confirm>         ← Create offline account
        ├── mgr reset_password <player> <pass> <confirm> ← Reset password
        ├── mgr delete <player>                          ← Delete account
        └── mgr login_cooldown
            ├── (no args)        ← Display setting
            ├── set <seconds>    ← Set (-1=never, 0=permanent, >0=timed)
            ├── status <player>  ← Query lock status
            └── unlock <player>  ← Unlock account
├── status
│   ├── <player> list                          → View player's stats (perm .query)
│   ├── upload                                  → Trigger stats upload (server console only)
│   └── Permissions: .query (OP 4; upload is console-only)
└── update [check]
    ├── Permission: youzaiworldcore.command.update (OP 4)
    └── Check for mod updates (fetches remote version info, reports normal/forced update + download link)
```

> **Client command note**: `/yzwc chat_style` directly updates local display settings and redraws chat history. `/yzwc pet`, `/yzwc mail`, `/yzwc function invisibility`, and `/yzwc function double_doors` are registered on the client and only parse arguments, forwarding them through the corresponding C→S packets (`PetCommandPayload` / `MailComposeOpenPayload` and other mail packets / `InvisibilityPayload` / `DoubleDoorsTogglePayload`); the server holds the authoritative state and permission checks. `/yzwc md`, `/yzwc function damage_numbers`, and other server branches without a client executor are routed unchanged to the server for argument and permission checks. New server branches do not require updates to the client placeholder list. See [command routing](docs/COMMAND_ROUTING.md) (Chinese).

### Permission Nodes Overview

| Permission Node                                             | Description                                       | Fallback                 |
| ----------------------------------------------------------- | ------------------------------------------------- | ------------------------ |
| `youzaiworldcore.command.teleport_world`                    | Cross-dimension teleport                          | OP 4                     |
| `youzaiworldcore.command.open_menu`                         | Open GUI menu                                     | OP 4                     |
| `youzaiworldcore.admin.menu`                                 | Access the in-game management menu                | OP 4                     |
| `youzaiworldcore.command.netmusic.mgr` | Manage NetEase Cloud Music and rooms | OP 4 |
| `youzaiworldcore.command.reload`                            | Mod reload                                        | OP 4                     |
| `youzaiworldcore.command.world_pool`                        | Dimension pool management                         | OP 4                     |
| `youzaiworldcore.command.md` | Create, bind, reset, delete and import managed dimensions | OP 4 |
| `youzaiworldcore.command.teleport_anchor`                   | Teleport anchor management                        | OP 4                     |
| `youzaiworldcore.command.backup.admin` | List and restore player data backups | Vanilla administrator |
| `youzaiworldcore.command.guide_book.admin` | Guide management and function conditions; personal status is public | Vanilla administrator |
| `youzaiworldcore.command.map.teleport` | Teleport to a map coordinate | OP 4 and explicitly enabled in config |
| `youzaiworldcore.command.function.invisibility`             | Invisibility function                             | OP 4                     |
| `youzaiworldcore.command.function.double_doors`             | Double Doors function (self toggle / query)       | Everyone (self-only)     |
| `youzaiworldcore.command.function.damage_numbers`           | Damage number display (self toggle / query)       | Everyone (self-only)     |
| `youzaiworldcore.command.function.afk`                     | AFK self toggle                                   | Everyone (self-only)     |
| `youzaiworldcore.command.admin.afk`                        | AFK admin (status/list/settings)                  | OP 4                     |
| `youzaiworldcore.command.event.query`                       | Event management query (omit arg = query)         | Everyone                 |
| `youzaiworldcore.command.event.set`                         | Event management modify (enable / settings)       | OP 4                     |
| `youzaiworldcore.command.function.query`                    | Per-player function toggle query (omit arg = query) | Everyone               |
| `youzaiworldcore.command.function.set`                      | Per-player function toggle modify (enable, etc.)  | OP 4                     |
| `youzaiworldcore.command.pet.list`                          | View pet list                                     | Everyone                 |
| `youzaiworldcore.command.pet.set`                           | Pet settings (rename/mode/trust/release/transfer) | Everyone (own pets)      |
| `youzaiworldcore.command.pet.highlight`                     | Highlight pet                                     | Everyone (owner/trusted) |
| `youzaiworldcore.command.pet`                               | Pet module parent permission (base)               | OP 4                     |
| `youzaiworldcore.mail`                                      | Mail system (compose/sent/recall/purge/list)      | OP 4                     |
| `youzaiworldcore.admin.junior`                              | Junior administrator cosmetic title              | Without LuckPerms, OP admins unlock all three tiers |
| `youzaiworldcore.admin.middle`                              | Middle administrator cosmetic title              | Without LuckPerms, OP admins unlock all three tiers |
| `youzaiworldcore.admin.senior`                              | Senior administrator cosmetic title              | Without LuckPerms, OP admins unlock all three tiers |
| `youzaiworldcore.command.status.query`                      | View stats                                        | OP 4                     |
| `youzaiworldcore.command.update`                            | Update check                                      | OP 4                     |
| `youzaiworldcore.command.account.mgr.create`                | Create account                                    | OP 4                     |
| `youzaiworldcore.command.account.mgr.reset_password`        | Reset password                                    | OP 4                     |
| `youzaiworldcore.command.account.mgr.delete`                | Delete account                                    | OP 4                     |
| `youzaiworldcore.command.account.mgr.login_cooldown`        | Login cooldown                                    | OP 4                     |
| `youzaiworldcore.command.account.mgr.login_cooldown.status` | Lock status query                                 | OP 4                     |
| `youzaiworldcore.command.account.mgr.login_cooldown.unlock` | Unlock                                            | OP 4                     |
| `youzaiworldcore.command.account.mgr.*`                     | Account mgr wildcard                              | OP 4                     |
| `youzaiworldcore.command.*`                                 | All commands wildcard                             | —                        |
| `youzaiworldcore.*`                                         | Full mod wildcard                                 | —                        |

---

## 🖥️ Menus & Network Packets

### GUI Menu IDs

| Internal ID    | Name         | Hierarchy           |
| -------------- | ------------ | ------------------- |
| `main`         | Main Menu    | Root                |
| `switch_world` | Switch World | Main → Switch World |
| `settings`     | Settings     | Main → Settings     |
| `about_me`     | About Me     | Main → About Me     |

### Container Menu Types

| ID                    | Block               |
| --------------------- | ------------------- |
| `decomposition_table` | Decomposition Table |
| `fly_beacon`          | Fly Beacon          |

### Network Packets

> Note: the `world_pool_teleport` packet class lives in the `dimensionalinventories` package; the rest (including the 18 mail packets) are in the `network` package.

| Packet ID                   | Direction | Purpose                                                                                       |
| --------------------------- | --------- | --------------------------------------------------------------------------------------------- |
| `open_menu`                 | S→C       | Open GUI menu                                                                                 |
| `guide_book_action` | C→S | Request own guide state, open, track, or claim rewards |
| `guide_book_snapshot` | S→C | Bounded chunks of definitions, own progress, rewards, and native advancements |
| `world_pool_menu_request`   | C→S       | Request the public world catalog or a switch, with a request ID                              |
| `world_pool_menu_state`     | S→C       | Public world names, modes, availability, and the current world                               |
| `world_pool_teleport_result` | S→C      | Confirmed switch result and original server feedback                                         |
| `open_auth_screen`          | S→C       | Open auth screen                                                                              |
| `registration_email_state` | S→C       | Sync email-registration steps, request results, and countdowns                                |
| `mana_sync`                 | S→C       | Sync mana values                                                                              |
| `level_exp_sync`            | S→C       | Sync adventure level XP                                                                       |
| `damage_number`             | S→C       | Sync the hit position and actual damage for client-side world-space numbers                   |
| `attribute_sync`            | S→C       | Sync player attribute data (skill points / attributes / level)                                |
| `teleport_anchor_list`      | S→C       | Send point list                                                                               |
| `teleport_anchor_open_name` | S→C       | Open anchor naming screen                                                                     |
| `mail_unread_count`         | S→C       | Sync unread count + compose permission (canSend)                                              |
| `mail_player_list`          | S→C       | Registered player-name list (for the compose screen's "Pick Players" popup)                   |
| `open_mail_compose`         | S→C       | Open compose GUI                                                                              |
| `mail_list`                 | S→C       | Send inbox list                                                                               |
| `mail_sent_list`            | S→C       | Send sent-mail list                                                                           |
| `mail_update`               | S→C       | Add/update/remove a single mail                                                               |
| `mail_op_result`            | S→C       | Mail operation result feedback                                                                |
| `function_toggle_sync`      | S→C       | Sync function toggle state (double doors, etc.)                                              |
| `laowu_meme_trigger`        | S→C       | Trigger Laowu Meme particles/sounds                                                          |
| `laowu_meme_stop`           | S→C       | Stop Laowu Meme client effects                                                               |
| `teleport_stone_interrupt`  | S→C       | Interrupt teleport stone/scroll charge                                                       |
| `in_place_respawn_info`     | S→C       | Sync whether the death dimension allows respawning here and its level cost                    |
| `in_place_respawn_result`   | S→C       | Return approval or rejection for a respawn-here request                                       |
| `title_state`               | S→C       | Sync the title catalog, this player's grants, and online equipped-title snapshots              |
| `registration_email_request` | C→S      | Submit an email address or email verification code                                             |
| `world_pool_teleport`       | C→S       | Request dimension pool teleport                                                               |
| `in_place_respawn_request`  | C→S       | Request a level-paid respawn at the death position                                             |
| `teleport_anchor_activate`  | C→S       | Activate anchor                                                                               |
| `teleport_anchor_teleport`  | C→S       | Request teleport                                                                              |
| `teleport_anchor_delete`    | C→S       | Delete point                                                                                  |
| `teleport_anchor_rename`    | C→S       | Rename point                                                                                  |
| `teleport_anchor_reorder`   | C→S       | Reorder points                                                                                |
| `decompose_item`            | C→S       | Decompose item                                                                                |
| `fly_beacon_active`         | C→S       | Toggle fly beacon                                                                             |
| `invisibility_toggle`       | C→S       | Toggle / disable own invisibility                                                             |
| `attribute_upgrade`         | C→S       | Request to allocate a point to an attribute                                                   |
| `double_doors_toggle`       | C→S       | Toggle / query own Double Doors setting                                                       |
| `pet_command`               | C→S       | Forward `/yzwc pet` client command to server                                                  |
| `trinket_interact`          | C→S       | YZUI trinket interaction (place/take/swap/quick-move; trusts client cursor in creative only)  |
| `inventory_collect`        | C→S       | Collect a matching slot stack into the cursor during YZUI survival left-drag                 |
| `mail_compose_open`         | C→S       | Request to open compose GUI                                                                   |
| `mail_open`                 | C→S       | Request inbox list                                                                            |
| `mail_sent_list_request`    | C→S       | Request sent-mail list                                                                        |
| `mail_recall`               | C→S       | Recall mail                                                                                   |
| `mail_purge`                | C→S       | Purge expired mail                                                                            |
| `mail_list_request`         | C→S       | View a player's mailbox                                                                       |
| `mail_fetch`                | C→S       | Fetch full mail for editing                                                                   |
| `mail_action`               | C→S       | Open/read/star/claim/delete                                                                   |
| `mail_admin_send`           | C→S       | Publish mail                                                                                  |
| `mail_admin_edit`           | C→S       | Edit/cancel-edit mail                                                                         |
| `mail_player_list_request`  | C→S       | Request the registered player-name list                                                       |
| `afk_heartbeat_v2` | C→S | AFK input sequence and idle duration; flushed before sending commands |
| `afk_state_v2` | S→C | AFK state and configured nameplate prefix |
| `title_state_request`       | C→S       | Request a refresh of the current player's title state                                          |
| `title_equip`               | C→S       | Request equipping a title; an empty ID unequips the current title                              |
| `map_view_request` | C→S | Subscribe to a bounded viewport in a dimension/layer/height |
| `map_action` | C→S | Position visibility or authorized teleport |
| `map_session` | S→C | Stable world UUID, capabilities and dimension height limits |
| `map_tile` | S→C | Explored chunk colors, heights, lighting and biomes |
| `map_waypoints` | S→C | Recipient's activated anchors; the legacy public-point list is always empty |
| `map_live` | S→C | Shared online player locations and optional chunk-load levels |
| `map_mob_query_v2` | C→S | Query a mob type within simulation range; the server controls origin and dimension |
| `map_mob_snapshot_v2` | S→C | Request-correlated mob positions and actual layers in bounded batches, applied after all parts arrive |
| `map_action_result` | S→C | Position-sharing or map-teleport confirmation |

---

JEI ingredient lists, bookmarks, lookup history, recipes, search completions and optional configuration screens follow the current in-game YZUI appearance. Backpack upgrades retain JEI exclusion areas. See [JEI YZUI](docs/YZUI_JEI.md) for installation and acceptance checks.

## 🔧 Tech Stack & Dependencies

| Dependency             | Version                                | Purpose                                                         |
| ---------------------- | -------------------------------------- | --------------------------------------------------------------- |
| Minecraft              | 26.3                                   | Engine                                                          |
| Fabric Loader          | 0.20.1                                 | Mod loader                                                      |
| Fabric API             | 0.169.0+26.3                           | Standard API                                                    |
| ModMenu                | 21.0.2                                 | Mod menu integration                                            |
| Placeholder API        | 3.2.0+26.3                             | Text placeholders                                               |
| Trinkets               | >=4.2.1+26.3, <4.3 (`trinkets_updated`) | Trinket slots (verified against 4.2.1+26.3; hard dependency)    |
| GeckoLib               | 5.5.7+                                 | Entity animation & model rendering (hard dependency)            |
| Moog's Structure Lib   | 4.1.0-fabric-26.3                       | Declared dependency (referenced by village structure injection) |
| Jade                   | 26.3.5+fabric (optional)                | YZUI theme integration                                          |
| Fabric Permissions API | 0.7.2 (bundled)                        | Cross-mod permission API                                        |
| Reflect / unchecked    | 1.6.4 / 1.9.2 (bundled)                | Startup entrypoint tracing and reflection support                |
| SQLite JDBC            | 3.54.1.0 (bundled)                     | Map persistence and native drivers                              |
| ASM / ASM Tree         | 9.11.1 (compile only)                  | Startup bytecode transformation; Loader supplies the runtime     |
| LuckPerms              | 5.5 (suggested runtime)                | Advanced permission control                                     |
| JEI / MezzConfig | 31.25.0.136 / 0.7.1 (required on both sides) | Recipes, ingredient lists and in-game YZUI styling |
| MezzConfig GUI | mc26.3-0.6.6 (optional client GUI) | JEI configuration screens and themed controls |
| ZXing / JLayer / jFLAC | 3.5.4 / 1.0.1 / 1.5.2 (bundled) | Local music QR codes and audio decoding |

**Build Requirements**: JDK 25+ · Gradle 9.9.4 (Fabric Loom 1.19.7) · Mod version in `gradle.properties`. Minecraft support is limited to the 26.3 series; 26.4 requires another API review.

The guide's content mods and profession workstation reference integration are listed as 31 strong recommendations in `fabric.mod.json` under `recommends`. These include Create, Farmer's Delight and addons, Kaleidoscope, Twilight Forest, Sophisticated Backpacks, Macaw's mods, and the Croptopia / BetterNether / BetterEnd providers. Missing recommended mods hide their routes; existing hard dependencies remain in `depends`. The local `run/mods` directory now contains 55 mods compatible with 26.3, including their required libraries. See the [26.3 development environment guide (Chinese)](docs/DEV_ENVIRONMENT_26_3.md) for the VS Code build fix, versions, and validation.

Compatibility fixes and verification commands: [Minecraft 26.3 compatibility notes](docs/COMPATIBILITY_26_3.md). Versions were checked on 2026-12-06; see the [dependency update record](docs/DEPENDENCIES_2026_12_06.md) for versions and sources. The optional backpack bridge previously passed checks against the Fabric continuation releases Backpacks 3.24.1.3 / Core 1.2.10.4. The current development directory uses Backpacks 3.24.1.6 / Core 1.2.10.10, with JEI and backpack theme integration verified through real Mixin transformations.

**Build & CI/CD**: GitHub Actions workflow (`.github/workflows/build.yml`) auto-builds on Ubuntu / Windows / macOS with JDK 25, with automatic Linux artifact upload.

---

## 🏗️ Project Structure

```
src/                                       # 452 Java source files (main 273 / client 179)
├── main/java/top/csituka/youzaiworldcore/
│   ├── YouzaiworldCore.java              # Main entry point
│   ├── account/                          # Account auth (data/command/mixin/util subpackages)
│   ├── block/ + entity/                  # Custom blocks & block entities
│   ├── command/                          # Command registration (Afk/Event/Function/Reload/TeleportAnchor/Update/Status)
│   ├── api/                              # Api bridge (ApiHttp shared HMAC transport + ApiServiceClient accounts/cosmetics)
│   ├── component/                        # Data components
│   ├── config/                           # Server external settings (global/per-player/event + per-module config, 17 sections)
│   ├── data/                             # Teleport anchor SavedData
│   ├── dimensionalinventories/           # Dimension pool system (incl. WorldPoolTeleportPayload)
│   ├── enchantment/                      # Custom enchantment ResourceKey registration (ModEnchantments, 12)
│   ├── enchlevellangpatch/               # Enchantment-level language patch (api + impl)
│   ├── event/                            # Event handlers (31: end portal, double doors, Laowu Meme, void staff, bone-meal sugar cane, charged creeper, warden, stonecutter, teleport-stone charge, leeching, wind charge, smelting, sun repair, spirit turbo, baby zombie, jukebox loop, craft sound, painting drop, anvil repair, death sound, etc.)
│   ├── entity/seat/                      # Seat entity system
│   ├── invisibility/                     # Invisibility system
│   ├── item/                             # Items, tools, creative tab (1, with 9 groups), presets (9), invisible item frames
│   ├── luckperms/                        # LuckPerms integration (LuckPermsHelper unified auth)
│   ├── mail/                             # Mail system (Mail / MailManager / MailApiClient / MailSettings / MailPermissionHelper; data lives on the Api server)
│   ├── mana/                             # Mana system
│   ├── mixin/                            # Mixins (35; subpackages: afk / babyzombie / chargedcreeper / craftsound / damagenumber / doubledoors / invisibility / jukebox / painting / pet / seat / skill / trialvault)
│   ├── network/                          # Network packets (Payload + ModPayloadTypes + ModNetworking)
│   ├── pet/                              # Pet system (config/command/event subpackages + PetGlobalState/PetEntry)
│   ├── placeholders/                     # Placeholder API (32 placeholders)
│   ├── respawn/                          # In-place respawn (InPlaceRespawnManager)
│   ├── screen/                           # Container menus
│   ├── skill/                            # Adventure level + attribute system
│   ├── sound/                            # Custom SoundEvent (1: cloud_genshin)
│   ├── status/                           # Stats system (StatsManager, 77 metrics + commands)
│   ├── trialvault/                       # Unlimited trial vault reward config (TrialVaultConfig)
│   ├── update/                           # Update checker (UpdateChecker + 5 supporting files)
│   ├── util/                             # DebugLogger, TrinketHelper, BackupArchive, etc.
│   └── worldgen/                         # World generation (VillageStructureInjector)
│
├── client/java/top/csituka/youzaiworldcore/
│   ├── client/Client.java                # Client entry (registers highlight/border/anvil/mail commands, etc.)
│   ├── command/                          # Client commands (Invisibility / DoubleDoors / Pet / Mail forwarding + YzwcServerMirrorCommand placeholder mirror)
│   ├── config/                           # Client external settings (incl. yzuiEnabled) + ConfigIOManager (config import/export) + PlatformDetector
│   ├── effect/                           # Teleport FOV effect
│   ├── higherchat/                       # Chat box position optimization (HUD icon position tracking)
│   ├── highlightitem/                    # Item highlight (HighlightItemClient / HighLightCommands / Configurator / Colors / ItemComparator)
│   ├── itemborder/                       # Item border (ItemBorderClient / ItemBorderConfig / ItemBorderRenderer)
│   ├── anviluses/                        # Anvil use-count display (AnvilUsesClient)
│   ├── client/accessor/                  # Render accessors (RenderCrownDuck, ConnectScreenCancelAccess)
│   ├── hud/                              # Mana / adventure-level HUDs / YZUI inventory·equipment·status-effect·scoreboard·health·food·armor·oxygen HUDs / hotbar / ToolInfoOverlay
│   ├── skill/                            # Client adventure level / attribute data (ClientAttributeData)
│   ├── update/                           # Update checker client state (ClientUpdateState)
│   ├── mixin/client/                     # Client Mixins (60: title, options, button, pause, chat, loading, seat, rendering, pickup, enchant-patch, itemborder, YZUI inventory·health bar·contextual bar·recipe book, technocrown, AFK input, experimental warning skip, etc.)
│   ├── network/                          # Client network handling (ClientNetworking)
│   ├── laowumeme/                        # Laowu Meme client (Geo model/render/audio pool)
│   ├── particle/                         # Particle rendering (block animation / item sparkle)
│   ├── pickup/                           # Pickup display (item/XP floating notifications + subtitle capture)
│   ├── renderer/                         # Block/entity renderers (incl. teleport anchor BER, fly beacon BER, feature/TechnoCrownFeatureRenderer)
│   └── screen/                           # GUI screens (MenuScreen, Login/Register, YzuInventoryScreen/YzuCreativeInventoryScreen, MailScreen/MailComposeScreen/MailSentScreen, element/widget/block subpackages)
│
└── main/resources/
    ├── assets/youzaiworldcore/           # Textures, models, language files (10 languages), sounds (4 .ogg: cloud_genshin + laowu2/qiliang/zhanhou), painting textures (12 meme paintings)
    ├── data/                             # Advancements, recipes, loot tables, ore generation, dimensions (login_hall, youzai_world), structure templates (36 Youzai World structures, 4 Cloud Gates, 36 decorative landmarks, 5 village variants and 4 ruins), structure sets, template pools, enchantments (12 JSON), beginner tutorial functions (19), jukebox_song (1), trinkets slots
    └── fabric.mod.json                   # Mod metadata (declares fabric-api / placeholder-api / modmenu / moogs_structures / trinkets_updated / geckolib as hard dependencies)

.github/workflows/
└── build.yml                             # CI/CD build workflow
```

---

## 📦 Recipe List

| Recipe                                                        | Type      | Description                                                    |
| ------------------------------------------------------------- | --------- | -------------------------------------------------------------- |
| `flame_ingot_from_smelting_flame_ore` / `flame_ingot_from_blasting_flame_ore` | Smelting / Blasting | 1 Flame Ore → 1 Flame Ingot |
| `flame_staff` | Shaped | 3 Flame Ingots + 2 Blaze Rods → 1 Flame Staff |
| `youzai/cloud_compass` | Shaped | 1 compass, 4 Youzai Ingots and 4 amethyst shards |
| `youzai/homeward_stone` | Shaped | 4 local rocks and one Starbell, Moon Fern or Dusk Orchid |
| `youzai/yunfu_lantern` | Shaped | 1 Yunfu in the centre with a Cloud Block on each side → 4 Yunfu Lanterns |
| `youzai/yunfu_block` / `youzai/yunfu_from_block` | Shaped / shapeless | 9 Yunfu ↔ 1 Yunfu Block |
| Other `youzai/` recipes | Crafting / stonecutting | [Six stone sets, three tile colours, four wood types and four lamps](doc/youzai-world.md) |
| `meteorite_ingot_from_blasting_meteorite` | Blast furnace only | 1 Meteorite → 1 Meteorite Ingot in 10 seconds |
| `meteorite_rod` | Shaped | Stack an Amethyst Shard, a Lightning Rod and a block of Polished Deepslate from top to bottom in one column to craft one Meteorite Repeller. |
| `meteorite_helmet` / `meteorite_chestplate` / `meteorite_leggings` / `meteorite_boots` | Shaped | Standard armor patterns using 5, 8, 7 and 4 Meteorite Ingots respectively |
| `meteorite_sword` / `meteorite_pickaxe` / `meteorite_axe` / `meteorite_shovel` / `meteorite_hoe` | Shaped | Standard sword and tool patterns using Meteorite Ingots and sticks |
| `sky_star_staff` | Shaped | 1 Nether Star + 2 Amethyst Shards + 2 End Rods → 1 Sky Star Staff |
| `yz_ingot_from_blasting_raw_yz`                               | Blasting  | Raw Youzai → Youzai Ingot                                      |
| `yz_block_from_blasting_raw_yz_block`                         | Blasting  | Raw Block → Youzai Block                                       |
| `yz_ingot_from_yz_block`                                      | Crafting  | Youzai Block → 9 Ingots                                        |
| `yz_ingot_from_nuggets`                                       | Crafting  | 9 Nuggets → Ingot                                              |
| `yz_block`                                                    | Crafting  | 9 Ingots → Block                                               |
| `yz_nugget_from_ingot`                                        | Crafting  | Ingot → 9 Nuggets                                              |
| `yz_pickaxe` / `yz_axe` / `yz_shovel` / `yz_hoe` / `yz_sword` | Crafting  | Youzai tools                                                   |
| `decomposition_table`                                         | Crafting  | Decomposition Table                                            |
| `fly_beacon`                                                  | Crafting  | Fly Beacon                                                     |
| `heart_of_guardianship`                                       | Crafting  | Heart of Guardianship                                          |
| `void_staff`                                                  | Crafting  | Void Staff                                                     |
| `invisible_item_frame`                                        | Shapeless | Item Frame + Phantom Membrane → Invisible Item Frame           |
| `invisible_glow_item_frame`                                   | Shapeless | Glow Item Frame + Phantom Membrane → Invisible Glow Item Frame |
| `raw_yz_block` / `raw_yz_from_raw_yz_block`                   | Crafting  | Ore block conversion                                           |
| `craftable_end_portal`                                        | Crafting  | End Portal Frame ×12 (ender eyes + dragon egg + end stone)     |

Picking up Flame Ore unlocks both furnace recipes. Obtaining a Flame Ingot unlocks the Flame Staff recipe. Place the ingots in the top center, middle left and middle right slots of a crafting table. Place the rods in the center and bottom center slots.

Obtaining a Nether Star unlocks the Sky Star Staff recipe. Place the star in the top right corner, with one Amethyst Shard directly to its left and another directly below it. Place the End Rods in the center and bottom left slots. The mirrored pattern also works.

> The **GAY Staff** and **67 Staff** have no crafting recipes. Each loot chest in the three Youzai surface ruins and three dungeons has a 0.1% chance of containing each staff, with at most one staff per chest. You can also find them under Tools & Weapons in the Youzai World creative tab or use `/give @s youzaiworldcore:gay_staff` and `/give @s youzaiworldcore:67_staff`, respectively.

---

## 🌐 Related Links

- **Official Website**: [https://mcyzw.top](https://mcyzw.top)
- **GitHub Repository**: [Youzai-World-Team/YouzaiWorldCore](https://github.com/Youzai-World-Team/YouzaiWorldCore)
- **Issue Tracker**: [Issues](https://github.com/Youzai-World-Team/YouzaiWorldCore/issues)

---

## 🤝 Contributors

**Core Authors:** Maskviva, ress2338396, zxabinbina, Youzai World Team  
**Contributors:** byzzdemy, Fogg05, lucko, MDLC01, why

---

> **Note**: Test the mod on a server environment; running it on the client alone will not function correctly. Client commands (`/yzwc pet`, `/yzwc mail`, `/yzwc function *`, `/yzwc settings highlight_item`) require being connected to a server to take effect.
>
> UI preference controls Minecraft screen styling and page transitions. Mod screens keep their theme in Vanilla UI. The OPPO Sans option is independent.

UI navigation update: the main menu includes direct pet and waypoint shortcuts, and map controls display text labels. Attribute upgrades preview their cost and bonus, wait for server feedback, and stop spending points at 80% damage reduction. Mail retains normal GUI text size in small windows, separates the inbox list and detail view, and scrolls message content and compose forms. Save/restore drafts keeps local content separated by server and player. See [the in-game menu notes](docs/YZUI_INGAME_MENU.md) for verification and in-game checks.
