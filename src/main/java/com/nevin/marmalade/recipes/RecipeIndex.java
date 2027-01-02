package com.nevin.marmalade.recipes;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.nevin.marmalade.Marmalade;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.util.Util;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Vanilla recipes only, read from the recipe files bundled inside the game itself (servers no
 * longer send players the full recipe list). Read in the background as you join, so opening the
 * first recipe doesn't freeze the game; indexed by what they make and by what they need.
 */
public final class RecipeIndex {
	/** One way to make something. Either a recipe-book display, or a brewing recipe. */
	public record Entry(String type, RecipeDisplay display, Brewing brewing, List<ItemStack> results) {
	}

	/** A brewing stand recipe: base potion(s) + reagent -> result. */
	public record Brewing(List<ItemStack> input, List<ItemStack> reagent, ItemStack output) {
	}

	/** Everything read for one connection; never changed once it's finished. */
	private static final class Index {
		final Map<Item, List<Entry>> makes = new HashMap<>();
		final Map<Item, List<Entry>> needs = new HashMap<>();
		int count;
	}

	/** The connection the recipes are read for. */
	private static volatile @Nullable Object wanted;
	/** The finished index, or null while it's being read. */
	private static volatile @Nullable Index index;
	private static CompletableFuture<Void> reading = CompletableFuture.completedFuture(null);

	private RecipeIndex() {
	}

	public static ContextMap context(Minecraft mc) {
		return SlotDisplayContext.fromLevel(mc.level);
	}

	/** Starts reading the recipes for this world or server, if that hasn't been done yet. */
	public static void prepare(Minecraft mc) {
		Object connection = mc.level == null ? null : mc.getConnection();
		if (connection == wanted) {
			return;
		}
		wanted = connection;
		index = null;
		if (connection == null) {
			return;
		}
		RegistryAccess registries = mc.level.registryAccess();
		ContextMap context = context(mc);
		reading = CompletableFuture.runAsync(() -> {
			Index built = new Index();
			try {
				read(built, registries, context);
			} catch (RuntimeException e) {
				Marmalade.LOGGER.error("Could not read the built-in recipes", e);
			}
			if (wanted == connection) {
				index = built;
			}
		}, Util.nonCriticalIoPool());
	}

	/** Have the recipes been read? */
	public static boolean ready() {
		return index != null;
	}

	/** Test runs: waits until the recipes are there. */
	public static void await(Minecraft mc) {
		prepare(mc);
		reading.join();
	}

	private static void read(Index index, RegistryAccess registries, ContextMap context) {
		long start = System.nanoTime();
		int failed = 0;
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
		List<Recipe<?>> recipes = new ArrayList<>();
		try {
			VanillaPackResources pack = ServerPacksSource.createVanillaPackSource();
			List<String> problems = new ArrayList<>();
			// The recipe files are data-pack files (not resource-pack files), so list that side of the pack.
			pack.fullResources().listResources(net.minecraft.server.packs.PackType.SERVER_DATA, "minecraft", "recipe", (id, resource) -> {
				if (!id.getPath().endsWith(".json")) {
					return;
				}
				try (InputStream in = resource.get()) {
					JsonElement json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
					Recipe.DIRECT_CODEC.parse(ops, json).result().ifPresentOrElse(recipes::add, () -> problems.add(id.toString()));
				} catch (Exception e) {
					problems.add(id.toString());
				}
			});
			failed = problems.size();
		} catch (Exception e) {
			Marmalade.LOGGER.error("Could not read the built-in recipes", e);
		}
		for (Recipe<?> recipe : recipes) {
			try {
				add(index, recipe, context);
			} catch (RuntimeException e) {
				failed++;
			}
		}
		Marmalade.LOGGER.info("Recipe viewer: {} vanilla recipes for {} items ({} skipped), read in the background in {} ms",
				index.count, index.makes.size(), failed, (System.nanoTime() - start) / 1_000_000);
	}

	private static void add(Index index, Recipe<?> recipe, ContextMap context) {
		if (recipe instanceof BrewingRecipe brewing) {
			ItemStack output = brewing.getOutput().create();
			Brewing b = new Brewing(stacks(brewing.getInput()), stacks(brewing.getReagent()), output);
			put(index, new Entry("Brewing Stand", null, b, List.of(output)), context);
			return;
		}
		String type = typeName(recipe.getType());
		for (RecipeDisplay display : recipe.display()) {
			List<ItemStack> results = display.result().resolveForStacks(context);
			if (!results.isEmpty()) {
				put(index, new Entry(type, display, null, results), context);
			}
		}
	}

	private static void put(Index index, Entry entry, ContextMap context) {
		index.count++;
		Set<Item> made = new LinkedHashSet<>();
		entry.results().forEach(stack -> made.add(stack.getItem()));
		made.forEach(item -> index.makes.computeIfAbsent(item, k -> new ArrayList<>()).add(entry));
		Set<Item> used = new LinkedHashSet<>();
		if (entry.brewing() != null) {
			entry.brewing().input().forEach(stack -> used.add(stack.getItem()));
			entry.brewing().reagent().forEach(stack -> used.add(stack.getItem()));
		} else {
			for (SlotDisplay ingredient : ingredients(entry.display())) {
				ingredient.resolveForStacks(context).forEach(stack -> used.add(stack.getItem()));
			}
		}
		used.forEach(item -> index.needs.computeIfAbsent(item, k -> new ArrayList<>()).add(entry));
	}

	/** What goes into a recipe, leaving out furnace fuel (or everything that burns would be "used in" all of them). */
	static List<SlotDisplay> ingredients(RecipeDisplay display) {
		return switch (display) {
			case ShapedCraftingRecipeDisplay shaped -> shaped.ingredients();
			case ShapelessCraftingRecipeDisplay shapeless -> shapeless.ingredients();
			case FurnaceRecipeDisplay furnace -> List.of(furnace.ingredient());
			case StonecutterRecipeDisplay cutter -> List.of(cutter.input());
			case SmithingRecipeDisplay smithing -> List.of(smithing.template(), smithing.base(), smithing.addition());
			default -> List.of();
		};
	}

	/** Every stack a brewing input or reagent accepts (each potion as its own stack). */
	@SuppressWarnings("deprecation") // items() is the only way to list every item an ingredient accepts
	private static List<ItemStack> stacks(PotionIngredient ingredient) {
		List<ItemStack> out = new ArrayList<>();
		ingredient.ingredient().items().forEach(item -> {
			if (ingredient.potions().isPresent() && ingredient.potions().get().potions().isPresent()) {
				for (Holder<Potion> potion : ingredient.potions().get().potions().get()) {
					out.add(PotionContents.createItemStack(item.value(), potion));
				}
			} else {
				out.add(new ItemStack(item));
			}
		});
		return out;
	}

	private static String typeName(RecipeType<?> type) {
		if (type == RecipeType.CRAFTING) {
			return "Crafting Table";
		} else if (type == RecipeType.SMELTING) {
			return "Furnace";
		} else if (type == RecipeType.BLASTING) {
			return "Blast Furnace";
		} else if (type == RecipeType.SMOKING) {
			return "Smoker";
		} else if (type == RecipeType.CAMPFIRE_COOKING) {
			return "Campfire";
		} else if (type == RecipeType.STONECUTTING) {
			return "Stonecutter";
		} else if (type == RecipeType.SMITHING) {
			return "Smithing Table";
		}
		return "Recipe";
	}

	/**
	 * Ways to make this stack. Potions, tipped arrows and the like are matched exactly
	 * (Swiftness shows Swiftness recipes, not every potion).
	 */
	public static List<Entry> recipesFor(ItemStack stack) {
		Index index = RecipeIndex.index;
		List<Entry> all = index == null ? List.of() : index.makes.getOrDefault(stack.getItem(), List.of());
		if (!stack.has(DataComponents.POTION_CONTENTS)) {
			return all;
		}
		List<Entry> exact = all.stream()
				.filter(e -> e.results().stream().anyMatch(r -> ItemStack.isSameItemSameComponents(r, stack)))
				.toList();
		return exact.isEmpty() ? all : exact;
	}

	/** Everything this stack is an ingredient of. A potion only counts for the brewing recipes that take that potion. */
	public static List<Entry> usesOf(ItemStack stack) {
		Index index = RecipeIndex.index;
		List<Entry> all = index == null ? List.of() : index.needs.getOrDefault(stack.getItem(), List.of());
		if (!stack.has(DataComponents.POTION_CONTENTS)) {
			return all;
		}
		return all.stream().filter(e -> e.brewing() == null
				|| e.brewing().input().stream().anyMatch(in -> ItemStack.isSameItemSameComponents(in, stack))).toList();
	}
}
