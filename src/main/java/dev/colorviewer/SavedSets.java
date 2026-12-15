package dev.colorviewer;

import dev.colorviewer.Config.Saved;
import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.SetBuilder.Pick;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The sets saved in the set builder, on the profile shown (kept in the config): their pieces are not offered to any other
 * set, and their slots without a piece make the Missing list.
 */
final class SavedSets {
	private SavedSets() {}

	static List<Saved> all() {
		String p = ColorViewer.config.profile;
		return ColorViewer.config.saved.computeIfAbsent(p == null ? "" : p, k -> new ArrayList<>());
	}

	static Saved get(Db db, String name) {
		return all().stream().filter(s -> s.db() == db && s.name().equals(name)).findFirst().orElse(null);
	}

	/** Saves the set under its own name with its picks that pass {@code keep} (the other slots are missing), or takes it off when saved. */
	static void toggle(Db db, String category, ArmorSet set, List<Pick> picks, Predicate<Pick> keep) {
		Saved old = get(db, set.name());
		if (old != null) remove(old);
		else save(db, category, set, set.name(), picks, keep);
	}

	/** Saves the set under this name (another one of that name goes); {@code set}'s slot colours are those wanted. */
	static void save(Db db, String category, ArmorSet set, String name, List<Pick> picks, Predicate<Pick> keep) {
		Saved old = get(db, name);
		if (old != null) all().remove(old);
		Map<String, String> pieces = new LinkedHashMap<>();
		for (Pick p : picks) if (keep.test(p)) pieces.put(p.slot(), p.piece().uuid());
		all().add(new Saved(db, category, name, new LinkedHashMap<>(set.slotHex()), pieces, System.currentTimeMillis(), set.name()));
		ColorViewer.config.usedNames.add(name);
		ColorViewer.config.save();
	}

	/** Saved with a piece of your collection in every slot it wants (or marked built before sets kept their pieces). */
	static boolean complete(Saved s) {
		return s.wanted().keySet().stream().allMatch(slot -> s.pieces().get(slot) != null && Collection.has(s.pieces().get(slot)));
	}

	/** The saved sets built from the set named {@code set} (an armour set may be saved in several colours). */
	static List<Saved> of(Db db, String set) {
		return all().stream().filter(s -> s.db() == db && s.base().equals(set)).toList();
	}

	/** The saved set with one slot wanting another colour (its piece kept), or (hex null) no longer wanting that slot; the set as it is now. */
	static Saved setWanted(Saved s, String slot, String hex) {
		int i = all().indexOf(s);
		if (i < 0) return s;
		Map<String, String> wanted = new LinkedHashMap<>(s.wanted()), pieces = new LinkedHashMap<>(s.pieces());
		if (hex == null) {
			wanted.remove(slot);
			pieces.remove(slot);
		} else wanted.put(slot, hex);
		Saved now = new Saved(s.db(), s.category(), s.name(), wanted, pieces, s.at(), s.set());
		all().set(i, now);
		ColorViewer.config.save();
		return now;
	}

	/**
	 * Best Match's sets: the database's complete sets saved before give way to them (as does one of the same name), and the
	 * sets still in progress lose the pieces they take.
	 */
	static void rebuild(Db db, List<Saved> built) {
		Set<String> taken = new HashSet<>(), names = new HashSet<>();
		built.forEach(s -> {
			taken.addAll(s.pieces().values());
			names.add(s.name());
		});
		List<Saved> all = all();
		all.removeIf(s -> s.db() == db && (complete(s) || names.contains(s.name())));
		all.replaceAll(s -> s.db() == db ? without(s, taken::contains) : s);
		all.addAll(built);
		ColorViewer.config.save();
	}

	/** The set without those of its pieces (their slots are missing). */
	private static Saved without(Saved s, Predicate<String> uuid) {
		Map<String, String> pieces = new LinkedHashMap<>(s.pieces());
		return pieces.values().removeIf(uuid) ? new Saved(s.db(), s.category(), s.name(), s.wanted(), pieces, s.at(), s.set()) : s;
	}

	/** The saved set with that piece of your collection in that slot. */
	static void fill(Saved s, String slot, String uuid) {
		int i = all().indexOf(s);
		if (i < 0) return;
		Map<String, String> pieces = new LinkedHashMap<>(s.pieces());
		pieces.put(slot, uuid);
		all().set(i, new Saved(s.db(), s.category(), s.name(), s.wanted(), pieces, s.at(), s.set()));
		ColorViewer.config.save();
	}

	/** The pieces of s that other saved sets hold too: theirs no longer (those slots go back to missing). */
	static void keep(Saved s) {
		all().replaceAll(o -> o.equals(s) ? o : without(o, s.pieces().values()::contains));
		ColorViewer.config.save();
	}

	/** The saved sets that hold a piece of s too (a piece is one set's only). */
	static List<Saved> sharing(Saved s) {
		return all().stream().filter(o -> !o.equals(s) && o.pieces().values().stream().anyMatch(u -> s.pieces().containsValue(u) && Collection.has(u))).toList();
	}

	/** Pieces deleted from the collection leave their sets too: scanned again later, they must not fill them by themselves. */
	static void forget(Predicate<String> uuid) {
		all().replaceAll(s -> without(s, uuid));
		ColorViewer.config.save();
	}

	/** The saved set under another name (still a copy of the same set); unchanged when that name is taken. */
	static Saved rename(Saved s, String name) {
		int i = all().indexOf(s);
		if (i < 0 || get(s.db(), name) != null) return s;
		Saved now = new Saved(s.db(), s.category(), name, s.wanted(), s.pieces(), s.at(), s.base());
		all().set(i, now);
		ColorViewer.config.usedNames.add(s.name());
		ColorViewer.config.usedNames.add(name);
		ColorViewer.config.save();
		return now;
	}

	static void remove(Saved s) {
		all().remove(s);
		ColorViewer.config.save();
	}

	/** The uuids of the pieces in the saved sets, but those of the set named {@code except} in db (null: none spared). */
	static Set<String> used(Db db, String except) {
		Set<String> out = new HashSet<>();
		for (Saved s : all()) if (s.db() != db || !s.name().equals(except)) out.addAll(s.pieces().values());
		return out;
	}

	/** A slot of a saved set with no piece of the collection in it: what the Missing list shows. */
	record Hole(Saved set, String slot, String hex) {}

	static List<Hole> holes() {
		List<Hole> out = new ArrayList<>();
		for (Saved s : all()) {
			s.wanted().forEach((slot, hex) -> {
				String uuid = s.pieces().get(slot);
				if (uuid == null || !Collection.has(uuid)) out.add(new Hole(s, slot, hex));
			});
		}
		return out;
	}
}
