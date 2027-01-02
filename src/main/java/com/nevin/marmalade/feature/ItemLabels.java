package com.nevin.marmalade.feature;

import com.nevin.marmalade.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** A few letters on items that all look the same: which enchantment a book has, which effect a potion gives. */
public final class ItemLabels {
	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	/** Names that are known by something better than their first letters. */
	private static final Map<String, String> KNOWN = Map.of("Silk Touch", "Silk", "Efficiency", "Eff", "Unbreaking", "Unb", "Sharpness", "Shrp",
			"Knockback", "Knbk", "Luck of the Sea", "Luck", "Curse of Vanishing", "Vani", "Curse of Binding", "Bind", "Instant Health", "Heal", "Instant Damage", "Harm");
	private static final Map<Object, Label> MADE = new HashMap<>();
	private static @Nullable Object language;

	private ItemLabels() {
	}

	/** Top left: what it is. Bottom right, where a count would be: its level, or how many more there are. */
	public record Label(String name, String level) {
	}

	public static @Nullable Label of(ItemStack stack) {
		ItemEnchantments book = stack.get(DataComponents.STORED_ENCHANTMENTS);
		if (book != null) {
			return book.isEmpty() ? null : made(book);
		}
		if (stack.is(Items.TIPPED_ARROW) || stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
			return potion == null || !potion.getAllEffects().iterator().hasNext() ? null : made(potion);
		}
		return null;
	}

	private static Label made(Object contents) {
		Object now = Minecraft.getInstance().options.languageCode;
		if (!now.equals(language) || MADE.size() > 500) {
			language = now;
			MADE.clear();
		}
		return MADE.computeIfAbsent(contents, c -> c instanceof ItemEnchantments book ? book(book) : potion((PotionContents) c));
	}

	private static Label book(ItemEnchantments book) {
		// the same one first every time
		var first = book.entrySet().stream().min(Comparator.comparing(e -> e.getKey().value().description().getString())).orElseThrow();
		String name = shorten(first.getKey().value().description().getString());
		if (book.size() > 1) {
			return new Label(name, "+" + (book.size() - 1));
		}
		return new Label(name, first.getKey().value().getMaxLevel() > 1 ? roman(first.getIntValue()) : "");
	}

	private static Label potion(PotionContents potion) {
		MobEffectInstance effect = potion.getAllEffects().iterator().next();
		return new Label(shorten(effect.getEffect().value().getDisplayName().getString()), effect.getAmplifier() > 0 ? roman(effect.getAmplifier() + 1) : "");
	}

	private static String roman(int level) {
		return level >= 0 && level < ROMAN.length ? ROMAN[level] : String.valueOf(level);
	}

	/** "Mending" is Mend, "Fire Aspect" is FAsp, "Bane of Arthropods" is BoA. */
	public static String shorten(String name) {
		// resource packs put colours and symbols in front of names
		String plain = net.minecraft.util.StringUtil.stripColor(name);
		String[] words = java.util.Arrays.stream(plain.trim().split("\\s+")).filter(word -> word.codePoints().anyMatch(Character::isLetterOrDigit)).toArray(String[]::new);
		if (words.length == 0) {
			return cut(plain.trim(), 4);
		}
		String known = KNOWN.get(String.join(" ", words));
		if (known != null) {
			return known;
		}
		if (words.length == 1) {
			return cut(words[0], 4);
		}
		if (words.length == 2) {
			return cut(words[0], 1) + cut(words[1], 3);
		}
		StringBuilder letters = new StringBuilder();
		for (String word : words) {
			letters.append(cut(word, 1));
		}
		return cut(letters.toString(), 4);
	}

	private static String cut(String text, int letters) {
		return text.codePointCount(0, text.length()) <= letters ? text : text.substring(0, text.offsetByCodePoints(0, letters));
	}

	public static void draw(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
		if (stack.isEmpty() || !ConfigManager.get().helpers.itemLabels) {
			return;
		}
		Label label = of(stack);
		if (label == null) {
			return;
		}
		// about half size, but always whole screen pixels so the letters stay even
		int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		float scale = (float) Math.ceilDiv(gui, 2) / gui;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.text(font, label.name(), 0, 0, 0xFFFFFFFF, true);
		if (!label.level().isEmpty() && stack.getCount() == 1) {
			int right = (int) (16 / scale);
			g.text(font, label.level(), right - font.width(label.level()) + 1, right - 8, 0xFFFFE070, true);
		}
		g.pose().popMatrix();
	}
}
