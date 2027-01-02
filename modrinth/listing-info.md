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
**Version number:** 1.19.0+26.4.1
**Version title:** Marmalade 1.19.0
**Release channel:** Release
**Loaders:** Fabric
**Game versions:** 26.4.1
**Dependencies:** none (Mod Menu is optional; you can add it as "optional")
**File:** `marmalade-1.19.0+26.4.1.jar`

**Changelog:**

For Minecraft 26.4.1. Needs only Fabric Loader 0.20.1 or newer. This covers everything new since 1.17.0.

**New look**
- Menu themes: Marmalade's menus now use the windows, buttons and slots of your own texture pack. You can also pick Default (the old look), Dark or Light, and what to use when your pack doesn't change the UI. It's under Other > Theme.
- Smooth scrolling in lists and the creative inventory, and a hotbar selector that slides.
- UI sounds for moving items, opening inventories, switching hotbar slots and typing, with a volume slider.

**Title and Escape screens**
- Join button next to Multiplayer for one server of your choice. Right-click it to change the server.
- Marmalade button in the row of small icons.

**Key Binds**
- Extra keys moved from Marmalade's settings into Minecraft's own Key Binds page: press the + next to a key. Keys you already set are kept.
- Search box in Key Binds, by action or by key.

**Crafting and brewing**
- Craft Helper, in the recipe viewer: what's missing, which of your chests have the rest, and every step in order.
- Potion Helper, beside the brewing stand: pick any potion and see what to put in, step by step.
- Right-click an item in the recipe viewer to see everything it's used in.

**Items and chests**
- Press H over any item to see which chests have more of it.
- Find Item shows how long ago you looked in each chest.
- Enchanted books and potions show a few letters, like Mend or Eff V. Open chests from before this version once more so H can tell their books and potions apart.

**Maps**
- The Nether is kept in layers by height. Page Up and Page Down on the world map switch between them.
- Torches, lamps and lava light up the maps at night. Places you've already mapped get their lights when you visit them again.
- Players in spectator mode aren't shown.

**Fixed**
- Find Item could forget a chest if you opened your inventory right after closing it.
- Parts of the world map could go missing while it was loading.
- Players talking about a restart no longer start the restart countdown, and it stops if the restart is called off.
- Chat mention alerts work with more servers' chat formats.
- A damaged file can no longer wipe your settings, waypoints, chests or maps.
- Look-at info no longer gives away infested blocks or invisible players and mobs.
- The first inventory and recipe you open no longer stutter as much.

**Known problem**
- Two singleplayer worlds with the same name share one map, waypoints and chest list.
