# Modrinth listing: what to fill in

**Name:** Marmalade
**URL slug:** marmalade (checked: free)
**Project type:** Mod

**Summary** (the short line under the name, max 256 characters):
> All-in-one client mod that needs only Fabric Loader, so it's quick to update to new snapshots. Minimap, world map, waypoints, zoom, fullbright, food info, armor HUD, recipes, shulker preview, item finder, chat tools and more.

**Description:** paste `description.md`.

**Icon:** `icon.png` (480×480 pixel art of a sunset photo, the same icon the mod uses).

**Categories:** Utility, Food, Social
**Additional categories (tags):** none needed
**Client side:** Required
**Server side:** Unsupported
**License:** MIT
**Source code:** https://github.com/Twizxlxr/marmalade
**Issue tracker:** https://github.com/Twizxlxr/marmalade/issues

## Gallery
Upload the images in `gallery/`, in order. Suggested titles:
1. `01_hud.png`: HUD and HUD editor
2. `02_fullbright.png`: Fullbright, off and on
3. `03_maps.png`: Minimap and world map
4. `04_waypoints_and_zoom.png`: Waypoints and zoom
5. `05_tools_and_inventory.png`: Durability guard, slot lock, recipe viewer and shulker box preview
6. `06_food.png`: Hunger bar with saturation and what your held food restores
7. `07_chat.png`: Chat timestamps and stacked repeats
8. `08_text_formatter.png`: Text formatter with gradients, fonts and symbols
9. `09_server_helpers.png`: Restart countdown, server online alert, Find Item and map limit
10. `10_sounds.png`: A volume slider for every mob and sound group
11. `11_loading_screens.png`: Animated loading screens
12. `12_settings.png`: Settings and settings search
13. `13_block_outline.png`: Rainbow block outline and look-at info

To retake them: `gradlew runShowcase`, then `modrinth/make-gallery.ps1`.

Set `01_hud.png` as the featured image.

## New version
**Version number:** 1.17.0+26.4.1
**Version title:** Marmalade 1.17.0
**Release channel:** Release
**Loaders:** Fabric
**Game versions:** 26.4.1
**Dependencies:** none (Mod Menu is optional; you can add it as "optional")
**File:** `marmalade-1.17.0+26.4.1.jar`

**Changelog:**

For Minecraft 26.4.1. Needs only Fabric Loader 0.20.1 or newer. This covers everything new since 1.5.2.

**New name**
- The mod is now called Marmalade, with a new logo. If you used TwizKit, remove the old `twizkit` jar: your settings, waypoints, maps and keybinds move over by themselves.

**Maps**
- Minimap: round or square, 4 to 12 chunks across, north-up or turning smoothly with you. Surface only: no cave maps, mobs or items.
- Full-screen world map (M) that remembers everywhere you explore, with the biome under your mouse. Works in the Nether too.
- Colours from the blocks' real textures, with biome tints, hill shading and night colours.
- Map Limit: stop the maps at a server's border, like 10k x 10k, set per server and dimension.
- Separate maps for servers that send you to a second server for spawn or minigames.
- Import your Xaero World Map from the button on the world map.
- Nearby players' faces, a choice of markers, Portal Memory for Nether portals, and a trail of where you've walked.

**Waypoints**
- Death waypoints count down until your dropped items despawn, and death markers can be hidden per server.
- Chat button: types a waypoint's coordinates into chat, for you to send.
- Removed the TP button.

**Items**
- Shulker box preview: see everything inside from the tooltip.
- Find Item (H): remembers what's in the containers you open and marks the right one.

**Servers**
- Restart countdown on screen.
- Tabbed-out alerts for damage, low health, chat mentions and restarts.

**Fixed**
- Fullbright no longer tints everything pink or blue in rain and snow.

**Also new**
- The dark loading screens fade out in about a third of a second instead of two seconds.
- Deleting a waypoint and the buttons that wipe something ask "Really?" first.
- Extra Keys: one or two more keys or mouse buttons for any action.
- Much shorter, reorganised settings (J).

**Good to know**
- New default keys: M (world map), Z (minimap zoom) and H (Find Item). If you also use Xaero's maps, turn one of them off or change the keys.
- The map and Find Item only know places and containers you've visited with this version, apart from imported Xaero maps.
