package com.nevin.marmalade.feature;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLVideo;

/**
 * While Minecraft isn't the focused window: flash the taskbar and show a Windows notification when you take
 * damage, get low on health, are mentioned in chat, or the server is about to restart.
 */
public final class AwayAlerts {
	private static final long COOLDOWN_MS = 15_000;
	/** PowerShell's own app id, so the notification shows without installing anything. */
	private static final String APP_ID = "{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\\WindowsPowerShell\\v1.0\\powershell.exe";

	private static final Map<String, Long> lastSent = new HashMap<>();
	private static float lastHealth = -1;
	/** Test runs: alerts are logged instead of shown. */
	public static int testCount;

	private AwayAlerts() {
	}

	private static boolean enabled() {
		return ConfigManager.get().helpers.awayAlerts;
	}

	private static boolean away(Minecraft mc) {
		return System.getProperty("marmalade.awayTest") != null || !mc.isWindowActive();
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			lastHealth = -1;
			return;
		}
		float health = mc.player.getHealth();
		if (lastHealth >= 0 && enabled() && away(mc) && health < lastHealth && health > 0) {
			float max = mc.player.getMaxHealth();
			if (health <= max * 0.3F && lastHealth > max * 0.3F) {
				alert("Low health!", "You're down to " + Math.round(health / 2) + " hearts.");
			} else {
				alert("You're taking damage", "Health: " + Math.round(health / 2) + " of " + Math.round(max / 2) + " hearts.");
			}
		}
		lastHealth = health;
	}

	/** Called for what players say in chat. */
	public static void onPlayerMessage(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || mc.player == null || !away(mc)) {
			return;
		}
		List<String> me = PlayerChat.myNames(mc);
		PlayerChat chat = PlayerChat.parse(text);
		// only mentions by others count, not your own messages
		if (chat == null ? PlayerChat.names(text, me) : PlayerChat.names(chat.message(), me) && !PlayerChat.names(chat.sender(), me)) {
			alert("You were mentioned", text.length() > 120 ? text.substring(0, 120) + "..." : text);
		}
	}

	/** Flash the taskbar and show a notification, at most once every 15 seconds per kind of alert. */
	public static void alert(String title, String body) {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || !away(mc)) {
			return;
		}
		long now = System.currentTimeMillis();
		Long last = lastSent.get(title);
		if (last != null && now - last < COOLDOWN_MS) {
			return;
		}
		lastSent.put(title, now);
		if (System.getProperty("marmalade.awayTest") != null) {
			testCount++;
			Marmalade.LOGGER.info("Away alert (test, not shown): {} - {}", title, body);
			return;
		}
		mc.execute(() -> {
			try {
				SDLVideo.SDL_FlashWindow(mc.getWindow().handle(), SDLVideo.SDL_FLASH_UNTIL_FOCUSED);
			} catch (Throwable e) {
				Marmalade.LOGGER.warn("Could not flash the window", e);
			}
		});
		notifyWindows(title, body);
	}

	/** Test runs: forget what was sent lately. */
	public static void testReset() {
		lastSent.clear();
		testCount = 0;
	}

	private static String quote(String text) {
		return "'" + text.replace("'", "''") + "'";
	}

	private static void notifyWindows(String title, String body) {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows")) {
			return;
		}
		String script = String.join("\n",
				"[Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null",
				"$x = [Windows.UI.Notifications.ToastNotificationManager]::GetTemplateContent([Windows.UI.Notifications.ToastTemplateType]::ToastText02)",
				"$t = $x.GetElementsByTagName('text')",
				"$t.Item(0).AppendChild($x.CreateTextNode(" + quote("Minecraft: " + title) + ")) | Out-Null",
				"$t.Item(1).AppendChild($x.CreateTextNode(" + quote(body) + ")) | Out-Null",
				"[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier(" + quote(APP_ID) + ").Show([Windows.UI.Notifications.ToastNotification]::new($x))");
		String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
		Thread thread = new Thread(() -> {
			try {
				new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
						.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
			} catch (Exception e) {
				Marmalade.LOGGER.warn("Could not show a Windows notification", e);
			}
		}, "Marmalade notification");
		thread.setDaemon(true);
		thread.start();
	}
}
