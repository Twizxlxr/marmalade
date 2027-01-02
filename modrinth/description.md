# Marmalade

**An all-in-one client mod that works on new snapshots the day they come out.**

Marmalade bundles the features of about fifteen popular client mods into one jar that needs **only Fabric Loader**: no Fabric API and no other libraries. When a new snapshot drops, there's nothing else to wait for.

If a new Minecraft version changes something one of Marmalade's features relies on, that feature **switches itself off instead of crashing your game**, and chat tells you which features are off. Everything else keeps working.

Open the settings with **J**, from Mod Menu, or with the Marmalade button on the title screen, the Escape screen and in Options. Every feature can be turned off.

---

## Features

### 🎨 Visuals
- **Fullbright** toggle that also works with shader packs, and clears the haze that rain and snow put over everything
- Remove the Warden's **darkness** effect
- **Fog** controls: terrain, liquid and blindness fog
- **FOV** slider past 110
- **Block outline**: rainbow, a colour of your choice or a versatile mode, with and without shaders
- Lower **fire, shield and totem** in first person; turn off the pumpkin and Elder Guardian overlays

### 📊 HUD
- **Info overlay**: coordinates, nether/overworld coordinates, direction, FPS, ping, biome, light, speed, chunk, world time and clock
- **Armor HUD** with durability
- **Crosshair indicator** that shows when you're aiming at a mob
- **Look-at info**: what block or mob you're looking at, the right tool, mob health, villager jobs, horse stats and more
- Move boss bars, effect icons and subtitles, and **drag everything where you want it** in the HUD editor

### 🍗 Food (AppleSkin-style)
- Saturation and exhaustion on the hunger bar
- Preview of the hunger and health you'll get from the food you're holding
- Food values in tooltips and on F3
- Uses your resource pack's AppleSkin textures when it has them

### ⚔️ Tools and inventory
- **Durability guard**: stops you using a diamond or netherite tool that's about to break (hold Left Alt to override)
- **Slot lock**: lock items so they can't be dropped or moved (N over a slot)
- **Recipe viewer**: search any item next to your inventory and see how to craft, smelt, smith or brew it, and right-click for **everything it's used in** (vanilla recipes)
- **Craft Helper**: pick an item and how many, and see what's still missing, which of your chests have the rest, and every crafting step in order
- **Potion Helper**: a panel beside the brewing stand. Pick any potion (longer, stronger, splash, lingering or on arrows) and see what to put in, step by step
- **Item labels**: a few letters on enchanted books and potions (Mend, Eff V), so you can tell them apart at a glance
- **Shulker box preview**: point at a shulker box to see everything inside, slot by slot

### 🗺️ Maps
- **Minimap**: round or square, 4 to 12 chunks across, north-up or turning smoothly with you. It only shows the surface (or, in the Nether, the floor at your height): no cave maps, mobs or items
- **World map (M)** that remembers everywhere you explore: drag to move, scroll to zoom, right-click to add a waypoint, and see the **biome under your mouse**
- **Colours from the blocks' real textures** (and your resource pack), with biome tints and hill shading
- **Real light at night**: the maps get darker, but places lit by torches, lamps or lava stay bright
- **Nether layers**: the Nether is remembered by height, and the world map lets you switch between layers
- **Imports your Xaero World Map**, so you can bring along what you've already explored
- **Map Limit**: stop the maps at a server's border (like 10k x 10k), set per server and dimension
- **Separate maps** for servers that send you to a second server for spawn or minigames
- **Nearby players' faces** on both maps, and your own marker as an arrow, cross, plus or dot
- **Portal Memory**: remembers which Nether portals you used and where they lead, and shows the matching Nether or Overworld spot under your mouse
- **Trail**: a faint line of where you've walked this session

### 📍 Waypoints and zoom
- **Waypoints** with in-world markers and a list. The Chat button types a waypoint's coordinates into chat for you to send
- Automatic **death waypoint** that counts down until your dropped items despawn, with a switch to **hide death markers on each server** you've joined
- **Zoom** with smooth animation, scroll to zoom further, and a second zoom level

### 💬 Chat
- **Timestamps**, repeated messages **stacked** as (x3), up to 5000 messages of history, and chat **kept when you leave** a server
- **Search** chat (Find button or Ctrl+F) and **right-click to copy** a message
- **Text formatter** (Aa button): solid colours or **gradients**, a colour picker and presets, bold/italic/underline/strikethrough/magic, **fancy letters** (ᴛɪɴʏ ᴄᴀᴘꜱ, ⓒⓘⓡⓒⓛⓔⓓ, 𝓼𝓬𝓻𝓲𝓹𝓽, 𝖋𝖗𝖆𝖐𝖙𝖚𝖗...), Minecraft's own fonts and a symbol picker

### 🧭 Server helpers
- **Find Item (H)**: Marmalade remembers what's in every chest, barrel, shulker box and your ender chest when you open them. Search for an item and a marker shows you which chest it's in and how long ago you looked. Press H **over any item** to see where there's more of it
- **Restart countdown**: spots restart warnings in chat, boss bars and titles and counts down on screen, so a restart is less likely to catch you mid-flight
- **Tabbed-out alerts**: while Minecraft is in the background, your taskbar flashes and Windows notifies you if you take damage, get low on health, are mentioned in chat or the server is about to restart

### 🔊 Sound
- A **volume slider for every mob and world sound**, with search
- **UI sounds**: soft sounds for moving items, opening inventories, switching hotbar slots and typing. Each item sounds like what it's made of

### 🎮 Controls and menus
- **Search** in Minecraft's Key Binds page, by action or by key
- **Extra keys**: give any action one or two more keys or mouse buttons, right there in Key Binds (the + next to each key)
- **Menu themes**: Marmalade's menus use the windows, buttons and slots of **your texture pack**, or pick Default, Dark or Light
- **Smooth scrolling** in every list and the creative inventory, and a hotbar selector that slides

### 📸 Screenshots
- F2 preview card, **copy to clipboard**, a gallery, a viewer and cropping

### 🌐 Loading and servers
- **Animated loading screens** instead of the Mojang logo, each with its own look
- **Join button**: a button on the title screen for your favourite server. Pick it from your server list or type an address
- **Live server list**: servers are re-checked every few seconds, with a pop-up and a ding when one comes back online after a restart

---

## Good to know

- **Server rules:** some servers don't allow minimaps, showing other players on a map, fullbright, removing darkness or look-at info. Check the rules of the server you play on and turn off anything that isn't allowed. Marmalade never automates gameplay.
- **Players on the map:** only players the server already sends to your game are shown (never spectators or invisible players), but that can include ones behind walls. Turn it off with Map → Players.
- **Using Xaero's maps too?** Turn one of them off or change the keys, as M and Z may clash.
- **Text formatter:** it writes tags like `<gradient:#FF512F:#F9D423>text</gradient>`. These only work on servers that support that tag format (for example servers using Placeholder API or MiniMessage). Fancy letters work everywhere; Minecraft's fonts only show for others if the server allows the font tag.
- **Fullbright and fog:** while Fullbright is on, terrain fog is cleared outdoors even if you've turned it on.
- **Mod Menu** is supported but not required.

## Default keys

| Key | Action |
| --- | --- |
| J | Open settings |
| Right Ctrl | Fullbright |
| C | Zoom |
| F6 | Second zoom level |
| N | Lock or unlock a slot |
| Left Alt | Override the durability guard |
| B | Add a waypoint |
| U | Waypoint list |
| F7 | Screenshot gallery |
| H | Find an item in your chests (over an item: find more of it) |
| M | World map |
| Z | Minimap zoom |
| Left Shift | More look-at details |
| Ctrl+F (in chat) | Search chat |

All keys can be changed under Marmalade in Controls.

---

## Thanks

Marmalade's code is written from scratch, but many of its features are modelled on these mods. Go and support them:
[AppleSkin](https://modrinth.com/mod/appleskin) (food display, public domain logic) · [Euphoria Patches](https://modrinth.com/mod/euphoria-patches) (outline colours) · [Crosshair Indicator](https://modrinth.com/mod/crosshair-indicator) · [Bactromod](https://modrinth.com/mod/bactromod) · [Full Brightness Toggle](https://modrinth.com/mod/fullbrightness-toggle) · [FOV Unbound](https://modrinth.com/mod/fov-unbound) · [Zoomify](https://modrinth.com/mod/zoomify) · [uku's Armor HUD](https://modrinth.com/mod/ukus-armor-hud) · [JEI](https://modrinth.com/mod/jei) · [Jade](https://modrinth.com/mod/jade) · [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) · [Essential](https://modrinth.com/mod/essential) · [Vanilla Tweaks](https://vanillatweaks.net) · [Sounds](https://modrinth.com/mod/sound) · [Smooth Scrolling](https://modrinth.com/mod/smooth-scroll) · [Sodium](https://modrinth.com/mod/sodium)

Not affiliated with any of these mods, Mojang or Microsoft.

Source code and issues: [GitHub](https://github.com/Twizxlxr/marmalade)
