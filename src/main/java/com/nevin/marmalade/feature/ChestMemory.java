package com.nevin.marmalade.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.SafeFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

/**
 * "Where did I put it?" Remembers what was in each chest, barrel, shulker box and ender chest you open,
 * per server or world, and finds items again. Only uses what you've seen yourself.
 */
public final class ChestMemory {
	public static class StoredItem {
		public String id;
		public int count;
		public @Nullable String name;
		/** Inside a shulker box in this container. */
		public boolean nested;
	}

	public static class Stored {
		public String dimension;
		public int x;
		public int y;
		public int z;
		public String block;
		public List<StoredItem> items = new ArrayList<>();
		public long seen;
	}

	/** One container that holds the searched item. */
	public record Location(Stored container, int count, double distance) {
	}

	/** One kind of item found, with every container holding it, nearest first. */
	public record Result(String id, String name, int total, List<Location> locations) {
	}

	public record Highlight(String dimension, BlockPos pos, String label, long until) {
	}

	private static final String ENDER = "ender";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(Marmalade.ID + "-chests.json");
	private static Map<String, Map<String, Stored>> data;
	private static @Nullable BlockPos lastUsed;
	private static long lastUsedAt;
	private static @Nullable BlockPos openPos;
	/** The container on screen that openPos belongs to. */
	private static @Nullable AbstractContainerMenu openMenu;
	private static int ticks;
	public static @Nullable Highlight highlight;

	private ChestMemory() {
	}

	private static boolean enabled() {
		return ConfigManager.get().helpers.chestMemory;
	}

	private static Map<String, Map<String, Stored>> data() {
		if (data == null) {
			data = new LinkedHashMap<>();
			Map<String, Map<String, Stored>> loaded = SafeFile.read(FILE, text -> GSON.fromJson(text, new TypeToken<Map<String, Map<String, Stored>>>() {
			}.getType()));
			if (loaded != null) {
				data.putAll(loaded);
			}
		}
		return data;
	}

	private static final java.util.concurrent.atomic.AtomicInteger SAVES = new java.util.concurrent.atomic.AtomicInteger();

	/** Writes the file in the background: with hundreds of chests it's too slow for closing a chest to wait on. */
	private static void save() {
		// what's stored for a chest is never changed, only replaced, so copying the maps is enough
		Map<String, Map<String, Stored>> copy = new LinkedHashMap<>();
		data().forEach((context, chests) -> copy.put(context, new LinkedHashMap<>(chests)));
		int save = SAVES.incrementAndGet();
		MapStore.inBackground(() -> {
			if (save == SAVES.get()) { // otherwise a newer save is waiting
				SafeFile.write(FILE, GSON.toJson(copy));
			}
		});
	}

	private static Map<String, Stored> here() {
		return data().computeIfAbsent(Place.context(), k -> new LinkedHashMap<>());
	}

	private static String key(String dimension, BlockPos pos) {
		return dimension + "|" + pos.getX() + "|" + pos.getY() + "|" + pos.getZ();
	}

	// ---- recording ----

	/** You right-clicked a block (it may open a container). */
	public static void onUseBlock(BlockPos pos) {
		lastUsed = pos.immutable();
		lastUsedAt = System.currentTimeMillis();
	}

	/** A container screen opened (or was laid out again): if it came from the block just clicked, remember that block. */
	public static void onScreenOpened(AbstractContainerMenu menu) {
		if (menu == openMenu) {
			return; // the same container: the window was resized, or you're back from the recipe viewer
		}
		openMenu = null;
		openPos = null;
		// 0 is your own inventory, which says nothing about the block you clicked before
		if (menu.containerId != 0 && lastUsed != null && System.currentTimeMillis() - lastUsedAt < 3000) {
			openMenu = menu;
			openPos = lastUsed;
			lastUsed = null; // one click opens one container
		}
	}

	/** A container screen closed: store what it held. */
	public static void onScreenClosed(AbstractContainerMenu menu) {
		BlockPos pos = openPos;
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || pos == null || menu != openMenu || mc.level == null) {
			return;
		}
		if (menu.getStateId() == 0 && menu.slots.stream().noneMatch(Slot::hasItem)) {
			return; // closed before the server said what's inside
		}
		BlockEntity entity = mc.level.getBlockEntity(pos);
		String dimension = Waypoints.currentDimension(mc);
		String key;
		if (entity instanceof EnderChestBlockEntity) {
			key = ENDER; // the same for every ender chest
		} else if (entity instanceof RandomizableContainerBlockEntity) {
			pos = mainHalf(mc.level.getBlockState(pos), pos);
			key = key(dimension, pos);
		} else {
			return;
		}
		Stored stored = new Stored();
		stored.dimension = dimension;
		stored.x = pos.getX();
		stored.y = pos.getY();
		stored.z = pos.getZ();
		stored.block = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).toString();
		stored.seen = System.currentTimeMillis();
		for (Slot slot : menu.slots) {
			if (slot.container instanceof Inventory || !slot.hasItem()) {
				continue;
			}
			add(stored, slot.getItem(), false);
			ItemContainerContents inside = slot.getItem().get(DataComponents.CONTAINER);
			if (inside != null) {
				inside.nonEmptyItemCopyStream().forEach(stack -> add(stored, stack, true));
			}
		}
		here().put(key, stored);
		save();
	}

	private static void add(Stored stored, ItemStack stack, boolean nested) {
		StoredItem item = new StoredItem();
		item.id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		item.count = stack.getCount();
		item.nested = nested;
		item.name = nameOf(stack);
		stored.items.add(item);
	}

	/** What tells this stack apart from others of its item: its own name, which potion, or a book's enchantments. Null for plain items. */
	private static @Nullable String nameOf(ItemStack stack) {
		String name = stack.getHoverName().getString();
		var book = stack.get(DataComponents.STORED_ENCHANTMENTS);
		if (book != null && !book.isEmpty()) {
			return name + ": " + String.join(", ", book.entrySet().stream()
					.map(e -> net.minecraft.world.item.enchantment.Enchantment.getFullname(e.getKey(), e.getIntValue()).getString()).sorted().toList());
		}
		return name.equals(stack.getItem().getDefaultInstance().getHoverName().getString()) ? null : name;
	}

	/** Both halves of a double chest are stored as one, under the half with the lower coordinates. */
	private static BlockPos mainHalf(BlockState state, BlockPos pos) {
		if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
			if (other.getX() < pos.getX() || other.getZ() < pos.getZ()) {
				return other;
			}
		}
		return pos;
	}

	// ---- keeping it true ----

	/** Every two seconds: forget containers near you that are gone. */
	public static void tick(Minecraft mc) {
		if (openMenu != null && (mc.player == null || mc.player.containerMenu != openMenu)) {
			openMenu = null;
			openPos = null;
		}
		if (mc.level == null || mc.player == null || ++ticks % 40 != 0 || !enabled()) {
			if (highlight != null && (System.currentTimeMillis() > highlight.until()
					|| (mc.player != null && mc.player.blockPosition().distSqr(highlight.pos()) < 9))) {
				highlight = null;
			}
			return;
		}
		String dimension = Waypoints.currentDimension(mc);
		boolean changed = here().entrySet().removeIf(entry -> {
			Stored s = entry.getValue();
			if (entry.getKey().equals(ENDER) || !s.dimension.equals(dimension)) {
				return false;
			}
			BlockPos pos = new BlockPos(s.x, s.y, s.z);
			if (pos.distSqr(mc.player.blockPosition()) > 48 * 48 || !mc.level.isLoaded(pos)) {
				return false;
			}
			return !(mc.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity);
		});
		if (changed) {
			save();
		}
	}

	public static void forgetHere() {
		here().clear();
		save();
	}

	/** Measuring runs: pretend chests far away. */
	public static void testFill(int chests) {
		for (int n = 0; n < chests; n++) {
			Stored stored = new Stored();
			stored.dimension = "perf:test";
			stored.x = n;
			stored.block = "minecraft:chest";
			for (int k = 0; k < 27; k++) {
				StoredItem item = new StoredItem();
				item.id = "minecraft:stone";
				item.count = k + 1;
				stored.items.add(item);
			}
			here().put("perf|" + n, stored);
		}
	}

	/** Test runs: a pretend chest in this dimension. */
	public static void testPut(int x, int y, int z, ItemStack... items) {
		Stored stored = new Stored();
		stored.dimension = Waypoints.currentDimension(Minecraft.getInstance());
		stored.x = x;
		stored.y = y;
		stored.z = z;
		stored.block = "minecraft:chest";
		stored.seen = System.currentTimeMillis() - 7_200_000;
		for (ItemStack stack : items) {
			add(stored, stack, false);
		}
		here().put("perf|" + x + "|" + z, stored);
	}

	public static void testClear() {
		here().keySet().removeIf(key -> key.startsWith("perf|"));
		save();
	}

	public static void testSave() {
		save();
	}

	public static int countHere() {
		return here().size();
	}

	// ---- searching ----

	public static String itemName(String id) {
		var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
		return item.getDefaultInstance().getHoverName().getString();
	}

	public static List<Result> search(String query) {
		String q = query.trim().toLowerCase(Locale.ROOT);
		return q.isEmpty() ? List.of() : find((item, name) -> name.toLowerCase(Locale.ROOT).contains(q) || item.id.contains(q));
	}

	/** Everywhere there's more of exactly this. Chests last opened before names were kept still count, as they might have it. */
	public static List<Result> more(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String name = nameOf(stack);
		return find((item, n) -> item.id.equals(id) && (name == null || item.name == null || item.name.equals(name)));
	}

	/** Plain items in every container, nearest first. */
	public static Map<net.minecraft.world.item.Item, List<Location>> byItem() {
		Map<net.minecraft.world.item.Item, List<Location>> items = new java.util.HashMap<>();
		for (Result result : find((item, n) -> item.name == null)) {
			BuiltInRegistries.ITEM.getOptional(Identifier.parse(result.id())).ifPresent(item -> items.put(item, result.locations()));
		}
		return items;
	}

	private static List<Result> find(java.util.function.BiPredicate<StoredItem, String> wanted) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return List.of();
		}
		String dimension = Waypoints.currentDimension(mc);
		Map<String, Map<Stored, Integer>> found = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		for (Stored stored : here().values()) {
			for (StoredItem item : stored.items) {
				String name = item.name != null ? item.name : itemName(item.id);
				if (!wanted.test(item, name)) {
					continue;
				}
				String group = item.id + (item.name != null ? "|" + item.name : "");
				names.put(group, name);
				found.computeIfAbsent(group, k -> new LinkedHashMap<>()).merge(stored, item.count, Integer::sum);
			}
		}
		List<Result> results = new ArrayList<>();
		for (var entry : found.entrySet()) {
			List<Location> locations = new ArrayList<>();
			int total = 0;
			for (var held : entry.getValue().entrySet()) {
				Stored s = held.getKey();
				double distance = s.dimension.equals(dimension) && !isEnderChest(s)
						? Math.sqrt(mc.player.blockPosition().distSqr(new BlockPos(s.x, s.y, s.z))) : Double.MAX_VALUE;
				locations.add(new Location(s, held.getValue(), distance));
				total += held.getValue();
			}
			locations.sort(Comparator.comparingDouble(Location::distance));
			results.add(new Result(entry.getKey().split("\\|")[0], names.get(entry.getKey()), total, locations));
		}
		results.sort(Comparator.comparingInt(Result::total).reversed());
		return results;
	}

	/** Show a marker on a container for a minute, or until you reach it. */
	public static void show(Stored container, String label) {
		highlight = new Highlight(container.dimension, new BlockPos(container.x, container.y, container.z), label,
				System.currentTimeMillis() + 60_000);
	}

	public static boolean isEnderChest(Stored stored) {
		return stored.block.endsWith("ender_chest");
	}
}
