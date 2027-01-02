package com.nevin.marmalade.recipes;

import com.nevin.marmalade.feature.ChestMemory;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything it takes to make an item, down to what has to be found: what you carry is used first, then what's in
 * chests you've opened, and the rest is made or listed as missing. Only reads; nothing is moved or crafted for you.
 */
public final class CraftPlan {
	private static final int MAX_DEPTH = 16;

	/** One recipe to do, a number of times. */
	public static final class Step {
		public final RecipeIndex.Entry recipe;
		public final Item result;
		public int times;
		public int made;
		public final Map<Item, Integer> uses = new LinkedHashMap<>();

		private Step(RecipeIndex.Entry recipe, Item result) {
			this.recipe = recipe;
			this.result = result;
		}
	}

	/** What to take out of one container. */
	public record Pickup(Item item, int count, ChestMemory.Location from) {
	}

	/** In the order to do them. */
	public final List<Step> steps = new ArrayList<>();
	public final Map<Item, Integer> missing = new LinkedHashMap<>();
	public final Map<Item, Integer> carried = new LinkedHashMap<>();
	public final List<Pickup> pickups = new ArrayList<>();

	private final Map<Item, Integer> onYou;
	private final Map<Item, List<ChestMemory.Location>> chests;
	private final Map<Item, Integer> inChests = new HashMap<>();
	/** Left over from steps that make more than was needed. */
	private final Map<Item, Integer> spare = new HashMap<>();
	private final Map<Item, Integer> fromChests = new LinkedHashMap<>();
	private final Map<RecipeIndex.Entry, Step> byRecipe = new LinkedHashMap<>();
	private final Map<SlotDisplay, List<Item>> options = new IdentityHashMap<>();
	private final @Nullable ContextMap context;

	private CraftPlan(Map<Item, Integer> onYou, Map<Item, List<ChestMemory.Location>> chests, @Nullable ContextMap context) {
		this.onYou = new HashMap<>(onYou);
		this.chests = chests;
		this.context = context;
		chests.forEach((item, places) -> this.inChests.put(item, places.stream().mapToInt(ChestMemory.Location::count).sum()));
	}

	/** Can this item be planned? Potions and things without a recipe can't. */
	public static boolean possible(ItemStack stack) {
		return !stack.has(DataComponents.POTION_CONTENTS) && !BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_map") && RecipeIndex.recipesFor(stack).stream().anyMatch(e -> e.brewing() == null);
	}

	public static CraftPlan make(Minecraft mc, Item target, int amount, boolean useChests) {
		Map<Item, Integer> onYou = new HashMap<>();
		if (mc.player != null) {
			var inventory = mc.player.getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				ItemStack stack = inventory.getItem(i);
				// worn, enchanted or named things are not for using up
				if (!stack.isEmpty() && !stack.isDamaged() && !stack.isEnchanted() && !stack.has(DataComponents.CUSTOM_NAME)) {
					onYou.merge(stack.getItem(), stack.getCount(), Integer::sum);
				}
			}
		}
		return make(onYou, useChests ? ChestMemory.byItem() : Map.of(), RecipeIndex.context(mc), target, amount);
	}

	public static CraftPlan make(Map<Item, Integer> onYou, Map<Item, List<ChestMemory.Location>> chests, @Nullable ContextMap context, Item target, int amount) {
		CraftPlan plan = new CraftPlan(onYou, chests, context);
		// it's about making it, so the ones you already have don't count
		plan.onYou.remove(target);
		plan.inChests.remove(target);
		plan.make(target, amount, new LinkedHashSet<>());
		plan.sort();
		plan.fromChests.forEach(plan::pickUp);
		return plan;
	}

	private int stock(Item item) {
		return spare.getOrDefault(item, 0) + onYou.getOrDefault(item, 0) + inChests.getOrDefault(item, 0);
	}

	/** Uses up to this many from what there is; returns how many are still needed. */
	private int take(Item item, int count) {
		count -= take(spare, item, count, null);
		count -= take(onYou, item, count, carried);
		count -= take(inChests, item, count, fromChests);
		return count;
	}

	private static int take(Map<Item, Integer> from, Item item, int count, @Nullable Map<Item, Integer> note) {
		int taken = Math.min(count, from.getOrDefault(item, 0));
		if (taken > 0) {
			from.merge(item, -taken, Integer::sum);
			if (note != null) {
				note.merge(item, taken, Integer::sum);
			}
		}
		return taken;
	}

	private void make(Item item, int count, Set<Item> path) {
		if (count <= 0) {
			return;
		}
		RecipeIndex.Entry recipe = path.size() < MAX_DEPTH ? choose(item, path) : null;
		if (recipe == null) {
			missing.merge(item, count, Integer::sum);
			return;
		}
		int each = makes(recipe, item);
		int times = Math.ceilDiv(count, each);
		Step step = byRecipe.computeIfAbsent(recipe, r -> new Step(r, item));
		step.times += times;
		step.made += times * each;
		path.add(item);
		for (Map.Entry<List<Item>, Integer> slot : slots(recipe).entrySet()) {
			ingredient(step, slot.getKey(), slot.getValue() * times, path);
		}
		path.remove(item);
		if (times * each > count) {
			spare.merge(item, times * each - count, Integer::sum);
		}
	}

	/** Fills one ingredient with whichever of its options there's most of, and makes the rest. */
	private void ingredient(Step step, List<Item> choices, int count, Set<Item> path) {
		List<Item> allowed = choices.stream().filter(i -> !path.contains(i)).toList();
		List<Item> owned = allowed.stream().filter(i -> stock(i) > 0).sorted(Comparator.comparingInt(this::stock).reversed()).toList();
		for (Item option : owned) {
			int left = take(option, count);
			if (left < count) {
				step.uses.merge(option, count - left, Integer::sum);
			}
			count = left;
			if (count == 0) {
				return;
			}
		}
		// recolouring starts from the plain or white one
		Item plain = plain(step.result);
		Item best = plain != null && allowed.contains(plain) ? plain : allowed.getFirst();
		for (Item option : allowed) {
			if (RecipeIndex.recipesFor(new ItemStack(option)).stream().anyMatch(r -> usable(r, option, path) && coverage(r, path) > 0)) {
				best = option;
				break;
			}
		}
		step.uses.merge(best, count, Integer::sum);
		make(best, count, path);
	}

	private static final List<String> COLOURS = java.util.Arrays.stream(net.minecraft.world.item.DyeColor.values()).map(c -> c.getName() + "_").toList();

	/** For "red_wool" it's "white_wool", for "red_candle" it's "candle"; null when the item has no colour. */
	private static @Nullable Item plain(Item item) {
		var id = BuiltInRegistries.ITEM.getKey(item);
		String colour = COLOURS.stream().filter(id.getPath()::startsWith).findFirst().orElse(null);
		if (colour == null) {
			return null;
		}
		String rest = id.getPath().substring(colour.length());
		return BuiltInRegistries.ITEM.getOptional(id.withPath(rest)).or(() -> BuiltInRegistries.ITEM.getOptional(id.withPath("white_" + rest))).orElse(null);
	}

	private static int makes(RecipeIndex.Entry recipe, Item item) {
		return Math.max(1, recipe.results().stream().filter(r -> r.is(item)).mapToInt(ItemStack::getCount).findFirst().orElse(1));
	}

	/** Ingredients by what each accepts, with how many of them one go needs. */
	private Map<List<Item>, Integer> slots(RecipeIndex.Entry recipe) {
		Map<List<Item>, Integer> slots = new LinkedHashMap<>();
		for (SlotDisplay slot : RecipeIndex.ingredients(recipe.display())) {
			List<Item> items = options.computeIfAbsent(slot, s -> s.resolveForStacks(context).stream().map(ItemStack::getItem).distinct().toList());
			if (!items.isEmpty()) {
				slots.merge(items, 1, Integer::sum);
			}
		}
		return slots;
	}

	private RecipeIndex.@Nullable Entry choose(Item item, Set<Item> path) {
		RecipeIndex.Entry best = null;
		double bestScore = -1;
		for (RecipeIndex.Entry recipe : RecipeIndex.recipesFor(new ItemStack(item))) {
			if (!usable(recipe, item, path)) {
				continue;
			}
			double covered = coverage(recipe, path);
			if (covered < 1 && roundabout(recipe, item)) {
				continue;
			}
			int inputs = slots(recipe).values().stream().mapToInt(Integer::intValue).sum();
			double score = covered * 100 + switch (recipe.type()) {
				case "Crafting Table" -> 20;
				case "Smithing Table" -> 15;
				case "Furnace" -> 10;
				case "Stonecutter" -> 5;
				default -> 0;
			} + Math.min(4, (double) makes(recipe, item) / inputs);
			if (score > bestScore) {
				bestScore = score;
				best = recipe;
			}
		}
		return best;
	}

	/** Not brewing, and every ingredient can be something other than what's already being made. */
	private boolean usable(RecipeIndex.Entry recipe, Item item, Set<Item> path) {
		if (recipe.brewing() != null) {
			return false;
		}
		Map<List<Item>, Integer> slots = slots(recipe);
		// copying a map you already have
		if (BuiltInRegistries.ITEM.getKey(item).getPath().endsWith("_map")) {
			return false;
		}
		return !slots.isEmpty() && slots.keySet().stream().allMatch(choices -> choices.stream().anyMatch(i -> i != item && !path.contains(i)));
	}

	/** How much of one go of a recipe is there already, from 0 to 1. */
	private double coverage(RecipeIndex.Entry recipe, Set<Item> path) {
		int needed = 0, there = 0;
		for (Map.Entry<List<Item>, Integer> slot : slots(recipe).entrySet()) {
			int stock = slot.getKey().stream().filter(i -> !path.contains(i)).mapToInt(this::stock).sum();
			needed += slot.getValue();
			there += Math.min(slot.getValue(), stock);
		}
		return (double) there / needed;
	}

	/**
	 * Recipes nobody would do on purpose, only when the ingredients happen to be there: smelting ore blocks or old gear,
	 * taking storage blocks apart, and putting nuggets together.
	 */
	private boolean roundabout(RecipeIndex.Entry recipe, Item item) {
		Map<List<Item>, Integer> slots = slots(recipe);
		// bleaching: nobody dyes black wool to get white
		if (item == plain(item) && slots.keySet().stream().anyMatch(in -> in.stream().anyMatch(i -> plain(i) == item))) {
			return true;
		}
		// taking a storage block apart
		if (slots.size() == 1 && makes(recipe, item) >= 9 && slots.keySet().iterator().next().getFirst() instanceof BlockItem) {
			return true;
		}
		for (List<Item> choices : slots.keySet()) {
			Item first = choices.getFirst();
			String id = BuiltInRegistries.ITEM.getKey(first).getPath();
			if (id.endsWith("_ore") || id.endsWith("_nugget") || id.equals("rabbit_hide")) {
				return true;
			}
			if (!recipe.type().equals("Crafting Table") && !recipe.type().equals("Smithing Table")
					&& (first.components().has(DataComponents.TOOL) || first.components().has(DataComponents.EQUIPPABLE) && !(first instanceof BlockItem))) {
				return true;
			}
			// storage blocks again, and cutting stone back into cobblestone
			if (first instanceof BlockItem && (!(item instanceof BlockItem) || recipe.type().equals("Stonecutter")) && RecipeIndex.recipesFor(new ItemStack(first)).stream()
					.anyMatch(back -> back.brewing() == null && slots(back).keySet().stream().allMatch(in -> in.contains(item)))) {
				return true;
			}
		}
		return false;
	}

	/** Each step after the ones that make its ingredients. */
	private void sort() {
		Set<Step> placed = new HashSet<>();
		for (Step step : byRecipe.values()) {
			place(step, placed);
		}
	}

	private void place(Step step, Set<Step> placed) {
		if (!placed.add(step)) {
			return;
		}
		for (Step other : byRecipe.values()) {
			if (step.uses.containsKey(other.result)) {
				place(other, placed);
			}
		}
		steps.add(step);
	}

	private void pickUp(Item item, int count) {
		for (ChestMemory.Location place : chests.getOrDefault(item, List.of())) {
			if (count <= 0) {
				return;
			}
			int here = Math.min(count, place.count());
			pickups.add(new Pickup(item, here, place));
			count -= here;
		}
	}
}
