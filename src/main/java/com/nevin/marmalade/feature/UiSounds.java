package com.nevin.marmalade.feature;

import com.nevin.marmalade.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Small sounds for menus. An item sounds like what it is: a block like its own block, armour like putting it on.
 * Everything here is one of Minecraft's own sounds, played quieter and higher.
 */
public final class UiSounds {
	private static long lastItem;
	private static long lastWindow;
	private static long lastKey;
	/** For the test run: the last sound played and how many there were. */
	public static int played;
	public static String last = "";

	private UiSounds() {
	}

	/** A sound with its volume and pitch. */
	private record Voice(Holder<SoundEvent> sound, float volume, float pitch) {
	}

	/** For the test run: the next sound needn't wait for the one before. */
	public static void testQuiet() {
		lastItem = lastKey = lastWindow = 0;
	}

	/** With the Sounds mod installed, every sound would play twice. */
	private static final boolean OTHER = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sounds");

	private static boolean on() {
		return !OTHER && ConfigManager.get().menus.sounds && ConfigManager.get().menus.soundVolume > 0;
	}

	private static Holder<SoundEvent> holder(SoundEvent sound) {
		return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
	}

	private static void play(Holder<SoundEvent> sound, float volume, float pitch) {
		played++;
		last = sound.getRegisteredName();
		float level = volume * ConfigManager.get().menus.soundVolume / 50F;
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, level));
	}

	public static void hotbar() {
		if (on()) {
			play(SoundEvents.NOTE_BLOCK_HAT, 0.14F, 1.7F);
		}
	}

	/** An inventory or container screen opened or closed. */
	public static void window(boolean open) {
		long now = System.currentTimeMillis();
		// one screen replacing another is one sound
		if (on() && now - lastWindow > 60) {
			lastWindow = now;
			play(open ? SoundEvents.UI_TOAST_IN : SoundEvents.UI_TOAST_OUT, 0.4F, open ? 1.9F : 1.7F);
		}
	}

	public static void typed() {
		long now = System.currentTimeMillis();
		if (on() && now - lastKey > 25) {
			lastKey = now;
			play(SoundEvents.NOTE_BLOCK_HAT, 0.07F, 1.45F + (float) Math.random() * 0.15F);
		}
	}

	/** Any click, shift-click, swap or drag in an inventory. */
	public static void slot(@Nullable Slot slot, int button, ContainerInput input, ItemStack carried) {
		if (!on()) {
			return;
		}
		boolean down = !carried.isEmpty();
		ItemStack stack = down ? carried : slot == null ? ItemStack.EMPTY : slot.getItem();
		if (stack.isEmpty() && input == ContainerInput.SWAP && Minecraft.getInstance().player != null) {
			stack = Minecraft.getInstance().player.getInventory().getItem(button);
			down = true;
		}
		long now = System.currentTimeMillis();
		// a drag or a held shift runs over many slots in no time
		if (stack.isEmpty() || now - lastItem < 45) {
			return;
		}
		lastItem = now;
		Voice voice = voice(stack);
		play(voice.sound(), voice.volume(), voice.pitch() * (down ? 0.88F : 1) * (0.97F + (float) Math.random() * 0.06F));
	}

	private static Voice voice(ItemStack stack) {
		var equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable != null && equippable.equipSound().isPresent()) {
			return new Voice(equippable.equipSound().get(), 0.35F, 1.3F);
		}
		var level = Minecraft.getInstance().level;
		if (stack.getItem() instanceof BlockItem item && level != null) {
			var sounds = item.getBlock().defaultBlockState().getSounds(level);
			var hit = sounds.hitSound().or(sounds::placeSound);
			if (hit.isPresent()) {
				return new Voice(hit.get(), 0.3F * sounds.volume(), 1.6F * sounds.pitch());
			}
		}
		if (stack.has(DataComponents.STORED_ENCHANTMENTS) || stack.has(DataComponents.WRITABLE_BOOK_CONTENT) || stack.has(DataComponents.WRITTEN_BOOK_CONTENT)
				|| stack.has(DataComponents.MAP_ID) || stack.has(DataComponents.PROVIDES_BANNER_PATTERNS)) {
			return new Voice(SoundEvents.BOOK_PAGE_TURN, 0.45F, 1.3F);
		}
		if (stack.has(DataComponents.POTION_CONTENTS)) {
			return new Voice(holder(SoundEvents.BOTTLE_FILL), 0.3F, 1.5F);
		}
		if (stack.has(DataComponents.BUNDLE_CONTENTS)) {
			return new Voice(holder(SoundEvents.BUNDLE_INSERT), 0.5F, 1.2F);
		}
		if (stack.has(DataComponents.TOOL) || stack.has(DataComponents.WEAPON)) {
			return new Voice(SoundEvents.ARMOR_EQUIP_IRON, 0.25F, 1.6F);
		}
		// ingots, gems and the like
		if (stack.has(DataComponents.PROVIDES_TRIM_MATERIAL)) {
			return new Voice(SoundEvents.ARMOR_EQUIP_CHAIN, 0.3F, 1.7F);
		}
		return new Voice(SoundEvents.ARMOR_EQUIP_LEATHER, 0.35F, 1.7F);
	}
}
