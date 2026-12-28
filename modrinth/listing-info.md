# Modrinth listing: what to fill in

**Name:** TwizKit
**URL slug:** twizkit (checked: free)
**Project type:** Mod

**Summary** (the short line under the name, max 256 characters):
> All-in-one client mod that needs only Fabric Loader, so it's quick to update to new snapshots. Minimap, world map, waypoints, zoom, fullbright, food info, armor HUD, recipes, shulker preview, item finder, chat tools and more.

**Description:** paste `description.md`.

**Icon:** `icon.png` (512×512, the same icon the mod uses; redraw it with `make-icon.ps1`).

**Categories:** Utility, Food, Social
**Additional categories (tags):** none needed
**Client side:** Required
**Server side:** Unsupported
**License:** MIT
**Source code:** https://github.com/Twizxlxr/twizkit
**Issue tracker:** https://github.com/Twizxlxr/twizkit/issues

## Gallery
Upload the images in `gallery/`, in order. Suggested titles:
1. `01_hud.png`: In-game HUD: info overlay, armor HUD, waypoints and food info
2. `02_settings.png`: Settings screen
3. `03_settings_search.png`: Search across every setting
4. `04_text_formatter.png`: Text formatter with gradients, fonts and symbols
5. `05_chat_search.png`: Chat timestamps, stacking and search
6. `06_recipes.png`: Recipe viewer
7. `07_inventory_items.png`: Item list next to your inventory
8. `08_loading_world.png`: Animated loading screens
9. `09_waypoints.png`: Waypoint list
10. `10_outline.png`: Rainbow block outline and look-at info

Set `01_hud.png` as the featured image.

## New version
**Version number:** 1.10.5+26.4.1
**Version title:** TwizKit 1.10.5
**Release channel:** Release
**Loaders:** Fabric
**Game versions:** 26.4.1
**Dependencies:** none (Mod Menu is optional; you can add it as "optional")
**File:** `twizkit-1.10.5+26.4.1.jar`

**Changelog:**

For Minecraft 26.4.1. Needs only Fabric Loader 0.20.1 or newer. This covers everything new since 1.5.2.

**Maps**
- Minimap: round or square, 4 to 12 chunks across, north-up or turning smoothly with you. Surface only: no cave maps, mobs or items.
- Full-screen world map (M) that remembers everywhere you explore, with the biome under your mouse. Works in the Nether too.
- Colours from the blocks' real textures, with biome tints, hill shading and night colours.
- Import your Xaero World Map from the button on the world map.
- Nearby players' faces, a choice of markers, Portal Memory for Nether portals, and a trail of where you've walked.

**Items**
- Shulker box preview: see everything inside from the tooltip.
- Find Item (H): remembers what's in the containers you open and marks the right one.

**Servers**
- Restart countdown on screen.
- Tabbed-out alerts for damage, low health, chat mentions and restarts.

**Also new**
- Death waypoints count down until your dropped items despawn.
- Extra Keys: one or two more keys or mouse buttons for any action.
- Much shorter, reorganised settings (J).

**Good to know**
- New default keys: M (world map), Z (minimap zoom) and H (Find Item). If you also use Xaero's maps, turn one of them off or change the keys.
- The map and Find Item only know places and containers you've visited with this version, apart from imported Xaero maps.
