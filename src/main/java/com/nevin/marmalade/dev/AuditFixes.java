package com.nevin.marmalade.dev;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.SafeFile;
import com.nevin.marmalade.feature.AwayAlerts;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.LookAtInfo;
import com.nevin.marmalade.feature.MapStore;
import com.nevin.marmalade.feature.Minimap;
import com.nevin.marmalade.feature.Place;
import com.nevin.marmalade.feature.PlayerChat;
import com.nevin.marmalade.feature.RestartCountdown;
import com.nevin.marmalade.feature.Waypoints;
import com.nevin.marmalade.gui.ChestSearchScreen;
import com.nevin.marmalade.gui.ScreenshotGalleryScreen;
import com.nevin.marmalade.gui.WorldMapScreen;
import com.nevin.marmalade.recipes.RecipeIndex;
import com.nevin.marmalade.recipes.RecipeScreen;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** The second half of the self-test: player chat, saved files, the recipe viewer's uses, Find Item, light and layers on the maps. */
final class AuditFixes {
	private static int x, y, z;
	private static RemotePlayer friend;
	private static NativeImage plain, glowing;
	private static int layerLow, layerHigh;

	private AuditFixes() {
	}

	private static void result(String name, String details, boolean ok) {
		Marmalade.LOGGER.info("SELFTEST {}: {} -> {}", name, details, ok ? "PASS" : "FAIL");
	}

	/** One step every 40 ticks; true when finished. */
	static boolean tick(Minecraft mc, int t) throws Exception {
		if (t % 40 == 30) {
			AuditRunner.shot(mc, "fix_" + t / 40);
		}
		if (t % 40 != 0) {
			return false;
		}
		var c = mc.player.connection;
		switch (t / 40) {
			case 0 -> {
				x = mc.player.getBlockX();
				y = mc.player.getBlockY();
				z = mc.player.getBlockZ();
				c.sendCommand("time set noon");
				c.sendCommand("gamerule advance_time false");
				c.sendCommand("tp @s " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 0");
				chat(mc);
				files(mc);
				regions(mc);
				friend = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Steve"));
				friend.snapTo(x + 0.5 - 5.4, y + 1.7, z + 6.5, 0, 0);
				friend.setId(987654);
				friend.setNoGravity(true);
				mc.level.addEntity(friend);
			}
			case 1 -> {
				Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> plain = image);
				// what the server does with the glowing effect: it sets this flag
				var flag = net.minecraft.world.entity.Entity.class.getDeclaredMethod("setSharedFlag", int.class, boolean.class);
				flag.setAccessible(true);
				flag.invoke(friend, 6, true);
			}
			case 2 -> Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> glowing = image);
			case 3 -> {
				glow(mc, mc.shouldEntityAppearGlowing(friend));
				spectator(mc);
				c.sendCommand("time set midnight");
				c.sendCommand("setblock " + (x + 6) + " " + y + " " + (z + 6) + " minecraft:torch");
				c.sendCommand("setblock " + (x - 14) + " " + (y - 1) + " " + (z - 12) + " minecraft:sea_lantern");
				c.sendCommand("fill " + (x + 14) + " " + (y - 1) + " " + (z - 16) + " " + (x + 18) + " " + (y - 1) + " " + (z - 12) + " minecraft:lava");
				ConfigManager.get().minimap.size = 160;
			}
			case 5 -> {
				mc.level.removeEntity(987654, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
				Minimap.forgetChunks();
				mc.gui.setScreen(null);
			}
			case 7 -> {
				int torch = Minimap.debugLightAt(x + 6, z + 7), lamp = Minimap.debugLightAt(x - 14, z - 12), dark = Minimap.debugLightAt(x + 40, z + 40);
				int night = Minimap.dayNightTint(mc), tint = Minimap.glowTint(mc);
				result("light on the map", "torch " + torch + " lamp " + lamp + " dark " + dark + " night " + Integer.toHexString(night) + " light " + Integer.toHexString(tint),
						torch >= 12 && lamp >= 13 && dark == 0 && night != -1 && tint >>> 24 > 200 && Minimap.hasGlow());
				mc.gui.setScreen(new WorldMapScreen(null));
				mc.gui.screen().mouseScrolled(200, 100, 0, 1);
				int zoom = WorldMapScreen.testZoom();
				mc.gui.screen().mouseScrolled(200, 100, 1, 0);
				boolean still = zoom == WorldMapScreen.testZoom();
				mc.gui.screen().mouseScrolled(200, 100, 0, -1);
				boolean moved = zoom == WorldMapScreen.testZoom() + 1;
				mc.gui.screen().mouseScrolled(200, 100, 0, 1);
				new ScreenshotGalleryScreen(null).mouseScrolled(10, 10, 1, 0);
				result("sideways scrolling", "zoom stays " + still + ", up and down still zooms " + moved, still && moved);
			}
			case 8 -> {
				// far enough out for the small pictures
				for (int n = 0; n < 3; n++) {
					mc.gui.screen().mouseScrolled(200, 100, 0, -1);
				}
			}
			case 9 -> {
				for (int n = 0; n < 2; n++) {
					mc.gui.screen().mouseScrolled(200, 100, 0, 1);
				}
				mc.gui.setScreen(null);
				c.sendCommand("time set noon");
				c.sendCommand("gamemode survival");
				c.sendCommand("tp @s " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 0");
				c.sendCommand("setblock " + x + " " + (y + 1) + " " + (z + 2) + " minecraft:infested_stone_bricks");
			}
			case 10 -> {
				var info = LookAtInfo.current(mc);
				String title = info == null ? "nothing" : info.title().getString();
				result("infested blocks", "called \"" + title + "\" with " + (info == null ? "" : info.icon().getHoverName().getString()), title.equals("Stone Bricks") && info.icon().is(Items.STONE_BRICKS));
				c.sendCommand("setblock " + x + " " + (y + 1) + " " + (z + 2) + " minecraft:air");
				c.sendCommand("setblock " + x + " " + (y + 1) + " " + (z + 4) + " minecraft:gold_block");
				c.sendCommand("summon minecraft:villager " + (x + 0.5) + " " + y + " " + (z + 2.5)
						+ " {NoAI:1b,Silent:1b,active_effects:[{id:\"minecraft:invisibility\",duration:99999,show_particles:0b}]}");
			}
			case 11 -> {
				var info = LookAtInfo.current(mc);
				boolean aimed = mc.crosshairPickEntity instanceof net.minecraft.world.entity.LivingEntity;
				String title = info == null ? "nothing" : info.title().getString();
				result("invisible mobs", "aiming at it " + aimed + ", shows \"" + title + "\"", aimed && title.equals("Block of Gold"));
				c.sendCommand("kill @e[type=!player]");
				c.sendCommand("gamemode creative");
				ChestMemory.testFill(9);
				var search = new ChestSearchScreen(null);
				mc.gui.setScreen(search);
				search.setQuery("stone");
			}
			case 12 -> {
				if (mc.gui.screen() instanceof ChestSearchScreen search) {
					int before = search.lineCount();
					int row = 20 + 42 + 12 * 6 + 5;
					search.mouseClicked(new MouseButtonEvent(search.width / 2.0, row, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
					int after = search.lineCount();
					String ages = ChestSearchScreen.ago(20_000) + ", " + ChestSearchScreen.ago(5 * 60_000) + ", " + ChestSearchScreen.ago(30 * 3_600_000L) + ", "
							+ ChestSearchScreen.ago(3 * 86_400_000L) + ", " + ChestSearchScreen.ago(100 * 86_400_000L);
					result("find item list", before + " lines, " + after + " after \"more\"; ages " + ages,
							before == 7 && after == 10 && ages.equals("just now, 5m ago, 30h ago, 3d ago, 3mo ago"));
				} else {
					result("find item list", "no screen", false);
				}
			}
			case 13 -> {
				ChestMemory.testClear();
				uses(mc);
			}
			case 14 -> mc.gui.setScreen(RecipeScreen.uses(null, new ItemStack(Items.REDSTONE)));
			case 15 -> {
				mc.gui.setScreen(null);
				c.sendCommand("gamemode spectator");
				c.sendCommand("execute in minecraft:the_nether run tp @s 8.5 40 8.5 0 20");
			}
			case 20 -> {
				layerLow = Minimap.layer();
				c.sendCommand("tp @s 8.5 101 8.5 0 20");
			}
			case 22 -> {
				layerHigh = Minimap.layer();
				MapStore.saveAll();
				mc.gui.setScreen(new WorldMapScreen(null));
			}
			case 23 -> {
				var map = (WorldMapScreen) mc.gui.screen();
				int mine = map.testLayer();
				map.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0, false));
				int below = map.testLayer();
				map.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0, false));
				int lowest = map.testLayer();
				String saved = java.util.Arrays.toString(MapStore.layers());
				Path dir = MapStore.folderFor(Place.context(), Waypoints.currentDimension(mc));
				boolean kept = Files.isDirectory(dir.resolve("y32")) && Files.isDirectory(dir.resolve("y96")) && Files.exists(dir.resolve("r.0.0.png"));
				result("nether layers", "at Y 40 layer " + layerLow + ", at Y 101 layer " + layerHigh + ", saved " + saved + ", shown " + mine + " then " + below + " then " + lowest,
						layerLow == 2 && layerHigh == 6 && mine == 6 && below == 2 && lowest == 2 && kept);
			}
			case 24 -> {
				// a real floor in the Nether, then one higher up, for the pictures
				mc.gui.setScreen(null);
				c.sendCommand("execute in minecraft:the_nether run spreadplayers 8 8 0 200 under 60 false @s");
			}
			case 28 -> {
				int holes = 0;
				for (int dx = -4; dx <= 4; dx++) {
					for (int dz = -4; dz <= 4; dz++) {
						int bx = mc.player.getBlockX() + dx * 16, bz = mc.player.getBlockZ() + dz * 16;
						int[] pixels = MapStore.region(Minimap.layer(), bx >> 9, bz >> 9).pixels;
						holes += pixels == null || pixels[(bz & 511) * 512 + (bx & 511)] == 0 ? 1 : 0;
					}
				}
				result("no holes around you", holes + " of 81 chunks missing in layer " + Minimap.layer(), holes == 0);
				mc.gui.setScreen(new WorldMapScreen(null));
			}
			case 29 -> {
				mc.gui.setScreen(null);
				c.sendCommand("tp @s ~ ~40 ~");
			}
			case 31 -> mc.gui.setScreen(new WorldMapScreen(null));
			case 32 -> mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0, false));
			case 33 -> {
				mc.gui.setScreen(null);
				ConfigManager.get().minimap.size = 96;
				c.sendCommand("execute in minecraft:overworld run tp @s " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 0");
			}
			case 35 -> {
				result("back under the sky", "layer " + Minimap.layer(), Minimap.layer() == MapStore.WHOLE);
				return true;
			}
			default -> {
			}
		}
		return false;
	}

	/** Pictures of the maps with real landscape: a village by day and night, and a real Nether at two heights. */
	static boolean terrain(Minecraft mc, int t) {
		if (t % 40 == 30) {
			AuditRunner.shot(mc, "terrain_" + t / 40);
		}
		if (t % 40 != 0) {
			return false;
		}
		var c = mc.player.connection;
		switch (t / 40) {
			case 0 -> {
				c.sendCommand("gamemode spectator");
				c.sendCommand("time set noon");
				c.sendCommand("gamerule advance_time false");
				c.sendCommand("tp @s 0.5 120 0.5 0 30");
				ConfigManager.get().minimap.size = 160;
			}
			case 4 -> c.sendCommand("place structure minecraft:village_plains 0 64 0");
			case 6 -> {
				mc.gui.setScreen(new WorldMapScreen(null));
				mc.gui.screen().mouseScrolled(200, 100, 0, 1);
			}
			case 7 -> {
				mc.gui.setScreen(null);
				c.sendCommand("time set midnight");
			}
			case 9 -> mc.gui.setScreen(new WorldMapScreen(null));
			case 10 -> {
				for (int n = 0; n < 3; n++) {
					mc.gui.screen().mouseScrolled(200, 100, 0, -1);
				}
			}
			case 11 -> {
				for (int n = 0; n < 2; n++) {
					mc.gui.screen().mouseScrolled(200, 100, 0, 1);
				}
				mc.gui.setScreen(null);
				c.sendCommand("execute in minecraft:the_nether run tp @s 0.5 60 0.5 0 0");
			}
			case 15 -> {
				c.sendCommand("spreadplayers 0 0 0 60 under 60 false @s");
				com.nevin.marmalade.feature.MapPerf.reset();
			}
			case 18 -> {
				int mapped = 0;
				for (int dx = -12; dx <= 12; dx++) {
					for (int dz = -12; dz <= 12; dz++) {
						mapped += Minimap.mappedNow(mc.player.chunkPosition().x() + dx, mc.player.chunkPosition().z() + dz) ? 1 : 0;
					}
				}
				var perf = com.nevin.marmalade.feature.MapPerf.tickNanos / 1e6 / Math.max(1, com.nevin.marmalade.feature.MapPerf.tickCount);
				result("nether mapping", String.format(java.util.Locale.ROOT, "%d of 625 chunks in 6 seconds at Y %d, %.2f ms a tick", mapped, mc.player.getBlockY(), perf), mapped > 400);
				mc.gui.setScreen(new WorldMapScreen(null));
			}
			case 19 -> {
				mc.gui.setScreen(null);
				c.sendCommand("tp @s ~ ~36 ~");
			}
			case 22 -> mc.gui.setScreen(new WorldMapScreen(null));
			case 23 -> mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0, false));
			case 24 -> {
				mc.gui.setScreen(null);
				return true;
			}
			default -> {
			}
		}
		return false;
	}

	/** Who said what, in the forms servers use. */
	private static void chat(Minecraft mc) {
		Set<String> online = Set.of("Steve", "Twizxlxr");
		String[][] cases = {
				{"<Steve> hi there", "Steve", "hi there"},
				{"[Main] <[Mod] Stevie B> restart in 5 minutes lol", "[Mod] Stevie B", "restart in 5 minutes lol"},
				{"[Admin] Steve: hello: again", "[Admin] Steve", "hello: again"},
				{"Steve \u00bb look", "Steve", "look"},
				{"<Server> Restarting in 5 minutes", null, null},
				{"[Server] Restarting in 5 minutes!", null, null},
				{"Restart: 04:59", null, null},
				{"Notch: not online", null, null},
				{"Welcome to the server", null, null}};
		int right = 0;
		for (String[] one : cases) {
			PlayerChat chat = PlayerChat.parse(one[0], name -> online.stream().anyMatch(name::equalsIgnoreCase));
			boolean ok = one[1] == null ? chat == null : chat != null && chat.sender().equals(one[1]) && chat.message().equals(one[2]);
			if (!ok) {
				Marmalade.LOGGER.warn("chat line \"{}\" read as {}", one[0], chat);
			}
			right += ok ? 1 : 0;
		}
		result("who said it", right + " of " + cases.length + " right", right == cases.length);

		String me = mc.getUser().getName();
		var chat = mc.gui.hud.getChat();
		System.setProperty("marmalade.awayTest", "true");
		AwayAlerts.testReset();
		chat.addServerSystemMessage(Component.literal("[Main] <[Mod] Stevie> hey " + me + ", come here"));
		int byOthers = AwayAlerts.testCount;
		AwayAlerts.testReset();
		chat.addServerSystemMessage(Component.literal("[Main] <[Helper] " + me + "> I am " + me));
		chat.addServerSystemMessage(Component.literal("[Main] <[Mod] Stevie> nothing about you"));
		chat.addServerSystemMessage(Component.literal(me + " joined the game"));
		int mine = AwayAlerts.testCount;
		result("mentions in server chat", byOthers + " for a mention, " + mine + " for your own messages and joins", byOthers == 1 && mine == 0);

		chat.addServerSystemMessage(Component.literal("[Main] <[Mod] Stevie> restarting in 5 minutes"));
		boolean fooled = RestartCountdown.active();
		chat.addServerSystemMessage(Component.literal("[Server] Restarting in 10 minutes"));
		boolean counting = RestartCountdown.active();
		chat.addServerSystemMessage(Component.literal("[Main] <Stevie> the restart was cancelled"));
		boolean stillCounting = RestartCountdown.active();
		chat.addServerSystemMessage(Component.literal("[Server] Restart postponed by 5 minutes"));
		long later = RestartCountdown.secondsLeft();
		chat.addServerSystemMessage(Component.literal("[Server] The restart has been cancelled."));
		boolean stopped = !RestartCountdown.active();
		System.clearProperty("marmalade.awayTest");
		result("restart countdown and chat", "player " + fooled + ", server " + counting + ", player cancels " + stillCounting + ", postponed to " + later + "s, stopped " + stopped,
				!fooled && counting && stillCounting && later > 890 && later <= 900 && stopped);
	}

	/** Damaged, empty and locked files never cost what was saved before. */
	private static void files(Minecraft mc) throws Exception {
		Path dir = Files.createDirectories(mc.gameDirectory.toPath().resolve("audit-files"));
		try (var old = Files.list(dir)) {
			for (Path path : old.toList()) {
				Files.delete(path);
			}
		}
		Path file = dir.resolve("data.json");
		java.util.function.Function<String, com.google.gson.JsonObject> parse = text -> JsonParser.parseString(text).getAsJsonObject();
		SafeFile.write(file, "{\"a\": 1}");
		boolean plain = SafeFile.read(file, parse).get("a").getAsInt() == 1;
		Files.writeString(file, "{\"a\": 1, \"b");
		var fromCopy = SafeFile.read(file, parse);
		boolean damaged = fromCopy != null && fromCopy.get("a").getAsInt() == 1 && Files.exists(dir.resolve("data.json.broken"));
		Files.writeString(file, "");
		var fromEmpty = SafeFile.read(file, parse);
		boolean empty = fromEmpty != null && fromEmpty.get("a").getAsInt() == 1;
		SafeFile.write(file, "{\"a\": 2}");
		boolean locked;
		try (FileChannel other = FileChannel.open(file, StandardOpenOption.WRITE); var lock = other.lock()) {
			var whileLocked = SafeFile.read(file, parse);
			locked = whileLocked != null && whileLocked.get("a").getAsInt() == 1; // the copy
		}
		SafeFile.write(file, "{\"a\": 3}");
		Path broken = dir.resolve("data.json.broken");
		boolean keptLocked = Files.readString(broken).contains("2") && Files.readString(file).contains("3");
		boolean none = SafeFile.read(dir.resolve("missing.json"), parse) == null;
		result("saved files", "plain " + plain + ", damaged " + damaged + ", empty " + empty + ", locked " + locked + ", kept the locked one " + keptLocked + ", missing " + none,
				plain && damaged && empty && locked && keptLocked && none);
	}

	/** The same for the map's pictures. */
	private static void regions(Minecraft mc) throws Exception {
		String context = Place.context(), dimension = Waypoints.currentDimension(mc);
		Path dir = Files.createDirectories(MapStore.folderFor("audit", "files"));
		try (var old = Files.list(dir)) {
			for (Path path : old.toList()) {
				Files.delete(path);
			}
		}
		Path damaged = dir.resolve("r.5.5.png"), locked = dir.resolve("r.6.6.png");
		Files.writeString(damaged, "not a picture");
		try (NativeImage image = new NativeImage(512, 512, true)) {
			image.setPixel(300, 300, 0xFF112233);
			image.writeToFile(locked);
		}
		int[] chunk = new int[256];
		java.util.Arrays.fill(chunk, 0xFF445566);
		MapStore.use("audit", "files");
		var first = MapStore.region(MapStore.WHOLE, 5, 5);
		MapStore.Region second;
		try (FileChannel other = FileChannel.open(locked, StandardOpenOption.WRITE); var lock = other.lock()) {
			second = MapStore.region(MapStore.WHOLE, 6, 6);
			MapStore.putChunk(MapStore.WHOLE, 6 * 32, 6 * 32, chunk);
			MapStore.flush();
			MapStore.flush();
		}
		// chunks drawn at the very moment a region finishes loading
		int lost = 0;
		for (int n = 0; n < 30; n++) {
			for (int i = 0; i < 1024; i++) {
				MapStore.putChunk(MapStore.WHOLE, (20 + n) * 32 + i % 32, i / 32, chunk);
			}
		}
		MapStore.flush();
		for (int n = 0; n < 30; n++) {
			for (int argb : MapStore.region(MapStore.WHOLE, 20 + n, 0).pixels) {
				lost += argb == 0 ? 1 : 0;
			}
		}
		result("chunks drawn while loading", lost / 256 + " of 30720 lost", lost == 0);
		boolean blank = first.pixels != null && Files.exists(dir.resolve("r.5.5.png.broken"));
		MapStore.flush();
		MapStore.flush();
		MapStore.use(context, dimension);
		MapStore.flush();
		int old, added;
		try (NativeImage image = NativeImage.read(Files.readAllBytes(locked))) {
			old = image.getPixel(300, 300);
			added = image.getPixel(3, 3);
		}
		result("saved map areas", "damaged one set aside " + blank + ", locked one keeps " + Integer.toHexString(old) + " and gains " + Integer.toHexString(added),
				blank && old == 0xFF112233 && added == 0xFF445566 && second.pixels != null);
	}

	/** A glowing player looks the same on the minimap, and the outline doesn't show through it. */
	private static void glow(Minecraft mc, boolean on) {
		if (plain == null || glowing == null) {
			result("glowing players", "no pictures", false);
			return;
		}
		int scale = mc.getWindow().getGuiScale();
		int size = Minimap.sizePixels() * scale, right = plain.getWidth() - 4 * scale, top = 4 * scale;
		int inside = 0, elsewhere = 0;
		float middleX = right - size / 2F, middleY = top + size / 2F, radius = size / 2F - 2 * scale;
		for (int py = 0; py < plain.getHeight(); py++) {
			for (int px = 0; px < plain.getWidth(); px++) {
				if (plain.getPixel(px, py) != glowing.getPixel(px, py)) {
					if (Math.hypot(px - middleX, py - middleY) < radius) {
						inside++;
					} else {
						elsewhere++;
					}
				}
			}
		}
		plain.close();
		glowing.close();
		result("glowing players", "glowing " + on + ", pixels changed on the minimap " + inside + ", around it " + elsewhere, on && inside == 0 && elsewhere > 0);
	}

	/** The pretend player goes from survival to spectator mode, the way the server tells you: through the tab list. */
	@SuppressWarnings("unchecked")
	private static void spectator(Minecraft mc) throws Exception {
		boolean before = Minimap.shows(mc, friend);
		var entry = new net.minecraft.client.multiplayer.PlayerInfo(friend.getGameProfile(), false);
		var mode = net.minecraft.client.multiplayer.PlayerInfo.class.getDeclaredMethod("setGameMode", net.minecraft.world.level.GameType.class);
		mode.setAccessible(true);
		mode.invoke(entry, net.minecraft.world.level.GameType.SURVIVAL);
		var entries = net.minecraft.client.multiplayer.ClientPacketListener.class.getDeclaredField("playerInfoMap");
		entries.setAccessible(true);
		var map = (java.util.Map<java.util.UUID, net.minecraft.client.multiplayer.PlayerInfo>) entries.get(mc.getConnection());
		map.put(friend.getUUID(), entry);
		boolean survival = Minimap.shows(mc, friend);
		mode.invoke(entry, net.minecraft.world.level.GameType.SPECTATOR);
		boolean spectator = Minimap.shows(mc, friend);
		// a new entry, as when they leave the tab list and come back
		var again = new net.minecraft.client.multiplayer.PlayerInfo(friend.getGameProfile(), false);
		mode.invoke(entry, net.minecraft.world.level.GameType.SURVIVAL);
		mode.invoke(again, net.minecraft.world.level.GameType.SPECTATOR);
		map.put(friend.getUUID(), again);
		boolean replaced = Minimap.shows(mc, friend);
		result("spectators on the maps", "shown without an entry " + before + ", in survival " + survival + ", as spectator " + spectator + ", with a new entry " + replaced,
				before && survival && !spectator && !replaced);
	}

	private static void uses(Minecraft mc) {
		ItemStack stick = new ItemStack(Items.STICK), coal = new ItemStack(Items.COAL);
		ItemStack swiftness = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
		int sticks = RecipeIndex.usesOf(stick).size(), coals = RecipeIndex.usesOf(coal).size(), potions = RecipeIndex.usesOf(swiftness).size();
		boolean torch = RecipeIndex.usesOf(coal).stream().anyMatch(e -> e.results().getFirst().is(Items.TORCH));
		var screen = RecipeScreen.uses(null, stick);
		mc.gui.setScreen(screen);
		screen.init(480, 270);
		result("used in", "stick " + sticks + ", coal " + coals + " (torch " + torch + "), swiftness potion " + potions, sticks > 30 && torch && coals < 12 && potions >= 3 && potions < 12);
	}
}
