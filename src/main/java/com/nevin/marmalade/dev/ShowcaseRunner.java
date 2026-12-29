package com.nevin.marmalade.dev;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.CalmLoading;
import com.nevin.marmalade.feature.DurabilityWatch;
import com.nevin.marmalade.feature.TextFormat;
import com.nevin.marmalade.feature.Waypoints;
import com.nevin.marmalade.gui.SettingsScreen;
import com.nevin.marmalade.gui.TextFormatterScreen;
import com.nevin.marmalade.recipes.RecipeScreen;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * "gradlew runShowcase": makes a normal world and takes clean screenshots of each feature for the
 * Modrinth gallery, into run/screenshots/showcase/. Not part of normal play.
 */
public final class ShowcaseRunner {
	private static int ticks;
	private static int stage;
	private static int stageStart;
	private static int loadingTicks;
	private static volatile net.minecraft.core.BlockPos plains;
	private static int view;

	private ShowcaseRunner() {
	}

	/** Turns resource packs off: the pictures show Minecraft's own textures. */
	private static void plainTextures(Minecraft mc) {
		mc.options.resourcePacks.removeIf(id -> id.startsWith("file/"));
		var packs = mc.getResourcePackRepository();
		packs.setSelected(packs.getSelectedIds().stream().filter(id -> !id.startsWith("file/")).toList());
		Marmalade.LOGGER.info("SHOWCASE packs {}", packs.getSelectedIds());
		mc.reloadResourcePacks();
	}

	private static void next(int s) {
		stage = s;
		stageStart = ticks;
	}

	private static int in() {
		return ticks - stageStart;
	}

	private static void shot(Minecraft mc, String name) {
		File folder = new File(mc.gameDirectory, "screenshots/showcase");
		folder.mkdirs();
		net.minecraft.client.Screenshot.grab(folder, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {
		});
		Marmalade.LOGGER.info("SHOWCASE shot {}", name);
	}

	private static void cmd(Minecraft mc, String command) {
		ClientPacketListener c = mc.player.connection;
		c.sendCommand(command);
	}

	private static void clearChat(Minecraft mc) {
		mc.gui.hud.getChat().clearMessages(false);
	}

	public static void tick(Minecraft mc) {
		ticks++;
		try {
			switch (stage) {
				case 0 -> {
					if (in() == 5) {
						plainTextures(mc);
					}
					if (in() == 160) { // the texture reload is done by then
						mc.options.pauseOnLostFocus = false;
						createWorld(mc);
						next(1);
					}
				}
				case 1 -> {
					if (mc.gui.screen() instanceof LevelLoadingScreen && ++loadingTicks > 5 && loadingTicks < 16) {
						shot(mc, "loading_world_" + loadingTicks);
					}
					if (mc.level != null && mc.player != null && mc.gui.screen() == null) {
						if (in() > 60) {
							next(2);
						}
					} else {
						stageStart = ticks;
					}
				}
				case 2 -> setUp(mc);
				case 3 -> tour(mc);
				default -> {
				}
			}
		} catch (Throwable t) {
			Marmalade.LOGGER.error("SHOWCASE crashed", t);
			mc.stop();
		}
	}

	private static void setUp(Minecraft mc) {
		int t = in();
		if (t == 1) {
			for (String rule : List.of("send_command_feedback", "sendCommandFeedback")) {
				cmd(mc, "gamerule " + rule + " false");
			}
			for (String rule : List.of("advance_time", "advance_weather", "spawn_mobs", "spawn_monsters")) {
				cmd(mc, "gamerule " + rule + " false");
			}
			cmd(mc, "gamemode creative");
			cmd(mc, "time set 5000");
			cmd(mc, "weather clear 100000");
			cmd(mc, "difficulty easy");
			cmd(mc, "item replace entity @s armor.head with minecraft:diamond_helmet");
			cmd(mc, "item replace entity @s armor.chest with minecraft:diamond_chestplate[damage=380]");
			cmd(mc, "item replace entity @s armor.legs with minecraft:diamond_leggings");
			cmd(mc, "item replace entity @s armor.feet with minecraft:diamond_boots[damage=200]");
			cmd(mc, "item replace entity @s weapon.offhand with minecraft:shield");
			cmd(mc, "item replace entity @s hotbar.0 with minecraft:diamond_sword");
			cmd(mc, "item replace entity @s hotbar.1 with minecraft:diamond_pickaxe[damage=900]");
			cmd(mc, "item replace entity @s hotbar.2 with minecraft:golden_apple 6");
			cmd(mc, "item replace entity @s hotbar.3 with minecraft:cooked_beef 24");
			cmd(mc, "item replace entity @s hotbar.4 with minecraft:torch 48");
			cmd(mc, "item replace entity @s hotbar.5 with minecraft:oak_log 32");
			cmd(mc, "item replace entity @s hotbar.6 with minecraft:ender_pearl 8");
		} else if (t == 20) {
			// find open plains so the shots aren't taken from the top of a forest
			var server = mc.getSingleplayerServer();
			net.minecraft.core.BlockPos origin = mc.player.blockPosition();
			server.execute(() -> {
				var found = server.overworld().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.PLAINS), origin, 6400, 32, 64);
				plains = found == null ? origin : found.getFirst();
			});
		} else if (t == 60) {
			if (plains != null) {
				cmd(mc, "tp @s " + plains.getX() + " 200 " + plains.getZ());
			}
		} else if (t == 90) {
			findOpenGround(mc);
			ConfigManager.get().info.biome = true;
		} else if (t == 100) {
			// no tall grass in the way of the close-ups
			for (String plant : List.of("short_grass", "tall_grass")) {
				cmd(mc, "fill ~-20 ~-3 ~-20 ~20 ~3 ~20 minecraft:air replace minecraft:" + plant);
			}
		} else if (t == 110) {
			cmd(mc, "gamemode survival");
			Waypoints.here().clear();
			cmd(mc, "effect give @s minecraft:hunger 5 200 true");
			cmd(mc, "damage @s 6 minecraft:generic");
			// a librarian a few blocks ahead for the look-at info, and some waypoints around
			int x = mc.player.getBlockX();
			int y = mc.player.getBlockY();
			int z = mc.player.getBlockZ();
			String[] names = {"Base", "Village", "Nether Portal", "Diamonds"};
			String[] symbols = {"H", "V", "P", "D"};
			int[] colors = {Waypoints.COLORS[6], Waypoints.COLORS[3], Waypoints.COLORS[8], Waypoints.COLORS[5]};
			int[] offsets = {-22, -6, 10, 24};
			int[] distances = {150, 170, 210, 120};
			for (int i = 0; i < 4; i++) {
				var dir = net.minecraft.world.phys.Vec3.directionFromRotation(0, view + offsets[i]);
				addWaypoint(mc, names[i], symbols[i], colors[i], x + (int) (dir.x * distances[i]), y + 3, z + (int) (dir.z * distances[i]));
			}
			ConfigManager.get().outline.mode = com.nevin.marmalade.config.ModConfig.OutlineMode.RAINBOW;
		} else if (t == 150) {
			cmd(mc, "kill @e[type=minecraft:item]");
		} else if (t == 160) {
			for (int i = 0; i < 9; i++) {
				if (mc.player.getInventory().getItem(i).is(Items.GOLDEN_APPLE)) {
					mc.player.getInventory().setSelectedSlot(i);
				}
			}
			clearChat(mc);
			next(3);
		}
	}

	/** Goes to the flattest open grass near here with the longest view, and faces that way. */
	private static void findOpenGround(Minecraft mc) {
		var level = mc.level;
		var from = mc.player.blockPosition();
		double best = -1;
		net.minecraft.core.BlockPos spot = from;
		for (int x = -96; x <= 96; x += 4) {
			for (int z = -96; z <= 96; z += 4) {
				int px = from.getX() + x;
				int pz = from.getZ() + z;
				int y = height(mc, px, pz);
				boolean flat = level.getBlockState(new net.minecraft.core.BlockPos(px, y - 1, pz)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
				for (int dx = -5; dx <= 5 && flat; dx++) {
					for (int dz = -5; dz <= 5 && flat; dz++) {
						flat = Math.abs(height(mc, px + dx, pz + dz) - y) <= 1;
					}
				}
				if (!flat) {
					continue;
				}
				var eye = new net.minecraft.world.phys.Vec3(px + 0.5, y + 1.6, pz + 0.5);
				double[] far = new double[24];
				for (int i = 0; i < 24; i++) {
					var end = eye.add(net.minecraft.world.phys.Vec3.directionFromRotation(1, i * 15).scale(96));
					far[i] = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
							net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player)).getLocation().distanceTo(eye);
				}
				for (int i = 0; i < 24; i++) {
					double score = 0;
					for (int d = -3; d <= 3; d++) {
						score += far[(i + d + 24) % 24];
					}
					if (score > best) {
						best = score;
						spot = new net.minecraft.core.BlockPos(px, y, pz);
						view = i * 15;
					}
				}
			}
		}
		Marmalade.LOGGER.info("SHOWCASE ground {} yaw {} score {}", spot, view, best);
		cmd(mc, "tp @s " + (spot.getX() + 0.5) + " " + spot.getY() + " " + (spot.getZ() + 0.5) + " " + view + " 2");
	}

	private static int height(Minecraft mc, int x, int z) {
		return mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
	}

	private static void addWaypoint(Minecraft mc, String name, String symbol, int color, int x, int y, int z) {
		Waypoints.Waypoint w = Waypoints.create(mc);
		w.name = name;
		w.symbol = symbol;
		w.color = color;
		w.x = x;
		w.y = y;
		w.z = z;
		Waypoints.add(w);
	}

	private static final List<Runnable> steps = new ArrayList<>();
	private static final List<Integer> times = new ArrayList<>();
	private static int planned;
	private static boolean zooming;
	private static int mouseX = -1;
	private static int mouseY = -1;

	/** Runs an action this many ticks after the one before it. */
	private static void then(int wait, Runnable step) {
		planned += wait;
		times.add(planned);
		steps.add(step);
	}

	/** Nothing on screen but the world (and the hotbar, when hud is true). */
	private static void clean(Minecraft mc, boolean hud) {
		mc.gui.setScreen(null);
		var c = ConfigManager.get();
		c.info.enabled = false;
		c.minimap.enabled = false;
		c.armorHud.enabled = false;
		c.lookAt.enabled = false;
		c.waypoints.enabled = false;
		c.helpers.restartCountdown = false;
		zooming = false;
		mouseX = -1;
		clearChat(mc);
		mc.gui.toastManager().clear();
		mc.gui.hud.setOverlayMessage(Component.empty(), false);
		if (mc.gui.hud.isHidden() == hud) {
			mc.gui.hud.toggle();
		}
	}

	private static void look(Minecraft mc, float yaw, float pitch) {
		mc.player.setYRot(yaw);
		mc.player.setXRot(pitch);
	}

	private static net.minecraft.core.BlockPos chest;

	private static void lookAt(Minecraft mc, Class<? extends net.minecraft.world.entity.Entity> kind) {
		for (var entity : mc.level.entitiesForRendering()) {
			if (kind.isInstance(entity) && entity.distanceTo(mc.player) < 60) {
				var d = entity.getEyePosition().subtract(mc.player.getEyePosition());
				look(mc, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
				return;
			}
		}
		Marmalade.LOGGER.error("SHOWCASE nothing to look at: {}", kind.getSimpleName());
	}

	/** Something to zoom in on: the farthest spot (up to 45 blocks) that can be seen from here. */
	private static void placeHorse(Minecraft mc) {
		var eye = mc.player.getEyePosition();
		for (int distance = 45; distance > 7; distance--) {
			for (int turn : new int[] {0, -10, 10, -20, 20, -30, 30, -45, 45, -60, 60}) {
				var dir = net.minecraft.world.phys.Vec3.directionFromRotation(0, view + turn);
				int x = (int) Math.floor(eye.x + dir.x * distance);
				int z = (int) Math.floor(eye.z + dir.z * distance);
				int y = height(mc, x, z);
				if (!mc.level.getBlockState(new net.minecraft.core.BlockPos(x, y - 1, z)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) {
					continue; // on the ground, not on a tree
				}
				var feet = new net.minecraft.world.phys.Vec3(x + 0.5, y + 1.0, z + 0.5);
				boolean seen = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, feet, net.minecraft.world.level.ClipContext.Block.COLLIDER,
						net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
				if (seen && Math.abs(y - mc.player.getY()) < 20) {
					Marmalade.LOGGER.info("SHOWCASE horse {} blocks away, turned {}, at {} {} {}", distance, turn, x, y, z);
					cmd(mc, "summon minecraft:horse " + (x + 0.5) + " " + y + " " + (z + 0.5) + " {NoAI:1b,Variant:3,Rotation:[" + (view + turn + 110F) + "f,0f]}");
					return;
				}
			}
		}
	}

	private static void hold(Minecraft mc, net.minecraft.world.item.Item item) {
		for (int i = 0; i < 9; i++) {
			if (mc.player.getInventory().getItem(i).is(item)) {
				mc.player.getInventory().setSelectedSlot(i);
			}
		}
	}

	private static void tour(Minecraft mc) {
		if (steps.isEmpty()) {
			plan(mc);
		}
		var mouse = (com.nevin.marmalade.mixin.MouseHandlerAccessor) mc.mouseHandler;
		// normally the mouse waits in the bottom-right corner so no tooltips show
		mouse.marmalade$setX(mouseX >= 0 ? mouseX : mc.getWindow().getScreenWidth() - 2);
		mouse.marmalade$setY(mouseX >= 0 ? mouseY : mc.getWindow().getScreenHeight() - 2);
		com.nevin.marmalade.Keybinds.ZOOM.setDown(zooming);
		for (int i = 0; i < times.size(); i++) {
			if (times.get(i) == in()) {
				steps.get(i).run();
			}
		}
	}

	private static void plan(Minecraft mc) {
		var c = ConfigManager.get();
		System.setProperty("marmalade.awayTest", "true");
		c.screenshots.autoCopy = false;
		c.slotLocks.clear();
		if (com.nevin.marmalade.feature.Fullbright.isOn()) {
			com.nevin.marmalade.feature.Fullbright.toggle(mc);
		}

		// food: hungry, holding steak, plain sky behind the bar
		then(1, () -> {
			clean(mc, true);
			look(mc, view, -50);
			hold(mc, Items.COOKED_BEEF);
			// half full with some saturation left, so the bar holds still and there's room to show what steak adds
			var server = mc.getSingleplayerServer();
			server.execute(() -> {
				var player = server.getPlayerList().getPlayers().getFirst();
				player.removeAllEffects();
				player.getFoodData().setFoodLevel(10);
				player.getFoodData().setSaturation(5);
			});
		});
		for (int i = 0; i < 6; i++) {
			String name = "food_" + i;
			then(i == 0 ? 70 : 6, () -> shot(mc, name));
		}

		// HUD: everything on, looking at a villager
		then(5, () -> {
			clean(mc, true);
			cmd(mc, "difficulty peaceful");
			cmd(mc, "execute at @s rotated " + view + " 0 positioned ^ ^ ^3 positioned over motion_blocking_no_leaves run summon minecraft:villager ~ ~ ~ "
					+ "{NoAI:1b,Tags:[\"show\"],Rotation:[" + (view + 180F) + "f,0f],VillagerData:{profession:\"minecraft:librarian\",level:3,type:\"minecraft:plains\"}}");
			look(mc, view, 5);
			var i = c.info;
			i.enabled = i.coordinates = i.otherDimension = i.direction = i.fps = i.ping = i.biome = i.light = i.speed = i.worldTime = i.clock = i.chunk = true;
			c.minimap.enabled = c.armorHud.enabled = c.lookAt.enabled = true;
			hold(mc, Items.DIAMOND_SWORD);
		});
		then(15, () -> lookAt(mc, net.minecraft.world.entity.npc.villager.Villager.class));
		then(70, () -> shot(mc, "hud"));
		then(5, () -> {
			mc.gui.hud.setOverlayMessage(Component.empty(), false);
			mc.gui.setScreen(new com.nevin.marmalade.hud.HudEditorScreen(null));
		});
		then(20, () -> shot(mc, "hud_editor"));
		then(5, () -> {
			clean(mc, false);
			cmd(mc, "tp @e[type=minecraft:villager,tag=show] ~ -200 ~");
			cmd(mc, "item replace entity @s weapon.offhand with minecraft:air");
		});

		// waypoints, then zoom
		then(5, () -> {
			clean(mc, true);
			c.waypoints.enabled = true;
			look(mc, view, 2);
			mc.player.getInventory().setSelectedSlot(8);
		});
		then(60, () -> shot(mc, "waypoints"));
		then(5, () -> {
			clean(mc, false);
			placeHorse(mc);
		});
		then(15, () -> lookAt(mc, net.minecraft.world.entity.animal.equine.Horse.class));
		then(30, () -> shot(mc, "zoom_off"));
		then(3, () -> zooming = true);
		then(50, () -> shot(mc, "zoom_on"));

		// maps
		then(5, () -> {
			clean(mc, true);
			Waypoints.here().clear();
			look(mc, view, -50);
			mc.player.getInventory().setSelectedSlot(8);
			c.minimap.enabled = true;
		});
		then(40, () -> shot(mc, "minimap"));
		then(5, () -> {
			clean(mc, false);
			mc.gui.setScreen(new com.nevin.marmalade.gui.WorldMapScreen(null));
		});
		then(50, () -> shot(mc, "world_map"));

		// block outline: look down at the grass
		then(5, () -> {
			clean(mc, true);
			c.lookAt.enabled = true;
			look(mc, view, 50);
			hold(mc, Items.DIAMOND_PICKAXE);
		});
		then(50, () -> shot(mc, "outline"));

		// tools and inventory
		then(5, () -> {
			clean(mc, true);
			look(mc, view, -50);
			cmd(mc, "item replace entity @s hotbar.1 with minecraft:diamond_pickaxe[damage=1555]");
			cmd(mc, "item replace entity @s inventory.4 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:23}},"
					+ "{slot:1,item:{id:\"minecraft:emerald\",count:41}},{slot:2,item:{id:\"minecraft:gold_ingot\",count:64}},{slot:3,item:{id:\"minecraft:iron_ingot\",count:64}},"
					+ "{slot:4,item:{id:\"minecraft:netherite_scrap\",count:6}},{slot:9,item:{id:\"minecraft:bread\",count:32}},{slot:10,item:{id:\"minecraft:golden_carrot\",count:48}},"
					+ "{slot:11,item:{id:\"minecraft:torch\",count:64}},{slot:12,item:{id:\"minecraft:oak_log\",count:64}},{slot:13,item:{id:\"minecraft:diamond_pickaxe\",count:1}},"
					+ "{slot:18,item:{id:\"minecraft:ender_pearl\",count:16}},{slot:19,item:{id:\"minecraft:obsidian\",count:14}},{slot:20,item:{id:\"minecraft:redstone\",count:52}}]]");
		});
		then(60, () -> DurabilityWatch.blocks(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND));
		then(8, () -> shot(mc, "durability"));
		then(5, () -> {
			clean(mc, false);
			c.slotLocks.put(com.nevin.marmalade.feature.SlotLock.context(), new ArrayList<>(List.of(0, 1, 6)));
			mc.gui.setScreen(new InventoryScreen(mc.player));
		});
		then(25, () -> shot(mc, "slot_lock"));
		then(5, () -> {
			// over the shulker box: fifth slot of the inventory's first row
			double scale = mc.getWindow().getGuiScale();
			mouseX = (int) (((mc.getWindow().getGuiScaledWidth() - 176) / 2 + 8 + 4 * 18 + 8) * scale);
			mouseY = (int) (((mc.getWindow().getGuiScaledHeight() - 166) / 2 + 84 + 8) * scale);
		});
		then(20, () -> shot(mc, "shulker"));
		then(5, () -> {
			clean(mc, false);
			mc.gui.setScreen(new RecipeScreen(null, new ItemStack(Items.BEACON)));
		});
		then(25, () -> shot(mc, "recipe"));

		// chat
		then(5, () -> {
			clean(mc, true);
			c.slotLocks.clear();
			mc.player.getInventory().setSelectedSlot(8);
			mc.gui.setScreen(new ChatScreen("", false));
			chatLines(mc);
		});
		then(20, () -> shot(mc, "chat"));
		then(2, () -> mc.gui.hud.toggle());
		then(10, () -> shot(mc, "chat_only"));

		// text formatter
		then(5, () -> {
			clean(mc, false);
			var f = c.formatter;
			f.gradient = true;
			f.colors = new ArrayList<>(List.of(0xFF512F, 0xF9D423));
			f.bold = true;
			f.letters = TextFormat.Letters.NORMAL;
			f.font = TextFormat.Fonts.NORMAL;
			ChatScreen chatScreen = new ChatScreen("", false);
			mc.gui.setScreen(chatScreen);
			TextFormatterScreen formatter = new TextFormatterScreen(chatScreen);
			mc.gui.setScreen(formatter);
			formatter.setText("Marmalade");
		});
		then(25, () -> shot(mc, "text_formatter"));

		// settings
		then(1, () -> {
			int[] volumes = {30, 100, 60, 100, 100, 20, 80, 0, 100, 45, 100, 70};
			int n = 0;
			for (var group : com.nevin.marmalade.feature.SoundGroups.ALL) {
				c.sounds.volumes.put(group.id(), volumes[n++ % volumes.length]);
			}
		});
		for (String page : List.of("Mob Sounds", "World Sounds", "Visuals")) {
			then(5, () -> {
				clean(mc, false);
				SettingsScreen.presetPage(page);
				mc.gui.setScreen(new SettingsScreen(null));
			});
			then(25, () -> shot(mc, "settings_" + page.toLowerCase(java.util.Locale.ROOT).replace(' ', '_')));
		}
		then(5, () -> {
			clean(mc, false);
			SettingsScreen.presetSearch("map");
			mc.gui.setScreen(new SettingsScreen(null));
		});
		then(25, () -> shot(mc, "settings_search"));

		// server helpers: restart countdown, find item, map limit, server back online
		then(5, () -> {
			SettingsScreen.presetSearch("");
			clean(mc, true);
			c.helpers.restartCountdown = true;
			look(mc, view + 180, -40);
			mc.player.getInventory().setSelectedSlot(8);
			com.nevin.marmalade.feature.RestartCountdown.onServerMessage("Restarting in 5 minutes");
		});
		then(200, () -> shot(mc, "restart"));
		then(5, () -> {
			clean(mc, false);
			var p = mc.player.blockPosition();
			mc.gui.setScreen(new com.nevin.marmalade.gui.WorldMapScreen(null));
			com.nevin.marmalade.feature.MapLimit.set(mc, new com.nevin.marmalade.feature.MapLimit.Limit(360, 240, p.getX(), p.getZ()));
		});
		then(40, () -> shot(mc, "map_limit"));
		then(5, () -> {
			com.nevin.marmalade.feature.MapLimit.set(mc, null);
			clean(mc, true);
			var servers = new net.minecraft.client.multiplayer.ServerList(mc);
			servers.load();
			while (servers.size() > 0) {
				servers.remove(servers.get(0));
			}
			servers.add(new net.minecraft.client.multiplayer.ServerData("Survival Server", "127.0.0.1:25599", net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
			servers.save();
			mc.getSingleplayerServer().setMotd("Welcome back!");
			mc.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(null));
		});
		then(160, () -> shot(mc, "server_offline"));
		then(2, () -> mc.getSingleplayerServer().publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, false, 25599));
		for (int i = 0; i < 12; i++) {
			String name = "server_online_" + i;
			then(6, () -> {
				// this computer's own address doesn't belong in a picture
				if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen screen) {
					((com.nevin.marmalade.mixin.JoinMultiplayerScreenAccessor) screen).marmalade$list().updateNetworkServers(List.of());
				}
			});
			then(6, () -> shot(mc, name));
		}
		then(1, () -> mc.getSingleplayerServer().unpublishServer());

		// find item: open a chest the way a player does, then search for what's in it
		then(5, () -> {
			clean(mc, true);
			com.nevin.marmalade.feature.ChestMemory.testClear();
			look(mc, view, 20);
			chest = mc.player.blockPosition().relative(mc.player.getDirection(), 3);
			String at = chest.getX() + " " + chest.getY() + " " + chest.getZ();
			cmd(mc, "setblock " + chest.getX() + " " + (chest.getY() + 1) + " " + chest.getZ() + " minecraft:air");
			cmd(mc, "setblock " + at + " minecraft:chest[facing=" + mc.player.getDirection().getOpposite().getName() + "]");
			cmd(mc, "item replace block " + at + " container.0 with minecraft:diamond 18");
			cmd(mc, "item replace block " + at + " container.1 with minecraft:diamond_horse_armor");
			cmd(mc, "item replace block " + at + " container.2 with minecraft:diamond_axe");
		});
		then(20, () -> mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
				net.minecraft.world.phys.Vec3.atCenterOf(chest), net.minecraft.core.Direction.UP, chest, false)));
		then(20, () -> mc.player.closeContainer());
		then(10, () -> {
			mc.gui.hud.toggle();
			var search = new com.nevin.marmalade.gui.ChestSearchScreen(null);
			mc.gui.setScreen(search);
			search.setQuery("diamond");
		});
		then(20, () -> shot(mc, "find_item"));
		then(5, () -> {
			clean(mc, true);
			c.waypoints.enabled = true;
			var found = com.nevin.marmalade.feature.ChestMemory.search("diamond");
			if (!found.isEmpty()) {
				com.nevin.marmalade.feature.ChestMemory.show(found.getFirst().locations().getFirst().container(), found.getFirst().name());
			}
		});
		then(30, () -> shot(mc, "find_item_marker"));

		// fullbright: the same view at night, then a cave
		then(5, () -> {
			clean(mc, false);
			look(mc, view, 2);
			cmd(mc, "time set 18000");
			findCave(mc);
		});
		then(60, () -> shot(mc, "night_off"));
		then(2, () -> com.nevin.marmalade.feature.Fullbright.toggle(mc));
		then(30, () -> shot(mc, "night_on"));
		then(2, () -> com.nevin.marmalade.feature.Fullbright.toggle(mc));
		then(30, () -> {
			if (cave != null) {
				cmd(mc, "gamemode spectator");
				cmd(mc, "tp @s " + (cave.getX() + 0.5) + " " + cave.getY() + " " + (cave.getZ() + 0.5) + " " + caveYaw + " 5");
			}
			Marmalade.LOGGER.info("SHOWCASE cave {} yaw {}", cave, caveYaw);
		});
		then(80, () -> shot(mc, "cave_off"));
		then(2, () -> com.nevin.marmalade.feature.Fullbright.toggle(mc));
		then(30, () -> shot(mc, "cave_on"));
		then(2, () -> com.nevin.marmalade.feature.Fullbright.toggle(mc));

		// loading screens (the world one was taken while this world loaded)
		then(10, () -> mc.gui.setScreen(new net.minecraft.client.gui.screens.Screen(Component.empty()) {
			@Override
			public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g) {
				CalmLoading.background(g, 1, CalmLoading.Theme.STARTUP);
			}

			@Override
			public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g) {
				// what the startup overlay draws, which is gone before a test can run
				CalmLoading.status(g, CalmLoading.Theme.STARTUP, null, 0.62F, 1);
			}
		}));
		then(20, () -> shot(mc, "loading_startup"));
		then(5, () -> mc.disconnectFromWorld(Component.literal("Showcase finished")));
		then(25, () -> mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.literal("Saving world"))));
		then(20, () -> shot(mc, "loading_saving"));
		then(5, () -> mc.gui.setScreen(com.nevin.marmalade.mixin.ConnectScreenAccessor.marmalade$create(
				new net.minecraft.client.gui.screens.TitleScreen(), Component.literal("Showcase"))));
		then(40, () -> shot(mc, "loading_connecting"));
		then(10, () -> {
			Marmalade.LOGGER.info("SHOWCASE DONE");
			mc.stop();
		});
	}

	private static void chatLines(Minecraft mc) {
		var chat = mc.gui.hud.getChat();
		chat.addClientSystemMessage(Component.literal("<Alex> morning!"));
		chat.addClientSystemMessage(Component.literal("<Steve> hey, who built the new bridge?"));
		chat.addClientSystemMessage(Component.literal("<Alex> me! took all weekend"));
		chat.addClientSystemMessage(Component.literal("Steve has made the advancement [Diamonds!]").withColor(0xFF7FD8A8));
		chat.addClientSystemMessage(Component.literal("<Alex> anyone up for the end fight?"));
		for (int i = 0; i < 3; i++) {
			chat.addClientSystemMessage(Component.literal("[Server] Restarting in 10 minutes!").withColor(0xFFFF5555));
		}
		chat.addClientSystemMessage(Component.literal("<Steve> give me 5 mins"));
		chat.addClientSystemMessage(Component.literal("<Steve> found diamonds at -20 12 60"));
		chat.addClientSystemMessage(Component.literal("<Alex> on my way!"));
	}

	private static volatile net.minecraft.core.BlockPos cave;
	private static volatile int caveYaw;

	/** The dark spot near here with the longest view, for the fullbright pictures. */
	private static void findCave(Minecraft mc) {
		var level = mc.level;
		var from = mc.player.blockPosition();
		double best = 0;
		for (int x = -96; x <= 96; x += 6) {
			for (int z = -96; z <= 96; z += 6) {
				for (int y = -50; y < 45; y += 3) {
					var pos = new net.minecraft.core.BlockPos(from.getX() + x, y, from.getZ() + z);
					if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir() || !level.getBlockState(pos.above(2)).isAir()
							|| level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) > 0
							|| level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) > 0) {
						continue;
					}
					var eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0, 1.6, 0);
					double[] far = new double[24];
					for (int i = 0; i < 24; i++) {
						var dir = net.minecraft.world.phys.Vec3.directionFromRotation(5, i * 15);
						far[i] = Math.min(40, level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(dir.scale(40)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
								net.minecraft.world.level.ClipContext.Fluid.ANY, mc.player)).getLocation().distanceTo(eye));
					}
					for (int i = 0; i < 24; i++) {
						double score = 0;
						for (int d = -2; d <= 2; d++) {
							score += far[(i + d + 24) % 24];
						}
						if (score > best) {
							best = score;
							cave = pos;
							caveYaw = i * 15;
						}
					}
				}
			}
		}
	}

	private static void createWorld(Minecraft mc) throws java.io.IOException {
		Path saves = mc.gameDirectory.toPath().resolve("saves");
		if (Files.isDirectory(saves)) {
			try (Stream<Path> old = Files.list(saves)) {
				for (Path p : old.filter(p -> p.getFileName().toString().startsWith("marmalade-showcase")).toList()) {
					try (Stream<Path> walk = Files.walk(p)) {
						walk.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
					}
				}
			}
		}
		LevelSettings settings = new LevelSettings("marmalade-showcase", GameType.SURVIVAL,
				new LevelSettings.DifficultySettings(Difficulty.EASY, false, false), true, WorldDataConfiguration.DEFAULT);
		mc.createWorldOpenFlows().createFreshLevel("marmalade-showcase-" + System.currentTimeMillis(), settings,
				new WorldOptions(Long.getLong("marmalade.showcaseSeed", 2026L), true, false), WorldPresets::createNormalWorldDimensions, null);
	}
}
