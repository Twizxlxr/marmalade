package com.nevin.marmalade.config;

import com.nevin.marmalade.Marmalade;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Reading and saving the mod's files so that one bad read never costs you what's in them. Each time a file loads
 * well a copy is kept beside it (.bak), and that copy is used when the file turns out damaged; the damaged one is
 * kept as .broken. A file that's there but can't be read at all (held by another program) isn't written over.
 */
public final class SafeFile {
	private static final int TRIES = 4;
	private static final Set<Path> UNREADABLE = ConcurrentHashMap.newKeySet();

	private SafeFile() {
	}

	private static Path beside(Path file, String ending) {
		return file.resolveSibling(file.getFileName() + ending);
	}

	/** Everything in the file, or null if it can't be read just now. Another program may hold it for a moment, so this tries a few times. */
	public static byte @Nullable [] bytes(Path file) {
		for (int attempt = 1; ; attempt++) {
			try {
				return Files.readAllBytes(file);
			} catch (IOException e) {
				if (attempt == TRIES) {
					Marmalade.LOGGER.warn("Could not read {}: {}", file, e.toString());
					return null;
				}
				try {
					Thread.sleep(40);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					return null;
				}
			}
		}
	}

	/**
	 * What's saved in a text file, or null when there's nothing usable.
	 *
	 * @param parse turns the text into the data; throwing or returning null means the text is damaged
	 */
	public static <T> @Nullable T read(Path file, Function<String, @Nullable T> parse) {
		if (Files.notExists(file)) {
			return null;
		}
		byte[] bytes = bytes(file);
		if (bytes == null) {
			UNREADABLE.add(file);
		} else {
			T data = parse(file, bytes, parse);
			if (data != null) {
				try {
					put(beside(file, ".bak"), bytes);
				} catch (IOException e) {
					Marmalade.LOGGER.warn("Could not keep a copy of {}: {}", file, e.toString());
				}
				return data;
			}
			setAside(file);
		}
		Path backup = beside(file, ".bak");
		if (Files.notExists(backup)) {
			return null;
		}
		byte[] older = bytes(backup);
		T data = older == null ? null : parse(backup, older, parse);
		if (data != null) {
			Marmalade.LOGGER.warn("Using the copy kept beside {}", file);
		}
		return data;
	}

	private static <T> @Nullable T parse(Path file, byte[] bytes, Function<String, @Nullable T> parse) {
		try {
			T data = parse.apply(new String(bytes, StandardCharsets.UTF_8));
			if (data == null) {
				Marmalade.LOGGER.warn("{} is empty", file);
			}
			return data;
		} catch (RuntimeException e) {
			Marmalade.LOGGER.warn("{} is damaged: {}", file, e.toString());
			return null;
		}
	}

	/** Moves a damaged file out of the way, keeping it as .broken. */
	public static boolean setAside(Path file) {
		try {
			Files.move(file, beside(file, ".broken"), StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			Marmalade.LOGGER.warn("Could not set {} aside: {}", file, e.toString());
			return false;
		}
	}

	public static boolean write(Path file, String text) {
		return write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	/** Replaces the file in one step, so it's never left half written. */
	public static boolean write(Path file, byte[] bytes) {
		if (UNREADABLE.contains(file)) {
			// it couldn't be read earlier, so what's in it isn't in these bytes: keep it
			if (Files.exists(file) && !setAside(file)) {
				return false;
			}
			UNREADABLE.remove(file);
		}
		try {
			put(file, bytes);
			return true;
		} catch (IOException e) {
			Marmalade.LOGGER.warn("Could not save {}", file, e);
			return false;
		}
	}

	private static void put(Path file, byte[] bytes) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = beside(file, ".tmp");
		try (FileChannel out = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
			ByteBuffer buffer = ByteBuffer.wrap(bytes);
			while (buffer.hasRemaining()) {
				out.write(buffer);
			}
			out.force(true); // really on the disk before it takes the old file's place, in case the computer stops
		}
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
	}
}
