package dev.colorviewer;

import com.google.gson.reflect.TypeToken;
import dev.colorviewer.core.Piece;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Every piece scans have recorded on the chosen SkyBlock profile, one per item uuid: the pool the set builder searches.
 * One file per profile (config/colorviewer/collections/Apple.json); before profiles, config/colorviewer/collection.json.
 */
final class Collection {
	private static final Path DIR = Config.DIR.resolve("collections"), LEGACY = Config.DIR.resolve("collection.json");
	private static final Map<String, Piece> PIECES = new LinkedHashMap<>();

	private Collection() {}

	/** The chosen profile's file; the one from before profiles while none is chosen. */
	private static Path file() {
		String p = ColorViewer.config.profile;
		return valid(p) ? DIR.resolve(p + ".json") : LEGACY;
	}

	/** A profile name is also a file name: letters, digits, spaces, - and _. */
	static boolean valid(String profile) {
		return profile != null && profile.matches("[A-Za-z0-9][A-Za-z0-9 _-]{0,23}");
	}

	/** The profiles with a collection, and the chosen one, by name. */
	static List<String> profiles() {
		TreeSet<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (valid(ColorViewer.config.profile)) out.add(ColorViewer.config.profile);
		try (Stream<Path> files = Files.list(DIR)) {
			files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5))
				.filter(Collection::valid).forEach(out::add);
		} catch (Exception e) {
			// no profile yet
		}
		return List.copyOf(out);
	}

	/** Shows and scans into this profile from now on. The first one chosen takes the pieces scanned before profiles. */
	static void use(String profile) {
		if (!valid(profile) || profile.equals(ColorViewer.config.profile)) return;
		Path target = DIR.resolve(profile + ".json");
		try {
			Files.createDirectories(DIR);
			if (ColorViewer.config.profile == null && Files.exists(LEGACY) && !Files.exists(target)) {
				Files.move(LEGACY, target);
				ColorViewer.chat(Lines.text("Your earlier scans (" + PIECES.size() + " pieces) are now on profile " + profile + ".", Lines.GRAY));
			}
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: earlier collection not moved to " + profile, e);
		}
		ColorViewer.config.profile = profile;
		ColorViewer.config.save();
		load();
	}

	static void load() {
		PIECES.clear();
		Path file = file();
		try {
			if (!Files.exists(file)) return;
			List<Piece> list = Config.GSON.fromJson(Files.readString(file), new TypeToken<List<Piece>>() {}.getType());
			if (list != null) list.stream().filter(p -> p != null && p.uuid() != null && p.hex() != null && p.slot() != null).forEach(p -> PIECES.put(p.uuid(), p));
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: collection unreadable, starting empty", e);
		}
	}

	/** Forgets every piece (settings, after a confirmation). */
	static void clear() {
		PIECES.clear();
		SavedSets.forget(u -> true);
		merge(List.of());
	}

	/** Forgets one piece (the collection list's "×"). */
	static void remove(String uuid) {
		PIECES.remove(uuid);
		SavedSets.forget(uuid::equals);
		merge(List.of());
	}

	/** A scan has recorded this piece. */
	static boolean has(String uuid) {
		return !uuid.isEmpty() && PIECES.containsKey(uuid);
	}

	/** The piece with this uuid, or null. */
	static Piece get(String uuid) {
		return PIECES.get(uuid);
	}

	static List<Piece> all() {
		return new ArrayList<>(PIECES.values());
	}

	/** The kinds of the pieces recorded: the screens offer only those. */
	static java.util.Set<dev.colorviewer.core.Kind> kinds() {
		java.util.Set<dev.colorviewer.core.Kind> out = java.util.EnumSet.noneOf(dev.colorviewer.core.Kind.class);
		PIECES.values().forEach(p -> out.add(p.kind()));
		return out;
	}

	/** A piece seen again keeps one entry, with its newest place. */
	static void merge(java.util.Collection<Piece> seen) {
		for (Piece p : seen) PIECES.put(p.uuid(), p);
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, Config.GSON.toJson(new ArrayList<>(PIECES.values())), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: collection not saved", e);
		}
	}
}
