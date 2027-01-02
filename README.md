# Marmalade

An all-in-one client-side Fabric mod. It bundles the features of about fifteen popular mods into one jar that needs **only Fabric Loader**: no Fabric API and no other libraries. That means it can be updated to a new snapshot the day it comes out.

Open the settings with **J**, from Mod Menu, or with the Marmalade button on the title screen, the Escape screen and in Options. Every feature can be turned off.

Marmalade was called TwizKit up to version 1.16.0. When you update, remove the old `twizkit` jar; your settings, waypoints, maps and keybinds move over by themselves.

## Features

**Visuals**
- Fullbright toggle that also works with shader packs, and clears the haze that rain and snow put over everything
- Remove the Warden's darkness effect
- Fog controls: terrain, liquid (water, lava, powder snow) and blindness fog
- FOV slider past 110
- Block outline colours: rainbow, a fixed colour or the versatile mode, with and without shaders
- Lower fire, shield and totem in first person, and turn off the pumpkin and Elder Guardian overlays

**HUD**
- Info overlay: coordinates, nether/overworld coordinates, direction, FPS, ping, biome, light, speed, chunk, world time and clock
- Armor HUD with durability
- Crosshair indicator that shows when you're aiming at a mob
- Move the boss bars, effect icons and subtitles, and drag everything where you want it with the HUD editor

**Food** (works like AppleSkin)
- Saturation and exhaustion on the hunger bar
- Preview of hunger and health gained from the food you're holding
- Food values in tooltips and on the F3 screen
- Uses your resource pack's AppleSkin textures if it has them

**Tools and inventory**
- Durability guard: stops you using a diamond or netherite tool or weapon that's about to break (hold Left Alt to override)
- Slot lock: lock items so they can't be dropped or moved (press N over a slot)
- Recipe viewer: search any item and see how to craft, smelt, smith or brew it, and right-click for everything it's used in (vanilla recipes)
- Craft Helper (button in the recipe viewer): what's missing, which of your chests have the rest, and every step in order
- Potion Helper: a panel beside the brewing stand that lists what to put in for any potion and follows along as you brew
- Item labels: a few letters on enchanted books and potions (Mend, Eff V)
- Shulker box preview: point at a shulker box to see everything inside, slot by slot

**Maps**
- Minimap: round or square, 4 to 12 chunks across, north-up or turning smoothly with you, with an adjustable border and Z to zoom. It only shows the surface (or, in the Nether, the floor at your height): no cave maps, mobs or items
- Full-screen world map (M) that remembers everywhere you explore: drag, zoom, right-click for a waypoint, and see the biome under your mouse
- Colours from the blocks' real textures (and your resource pack) with biome tints, hill shading and see-through water
- Darker at night, while places lit by torches, lamps or lava stay bright
- The Nether is kept in layers by height: Page Up and Page Down on the world map switch between them
- Import your existing Xaero World Map data
- Map Limit: stop the maps at a server's border (like 10k x 10k), set per server and dimension
- Separate maps for servers that send you to a second server for spawn or minigames
- Nearby players' faces on both maps (only players the server already shows you, and no spectators), and your own marker as an arrow, cross, plus or dot in any size
- Portal Memory: remembers which Nether portals you used and where they lead, and shows the matching Nether or Overworld spot under your mouse
- Trail: a faint line of where you've walked this session

**World**
- Waypoints with in-world markers. The Chat button types a waypoint's coordinates into chat for you to send
- Automatic death waypoint that counts down until your dropped items despawn, with a switch to hide death markers on each server you've joined
- Look-at info: what block or mob you're looking at, with extra details
- Zoom with smooth scrolling and a second zoom level

**Server helpers**
- Find Item (H): remembers what's in the chests, barrels, shulker boxes and ender chest you open, and finds items again with a marker on the right chest and how long ago you looked in it; H over any item shows where there's more of it
- Restart countdown: spots restart warnings in chat, boss bars and titles and counts down on screen
- Tabbed-out alerts: your taskbar flashes and Windows notifies you if you take damage, get low on health, are mentioned in chat or the server is about to restart while Minecraft is in the background

**Loading and servers**
- Dark animated loading screens instead of the Mojang logo, each with its own look: a spinning ring at startup and on resource pack reloads, a signal pulse while connecting, little grass blocks building up while a world loads, with drifting particles, a progress bar and tips
- Join button on the title screen for one server of your choice (right-click it to change the server)
- Marmalade button in the row of icons on the title and Escape screens
- Live server list: servers are re-checked quietly every few seconds (no flicker), so you don't have to press Refresh after a restart
- A pop-up and a ding when a server comes back online

**Chat**
- Timestamps, repeated messages stacked as (x3), up to 5000 messages of history, and chat kept when you leave a server
- Search chat with the Find button or Ctrl+F, and right-click a message to copy it
- Text formatter (Aa button): solid colours or gradients of up to 8 colours, a colour picker, presets, bold/italic/underline/strikethrough/magic, fancy letters (small caps, circled, fullwidth, bold serif, script, fraktur, double-struck, monospace), Minecraft's fonts (Uniform, Galactic, Illager) and symbols, output in the server's tag format

**Sound**
- A volume slider for every mob and world sound group, with search

**Controls and menus**
- Extra keys and a search box in Minecraft's own Key Binds page: the + next to a key adds one or two more keys or mouse buttons
- Menu themes: match your texture pack's windows, buttons and slots, or pick Default, Dark or Light
- UI sounds for moving items, opening inventories, hotbar slots and typing, with a volume slider
- Smooth scrolling in every list and the creative inventory, and a sliding hotbar selector

**Screenshots**
- F2 preview card with copy to clipboard, a gallery, a viewer and cropping

## Default keys

All keys can be changed under Marmalade in Controls.

| Key | Action |
| --- | --- |
| J | Open settings |
| Right Ctrl | Fullbright |
| C | Zoom |
| F6 | Second zoom level |
| N | Lock or unlock the slot under the mouse |
| Left Alt | Override the durability guard |
| B | Add a waypoint |
| U | Waypoint list |
| F7 | Screenshot gallery |
| H | Find an item in your chests (over an item: find more of it) |
| M | World map |
| Page Up / Page Down (on the world map) | Higher or lower Nether layer |
| Z | Minimap zoom |
| Ctrl+F (in chat) | Search chat |
| Left Shift | More look-at details |
| Numpad 2 | Look at fluids |

## Install

Requires Minecraft 26.4.1 or newer and Fabric Loader 0.20.1 or newer. Put the jar in your `mods` folder. Mod Menu is optional.

Settings are saved in `config/marmalade.json`, waypoints in `config/marmalade-waypoints.json`, map limits in `config/marmalade-map-limits.json` and the explored map in `config/marmalade-map`.

## Building

Needs JDK 25 or newer.

```
gradlew build
```

The jar is in `build/libs`, named with the Minecraft version it was built for.

`gradlew runAudit` starts a test game that checks every hook applies, runs the self-tests, builds a test world, takes screenshots of each feature to `run/screenshots/audit` and quits.

`gradlew runPerf` measures how much time each part of the mod takes. It needs the test world, which `gradlew runTestWorld` builds.

## Updating to a new snapshot

```powershell
.\update.ps1 -Install
```

This switches to the newest Minecraft version (or the one you name, like `.\update.ps1 26.5-snapshot-2`), updates Fabric Loader, builds, runs the full test and puts the jar in your Modrinth instance. Use `-Instance "Name"` for a different instance and `-SkipTest` to skip the test. If the build fails it lists the errors, and `.\update.ps1 <old version>` goes back.

Marmalade is also built to survive a new version on its own. If Minecraft changes code that one of its hooks relies on, that feature switches itself off instead of crashing the game, and chat tells you which features are off. Everything else keeps working.

## Thanks

Marmalade's code is written from scratch, but many of its features are modelled on these mods. Go and support them:

- [AppleSkin](https://modrinth.com/mod/appleskin): food and saturation display (its logic is ported, as it's public domain)
- [Euphoria Patches](https://modrinth.com/mod/euphoria-patches): rainbow block outline colours
- [Crosshair Indicator](https://modrinth.com/mod/crosshair-indicator): the crosshair indicator (CC0)
- [Bactromod](https://modrinth.com/mod/bactromod): overlay and effect tweaks
- [Full Brightness Toggle](https://modrinth.com/mod/fullbrightness-toggle): fullbright
- [FOV Unbound](https://modrinth.com/mod/fov-unbound): FOV slider
- [Zoomify](https://modrinth.com/mod/zoomify): zoom
- [uku's Armor HUD](https://modrinth.com/mod/ukus-armor-hud): armor HUD and durability warning
- [JEI](https://modrinth.com/mod/jei): recipe viewer
- [Jade](https://modrinth.com/mod/jade): look-at info
- [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap): waypoints and maps
- [Essential](https://modrinth.com/mod/essential): screenshot system
- [Vanilla Tweaks](https://vanillatweaks.net): sound groups
- [Sounds](https://modrinth.com/mod/sound): the idea for UI sounds
- [Smooth Scrolling](https://modrinth.com/mod/smooth-scroll): the idea for smooth scrolling
- [Sodium](https://modrinth.com/mod/sodium): settings screen style

Not affiliated with any of these mods, Mojang or Microsoft.

## License

MIT
