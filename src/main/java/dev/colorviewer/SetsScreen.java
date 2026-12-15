package dev.colorviewer;

import dev.colorviewer.Config.Saved;
import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.SetBuilder;
import dev.colorviewer.core.SetBuilder.Combo;
import dev.colorviewer.core.SetBuilder.Pick;
import dev.colorviewer.core.Sources.Item;
import dev.colorviewer.core.Target;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * The set builder of one database (Seymour, Exotic, Crystal…): first its categories as tiles, Custom sets last; in a
 * category, its sets on the left, and on the right the chosen set worn in your colours, then per slot the piece of that
 * database that fits it. Seymour: the closest to the slot's colour within the max ΔE (the footer's slider). Armour of
 * the other kinds: its own pieces, grouped by look (the most even and cleanest group first, the others a click away).
 * Each set is green once saved with all its pieces, red while saved with some missing, orange when your free pieces
 * complete it; the header counts the green ones. A saved set keeps its pieces, which no other set is offered.
 */
final class SetsScreen extends PanelScreen {
	/** Colour families; every other category is an armor category, shown first. */
	private static final Set<String> COLOURS = Set.of("Pure", "Minecraft", "Dyes", "Fairy", "Crystal", "Great Spook");
	static final String CUSTOM = "Custom sets";
	private static final int ROW = 13, LX = 14, LY = TOP, LW = 216, RX = 238, ROW_END = 10;
	/** Category tiles: columns and gap. */
	private static final int COLS = 5, GAP = 8;
	/** The max ΔE slider's track (0 to 10), as the fade builder draws it with {@link #maxDe}. */
	private static final int SL_W = 200, MAX_DE = 30;
	/** Best Match is armed once when it would redo saved sets. */
	private static boolean confirmBest;
	/** Beyond Seymour there is no slider: a piece within this ΔE (T2) of what it should look like fits. */
	static final double FIXED_DE = 5;
	/** Set markers: green complete, orange completable, red saved with pieces missing. */
	static final int COMPLETE = Ui.GOOD, COMPLETABLE = Ui.ACCENT, PENDING = Ui.RED;

	static Db db = Db.SEYMOUR;
	/** The category open, null for the tiles. */
	static String tab;
	static ArmorSet selected;
	/** The custom set being made, on the right (its name and slot colours kept while you type). */
	static boolean creating;
	private static String draftName = "";
	private static final String[] DRAFT = {"", "", "", ""};
	/** Armour in a colour of its own: the group of your pieces shown, by set name (0: the most even). */
	static final Map<String, Integer> group = new HashMap<>();
	/** Per set (database/name), which of its copies is shown: 0 the first saved, 1 the second…; past the saved ones, the one being made. */
	static final Map<String, Integer> slotAt = new HashMap<>();

	private List<Piece> pool = List.of();
	private List<Pick> picks = List.of();
	/** Armour in a colour of its own: your pieces of the set shown, grouped by look. */
	private List<Combo> combos = List.of();
	private int scroll;
	private TextButton saveButton;
	/** Beyond Seymour: your pieces of each armour set, by name; saved sets' too, so the list keeps its order when you open or save one. */
	private Map<String, List<Piece>> owned = Map.of();
	/** The name of the saved copy, or of the custom set, shown: edited in place. */
	private EditBox nameBox;

	SetsScreen() {
		super("ColorViewer · Set builder");
	}

	/** The set builder of a database on its category tiles (Seymour's when you have no piece of that one). */
	static SetsScreen categories(Db d) {
		db = dbs().contains(d) ? d : Db.SEYMOUR;
		tab = null;
		creating = confirmBest = false;
		return new SetsScreen();
	}

	/** The databases offered: Seymour's, and those you have scanned a piece of. */
	static List<Db> dbs() {
		Set<dev.colorviewer.core.Kind> have = Collection.kinds();
		return java.util.Arrays.stream(Db.values()).filter(d -> d == Db.SEYMOUR || d.kinds.stream().anyMatch(have::contains)).toList();
	}

	@Override
	protected int section() {
		return 0;
	}

	@Override
	protected int sub() {
		return dbs().indexOf(db);
	}


	/** Where the progress at the toolbar's left stops: before Settings ▾. */
	private int progressEnd;

	/**
	 * At the toolbar's left, the score: a star (gold once all are done), "3 / 319 sets complete", how far in percent, and a bar
	 * of the sets of the database (of the category open), green complete, orange to build, red in progress; hovered, in words.
	 */
	private void progress(GuiGraphicsExtractor g, Set<ArmorSet> ready, int mx, int my) {
		List<ArmorSet> sets = new ArrayList<>();
		for (String c : tab == null ? tabs(db) : List.of(tab)) sets.addAll(setsOf(db, c));
		if (sets.isEmpty()) return;
		Map<State, Long> by = sets.stream().collect(Collectors.groupingBy(s -> state(db, s, ready), () -> new EnumMap<>(State.class), Collectors.counting()));
		long done = by.getOrDefault(State.COMPLETE, 0L);
		int x = LX + 20, w = progressEnd - x, pct = (int) (100 * done / sets.size());
		Icons.draw(g, "star", LX, TOOL_Y + 3, 14, done == sets.size() ? Ui.GOLD : done > 0 ? COMPLETE : Ui.HINT);
		Component n = Ui.t(done + " / " + sets.size(), Ui.BOLD);
		Ui.text(g, n, x, TOOL_Y + 1, Ui.TEXT);
		Ui.text(g, Ui.t(" sets complete", Ui.SMALL), x + Ui.width(n), TOOL_Y + 1, Ui.MUTED);
		Ui.textRight(g, Ui.t(pct + "%", Ui.BOLD), progressEnd, TOOL_Y + 1, done > 0 ? COMPLETE : Ui.DIM);
		Ui.round(g, x, TOOL_Y + 13, w, 6, 3, Ui.FIELD_EDGE);
		float at = x;
		List<String> words = new ArrayList<>();
		for (State st : new State[] {State.COMPLETE, State.COMPLETABLE, State.PENDING}) {
			long k = by.getOrDefault(st, 0L);
			if (k == 0) continue;
			float sw = (float) w * k / sets.size();
			Ui.round(g, at, TOOL_Y + 13, Math.max(2, sw), 6, 3, colour(st));
			at += sw;
			words.add(k + switch (st) {
				case COMPLETE -> " complete";
				case COMPLETABLE -> " to build";
				default -> " in progress";
			});
		}
		if (mx >= LX && mx < progressEnd && my >= TOOL_Y && my < TOOL_Y + 20) Ui.hover = words.isEmpty() ? "None started yet" : String.join(" · ", words);
	}

	/** The pieces of a database in the collection (not those of a scan still running), but those of saved sets (except the one named). */
	static List<Piece> pool(Db d, String except) {
		Set<String> used = SavedSets.used(d, except);
		return pieces(d).stream().filter(p -> !used.contains(p.uuid())).collect(Collectors.toCollection(ArrayList::new));
	}

	/** Every piece of a database, saved sets' too. */
	private static List<Piece> pieces(Db d) {
		return Collection.all().stream().filter(p -> d.kinds.contains(p.kind())).collect(Collectors.toCollection(ArrayList::new));
	}

	/** The Seymour pieces free for a set: what the fade builder uses. */
	static List<Piece> seymourPool() {
		return pool(Db.SEYMOUR, null);
	}

	/**
	 * A database's categories: armour first (Seymour: all of it, then the colour families; the others: only the armour
	 * that exists in their kind, then their own shades), then Custom sets (not for Bleached: it has no colour).
	 */
	static List<String> tabs(Db d) {
		LinkedHashSet<String> t = new LinkedHashSet<>();
		ColorViewer.catalog.sets().forEach(s -> t.add(s.category()));
		List<String> out = new ArrayList<>(t.stream().filter(c -> !COLOURS.contains(c) && !c.equals("Other")).toList());
		if (t.contains("Other")) out.add("Other");
		if (d == Db.SEYMOUR) out.addAll(t.stream().filter(COLOURS::contains).toList());
		else if (d.shades != null && t.contains(d.shades)) out.add(d.shades);
		out.removeIf(c -> setsOf(d, c).isEmpty()); // none that exist in its kind, or all hidden (Settings: 1- and 2-piece sets)
		if (d != Db.BLEACHED) out.add(CUSTOM);
		return out;
	}

	/**
	 * The sets of a category of a database: your custom ones, or the catalog's (beyond Seymour, only the armour with a
	 * piece known in that kind, on players or in your collection: Helix, Canopy… came after exotics could be made).
	 */
	static List<ArmorSet> setsOf(Db d, String category) {
		if (CUSTOM.equals(category)) return ColorViewer.config.custom.stream().filter(c -> c.db() == d).map(c -> {
			Map<String, String> slots = new LinkedHashMap<>(); // helmet to boots, whatever order the file kept
			Catalog.SLOTS.stream().filter(c.slotHex()::containsKey).forEach(s -> slots.put(s, c.slotHex().get(s)));
			return new ArmorSet(c.name(), CUSTOM, slots);
		}).toList();
		Set<ArmorSet> exist = d == Db.SEYMOUR || COLOURS.contains(category) ? null : existing(d);
		return ColorViewer.catalog.sets().stream().filter(s -> s.category().equals(category) && (exist == null || exist.contains(s)) && sizeShown(s)).toList();
	}

	/** Settings may hide the catalog's sets of 1 or 2 pieces (single items, pairs). */
	private static boolean sizeShown(ArmorSet s) {
		int n = s.slotHex().size();
		return !(n == 1 && ColorViewer.config.hideOnePiece || n == 2 && ColorViewer.config.hideTwoPiece);
	}

	/** The catalog sets that exist in a database's kinds: a piece seen so on players (kinds.json) or in your collection. */
	private static Set<ArmorSet> existing(Db d) {
		Set<String> ids = new java.util.HashSet<>(ColorViewer.catalog.known() == null ? Set.of() : ColorViewer.catalog.known().kinds.getOrDefault(d.name(), Set.of()));
		Collection.all().stream().filter(p -> d.kinds.contains(p.kind())).forEach(p -> ids.add(p.id()));
		return ids.stream().map(ColorViewer.catalog::setOf).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
	}

	/** An armour set beyond Seymour: built from its own pieces. */
	private static boolean armour(Db d, ArmorSet s) {
		return d != Db.SEYMOUR && s != null && !CUSTOM.equals(s.category()) && !COLOURS.contains(s.category());
	}

	/** An armour set built in a colour of its own (all but Seymour's and Bleached's): its pieces grouped by look. */
	private static boolean ownColour(Db d, ArmorSet s) {
		return armour(d, s) && d.colourChosen();
	}

	private static boolean sameSet(ArmorSet s, Piece p) {
		ArmorSet o = ColorViewer.catalog.setOf(p.id());
		return o != null && o.name().equals(s.name());
	}

	/** How far a piece may be from what its slot should look like: the slider's max ΔE for Seymour, T2 for the others. */
	static double tolerance(Db d) {
		return d == Db.SEYMOUR ? ColorViewer.config.builderMaxDe : FIXED_DE;
	}

	/** A pick worth showing, saving and highlighting: a piece within the tolerance. */
	private static boolean close(Db d, Pick p) {
		return p.piece() != null && p.dE() <= tolerance(d);
	}

	/** Your pieces of an armour set grouped by look, the most even and cleanest first. */
	private static List<Combo> combos(ArmorSet s, List<Piece> pool) {
		return SetBuilder.coherent(s.slotHex().keySet(), pool.stream().filter(p -> sameSet(s, p)).toList(), Piece::cleanRank);
	}

	/** A group's picks: each slot's piece and its ΔE to the group's colour; none where the group lacks the slot. */
	private static List<Pick> picksOf(ArmorSet s, Combo c) {
		List<Pick> out = new ArrayList<>();
		for (String slot : s.slotHex().keySet()) {
			Piece p = c == null ? null : c.pieces().get(slot);
			out.add(new Pick(slot, p, p == null ? Double.NaN : ColorMath.deltaE(p.hex(), c.hex())));
		}
		return out;
	}

	/**
	 * For each slot of the set, the piece of the pool that fits it: the closest to its colour (beyond Seymour, the cleanest
	 * within the tolerance); armour in a colour of its own: its most even group; Bleached armour: the cleanest, no colour.
	 */
	static List<Pick> match(Db d, ArmorSet s, List<Piece> pool) {
		if (!armour(d, s)) return new ArrayList<>(SetBuilder.best(s, pool, tolerance(d), d.tiers() ? p -> 0 : Piece::cleanRank).values());
		if (d.colourChosen()) {
			List<Combo> c = combos(s, pool);
			return picksOf(s, c.isEmpty() ? null : c.getFirst());
		}
		List<Pick> out = new ArrayList<>();
		for (String slot : s.slotHex().keySet()) {
			Piece best = pool.stream().filter(p -> sameSet(s, p) && p.slot().equals(slot)).min(Comparator.comparingInt(Piece::cleanRank)).orElse(null);
			out.add(new Pick(slot, best, best == null ? Double.NaN : 0));
		}
		return out;
	}

	private static final Map<Db, Object> READY_KEY = new EnumMap<>(Db.class);
	private static final Map<Db, Set<ArmorSet>> READY = new EnumMap<>(Db.class);

	/** The sets of a database your free pieces complete (armour in a colour of its own: its most even group). */
	static Set<ArmorSet> ready(Db d, List<Piece> pool) {
		Object key = List.of(pool.hashCode(), tolerance(d), ColorViewer.catalog.sets().size(), ColorViewer.config.custom.hashCode(), ColorMath.ciede2000);
		if (!key.equals(READY_KEY.get(d))) {
			READY_KEY.put(d, key);
			List<ArmorSet> sets = new ArrayList<>();
			for (String c : tabs(d)) sets.addAll(setsOf(d, c));
			READY.put(d, pool.isEmpty() ? Set.of() : sets.stream().filter(s -> match(d, s, pool).stream().allMatch(p -> close(d, p))).collect(Collectors.toSet()));
		}
		return READY.get(d);
	}

	/** Where a set stands: saved with all its pieces, saved with some missing, completable by your free pieces, or none of these. */
	enum State {COMPLETE, PENDING, COMPLETABLE, NONE}

	static State state(Db d, ArmorSet s, Set<ArmorSet> ready) {
		List<Saved> saved = SavedSets.of(d, s.name());
		if (saved.stream().anyMatch(SavedSets::complete)) return State.COMPLETE;
		if (!saved.isEmpty()) return State.PENDING;
		return ready.contains(s) ? State.COMPLETABLE : State.NONE;
	}

	/**
	 * Best Match: as many sets of the database as your pieces complete within the tolerance, with the closest pieces, all
	 * saved (see SavedSets.rebuild: the complete sets saved before are redone). Armour in a colour of its own first, each
	 * set as often as its groups of looks allow; then the other sets share the pieces left (SetBuilder.pack). How many.
	 */
	static int bestMatch(Db d) {
		List<Piece> free = pieces(d);
		List<Saved> built = new ArrayList<>();
		Set<String> taken = new java.util.HashSet<>();
		long now = System.currentTimeMillis();
		List<ArmorSet> rest = new ArrayList<>();
		List<String> restTab = new ArrayList<>();
		for (String c : tabs(d)) for (ArmorSet s : setsOf(d, c)) {
			if (!ownColour(d, s)) {
				rest.add(s);
				restTab.add(c);
				continue;
			}
			while (true) {
				Combo best = combos(s, free).stream().filter(x -> picksOf(s, x).stream().allMatch(p -> close(d, p))).findFirst().orElse(null);
				if (best == null) break;
				// Named after its colour, in its database's names (Plum, 1F0…).
				String colour = d.colourName(best.hex()), name = s.name() + " · " + colour;
				for (int k = 2; !taken.add(name); k++) name = s.name() + " · " + colour + " " + k;
				Map<String, String> want = new LinkedHashMap<>(), got = new LinkedHashMap<>();
				s.slotHex().keySet().forEach(slot -> {
					want.put(slot, best.hex());
					got.put(slot, best.pieces().get(slot).uuid());
				});
				built.add(new Saved(d, c, name, want, got, now, s.name()));
				free.removeAll(best.pieces().values());
			}
		}
		// The other sets: per slot, the pieces within the tolerance (Bleached armour: its own pieces), the cleaner the cheaper beyond Seymour.
		double tol = tolerance(d);
		Map<Piece, double[]> lab = new HashMap<>();
		free.stream().filter(p -> p.hex().length() == 6).forEach(p -> lab.put(p, ColorMath.lab(p.hex())));
		List<Map<String, Map<Piece, Double>>> options = new ArrayList<>();
		for (ArmorSet s : rest) {
			Map<String, Map<Piece, Double>> o = new LinkedHashMap<>();
			s.slotHex().forEach((slot, hex) -> {
				Map<Piece, Double> fit = new LinkedHashMap<>();
				double[] want = armour(d, s) ? null : ColorMath.lab(hex);
				for (Piece p : free) {
					if (!p.slot().equals(slot)) continue;
					if (want == null) {
						if (sameSet(s, p)) fit.put(p, (double) p.cleanRank());
						continue;
					}
					double de = lab.containsKey(p) ? ColorMath.deltaE(want, lab.get(p)) : Double.MAX_VALUE;
					if (de <= tol) fit.put(p, de + (d.tiers() ? 0 : SetBuilder.CLEAN_STEP * p.cleanRank()));
				}
				o.put(slot, fit);
			});
			options.add(o);
		}
		List<Map<String, Piece>> got = SetBuilder.pack(options);
		for (int i = 0; i < rest.size(); i++) {
			if (got.get(i) == null) continue;
			Map<String, String> uuids = new LinkedHashMap<>();
			got.get(i).forEach((slot, p) -> uuids.put(slot, p.uuid()));
			built.add(new Saved(d, restTab.get(i), rest.get(i).name(), new LinkedHashMap<>(rest.get(i).slotHex()), uuids, now, rest.get(i).name()));
		}
		SavedSets.rebuild(d, built);
		return built.size();
	}

	/** How many sets, in every database, your free pieces complete and you have not saved: the counts of the home screen. */
	static int toBuild() {
		int n = 0;
		for (Db d : Db.values()) n += (int) ready(d, pool(d, null)).stream().filter(s -> SavedSets.of(d, s.name()).isEmpty()).count();
		return n;
	}

	private int rw() {
		return pw - 14 - RX;
	}

	private int lh() {
		return ph - 10 - LY;
	}

	/** Each pick row: 32 high from pickY(), at its right end T0 / T1 / T2 (Seymour: the tiers wanted on the Bounty list), or one "+". */
	private static final int PICK_H = 32, BTN_W = 13, BTN_STEP = 15;

	/** Under the row of copies, and of looks when there is one. */
	private int pickY() {
		return ownColour(db, selected) ? LY + 66 : LY + 48;
	}

	private int tiersX() {
		return RX + rw() - 10 - 3 * BTN_STEP + 2;
	}

	/** The copy shown is a saved one (not the one being made). */
	private boolean saved() {
		return shown() && current() != null;
	}

	/** The saved copies of the set shown, in the order saved: its slots 1, 2… */
	private List<Saved> slots() {
		return selected == null ? List.of() : SavedSets.of(db, selected.name());
	}

	private String slotKey() {
		return db + "/" + (selected == null ? "" : selected.name());
	}

	/** The slot shown: a saved copy, or (past them) the one being made. */
	private int slot() {
		return Math.clamp(slotAt.getOrDefault(slotKey(), 0), 0, slots().size());
	}

	/** The saved copy shown, or null while one is being made. */
	private Saved current() {
		List<Saved> s = slots();
		int i = slot();
		return i < s.size() ? s.get(i) : null;
	}

	/** The name a copy is shown under: after "set · ", else its whole name. */
	private static String label(Saved s) {
		return s.name().startsWith(s.base() + " · ") ? s.name().substring(s.base().length() + 3) : s.name();
	}

	/** The name the copy being made gets: in a colour of its own, its colour's (in its database's names); else the set's, numbered from the second. */
	private String draftName() {
		String base = selected.name(), name = ownColour(db, selected) ? base + " · " + db.colourName(want(selected.slotHex().keySet().iterator().next()))
			: slots().isEmpty() ? base : base + " " + (slots().size() + 1);
		String n = name;
		for (int k = 2; SavedSets.get(db, n) != null; k++) n = name + " " + k;
		return n;
	}

	/** A custom set under another name, with its saved copies and its Wanted entries; false when the name is empty or taken. */
	static boolean rename(Db d, String old, String name) {
		List<Config.Custom> all = ColorViewer.config.custom;
		Config.Custom c = all.stream().filter(x -> x.db() == d && x.name().equals(old)).findFirst().orElse(null);
		if (c == null || name.isBlank() || taken(d, name)) return false;
		all.set(all.indexOf(c), new Config.Custom(d, name, c.slotHex()));
		SavedSets.all().replaceAll(s -> s.db() != d || !CUSTOM.equals(s.category()) || !s.base().equals(old) ? s
			: new Saved(d, CUSTOM, s.name().startsWith(old) ? name + s.name().substring(old.length()) : s.name(), s.wanted(), s.pieces(), s.at(), name));
		ColorViewer.config.save();
		Bounty.rename(d, old, name);
		Integer at = slotAt.remove(d + "/" + old);
		if (at != null) slotAt.put(d + "/" + name, at);
		if (db == d && selected != null && CUSTOM.equals(selected.category()) && selected.name().equals(old)) selected = new ArmorSet(name, CUSTOM, selected.slotHex());
		return true;
	}

	/** Whether a custom or saved set of the database has this name. */
	static boolean taken(Db d, String name) {
		return ColorViewer.config.custom.stream().anyMatch(c -> c.db() == d && c.name().equals(name)) || SavedSets.get(d, name) != null;
	}

	/** The names the dice showed while the game runs: each comes once before any comes again. */
	private static final Set<String> ROLLED = new java.util.HashSet<>();

	/**
	 * Puts in the field another name these colours (helmet to boots, null for none) give: never one a set has had (every
	 * set's name is remembered), nor one the dice showed already while others are left.
	 */
	static void roll(Db d, EditBox box, List<String> colours) {
		List<String> in = colours.stream().filter(java.util.Objects::nonNull).toList();
		if (in.isEmpty()) return;
		Set<String> used = ColorViewer.config.usedNames;
		int known = used.size();
		ColorViewer.config.saved.values().forEach(l -> l.forEach(s -> used.add(s.name())));
		ColorViewer.config.custom.forEach(c -> used.add(c.name()));
		if (used.size() != known) ColorViewer.config.save();
		List<String> free = dev.colorviewer.core.SetNames.of(in).stream().filter(n -> !used.contains(n) && !taken(d, n) && !n.equals(box.getValue())).toList();
		if (free.isEmpty()) return;
		List<String> fresh = free.stream().filter(n -> !ROLLED.contains(n)).toList();
		if (fresh.isEmpty()) {
			ROLLED.removeAll(free); // all shown: round again
			fresh = free;
		}
		String name = fresh.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(fresh.size()));
		ROLLED.add(name);
		box.setValue(name);
	}

	private boolean shown() {
		return selected != null && tab != null && selected.category().equals(tab) && !creating;
	}

	/** The rows of the category: its sets (Custom sets: "+ New" first). */
	private List<ArmorSet> list() {
		return tab == null ? List.of() : rows(setsOf(db, tab));
	}

	/** Armour beyond Seymour: the sets you own pieces of first. */
	private List<ArmorSet> rows(List<ArmorSet> sets) {
		if (db == Db.SEYMOUR || CUSTOM.equals(tab) || COLOURS.contains(tab)) return sets;
		return sets.stream().sorted(Comparator.comparingInt((ArmorSet s) -> -owned.getOrDefault(s.name(), List.of()).size())).toList();
	}

	private int offset() {
		return CUSTOM.equals(tab) ? 1 : 0;
	}

	@Override
	protected void build() {
		if (tab != null && !tabs(db).contains(tab)) tab = null;
		Saved cur = shown() ? current() : null;
		pool = pool(db, cur != null ? cur.name() : null); // again on coming back: the collection may have changed meanwhile
		owned = db == Db.SEYMOUR ? Map.of() : pieces(db).stream().filter(p -> ColorViewer.catalog.setOf(p.id()) != null)
			.collect(Collectors.groupingBy(p -> ColorViewer.catalog.setOf(p.id()).name()));
		combos = shown() && ownColour(db, selected) && cur == null ? combos(selected, pool) : List.of();
		saveButton = null;
		nameBox = null;
		picks = List.of();
		// The toolbar's right: Settings ▾, Highlight (on a category), then Best Match: every set of the database your pieces
		// complete, saved at once (a second press when it redoes saved sets).
		int x = RIGHT - 84;
		addRenderableWidget(new TextButton(x, TOOL_Y, 84, 20, () -> confirmBest ? "Confirm" : "Best Match", Look.PRIMARY, null, () -> {
			if (!confirmBest && SavedSets.all().stream().anyMatch(s -> s.db() == db && SavedSets.complete(s))) {
				confirmBest = true;
				toast("Press Confirm: it redoes your complete sets");
				return;
			}
			confirmBest = false;
			int n = bestMatch(db);
			toast(n + (n == 1 ? " set" : " sets") + " saved");
			rebuildWidgets();
		}).icon("sparkle", 0));
		if (tab != null) {
			x -= 6 + 100;
			addRenderableWidget(new TextButton(x, TOOL_Y, 100, 20, () -> Highlight.active() ? "Clear highlight" : "Highlight", Look.GHOST, null, () -> {
				if (Highlight.active()) Highlight.clear();
				else Highlight.show(picks.stream().filter(p -> close(db, p)).map(Pick::piece).toList());
			}).icon("search", 0));
		}
		Dropdown settings = drop(new Dropdown(x - 6 - 90, TOOL_Y, 90, "gear", () -> "Settings", false)).width(200);
		progressEnd = x - 6 - 90 - 14;
		if (db == Db.SEYMOUR) settings.slider("Max ΔE", () -> {
			Grade.Tier t = Grade.tier(ColorViewer.config.builderMaxDe, Grade.LIMITS);
			return format(ColorViewer.config.builderMaxDe) + " (" + (t == Grade.Tier.PERFECT ? "PERFECT" : t.name()) + ")";
		}, MAX_DE, () -> ColorViewer.config.builderMaxDe, v -> {
			ColorViewer.config.builderMaxDe = v;
			ColorViewer.config.save();
			compute();
		});
		else settings.head("A piece fits within ΔE " + format(FIXED_DE));
		settings.line().check("Hide 1-piece sets", null, 0, () -> ColorViewer.config.hideOnePiece, () -> {
			ColorViewer.config.hideOnePiece = !ColorViewer.config.hideOnePiece;
			ColorViewer.config.save();
		}).check("Hide 2-piece sets", null, 0, () -> ColorViewer.config.hideTwoPiece, () -> {
			ColorViewer.config.hideTwoPiece = !ColorViewer.config.hideTwoPiece;
			ColorViewer.config.save();
		});
		if (tab == null) return;
		int by = LY + lh() - 26;
		if (creating) {
			editor(by);
			return;
		}
		if (!shown()) return;
		compute();
		// Save set: the copy shown, with its pieces, under its colour's name (renamed in place once saved); again: no longer saved.
		saveButton = addRenderableWidget(new TextButton(RX + 10, by, 84, 18, () -> saved() ? "Saved" : "Save set", Look.TOGGLE, this::saved, () -> {
			Saved c = current();
			if (c != null) SavedSets.remove(c);
			else {
				Map<String, String> want = new LinkedHashMap<>();
				selected.slotHex().keySet().forEach(slot -> want.put(slot, want(slot)));
				SavedSets.save(db, tab, ownColour(db, selected) ? new ArmorSet(selected.name(), selected.category(), want) : selected, draftName(), picks, p -> close(db, p));
				slotAt.put(slotKey(), slots().size() - 1);
			}
			rebuildWidgets();
		}));
		// Its name, edited in place (a custom set's own, else the saved copy's), and the dice: another one from its colours.
		boolean mine = CUSTOM.equals(tab);
		if (mine || cur != null) {
			nameBox = field(RX + rw() - 144, LY + 31, 112, 48, mine ? selected.name() : label(cur), n -> {
				if (mine) {
					rename(db, selected.name(), n.strip());
					return;
				}
				Saved c = current();
				if (c == null || n.isBlank()) return;
				SavedSets.rename(c, n.strip().equals(c.base()) ? c.base() : c.base() + " · " + n.strip());
			});
			addRenderableWidget(new TextButton(RX + rw() - 26, LY + 27, 16, 16, "", Look.GHOST, null, () -> roll(db, nameBox, worn())).icon("dice", 0));
		}
		// Top right of the set: its view, the pieces' rows or a 3D figure wearing them (in a world only).
		if (Figure.available()) addRenderableWidget(new TextButton(RX + rw() - 34, LY + 6, 24, 14, () -> view3d ? "2D" : "3D", Look.GHOST, null, () -> view3d = !view3d));
		if (CUSTOM.equals(tab)) addRenderableWidget(new TextButton(RX + 100, by, 60, 18, "Delete", Look.GHOST, null, () -> {
			ColorViewer.config.custom.removeIf(c -> c.db() == db && c.name().equals(selected.name()));
			ColorViewer.config.save();
			selected = null;
			rebuildWidgets();
		}));
	}

		/** The custom set being made: its name, a colour per slot (empty: the set has no such piece), then Create. */
	private void editor(int by) {
		EditBox name = field(RX + 14, LY + 32, rw() - 48, 48, draftName, s -> draftName = s);
		addRenderableWidget(new TextButton(RX + rw() - 26, LY + 28, 16, 16, "", Look.GHOST, null,
			() -> roll(db, name, java.util.Arrays.stream(DRAFT).filter(h -> h.matches("[0-9A-Fa-f]{6}")).toList())).icon("dice", 0));
		for (int j = 0; j < 4; j++) {
			int n = j;
			field(RX + 94, LY + 62 + j * 24, 46, 6, DRAFT[j], s -> DRAFT[n] = s);
		}
		addRenderableWidget(new TextButton(RX + 10, by, 70, 18, "Create", Look.PRIMARY, null, () -> {
			Map<String, String> slots = new LinkedHashMap<>();
			for (int j = 0; j < 4; j++) if (DRAFT[j].matches("[0-9A-Fa-f]{6}")) slots.put(Catalog.SLOTS.get(j), DRAFT[j].toUpperCase(Locale.ROOT));
			String n = draftName.strip();
			if (n.isEmpty() || slots.isEmpty()) return;
			ColorViewer.config.custom.removeIf(c -> c.db() == db && c.name().equals(n));
			ColorViewer.config.custom.add(new Config.Custom(db, n, slots));
			ColorViewer.config.save();
			selected = new ArmorSet(n, CUSTOM, slots);
			creating = false;
			draftName = "";
			java.util.Arrays.fill(DRAFT, "");
			rebuildWidgets();
		}));
	}

		/** The group shown of the armour set shown. */
	private Combo combo() {
		return combos.isEmpty() ? null : combos.get(Math.clamp(group.getOrDefault(selected.name(), 0), 0, combos.size() - 1));
	}

	/** The picks of the set shown: a saved copy's own pieces; for the one being made, the group of looks chosen, else the best of the pool. */
	private void compute() {
		if (!shown()) {
			picks = List.of();
			return;
		}
		Saved s = current();
		if (s == null && ownColour(db, selected)) {
			picks = picksOf(selected, combo());
			return;
		}
		if (s == null || s.wanted().isEmpty()) {
			picks = match(db, selected, pool);
			return;
		}
		List<Pick> out = new ArrayList<>();
		s.wanted().forEach((slot, hex) -> {
			Piece p = s.pieces().get(slot) == null ? null : Collection.get(s.pieces().get(slot));
			out.add(new Pick(slot, p, p == null ? Double.NaN : db == Db.BLEACHED ? 0 : ColorMath.deltaE(p.hex(), hex))); // Bleached: no colour to compare
		});
		picks = out;
	}

	/** 14 → "14", 4.5 → "4.5", 4.25 → "4.25". */
	static String format(double v) {
		return String.format(Locale.ROOT, "%.2f", v).replaceAll("\\.?0+$", "");
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Set<ArmorSet> ready = ready(db, pool(db, null));
		progress(g, ready, mx, my);
		if (tab == null) {
			tiles(g, mx, my, ready);
			return;
		}
		List<ArmorSet> list = list();
		// Left: the sets, each with where it stands (green complete, orange to build, red in progress), else how many of its pieces you have.
		int lh = lh();
		Ui.panel(g, LX, LY, LW, lh, 9, Ui.CARD, Ui.CARD_EDGE);
		int rows = (lh - 8) / ROW, off = offset();
		for (int i = scroll; i < Math.min(list.size() + off, scroll + rows); i++) {
			int y = LY + 4 + (i - scroll) * ROW;
			if (i < off) {
				row(g, mx, my, y, creating);
				Ui.icon(g, "+", LX + 12, y + 6.5f, Ui.ACCENT);
				Ui.text(g, Ui.t("New custom set", Ui.SMALL), LX + 22, y + 3, Ui.ACCENT);
				continue;
			}
			ArmorSet s = list.get(i - off);
			row(g, mx, my, y, s.equals(selected) && !creating);
			int sx = LX + 7;
			for (String hex : s.slotHex().values()) {
				Ui.swatch(g, sx, y + 2, 9, 9, hex);
				sx += 10;
			}
			marker(g, s, state(db, s, ready), LX + LW - 18, y);
			Ui.text(g, Ui.fit(s.name(), Ui.SMALL, LW - 80), LX + 52, y + 3, Ui.SOFT);
		}
		Ui.scrollbar(g, LX + LW - 6, LY + 5, rows * ROW - 2, scroll, rows, list.size() + off, v -> scroll = v);
		int rw = rw();
		Ui.panel(g, RX, LY, rw, lh, 9, Ui.CARD, Ui.CARD_EDGE);
		if (saveButton != null) saveButton.visible = shown();
		if (creating) {
			drawEditor(g);
			return;
		}
		boolean shown = shown();
		String title = shown ? selected.name().toUpperCase(Locale.ROOT) : CUSTOM.equals(tab) ? "MAKE OR PICK A SET ON THE LEFT" : "PICK A SET ON THE LEFT";
		Ui.text(g, Ui.fit(title, Ui.LABEL, rw - 110), RX + 10, LY + 10, Ui.DIM);
		if (shown) {
			copies(g, mx, my);
			if (ownColour(db, selected) && current() == null) looks(g, mx, my);
		}
		int py = pickY();
		if (shown && view3d && Figure.available()) Figure.draw(g, worn(), RX + 10, py, RX + rw - 10, figureBottom());
		else for (Pick p : picks) {
			pick(g, p, RX + 10, py, mx, my);
			py += PICK_H;
		}
		if (pool.isEmpty() && !CUSTOM.equals(tab)) Ui.wrap(g, "No free " + db.label + " piece in your collection", Ui.SMALL, RX + rw / 2f, LY + lh / 2f, rw - 20, Ui.ACCENT);
	}

	static int colour(State s) {
		return switch (s) {
			case COMPLETE -> COMPLETE;
			case COMPLETABLE -> COMPLETABLE;
			case PENDING -> PENDING;
			default -> Ui.DIM;
		};
	}

	/** A set row's right end: a green check (complete), an orange "!" (to build), a red "2/4" (saved, in progress), else your pieces of it. */
	private void marker(GuiGraphicsExtractor g, ArmorSet s, State st, int right, int y) {
		switch (st) {
			case COMPLETE -> Ui.check(g, right - 8, y + 3.5f, 1, COMPLETE);
			case COMPLETABLE -> Ui.textMiddle(g, Ui.t("!", Ui.BOLD), right - 4, y + 6.5f, COMPLETABLE);
			case PENDING -> {
				Saved sv = SavedSets.of(db, s.name()).getFirst();
				long have = sv.wanted().keySet().stream().filter(slot -> sv.pieces().get(slot) != null && Collection.has(sv.pieces().get(slot))).count();
				Ui.textRight(g, Ui.t(have + "/" + sv.wanted().size(), Ui.SMALL), right, y + 3, PENDING);
			}
			default -> {
				int mine = owned.getOrDefault(s.name(), List.of()).size();
				if (armour(db, s) && mine > 0) Ui.textRight(g, Ui.t(String.valueOf(mine), Ui.SMALL), right, y + 3, Ui.SOFT);
			}
		}
	}

	/** The colour a slot wants: Bleached armour's own; a saved copy's; the look of the group shown; else the set's. */
	private String want(String slot) {
		if (armour(db, selected) && !db.colourChosen()) return dev.colorviewer.core.Classifier.BLEACHED_HEX;
		Saved c = current();
		if (c != null && c.wanted().containsKey(slot)) return c.wanted().get(slot);
		if (ownColour(db, selected)) return combo() == null ? "000000" : combo().hex();
		return selected.slotHex().get(slot);
	}

	/**
	 * The copies of the set: 1, 2… saved (outlined green when complete, red while in progress), then "+" for another one;
	 * right of them, the name of the copy shown (in a field, once saved) or the name it will be saved under.
	 */
	private void copies(GuiGraphicsExtractor g, int mx, int my) {
		int y = LY + 28;
		Ui.text(g, Ui.t("SETS", Ui.LABEL), RX + 10, y + 4, Ui.DIM);
		List<Saved> s = slots();
		int at = slot(), first = firstCopy();
		for (int i = first; i < Math.min(s.size() + 1, first + copyCount()); i++) {
			float x = RX + 56 + (i - first) * 18;
			boolean on = i == at, over = mx >= x && mx < x + 16 && my >= y && my < y + 14, made = i == s.size();
			int edge = on ? Ui.ACCENT_EDGE : made ? Ui.FIELD_EDGE : SavedSets.complete(s.get(i)) ? Ui.GOOD_EDGE : Ui.BAD_EDGE;
			Ui.panel(g, x, y, 16, 14, 3, on ? Ui.ACCENT_SOFT : over ? Ui.GHOST_HOVER : Ui.GHOST, edge);
			if (made && !on) Ui.icon(g, "+", x + 8, y + 7, over ? Ui.ACCENT : Ui.SOFT);
			else Ui.textMiddle(g, Ui.t(String.valueOf(i + 1), Ui.LABEL), x + 8, y + 7, on ? Ui.TEXT : Ui.SOFT);
		}
		if (nameBox != null) Ui.panel(g, RX + rw() - 148, y - 1, 120, 16, 4, Ui.FIELD, nameBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		else {
			String n = draftName(), as = n.startsWith(selected.name() + " · ") ? n.substring(selected.name().length() + 3) : n;
			Ui.textRight(g, Ui.fit("saves as " + as, Ui.SMALL, 150), RX + rw() - 10, y + 4, Ui.DIM);
		}
	}

	/** How many copies fit in their row, and the first shown (the row follows the one shown). */
	private int copyCount() {
		return (rw() - 56 - 152) / 18;
	}

	private int firstCopy() {
		return Math.clamp(slot() - copyCount() / 2, 0, Math.max(0, slots().size() + 1 - copyCount()));
	}

	/** Armour in a colour of its own: its groups of looks (each one's colour), the one shown outlined; a click shows another. */
	private void looks(GuiGraphicsExtractor g, int mx, int my) {
		int y = LY + 46;
		Ui.text(g, Ui.t("LOOKS", Ui.LABEL), RX + 10, y + 4, Ui.DIM);
		if (combos.isEmpty()) {
			Ui.text(g, Ui.t("none of its pieces scanned", Ui.SMALL), RX + 56, y + 4, Ui.HINT);
			return;
		}
		int at = combos.indexOf(combo());
		for (int i = 0; i < Math.min(combos.size(), lookCount()); i++) {
			float x = RX + 56 + i * 16;
			boolean over = mx >= x && mx < x + 14 && my >= y && my < y + 14;
			if (i == at || over) Ui.round(g, x - 1.5f, y - 1.5f, 17, 17, 3, i == at ? Ui.ACCENT : Ui.SOFT);
			Ui.swatch(g, x, y, 14, 14, combos.get(i).hex());
		}
		Combo c = combo();
		Ui.textRight(g, Ui.t(String.format(Locale.ROOT, "%d/%d · spread ΔE %.1f", c.pieces().size(), selected.slotHex().size(), c.spread()), Ui.SMALL),
			RX + rw() - 10, y + 4, c.pieces().size() == selected.slotHex().size() && c.spread() <= FIXED_DE ? Ui.GOOD_TEXT : Ui.MUTED);
	}

	private int lookCount() {
		return (rw() - 56 - 110) / 16;
	}

		private void drawEditor(GuiGraphicsExtractor g) {
		Ui.text(g, Ui.t("NEW " + db.label.toUpperCase(Locale.ROOT) + " CUSTOM SET", Ui.LABEL), RX + 10, LY + 10, Ui.DIM);
		Ui.panel(g, RX + 10, LY + 28, rw() - 40, 16, 4, Ui.FIELD, Ui.FIELD_EDGE);
		if (draftName.isEmpty()) Ui.text(g, Ui.t("Its name", Ui.SMALL), RX + 14, LY + 32, Ui.HINT);
		for (int j = 0; j < 4; j++) {
			int y = LY + 58 + j * 24;
			Ui.text(g, Ui.t(Catalog.SLOTS.get(j).charAt(0) + Catalog.SLOTS.get(j).substring(1).toLowerCase(Locale.ROOT), Ui.SMALL), RX + 10, y + 4, Ui.SOFT);
			Ui.panel(g, RX + 76, y, 64, 16, 4, Ui.FIELD, Ui.FIELD_EDGE);
			Ui.text(g, Ui.t("#", Ui.BOLD), RX + 81, y + 4, Ui.DIM);
			if (DRAFT[j].matches("[0-9A-Fa-f]{6}")) Ui.swatch(g, RX + 146, y, 16, 16, DRAFT[j]);
			else Ui.text(g, Ui.t(DRAFT[j].isEmpty() ? "no " + Catalog.SLOTS.get(j).toLowerCase(Locale.ROOT) : "6 hex digits", Ui.SMALL), RX + 146, y + 4, Ui.HINT);
		}
	}

	/** The max ΔE, shared by the set builder and the fade builder: its name and value (Seymour: with the tier) at (x, y), its slider right of them. */
	static void maxDe(GuiGraphicsExtractor g, int x, int y, int mx, int my, boolean held) {
		maxDe(g, x, y, mx, my, held, true);
	}

	static void maxDe(GuiGraphicsExtractor g, int x, int y, int mx, int my, boolean held, boolean tiers) {
		double max = ColorViewer.config.builderMaxDe;
		Grade.Tier t = Grade.tier(max, Grade.LIMITS);
		Ui.text(g, Ui.t("Max ΔE", Ui.BOLD), x, y, Ui.TEXT);
		if (tiers) Ui.text(g, Ui.t(format(max) + " (" + (t == Grade.Tier.PERFECT ? "PERFECT" : t.name()) + ")", Ui.BOLD), x, y + 12, Card.tierRgb(t, false));
		else Ui.text(g, Ui.t(format(max), Ui.BOLD), x, y + 12, Ui.ACCENT); // tiers are Seymour's only
		Ui.slider(g, x + 70, y + 2, SL_W, MAX_DE, Double.NaN, Math.min(max, MAX_DE), mx, my, held);
	}

	/** The max ΔE under the mouse on the slider of {@link #maxDe} drawn at x; whether it changed. */
	static boolean setMaxDe(double mx, int x) {
		double v = Ui.sliderValue(mx, x + 70, SL_W, MAX_DE);
		if (v == ColorViewer.config.builderMaxDe) return false;
		ColorViewer.config.builderMaxDe = v;
		ColorViewer.config.save();
		return true;
	}

	private int tileW() {
		return (pw - 28 - GAP * (COLS - 1)) / COLS;
	}

	private int tileH() {
		int rows = Math.max(3, (tabs(db).size() + COLS - 1) / COLS);
		return (ph - LY - 10 - GAP * (rows - 1)) / rows;
	}

	private int tileAt(double x, double y) {
		List<String> tabs = tabs(db);
		for (int i = 0; i < tabs.size(); i++) {
			int tx = LX + i % COLS * (tileW() + GAP), ty = LY + i / COLS * (tileH() + GAP);
			if (x >= tx && x < tx + tileW() && y >= ty && y < ty + tileH()) return i;
		}
		return -1;
	}

	/** The categories: their name, how many sets, a piece in one of their colours, and at the top right how many are complete, to build and in progress. */
	private void tiles(GuiGraphicsExtractor g, int mx, int my, Set<ArmorSet> ready) {
		List<String> tabs = tabs(db);
		int over = tileAt(mx, my), w = tileW(), h = tileH();
		for (int i = 0; i < tabs.size(); i++) {
			String c = tabs.get(i);
			int x = LX + i % COLS * (w + GAP), y = LY + i / COLS * (h + GAP);
			boolean on = i == over;
			Ui.panel(g, x, y, w, h, 9, on ? Ui.ROW_HOVER : Ui.CARD, on ? Ui.ACCENT_EDGE : Ui.CARD_EDGE);
			if (on) Ui.accent(g, x + 1, y + 1, w - 2, 3);
			List<ArmorSet> sets = setsOf(db, c);
			String hex = CUSTOM.equals(c) ? "FF8A1F" : sets.isEmpty() ? null : sets.get(sets.size() / 2).slotHex().values().iterator().next();
			Ui.hexagon(g, x + w / 2f, y + h / 2f - 12, 15, on ? Ui.ACCENT_SOFT : Ui.GHOST);
			Ui.item(g, Ui.leather(1, hex), x + w / 2f - 8, y + h / 2f - 20, 1);
			Ui.textCenter(g, Ui.fit(c, Ui.BOLD, w - 8), x + w / 2f, y + h / 2f + 8, on ? Ui.TEXT : Ui.SOFT);
			Ui.textCenter(g, Ui.t(sets.size() + (sets.size() == 1 ? " set" : " sets"), Ui.SMALL), x + w / 2f, y + h / 2f + 19, Ui.DIM);
			Map<State, Long> by = sets.stream().collect(Collectors.groupingBy(s -> state(db, s, ready), () -> new EnumMap<>(State.class), Collectors.counting()));
			float right = x + w - 8;
			for (State st : new State[] {State.PENDING, State.COMPLETABLE, State.COMPLETE}) {
				long n = by.getOrDefault(st, 0L);
				if (n == 0) continue;
				Component t = Ui.t(String.valueOf(n), Ui.BOLD);
				Ui.textRight(g, t, Math.round(right), y + 7, colour(st));
				right -= Ui.width(t) + 4;
				if (st == State.COMPLETE) {
					Ui.check(g, right - 8, y + 8, 1, COMPLETE);
					right -= 12;
				}
			}
		}
	}

	private void row(GuiGraphicsExtractor g, int mx, int my, int y, boolean on) {
		// A row stops before the scroll bar: over it, the bar alone answers.
		boolean hover = mx >= LX + 2 && mx < LX + LW - ROW_END && my >= y && my < y + ROW;
		if (on) Ui.round(g, LX + 3, y, LW - ROW_END - 3, ROW, 3, Ui.ACCENT_SOFT);
		else if (hover) Ui.round(g, LX + 3, y, LW - ROW_END - 3, ROW, 3, Ui.ROW_HOVER);
	}

	/** The piece a slot of the set shown calls for: Seymour's of that slot, an armour set's own item, else the database and slot. */
	private String pieceName(String slot) {
		String s = slot.charAt(0) + slot.substring(1).toLowerCase(Locale.ROOT);
		if (db == Db.SEYMOUR) return Bounty.SEYMOUR_BY_SLOT.getOrDefault(slot, s);
		if (armour(db, selected)) {
			for (Item i : ColorViewer.catalog.items().values()) {
				ArmorSet o = ColorViewer.catalog.setOf(i.id());
				if (i.slot().equals(slot) && o != null && o.name().equals(selected.name())) return Catalog.shortName(i.name());
			}
		}
		return db.label + " " + s;
	}

	/** Where the Bounty buttons of a missing slot start: T0 / T1 / T2 for Seymour, a single "+" for the others (none for Bleached). */
	private int bountyX() {
		return db.tiers() ? tiersX() : tiersX() + 2 * BTN_STEP;
	}

	private void pick(GuiGraphicsExtractor g, Pick p, int x, int y, int mx, int my) {
		String slot = p.slot().charAt(0) + p.slot().substring(1).toLowerCase(Locale.ROOT);
		Ui.text(g, Ui.t(slot, Ui.SMALL), x, y + 9, Ui.DIM);
		String want = want(p.slot());
		Ui.swatch(g, x + 60, y + 6, 12, 12, want);
		int tiersX = tiersX();
		if (!close(db, p) && !(saved() && p.piece() != null)) {
			// Missing: the piece to look for, in the slot's colour, and the closest one you have if any.
			Ui.panel(g, x + 76, y + 6, 12, 12, 2, Ui.FIELD, Ui.FIELD_EDGE);
			boolean bleached = db == Db.BLEACHED;
			int textW = (bleached ? x + rw() - 20 : bountyX()) - 4 - (x + 92);
			Ui.text(g, Ui.fit(pieceName(p.slot()) + (bleached ? "" : "  #" + want), Ui.BODY, textW), x + 92, y + 2, Ui.BAD_TEXT);
			String sub = p.piece() == null || bleached ? "missing · none in your free " + db.label + " pieces" : String.format(Locale.ROOT, "missing · closest ΔE %.2f", p.dE());
			Ui.text(g, Ui.fit(sub, Ui.SMALL, textW), x + 92, y + 14, Ui.DIM);
			if (bleached) return;
			Bounty.Entry listed = Bounty.get(db, selected.name(), p.slot(), want);
			if (!db.tiers()) {
				// No tiers beyond Seymour: "+" puts the slot on the Bounty list (any piece within ΔE 5), again takes it off.
				int bx = bountyX(), by = y + 5;
				boolean over = mx >= bx && mx < bx + BTN_W && my >= by && my < by + 14;
				Ui.panel(g, bx, by, BTN_W, 14, 3, listed != null ? Ui.GOOD_BG : over ? Ui.ACCENT_SOFT : Ui.GHOST,
					listed != null ? Ui.GOOD_EDGE : over ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
				Ui.icon(g, listed != null ? "−" : "+", bx + BTN_W / 2f, by + 7, listed != null ? Ui.GOOD_TEXT : over ? Ui.ACCENT : Ui.SOFT);
				return;
			}
			for (int b = 0; b < 3; b++) {
				Grade.Tier t = Grade.Tier.values()[b + 1];
				int bx = tiersX + b * BTN_STEP, by = y + 5, c = Card.tierRgb(t, false);
				boolean on = listed != null && listed.wants(t), over = mx >= bx && mx < bx + BTN_W && my >= by && my < by + 14;
				Ui.panel(g, bx, by, BTN_W, 14, 3, on ? Ui.soft(c) : over ? Ui.ACCENT_SOFT : Ui.GHOST, on ? Ui.edge(c) : over ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
				Ui.textMiddle(g, Ui.t(t.name(), Ui.LABEL), bx + BTN_W / 2f, by + 7, on ? c : over ? Ui.ACCENT : Ui.SOFT);
			}
			return;
		}
		Ui.swatch(g, x + 76, y + 6, 12, 12, p.piece().hex());
		Ui.text(g, Ui.fit(p.piece().name(), Ui.BODY, rw() - 112), x + 92, y + 2, Ui.TEXT);
		int cx = x + 92;
		if (db.tiers()) {
			// Seymour's tags (PERFECT, T0…): the other kinds have none.
			Grade.Tier tier = Grade.tier(p.dE(), Grade.LIMITS);
			int c = Card.tierRgb(tier, false);
			cx += Ui.chip(g, tier == Grade.Tier.PERFECT ? "PERFECT" : tier.name(), cx, y + 12, c, Ui.soft(c), Ui.edge(c)) + 4;
		}
		if (Card.shows(p.piece().clean())) cx += Card.cleanChip(g, p.piece().clean(), cx, y + 12) + 4; // beyond Seymour: how clean
		if (!armour(db, selected) || db.colourChosen()) {
			String d = String.format(Locale.ROOT, "ΔE %.2f", p.dE());
			Ui.text(g, Ui.t(d, Ui.SMALL), cx, y + 14, Ui.MUTED);
			cx += Ui.width(Ui.t(d, Ui.SMALL)) + 6;
		}
		Ui.text(g, Ui.fit("· " + p.piece().where(), Ui.SMALL, x + rw() - 20 - cx), cx, y + 14, Ui.DIM);
	}

	@Override
	protected boolean dragged(double x, double y) {
		if (turning) {
			Figure.turn(x - turnX);
			turnX = x;
			return true;
		}
		return false;
	}

	/** The 3D view: on the set shown, instead of its pieces' rows; turned by dragging it. */
	static boolean view3d;
	private boolean turning;
	private double turnX;

	private int figureBottom() {
		return LY + lh() - 30;
	}

	/** The set worn, helmet to boots: your piece's colour, else the one wanted; null for a slot the set has not. */
	private List<String> worn() {
		List<String> out = new ArrayList<>(java.util.Collections.nCopies(4, (String) null));
		for (Pick p : picks) {
			boolean have = db != Db.BLEACHED && (close(db, p) || saved() && p.piece() != null); // Bleached: no colour of its own, the plain leather's
			out.set(Catalog.SLOTS.indexOf(p.slot()), have ? p.piece().hex() : want(p.slot()));
		}
		return out;
	}

	@Override
	protected boolean clicked(double x, double y) {
		confirmBest = turning = false;
		if (view3d && shown() && Figure.available() && x >= RX + 10 && x < RX + rw() - 10 && y >= pickY() && y < figureBottom()) {
			turning = true;
			turnX = x;
			return true;
		}
		if (tab == null) {
			int i = tileAt(x, y);
			if (i < 0) return false;
			tab = tabs(db).get(i);
			scroll = 0;
			rebuildWidgets();
			return true;
		}
		// Another copy of the set: a saved one, or "+" for a new one.
		if (shown() && y >= LY + 28 && y < LY + 42 && x >= RX + 56) {
			int i = firstCopy() + (int) Math.floor((x - RX - 56) / 18);
			if (i <= slots().size() && i < firstCopy() + copyCount() && (x - RX - 56) % 18 < 16) {
				slotAt.put(slotKey(), i);
				rebuildWidgets();
				return true;
			}
		}
		// Another group of looks, for the copy being made.
		if (ownColour(db, selected) && shown() && current() == null && y >= LY + 46 && y < LY + 60 && x >= RX + 56) {
			int i = (int) Math.floor((x - RX - 56) / 16);
			if (i < Math.min(combos.size(), lookCount())) {
				group.put(selected.name(), i);
				rebuildWidgets();
				return true;
			}
		}
		// T0 / T1 / T2 of a missing Seymour slot: add or remove that wanted tier on the Bounty list (several can be on); "+" for the others.
		int tiersX = tiersX(), py = pickY();
		if (x >= tiersX && x < tiersX + 3 * BTN_STEP && y >= py && shown() && db != Db.BLEACHED) {
			int i = (int) ((y - py) / PICK_H), b = (int) ((x - tiersX) / BTN_STEP);
			double ry = y - py - i * PICK_H;
			if (i < picks.size() && ry >= 5 && ry < 19 && x - tiersX - b * BTN_STEP < BTN_W && !close(db, picks.get(i)) && !(saved() && picks.get(i).piece() != null)
				&& (db.tiers() || b == 2)) {
				Pick p = picks.get(i);
				if (db.tiers()) Bounty.toggle(db, selected.name(), p.slot(), pieceName(p.slot()), want(p.slot()), Grade.Tier.values()[b + 1]);
				else Bounty.toggleAny(db, selected.name(), p.slot(), pieceName(p.slot()), want(p.slot()));
				return true;
			}
		}
		if (x < LX || x >= LX + LW - ROW_END || y < LY + 4 || y > LY + lh()) return false;
		int i = scroll + (int) ((y - LY - 4) / ROW), off = offset();
		List<ArmorSet> list = list();
		if (i >= list.size() + off) return false;
		creating = i < off;
		if (!creating) selected = list.get(i - off);
		rebuildWidgets(); // its own buttons and fields
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		if (tab == null || x < LX || x > LX + LW || y < LY || y > LY + lh()) return false;
		int size = list().size() + offset(), rows = (lh() - 8) / ROW;
		scroll = Math.max(0, Math.min(Math.max(0, size - rows), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
