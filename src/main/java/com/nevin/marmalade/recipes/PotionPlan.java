package com.nevin.marmalade.recipes;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The shortest way to brew a potion, starting from a water bottle. Read from the game's own brewing recipes. */
public final class PotionPlan {
	/** Put this on top, get that. */
	public record Brew(ItemStack reagent, ItemStack result) {
	}

	/** More steps than any vanilla potion takes. */
	private static final int MAX_STEPS = 8;

	private PotionPlan() {
	}

	public static ItemStack water() {
		return PotionContents.createItemStack(Items.POTION, Potions.WATER);
	}

	public static boolean same(ItemStack a, ItemStack b) {
		if (!a.is(b.getItem())) {
			return false;
		}
		PotionContents one = a.get(DataComponents.POTION_CONTENTS), two = b.get(DataComponents.POTION_CONTENTS);
		return one != null && two != null && one.potion().equals(two.potion());
	}

	/** The brews in order, or none when it can't be brewed. Of equally short ways, the one with the most ingredients at hand. */
	public static List<Brew> brews(Item bottle, Holder<Potion> potion, Predicate<Item> have) {
		ItemStack target = PotionContents.createItemStack(bottle, potion);
		for (int length = 1; length <= MAX_STEPS; length++) {
			List<List<Brew>> ways = new ArrayList<>();
			back(target, length, new ArrayList<>(), ways);
			List<Brew> best = List.of();
			int least = Integer.MAX_VALUE;
			for (List<Brew> way : ways) {
				int cost = 0;
				for (int i = 0; i < way.size(); i++) {
					ItemStack reagent = way.get(i).reagent();
					cost += (have.test(reagent.getItem()) ? 0 : 100) + trouble(reagent);
					// turning it into a splash or lingering potion comes last, as most people do it
					if (reagent.is(Items.GUNPOWDER) || reagent.is(Items.DRAGON_BREATH)) {
						cost += (way.size() - i) * 1000;
					}
				}
				if (cost < least) {
					least = cost;
					best = way;
				}
			}
			if (!best.isEmpty()) {
				return best;
			}
		}
		return List.of();
	}

	/** Every way of exactly this many steps, worked out from the end. */
	private static void back(ItemStack target, int steps, List<Brew> after, List<List<Brew>> ways) {
		if (steps == 0) {
			if (same(target, water())) {
				ways.add(new ArrayList<>(after));
			}
			return;
		}
		for (RecipeIndex.Entry entry : RecipeIndex.recipesFor(target)) {
			RecipeIndex.Brewing brewing = entry.brewing();
			if (brewing == null || brewing.reagent().isEmpty() || !same(brewing.output(), target)) {
				continue;
			}
			after.addFirst(new Brew(brewing.reagent().getFirst(), target));
			for (ItemStack input : brewing.input()) {
				back(input, steps - 1, after, ways);
			}
			after.removeFirst();
		}
	}

	/** Between equals, the ingredient that's easier to get. */
	private static int trouble(ItemStack reagent) {
		if (reagent.is(Items.GLISTERING_MELON_SLICE) || reagent.is(Items.GOLDEN_CARROT) || reagent.is(Items.RABBIT_FOOT)) {
			return 2;
		}
		return reagent.is(Items.SUGAR) ? 0 : 1;
	}

	/** One of each effect that can be brewed, without the longer and stronger kinds. */
	public static List<Holder<Potion>> all() {
		List<Holder<Potion>> potions = new ArrayList<>();
		BuiltInRegistries.POTION.listElements().forEach(potion -> {
			String id = potion.key().identifier().getPath();
			if (!potion.value().getEffects().isEmpty() && !id.startsWith("long_") && !id.startsWith("strong_") && !brews(Items.POTION, potion, i -> false).isEmpty()) {
				potions.add(potion);
			}
		});
		potions.sort(java.util.Comparator.comparing(PotionPlan::name, String.CASE_INSENSITIVE_ORDER));
		return potions;
	}

	/** The "long_" or "strong_" kind of a potion, or null when there isn't one. */
	public static @org.jspecify.annotations.Nullable Holder<Potion> kind(Holder<Potion> potion, String prefix) {
		return potion.unwrapKey().flatMap(key -> BuiltInRegistries.POTION.get(key.identifier().withPrefix(prefix))).orElse(null);
	}

	/** "Swiftness" rather than "Potion of Swiftness". */
	public static String name(Holder<Potion> potion) {
		String name = net.minecraft.util.StringUtil.stripColor(PotionContents.createItemStack(Items.POTION, potion).getHoverName().getString()).trim();
		for (String start : List.of("Potion of the ", "Potion of ")) {
			int at = name.indexOf(start);
			if (at >= 0) {
				return name.substring(at + start.length());
			}
		}
		return name;
	}
}
