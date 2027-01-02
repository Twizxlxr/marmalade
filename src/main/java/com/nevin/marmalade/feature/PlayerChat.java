package com.nevin.marmalade.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Who said what in a chat line. Servers with ranks and nicknames usually send what players say as a message of
 * their own, so whether a line is a player talking has to be read from the line itself.
 */
public record PlayerChat(String sender, String message) {
	/** "<Steve> hi" and "[World] <[Rank] Steve> hi". */
	private static final Pattern BRACKETS = Pattern.compile("^\\s*(?:\\[[^\\]]{1,24}\\]\\s*)*<([^<>]{1,64})>\\s*(.+)$", Pattern.DOTALL);
	/** "[Rank] Steve: hi" and "Steve » hi". Only counts when that name is really online. */
	private static final Pattern NAME_FIRST = Pattern.compile("^([^:»›>➤]{1,64}?)\\s*[:»›>➤]\\s*(.+)$", Pattern.DOTALL);
	private static final Pattern SERVER_NAME = Pattern.compile("(?i)\\b(server|console|broadcast|announcements?|system|alert)\\b");
	private static final Pattern RANKS = Pattern.compile("\\[[^\\]]*\\]|\\([^)]*\\)");

	/** The player's line this is, or null if it's from the server itself. */
	public static @Nullable PlayerChat parse(String text, Predicate<String> online) {
		Matcher brackets = BRACKETS.matcher(text);
		if (brackets.matches()) {
			String sender = brackets.group(1).trim();
			return SERVER_NAME.matcher(sender).find() && !online.test(lastWord(sender)) ? null : new PlayerChat(sender, brackets.group(2));
		}
		Matcher first = NAME_FIRST.matcher(text);
		if (first.matches() && online.test(lastWord(first.group(1)))) {
			return new PlayerChat(first.group(1).trim(), first.group(2));
		}
		return null;
	}

	public static @Nullable PlayerChat parse(String text) {
		return parse(text, PlayerChat::online);
	}

	private static String lastWord(String text) {
		String[] words = RANKS.matcher(text).replaceAll(" ").trim().split("\\s+");
		return words[words.length - 1].replaceAll("^\\W+|\\W+$", "");
	}

	private static boolean online(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (name.isEmpty() || mc.getConnection() == null) {
			return false;
		}
		for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
			if (info.getProfile().name().equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	/** Your username, and your nickname from the player list if you have one. */
	public static List<String> myNames(Minecraft mc) {
		List<String> names = new ArrayList<>();
		names.add(mc.getUser().getName());
		PlayerInfo me = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		Component shown = me == null ? null : me.getTabListDisplayName();
		if (shown != null) {
			String nickname = RANKS.matcher(shown.getString()).replaceAll(" ").trim();
			if (nickname.length() >= 3 && nickname.length() <= 32 && !nickname.equalsIgnoreCase(names.getFirst())) {
				names.add(nickname);
			}
		}
		return names;
	}

	/** Is one of these names in the text as a word of its own? */
	public static boolean names(String text, List<String> names) {
		String lower = text.toLowerCase(Locale.ROOT);
		for (String name : names) {
			if (Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(name.toLowerCase(Locale.ROOT)) + "(?![\\p{L}\\p{N}_])").matcher(lower).find()) {
				return true;
			}
		}
		return false;
	}
}
