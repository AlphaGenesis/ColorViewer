package dev.colorviewer;

import com.google.gson.reflect.TypeToken;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Bounty list: pieces you hunt, added by hand (T0 / T1 / T2 in the set builder, "+" in the fade builder), each in its
 * database (config/colorviewer/missing.json, its name from before).
 */
final class Bounty {
	/**
	 * @param piece the piece for that slot (Cashmere Jacket, Strong Dragon Chestplate…), hex the colour wanted, tiers the
	 *              tiers wanted (null in older lists), db its database (Seymour in older lists)
	 */
	record Entry(String set, String slot, String piece, String hex, Set<Tier> tiers, long at, Db db) {
		boolean same(Db db, String set, String slot, String hex) {
			return this.db == db && this.set.equals(set) && this.slot.equals(slot) && this.hex.equals(hex);
		}

		boolean wants(Tier t) {
			return tiers != null && tiers.contains(t);
		}
	}

	static final Map<String, String> SEYMOUR_BY_SLOT = Map.of("HELMET", "Velvet Top Hat", "CHESTPLATE", "Cashmere Jacket",
		"LEGGINGS", "Satin Trousers", "BOOTS", "Oxford Shoes");
	private static final Path FILE = Config.DIR.resolve("missing.json");
	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static boolean loaded;

	private Bounty() {}

	static List<Entry> all() {
		load();
		return List.copyOf(ENTRIES);
	}

	static boolean has(Db db, String set, String slot, String hex) {
		return get(db, set, slot, hex) != null;
	}

	/** The entry of this slot, or null when it is not listed. */
	static Entry get(Db db, String set, String slot, String hex) {
		load();
		return ENTRIES.stream().filter(e -> e.same(db, set, slot, hex)).findFirst().orElse(null);
	}

	/** Adds or removes one wanted tier of the slot (several can be wanted); the entry goes when no tier is left. */
	static void toggle(Db db, String set, String slot, String piece, String hex, Tier tier) {
		load();
		for (int i = 0; i < ENTRIES.size(); i++) {
			Entry e = ENTRIES.get(i);
			if (!e.same(db, set, slot, hex)) continue;
			Set<Tier> tiers = EnumSet.noneOf(Tier.class);
			if (e.tiers() != null) tiers.addAll(e.tiers());
			if (!tiers.remove(tier)) tiers.add(tier);
			if (tiers.isEmpty()) ENTRIES.remove(i);
			else ENTRIES.set(i, new Entry(set, slot, e.piece(), hex, tiers, e.at(), db));
			save();
			return;
		}
		ENTRIES.add(new Entry(set, slot, piece, hex, EnumSet.of(tier), System.currentTimeMillis(), db));
		save();
	}

	/** Adds or removes the slot with no tier wanted (the pieces other than Seymour's have none): any piece within the max ΔE. */
	static void toggleAny(Db db, String set, String slot, String piece, String hex) {
		Entry e = get(db, set, slot, hex);
		if (e != null) remove(e);
		else {
			ENTRIES.add(new Entry(set, slot, piece, hex, null, System.currentTimeMillis(), db));
			save();
		}
	}

	/**
	 * A scanned piece takes off the entries of its database and slot that its tier satisfies, or that it is within the max
	 * ΔE of when no tier is wanted (for an exotic one, of its own item too); returns them.
	 */
	static List<Entry> found(Db db, String name, String slot, String hex) {
		load();
		List<Entry> done = ENTRIES.stream().filter(e -> e.db() == db && e.slot().equals(slot) && (db != Db.EXOTIC || e.piece().equals(name))
			&& (e.tiers() == null || e.tiers().isEmpty() ? ColorMath.deltaE(hex, e.hex()) <= ColorViewer.config.builderMaxDe
				: e.wants(Grade.tier(ColorMath.deltaE(hex, e.hex()), Grade.LIMITS)))).toList();
		if (!done.isEmpty()) {
			ENTRIES.removeAll(done);
			save();
		}
		return done;
	}

	/** An entry changed in the Bounty list (its colour, its tiers), in its place. */
	static void replace(Entry old, Entry changed) {
		load();
		int i = ENTRIES.indexOf(old);
		if (i < 0) return;
		ENTRIES.set(i, changed);
		save();
	}

	/** The entries of a set follow its new name. */
	static void rename(Db db, String set, String name) {
		load();
		ENTRIES.replaceAll(e -> e.db() == db && e.set().equals(set) ? new Entry(name, e.slot(), e.piece(), e.hex(), e.tiers(), e.at(), db) : e);
		save();
	}

	static void remove(Entry e) {
		load();
		ENTRIES.remove(e);
		save();
	}

	static void clear() {
		load();
		ENTRIES.clear();
		save();
	}

	/** What the pieces added from Custom fade stand for, in place of a set. */
	static final String FROM_FADE = "Custom fade";

	private static void load() {
		if (loaded) return;
		loaded = true;
		try {
			if (!Files.exists(FILE)) return;
			List<Entry> list = Config.GSON.fromJson(Files.readString(FILE), new TypeToken<List<Entry>>() {}.getType());
			if (list != null) list.stream().filter(e -> e != null && e.set() != null && e.slot() != null && e.hex() != null)
				.map(e -> e.db() != null ? e : new Entry(e.set(), e.slot(), e.piece(), e.hex(), e.tiers(), e.at(), Db.SEYMOUR))
				.map(e -> !e.set().equals("Bounty") ? e : new Entry(FROM_FADE, e.slot(), e.piece(), e.hex(), e.tiers(), e.at(), e.db())) // its name before 1.1
				.forEach(ENTRIES::add);
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: missing list unreadable, starting empty", e);
		}
	}

	private static void save() {
		try {
			Files.createDirectories(Config.DIR);
			Files.writeString(FILE, Config.GSON.toJson(ENTRIES), StandardCharsets.UTF_8);
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: missing list not saved", e);
		}
	}
}
