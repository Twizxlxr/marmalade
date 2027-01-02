package com.nevin.marmalade.dev;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.MapPerf;
import com.nevin.marmalade.feature.MapStore;
import com.nevin.marmalade.feature.Trail;
import com.nevin.marmalade.feature.Waypoints;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * "gradlew runPerf": opens the test world with every HUD line on, a long trail and a full chest memory, and logs how
 * much time and memory each part of Marmalade takes per frame and per tick. Used to compare versions.
 */
public final class PerfRunner {
	private static final com.sun.management.ThreadMXBean MEMORY =
			(com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
	/** Calls, total nanos, worst nanos, bytes, calls that took over 4 ms. */
	private static final Map<String, long[]> PARTS = new LinkedHashMap<>();
	private static boolean measuring;
	private static int ticks;
	private static boolean opened;
	private static long reloadStarted;
	private static volatile long reloaded;

	private PerfRunner() {
	}

	public static void time(String name, Runnable work) {
		if (!measuring) {
			work.run();
			return;
		}
		long bytes = MEMORY.getCurrentThreadAllocatedBytes();
		long started = System.nanoTime();
		work.run();
		long spent = System.nanoTime() - started;
		long[] part = PARTS.computeIfAbsent(name, k -> new long[5]);
		part[0]++;
		part[1] += spent;
		part[2] = Math.max(part[2], spent);
		part[3] += MEMORY.getCurrentThreadAllocatedBytes() - bytes;
		if (spent > 4_000_000) {
			part[4]++;
		}
	}

	private static void report(String title) {
		PARTS.forEach((name, p) -> Marmalade.LOGGER.info(String.format(Locale.ROOT, "PERF %s | %-22s avg %8.1f us  worst %8.2f ms  %8.1f KB each  (%d calls, %d slow)",
				title, name, p[1] / 1e3 / p[0], p[2] / 1e6, p[3] / 1024.0 / p[0], p[0], p[4])));
		Marmalade.LOGGER.info("PERF {} | {} | {} fps", title, MapPerf.summary(), Minecraft.getInstance().getFps());
		PARTS.clear();
		MapPerf.reset();
	}

	/** Everything on, and as much on the map as a long session would leave. */
	private static void setUp(Minecraft mc) {
		var c = ConfigManager.get();
		var i = c.info;
		i.enabled = i.coordinates = i.otherDimension = i.direction = i.fps = i.ping = i.biome = i.light = i.speed = i.worldTime = i.clock = i.chunk = true;
		c.lookAt.enabled = c.armorHud.enabled = c.minimap.enabled = c.minimap.worldMap = c.minimap.trail = c.minimap.rotate = true;
		c.hudPositions.clear();
		c.minimap.size = 160;
		mc.options.framerateLimit().set(260);
		mc.options.enableVsync().set(false);
		// a long wander around the spot
		var points = new java.util.ArrayList<double[]>();
		for (int n = 0; n < 3000; n++) {
			double a = n * 0.05, r = 5 + 70 * Math.abs(Math.sin(n * 0.0021));
			points.add(new double[] {mc.player.getX() + Math.cos(a) * r, mc.player.getZ() + Math.sin(a) * r});
		}
		Trail.testFill(mc, points);
		for (int n = 0; n < 12; n++) {
			var w = Waypoints.create(mc);
			w.x += (n - 6) * 20;
			w.z += 60;
			Waypoints.here().add(w);
		}
		ChestMemory.testFill(400);
		bigMap(mc);
	}

	/** 300 explored areas around you, as a long time on a server leaves. */
	private static void bigMap(Minecraft mc) {
		var dir = MapStore.folderFor(com.nevin.marmalade.feature.Place.context(), Waypoints.currentDimension(mc));
		try (var image = new com.mojang.blaze3d.platform.NativeImage(512, 512, true)) {
			java.util.Random random = new java.util.Random(7);
			for (int z = 0; z < 512; z++) {
				for (int x = 0; x < 512; x++) {
					int hill = (int) (40 * Math.sin(x / 31.0) * Math.cos(z / 23.0)) + random.nextInt(4) * 6;
					image.setPixel(x, z, 0xFF000000 | (90 + hill) << 16 | (130 + hill) << 8 | (60 + hill / 2));
				}
			}
			java.nio.file.Files.createDirectories(dir);
			var first = dir.resolve("r.1000.1000.png");
			image.writeToFile(first);
			int px = mc.player.getBlockX() >> 9, pz = mc.player.getBlockZ() >> 9;
			for (int rx = -10; rx < 10; rx++) {
				for (int rz = -7; rz < 8; rz++) {
					var to = dir.resolve("r." + (px + rx) + "." + (pz + rz) + ".png");
					if (Math.abs(rx) > 1 || Math.abs(rz) > 1) {
						java.nio.file.Files.copy(first, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
		} catch (java.io.IOException e) {
			Marmalade.LOGGER.error("PERF map", e);
		}
	}

	public static void tick(Minecraft mc) {
		ticks++;
		if (!opened) {
			if (ticks == 40) {
				opened = true;
				mc.options.pauseOnLostFocus = false;
				mc.createWorldOpenFlows().openWorld(TestWorldBuilder.NAME, () -> {
				});
				ticks = 0;
			}
			return;
		}
		if (mc.player == null || mc.level == null || (mc.gui.screen() != null && !(mc.gui.screen() instanceof com.nevin.marmalade.gui.WorldMapScreen))) {
			ticks = 0;
			return;
		}
		if (ticks == 150 || ticks == 640) {
			TestWorldBuilder.shot(mc, ticks == 150 ? "perf_playing" : "perf_world_map");
		}
		if (ticks == 20) {
			setUp(mc);
			mc.player.connection.sendCommand("gamemode spectator");
			mc.player.connection.sendCommand("tp @s ~ ~12 ~ 0 60");
		} else if (ticks == 60 && Boolean.getBoolean("marmalade.perfShort")) {
			// only the world map and the first uses
			measuring = true;
			ticks = 579;
		} else if (ticks == 160) {
			// warmed up: 12 seconds of turning and moving
			MapPerf.reset();
			measuring = true;
		} else if (ticks > 160 && ticks < 400 || ticks > 400 && ticks < 580) {
			mc.player.setYRot(mc.player.getYRot() + 3);
			mc.player.setPos(mc.player.getX() + 0.5, mc.player.getY(), mc.player.getZ());
		} else if (ticks == 400) {
			report("everything on");
			// an ordinary set-up: position and FPS, the minimap without a trail
			var c = ConfigManager.get();
			c.info.otherDimension = c.info.direction = c.info.ping = c.info.biome = c.info.light = c.info.speed = c.info.worldTime = c.info.clock = c.info.chunk = false;
			c.minimap.trail = false;
		} else if (ticks == 580) {
			report("everyday");
			ConfigManager.get().minimap.trail = true;
			for (int n = 0; n < 8; n++) {
				time("close a chest", () -> ChestMemory.testSave());
			}
			time("map save, no wait", MapStore::saveAll);
			MapStore.testDirty();
			time("leave a dimension", () -> MapStore.use("perf-test", "nowhere"));
			report("one-offs");
			mc.gui.setScreen(new com.nevin.marmalade.gui.WorldMapScreen(null) {
				@Override
				public boolean isPauseScreen() {
					return false;
				}

				@Override
				public void extractRenderState(GuiGraphicsExtractor g) {
					time("world map frame", () -> super.extractRenderState(g));
				}
			});
		} else if (ticks == 660) {
			report("world map");
			for (int n = 0; n < 6; n++) {
				mc.gui.screen().mouseScrolled(400, 225, 0, -1);
			}
		} else if (ticks == 780) {
			report("world map, zoomed out");
			mc.gui.setScreen(null);
			var inventory = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
			time("creative tabs again", () -> net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), !mc.player.canUseGameMasterBlocks(), mc.level.registryAccess()));
			time("first inventory", () -> inventory.init(480, 270));
			var again = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
			time("second inventory", () -> again.init(480, 270));
			var box = com.nevin.marmalade.recipes.ItemListOverlay.createSearchBox(again, 152, 176);
			time("first search letter", () -> box.setValue("s"));
			time("second search letter", () -> box.setValue("st"));
			box.setValue("");
			time("first recipe click", () -> new com.nevin.marmalade.recipes.RecipeScreen(null, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE)));
			report("first uses");
			measuring = false;
			reloadStarted = System.nanoTime();
			mc.reloadResourcePacks().thenRun(() -> reloaded = System.nanoTime());
		} else if (ticks > 780 && reloaded != 0 && mc.gui.overlay() == null) {
			Marmalade.LOGGER.info("PERF reload | loaded in {} ms, loading screen gone {} ms after that", (reloaded - reloadStarted) / 1_000_000,
					(System.nanoTime() - reloaded) / 1_000_000);
			Marmalade.LOGGER.info("PERF DONE");
			mc.stop();
		}
	}
}
