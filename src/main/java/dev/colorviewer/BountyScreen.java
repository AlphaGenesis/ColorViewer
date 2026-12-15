package dev.colorviewer;

import dev.colorviewer.core.Sort;
import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.Sheet;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * List › Wanted: every piece you hunt, in one list: those you added (T0 / T1 / T2 or "+" in the set builder, the fade
 * builder) and the empty slots of your saved sets no entry covers yet. Each row is edited in place: its hex (a set's slot:
 * the colour the set wants), its tiers (on a set's slot: they add it as an entry), "×" (an entry goes; a set's slot is
 * dropped from the set); a click elsewhere selects it. Export (the toolbar: the rows shown; the selection bar: those
 * selected) copies them for Google Sheets or writes them as text.
 */
final class BountyScreen extends PanelScreen {
	/**
	 * A list: its card from HEAD_Y (its columns' names, a line), its rows from LY, its counts at its foot; the search field SEARCH_W
	 * wide in the toolbar. A row ends at pw - ROW_END, just after its "×": the scroll bar's right of it is its own.
	 */
	static final int ROW = 16, LX = 14, HEAD_Y = TOP, LY = TOP + 20, SEARCH_W = 136, ROW_END = 25;
	/** A row's hex, a click edits it there; Seymour's tier toggles after it; where it comes from. */
	static final int HEX_X = LX + 156, HEX_W = 52, TIERS_X = LX + 214, FROM_X = LX + 270, BTN_W = 13, BTN_STEP = 15;
	private static final String[] HEADS = {"PIECE", "HEX", "", "FROM"}; // the tiers' own: a toggle each
	private static final int[] HEAD_X = {LX + 24, HEX_X, TIERS_X, FROM_X};
	/** The database shown, null for all of them. */
	static Db only;
	/** The slots of a piece, helmet to boots: the order Sort · Piece goes in. */
	static final List<String> SLOTS = dev.colorviewer.core.Catalog.SLOTS;
	/** The slots shown (Filter ▾). */
	static final Set<String> slots = new java.util.LinkedHashSet<>(SLOTS);
	/** The order: newest first, or by a column (its name clicked): the piece (helmet to boots), the hex (by AxBxCx), where from (A to Z). */
	static final Sort SORT = new Sort();
	private static final boolean[] SORTABLE = {true, true, false, true};
	/** The rows picked, for the selection bar's exports. */
	static final Set<Row> selected = new java.util.HashSet<>();
	private int scroll;
	private EditBox search;

	BountyScreen() {
		super("ColorViewer · Missing");
	}

	@Override
	protected int section() {
		return 2;
	}

	@Override
	protected int sub() {
		return 0;
	}


	private int rows() {
		return visible(this);
	}

	/** How many rows a list shows: down to its foot, or above the selection bar while it shows. */
	static int visible(PanelScreen s) {
		return ((s.barShown() ? SelectionBar.top(s.ph) - 2 : FOOT_Y - 8) - LY) / ROW;
	}

	/**
	 * A list's card, its columns' names (at xs) over a line, its foot under another; box ≥ 0: a box at the left for every row
	 * shown (0 none, 1 all, 2 some).
	 */
	static void listFrame(GuiGraphicsExtractor g, PanelScreen s, String[] heads, int[] xs, int box) {
		listFrame(g, s, heads, xs, box, new boolean[heads.length], new Sort(), "", 0, 0);
	}

	/** The same, its columns' names clicked to sort it (sortable ones; own: the list's own order, said on hover). */
	static void listFrame(GuiGraphicsExtractor g, PanelScreen s, String[] heads, int[] xs, int box, boolean[] sortable, Sort sort, String own, int mx, int my) {
		Ui.panel(g, LX, HEAD_Y, s.pw - 28, s.ph - 10 - HEAD_Y, 9, Ui.CARD, Ui.CARD_EDGE);
		if (box >= 0) Dropdown.box(g, LX + 8, HEAD_Y + 5, box);
		heads(g, heads, xs, sortable, sort, own, mx, my);
		Ui.hline(g, LX + 6, LY - 3, s.pw - 40, Ui.CARD_EDGE);
		Ui.hline(g, LX + 6, FOOT_Y - 6, s.pw - 40, Ui.CARD_EDGE);
	}

	/** Whether (x, y) is on a row of a list: from its left to just after its "×", not on the scroll bar. */
	static boolean onRow(int pw, double x) {
		return x >= LX && x < pw - ROW_END;
	}

	/** Whether (x, y) is on the box of {@link #listFrame} ticking every row. */
	static boolean overAll(double x, double y) {
		return x >= LX + 3 && x < LX + 23 && y >= HEAD_Y + 1 && y < LY - 3;
	}

	/** A box's state for n rows of shown ticked. */
	static int boxState(long n, int shown) {
		return n == 0 ? 0 : n >= shown ? 1 : 2;
	}

	/** A row's background: the accent when ticked, lighter under the mouse; its box. */
	static void rowBack(GuiGraphicsExtractor g, PanelScreen s, int y, boolean ticked, int mx, int my) {
		if (ticked) Ui.round(g, LX + 3, y, s.pw - ROW_END - LX - 3, ROW, 6, Ui.alpha(Ui.ACCENT, 0.16f));
		else if (onRow(s.pw, mx) && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, s.pw - ROW_END - LX - 3, ROW, 6, Ui.ROW_HOVER);
		Dropdown.box(g, LX + 8, y + 3, ticked ? 1 : 0);
	}

	/** A row: an entry you added, or a saved set's empty slot no entry covers (exactly one of the two). */
	record Row(Bounty.Entry entry, SavedSets.Hole hole) {
		String hex() {
			return entry != null ? entry.hex() : hole.hex();
		}

		Db db() {
			return entry != null ? entry.db() : hole.set().db();
		}

		String set() {
			return entry != null ? entry.set() : hole.set().name();
		}

		String slot() {
			return entry != null ? entry.slot() : hole.slot();
		}

		/** When it was added: its entry, else its saved set. */
		long at() {
			return entry != null ? entry.at() : hole.set().at();
		}

		String piece() {
			if (entry != null) return entry.piece();
			String s = slot().charAt(0) + slot().substring(1).toLowerCase(Locale.ROOT);
			return db() == Db.SEYMOUR ? Bounty.SEYMOUR_BY_SLOT.getOrDefault(slot(), s) : db().label + " " + s;
		}

		boolean wants(Tier t) {
			return entry != null && entry.wants(t);
		}
	}

	/** Every row: your entries, then your saved sets' empty slots that no entry covers. */
	static List<Row> rows(Db only) {
		List<Row> out = new java.util.ArrayList<>();
		Bounty.all().stream().filter(e -> only == null || e.db() == only).forEach(e -> out.add(new Row(e, null)));
		SavedSets.holes().stream().filter(h -> (only == null || h.set().db() == only) && Bounty.get(h.set().db(), h.set().name(), h.slot(), h.hex()) == null)
			.forEach(h -> out.add(new Row(null, h)));
		return out;
	}

	/** The row whose hex is being typed in its place, or null. */
	private Row editing;
	private EditBox hexBox;

	@Override
	protected void build() {
		hexBox = null;
		search = addRenderableWidget(search(s -> scroll = 0));
		pieceChecks(dbDrop(this, LX + SEARCH_W + 6, () -> only, d -> only = d, () -> slots.size() < 4), slots,
			slot -> rows(only).stream().filter(r -> r.slot().equals(slot)).count());
		if (editing != null) {
			// A whole hex typed is kept at once: an entry's own; a set's slot, the colour the set wants there.
			hexBox = hexField(this, editing.hex(), s -> {
				String h = s.toUpperCase(Locale.ROOT);
				if (!h.matches("[0-9A-F]{6}") || h.equals(editing.hex())) return;
				if (editing.hole() != null) {
					SavedSets.Hole o = editing.hole();
					editing = new Row(null, new SavedSets.Hole(SavedSets.setWanted(o.set(), o.slot(), h), o.slot(), h));
					return;
				}
				Bounty.Entry e = editing.entry(), changed = new Bounty.Entry(e.set(), e.slot(), e.piece(), h, e.tiers(), e.at(), e.db());
				Bounty.replace(e, changed);
				// The saved set it stands for wants the new colour too, or its old one would come back as a row.
				Config.Saved set = SavedSets.get(e.db(), e.set());
				if (set != null && e.hex().equals(set.wanted().get(e.slot()))) SavedSets.setWanted(set, e.slot(), h);
				editing = new Row(changed, null);
			});
			return;
		}
		// The toolbar's right: Clear added, then Export (the rows shown); the selection bar exports those ticked.
		exportDrop(this, () -> export(true, list()), () -> export(false, list()));
		addRenderableWidget(new TextButton(RIGHT - 84 - 6 - 84, TOOL_Y, 84, 20, "Clear added", Look.GHOST, null, () -> {
			Bounty.clear();
			scroll = 0;
		}));
		bar(new SelectionBar(() -> picked().size(), selected::clear).action("Copy for Sheets", "copy", () -> export(true, picked()))
			.action("Save as text", "save", () -> export(false, picked())).action("Remove", "close", () -> {
				List<Row> rows = picked();
				rows.forEach(BountyScreen::remove);
				scroll = 0;
				toast("Removed " + rows.size() + (rows.size() == 1 ? " piece" : " pieces"));
			}));
	}

	/** Takes a row off the list: its entry removed, or its saved set no longer wanting that slot. */
	private static void remove(Row r) {
		selected.remove(r);
		if (r.entry() != null) Bounty.remove(r.entry());
		else SavedSets.setWanted(SavedSets.get(r.hole().set().db(), r.hole().set().name()), r.slot(), null); // the set as it is now: a row before may have changed it
	}

	@Override
	protected void changed() {
		scroll = 0;
	}

	/** Export ▾ at the toolbar's right: copy for Google Sheets, or save as text. */
	static Dropdown exportDrop(PanelScreen s, Runnable sheet, Runnable text) {
		return s.drop(new Dropdown(RIGHT - 84, TOOL_Y, 84, "download", () -> "Export", true)).width(196)
			.action("Copy for Google Sheets", "Coloured: paste it with Ctrl+V", sheet).action("Save as text", "For the Seymour café, in exports/", text);
	}

	/** Where an export went, shown as a toast: the clipboard, or its file (null: it could not be written). */
	static void exported(boolean sheet, String file) {
		toast(sheet ? "Copied: paste it in Google Sheets" : file == null ? "Could not write the file" : "Saved to exports/" + file);
	}

	/** The rows selected among those shown. */
	private List<Row> picked() {
		return list().stream().filter(selected::contains).toList();
	}

	/** Exports rows: copied as a sheet, else the same lines without their header written to missing-profile.txt. */
	private void export(boolean sheet, List<Row> rows) {
		List<List<Sheet.Cell>> cells = sheetRows(rows);
		if (sheet) Exports.copy(cells);
		exported(sheet, sheet ? null : Exports.write("missing", Sheet.tsv(cells.subList(1, cells.size())) + "\n"));
	}

	/** The export, a row per piece under its columns' names: the piece, its hex and AxBxCx on its colour ("Boots", "#EABAFA - ExBxFx"). */
	static List<List<Sheet.Cell>> sheetRows(List<Row> rows) {
		List<List<Sheet.Cell>> out = new java.util.ArrayList<>();
		out.add(List.of(Sheet.Cell.of("Piece"), Sheet.Cell.of("Hex")));
		for (Row r : rows) out.add(List.of(Sheet.Cell.of(r.slot().charAt(0) + r.slot().substring(1).toLowerCase(Locale.ROOT)), Sheet.hex(r.hex())));
		return out;
	}

	/** Edits a row's hex in its place, or stops (null). */
	private void edit(Row r) {
		editing = r;
		rebuildWidgets();
	}

	/** A row's hex field (its place set each frame by {@link #placeHex}), focused. */
	static EditBox hexField(PanelScreen s, String value, java.util.function.Consumer<String> onChange) {
		EditBox b = new EditBox(net.minecraft.client.Minecraft.getInstance().font, HEX_X + 8, 0, HEX_W - 10, 10, Component.literal("hex"));
		b.setBordered(false);
		b.setMaxLength(6);
		b.setTextColor(Ui.TEXT);
		b.setValue(value);
		b.setResponder(onChange);
		s.add(b);
		s.setFocused(b);
		return b;
	}

	/** The hex field on its row (row -1: scrolled out of sight), with its frame and "#". */
	static void placeHex(GuiGraphicsExtractor g, EditBox box, int row) {
		box.visible = row >= 0;
		if (row < 0) return;
		int y = LY + row * ROW;
		box.setPosition(HEX_X + 8, y + 4);
		Ui.panel(g, HEX_X - 2, y + 1, HEX_W, 14, 3, Ui.FIELD, Ui.ACCENT_EDGE);
		Ui.text(g, Ui.t("#", Ui.BOLD), HEX_X + 1, y + 4, Ui.DIM);
	}

	/** A row's hex, brighter under the mouse: a click edits it. */
	static void drawHex(GuiGraphicsExtractor g, String hex, int y, int mx, int my) {
		boolean over = mx >= HEX_X - 2 && mx < HEX_X - 2 + HEX_W && my >= y && my < y + ROW;
		if (over) Ui.round(g, HEX_X - 2, y + 1, HEX_W, 14, 3, Ui.GHOST_HOVER);
		Ui.text(g, Ui.t("#" + hex, Ui.BOLD), HEX_X, y + 4, over ? Ui.ACCENT : hexColor(hex));
	}

	static boolean overHex(double x) {
		return x >= HEX_X - 2 && x < HEX_X - 2 + HEX_W;
	}

	/** While a hex is typed, floating at the bottom: the named colours nearest to it (one click takes one). */
	static void drawNear(GuiGraphicsExtractor g, PanelScreen s, String hex, int mx, int my) {
		int y = s.ph - 30;
		Ui.panel(g, LX - 6, y - 4, 96 + 6 * 18 + 10, 26, 10, Ui.SOLID, Ui.ACCENT_EDGE);
		Ui.text(g, Ui.t("Colours near it", Ui.SMALL), LX, y + 5, Ui.DIM);
		List<String> near = nearHexes(hex);
		for (int i = 0; i < near.size(); i++) {
			float x = LX + 96 + i * 18;
			if (mx >= x && mx < x + 16 && my >= y + 1 && my < y + 17) Ui.round(g, x - 1, y, 18, 18, 3, Ui.ACCENT);
			Ui.swatch(g, x, y + 1, 16, 16, near.get(i));
		}
	}

	/** The named colour under (x, y) in the footer's suggestions, or null. */
	static String nearAt(PanelScreen s, double x, double y, String hex) {
		List<String> near = nearHexes(hex);
		int i = (int) Math.floor((x - LX - 96) / 18);
		return y >= s.ph - 29 && y < s.ph - 13 && x >= LX + 96 && i < near.size() ? near.get(i) : null;
	}

	/** The hexes of the six named colours (pure colours, dyes, armour…) nearest to hex. */
	static List<String> nearHexes(String hex) {
		if (hex == null || !hex.matches("[0-9A-F]{6}")) return List.of();
		return ColorViewer.catalog.targets().stream().filter(t -> t.source() != dev.colorviewer.core.Target.Source.FADE).map(dev.colorviewer.core.Target::hex)
			.distinct().sorted(java.util.Comparator.comparingDouble(h -> dev.colorviewer.core.ColorMath.deltaE(hex, h))).limit(6).toList();
	}

	/** A tier toggle of a row: in its tier's colour when on. */
	static void tierButton(GuiGraphicsExtractor g, Tier t, boolean on, int bx, int by, int mx, int my) {
		int c = Card.tierRgb(t, false);
		boolean over = mx >= bx && mx < bx + BTN_W && my >= by && my < by + 14;
		Ui.panel(g, bx, by, BTN_W, 14, 3, on ? Ui.soft(c) : over ? Ui.ACCENT_SOFT : Ui.GHOST, on ? Ui.edge(c) : over ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		Ui.textMiddle(g, Ui.t(t.name(), Ui.LABEL), bx + BTN_W / 2f, by + 7, on ? c : over ? Ui.ACCENT : Ui.SOFT);
	}

	/** The T0 / T1 / T2 toggle (0 to 2) under x from x0, on a row's button height (ry from the row's top), or -1. */
	static int tierAt(double x, double ry, int x0) {
		int b = (int) Math.floor((x - x0) / BTN_STEP);
		return b >= 0 && b < 3 && x - x0 - b * BTN_STEP < BTN_W && ry >= 1 && ry < 15 ? b : -1;
	}

	/** A list's Filter ▾ width. */
	static final int FILTER_W = 96;

	/** The column whose name (sortable) is under (x, y) on a list's head, or -1. */
	static int headAt(String[] heads, int[] xs, boolean[] sortable, double x, double y) {
		if (y < HEAD_Y + 2 || y >= LY - 3) return -1;
		for (int i = 0; i < heads.length; i++)
			if (sortable[i] && !heads[i].isEmpty() && x >= xs[i] - 1 && x < xs[i] + Ui.width(Ui.t(heads[i], Ui.LABEL)) + 12) return i;
		return -1;
	}

	/** Its columns' names over a list, those that sort brighter under the mouse, the one it is sorted by with its arrow. */
	static void heads(GuiGraphicsExtractor g, String[] heads, int[] xs, boolean[] sortable, Sort sort, String own, int mx, int my) {
		int over = headAt(heads, xs, sortable, mx, my);
		for (int i = 0; i < heads.length; i++) {
			boolean on = sort.col == i;
			if (i == over) Ui.round(g, xs[i] - 3, HEAD_Y + 3, Ui.width(Ui.t(heads[i], Ui.LABEL)) + (on ? 15 : 6), 13, 4, Ui.ROW_HOVER);
			Ui.text(g, Ui.t(heads[i], Ui.LABEL), xs[i], HEAD_Y + 6, on ? Ui.ACCENT : i == over ? Ui.TEXT : Ui.DIM);
			if (on) Ui.icon(g, sort.desc ? "▾" : "▴", xs[i] + Ui.width(Ui.t(heads[i], Ui.LABEL)) + 5, HEAD_Y + 9.5f, Ui.ACCENT);
			if (i == over) Ui.hover = !on ? "Sort by this column" : !sort.desc ? "Click: reversed" : "Click: " + own + " again";
		}
	}

	/**
	 * A list's Filter ▾ in the toolbar at x, its database first: All, then each one; its label the database shown, or
	 * "Filtered" while {@code more} (what the caller adds under it) hides some too.
	 */
	static Dropdown dbDrop(PanelScreen s, int x, java.util.function.Supplier<Db> get, java.util.function.Consumer<Db> set, java.util.function.BooleanSupplier more) {
		Dropdown d = s.drop(new Dropdown(x, TOOL_Y, FILTER_W, "filter", () -> more.getAsBoolean() ? "Filtered" : get.get() == null ? "All" : get.get().label, false)).width(170);
		d.head("Database").radio("All", null, () -> get.get() == null, () -> set.accept(null));
		for (Db db : Db.values()) d.radio(db.label, null, () -> get.get() == db, () -> set.accept(db));
		return d;
	}

	/** Under a Filter ▾, the pieces shown: a check per slot, with how many rows it has. */
	static void pieceChecks(Dropdown d, Set<String> shown, java.util.function.ToLongFunction<String> count) {
		d.head("Pieces");
		for (String slot : SLOTS) d.check(slot.charAt(0) + slot.substring(1).toLowerCase(Locale.ROOT), () -> String.valueOf(count.applyAsLong(slot)), 0,
			() -> shown.contains(slot), () -> {
				if (!shown.remove(slot)) shown.add(slot);
			});
	}



	/** The search field of a list (Missing, collection), at the top left; {@code onChange} sees each new query. */
	static EditBox search(java.util.function.Consumer<String> onChange) {
		EditBox b = new EditBox(net.minecraft.client.Minecraft.getInstance().font, LX + 22, TOOL_Y + 6, SEARCH_W - 30, 10, Component.literal("search"));
		b.setBordered(false);
		b.setMaxLength(32);
		b.setTextColor(Ui.TEXT);
		b.setHint(Component.literal("Hex, word, name…").withStyle(st -> st.withColor(Ui.DIM)));
		b.setResponder(onChange);
		return b;
	}

	/** Draws the search field's frame and magnifier. */
	static void searchFrame(GuiGraphicsExtractor g, EditBox b) {
		Ui.panel(g, LX, TOOL_Y, SEARCH_W, 20, 8, Ui.FIELD, b.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		int c = b.isFocused() ? Ui.ACCENT : Ui.MUTED;
		Ui.circle(g, LX + 10, TOOL_Y + 9, 3.5f, c); // the lens: a ring, then the handle
		Ui.circle(g, LX + 10, TOOL_Y + 9, 2, Ui.FIELD);
		Ui.round(g, LX + 12.5f, TOOL_Y + 11.5f, 1.5f, 1.5f, 0, c);
		Ui.round(g, LX + 13.5f, TOOL_Y + 12.5f, 1.5f, 1.5f, 0, c);
	}

	/**
	 * Whether a piece fits the search: its hex contains the query (an x stands for any character: CxCxCx) or the word it is, or its name
	 * does. An empty query fits everything.
	 */
	static boolean matches(String query, String hex, String name) {
		String q = query.strip().toUpperCase(Locale.ROOT).replace("#", "");
		if (q.isEmpty()) return true;
		if (q.matches("[0-9A-FX]{1,6}") && Pattern.compile(q.replace("X", "[0-9A-F]")).matcher(hex).find()) return true;
		if (HexPattern.holds(hex, q)) return true; // a word, fake ones too: DECADE in D3CAD3
		return name.toUpperCase(Locale.ROOT).contains(q);
	}

	/** A hex in a list: green when it has a word, in the patterns' colour when it has one of them too. */
	static int hexColor(String hex) {
		return HexPattern.word(hex) == null ? Ui.SOFT : HexPattern.pattern(hex) == null ? Ui.GOOD : Ui.PATTERN;
	}

	List<Row> list() {
		java.util.Comparator<Row> slot = java.util.Comparator.comparingInt(r -> SLOTS.indexOf(r.slot()));
		return SORT.sort(rows(only).stream().filter(r -> slots.contains(r.slot()) && matches(search.getValue(), r.hex(), r.piece() + " " + r.set())),
			java.util.Comparator.comparingLong(Row::at).reversed().thenComparing(slot), c -> switch (c) {
				case 0 -> slot;
				case 1 -> java.util.Comparator.comparing((Row r) -> HexPattern.axbxcx(r.hex())).thenComparing(Row::hex);
				default -> java.util.Comparator.comparing(Row::set, String.CASE_INSENSITIVE_ORDER).thenComparing(slot);
			});
	}

	/** The rows the pieces in owned were worked out for, and the collection's size then: they are slow to work out each frame. */
	private static List<Row> ownedFor;
	private static int ownedSize = -1;
	private static boolean ownedCie76;
	private static java.util.Map<Row, dev.colorviewer.core.Piece> owned = java.util.Map.of();

	/** Of these rows, those a piece of your collection meets, each with its own piece (no piece goes to two rows). */
	static java.util.Map<Row, dev.colorviewer.core.Piece> owned(List<Row> rows) {
		if (rows.equals(ownedFor) && Collection.all().size() == ownedSize && ColorViewer.config.cie76 == ownedCie76) return owned;
		ownedCie76 = ColorViewer.config.cie76;
		Set<String> taken = new java.util.HashSet<>();
		java.util.Map<Row, dev.colorviewer.core.Piece> out = new java.util.HashMap<>();
		for (Row r : rows) {
			Set<String> used = SavedSets.used(r.db(), r.set());
			List<dev.colorviewer.core.Piece> can = Collection.all().stream().filter(p -> r.db().kinds.contains(p.kind()) && p.slot().equals(r.slot())
				&& (r.db() != Db.EXOTIC || r.entry() == null || p.name().equals(r.piece())) && !used.contains(p.uuid()) && !taken.contains(p.uuid())).toList();
			dev.colorviewer.core.Piece p = dev.colorviewer.core.ListMatch.owned(can, r.hex(), r.entry() != null ? r.entry().tiers() : null, ColorViewer.config.builderMaxDe);
			if (p == null) continue;
			out.put(r, p);
			taken.add(p.uuid());
		}
		ownedFor = rows;
		ownedSize = Collection.all().size();
		return owned = out;
	}

	/** The rows shown that you have a piece for leave the list: a saved set's slot gets the piece, an entry goes. */
	private void takeOwned() {
		var found = owned(list());
		found.forEach((r, p) -> {
			Config.Saved s = SavedSets.get(r.db(), r.set());
			if (s != null && r.hex().equals(s.wanted().get(r.slot()))) SavedSets.fill(s, r.slot(), p.uuid());
			if (r.entry() != null) Bounty.remove(r.entry());
			selected.remove(r);
		});
		scroll = 0;
		toast(found.size() + (found.size() == 1 ? " piece" : " pieces") + " taken off: you have them");
	}

	/** At the list's foot, left: how many rows shown you have a piece for, and the link that takes them off. */
	private static final String TAKE = "Take them off";

	int takeX(int n) {
		return LX + 10 + Ui.width(Ui.t(n + " already in your collection · ", Ui.SMALL));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		List<Row> list = list();
		var mine = owned(list);
		int all = rows(null).size();
		frame(g);
		if (!mine.isEmpty() && !barShown()) {
			String n = mine.size() + " already in your collection · ";
			Ui.text(g, Ui.t(n, Ui.SMALL), LX + 10, FOOT_Y, Ui.DIM);
			int tx = takeX(mine.size());
			boolean over = mx >= tx && mx < tx + Ui.width(Ui.t(TAKE, Ui.SMALL)) && my >= FOOT_Y - 3 && my < FOOT_Y + 9;
			Ui.text(g, Ui.t(TAKE, Ui.SMALL), tx, FOOT_Y, over ? Ui.TEXT : Ui.ACCENT);
			if (over) Ui.hover = "Your saved sets get the piece in that slot; the pieces you added leave the list";
		}
		searchFrame(g, search);
		listFrame(g, this, HEADS, HEAD_X, boxState(picked().size(), list.size()), SORTABLE, SORT, "newest first", mx, my);
		Ui.textRight(g, Ui.t("click a hex or tier to edit it", Ui.SMALL), pw - ROW_END, HEAD_Y + 6, Ui.HINT);
		// Over the rows' tiers, a toggle each: every row shown wants it, or none.
		for (int b = 0; b < 3; b++) {
			Tier t = Tier.values()[b + 1];
			int bx = TIERS_X + b * BTN_STEP;
			tierButton(g, t, allWant(list, t), bx, HEAD_Y + 3, mx, my);
			if (mx >= bx && mx < bx + BTN_W && my >= HEAD_Y + 3 && my < HEAD_Y + 17) Ui.hover = t.name() + " for every Seymour piece shown; again: for none";
		}
		if (list.isEmpty()) {
			String why = all == 0 ? "Empty: save a set in the set builder, or press T0 / T1 / T2 (+) on a missing piece." : "Nothing matches the search.";
			Ui.text(g, Ui.fit(why, Ui.SMALL, pw - 48), LX + 10, LY + 6, Ui.MUTED);
		}
		int at = -1;
		for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++) {
			Row r = list.get(i);
			int y = LY + (i - scroll) * ROW;
			rowBack(g, this, y, selected.contains(r), mx, my);
			Ui.swatch(g, LX + 24, y + 3, 10, 10, r.hex());
			Ui.text(g, Ui.fit(r.piece(), Ui.BODY, HEX_X - LX - 44), LX + 38, y + 4, Ui.TEXT);
			if (r.equals(editing)) at = i - scroll;
			else drawHex(g, r.hex(), y, mx, my);
			// Seymour: the tiers wanted, each one a toggle; the others: "+" (any piece within the max ΔE); Bleached has no colour to hunt.
			if (r.db().tiers()) for (int b = 0; b < 3; b++) tierButton(g, Tier.values()[b + 1], r.wants(Tier.values()[b + 1]), TIERS_X + b * BTN_STEP, y + 1, mx, my);
			else if (r.db() != Db.BLEACHED) {
				int bx = TIERS_X + 2 * BTN_STEP;
				boolean on = r.entry() != null, over = mx >= bx && mx < bx + BTN_W && my >= y + 1 && my < y + 15;
				Ui.panel(g, bx, y + 1, BTN_W, 14, 3, on ? Ui.soft(Ui.GOOD) : over ? Ui.ACCENT_SOFT : Ui.GHOST, on ? Ui.edge(Ui.GOOD) : over ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
				Ui.icon(g, on ? "−" : "+", bx + BTN_W / 2f, y + 8, on ? Ui.GOOD_TEXT : over ? Ui.ACCENT : Ui.SOFT);
			}
			// Where it comes from: the set it completes or the name it was added under; "owned" when you have a piece for it.
			String from = (only == null ? r.db().label + " · " : "") + r.set();
			dev.colorviewer.core.Piece have = mine.get(r);
			int ow = have == null ? 0 : Ui.width(Ui.t("owned", Ui.SMALL)) + 6;
			Ui.text(g, Ui.fit(from, Ui.SMALL, pw - ROW_END - 20 - FROM_X - ow), FROM_X, y + 4, r.hole() != null ? Ui.MUTED : Ui.DIM);
			if (have != null) {
				Ui.textRight(g, Ui.t("owned", Ui.SMALL), pw - ROW_END - 20, y + 4, Ui.GOOD_TEXT);
				if (mx >= pw - ROW_END - 20 - ow && mx < pw - ROW_END - 20 && my >= y && my < y + ROW)
					Ui.hover = "You have one: #" + have.hex() + (have.where() == null ? "" : " · " + have.where());
			}
			removeButton(g, pw, y, mx, my);
		}
		Ui.scrollbar(g, pw - 21, LY, rows() * ROW - 2, scroll, rows(), list.size(), v -> scroll = v);
		if (hexBox != null) placeHex(g, hexBox, at);
		if (editing != null) drawNear(g, this, hexBox.getValue().toUpperCase(Locale.ROOT), mx, my);
	}

	@Override
	protected String status() {
		return count(list().size(), rows(null).size(), "missing");
	}

	/** "12 pieces to find", or "3 of 12" while searching. */
	static String count(int shown, int all, String what) {
		return shown == all ? all + " piece" + (all == 1 ? " " : "s ") + what : shown + " of " + all;
	}

	/** The "×" at the end of a row, while the mouse is on the row. */
	static void removeButton(GuiGraphicsExtractor g, int pw, int y, int mx, int my) {
		if (!onRow(pw, mx) || my < y || my >= y + ROW) return;
		boolean over = overRemove(pw, mx, my, y);
		float dy = Ui.button(g, pw - ROW_END - 17, y + 2, 14, 12, 4, over ? Ui.BAD_BG : Ui.RAISED, over ? Ui.BAD_EDGE : Ui.RAISED_EDGE, over);
		Ui.icon(g, "×", pw - ROW_END - 10, y + 8 + dy, over ? Ui.BAD_TEXT : Ui.MUTED);
	}

	static boolean overRemove(int pw, double x, double y, int rowY) {
		return x >= pw - ROW_END - 17 && x < pw - ROW_END - 3 && y >= rowY + 2 && y < rowY + 14;
	}

	/** Whether every Seymour row of these wants tier t (none: no). */
	private static boolean allWant(List<Row> rows, Tier t) {
		List<Row> tiered = rows.stream().filter(r -> r.db().tiers()).toList();
		return !tiered.isEmpty() && tiered.stream().allMatch(r -> r.wants(t));
	}

	/**
	 * A tier's toggle over the column: every Seymour row shown wants t; when all did, none does. An entry keeps its last
	 * tier (× takes it off), unless it stands for a saved set's empty slot, which then shows again as it was.
	 */
	private void tierAll(Tier t) {
		List<Row> rows = list().stream().filter(r -> r.db().tiers()).toList();
		boolean all = allWant(rows, t);
		for (Row r : rows) {
			if (!all) {
				if (!r.wants(t)) Bounty.toggle(r.db(), r.set(), r.slot(), r.piece(), r.hex(), t);
				continue;
			}
			Bounty.Entry e = r.entry();
			Set<Tier> tiers = EnumSet.copyOf(e.tiers());
			tiers.remove(t);
			if (!tiers.isEmpty()) Bounty.replace(e, new Bounty.Entry(e.set(), e.slot(), e.piece(), e.hex(), tiers, e.at(), e.db()));
			else if (SavedSets.holes().stream().anyMatch(h -> h.set().db() == e.db() && h.set().name().equals(e.set()) && h.slot().equals(e.slot()) && h.hex().equals(e.hex())))
				Bounty.remove(e);
		}
	}

	@Override
	protected boolean clicked(double x, double y) {
		if (editing != null) {
			String near = nearAt(this, x, y, hexBox.getValue().toUpperCase(Locale.ROOT));
			if (near != null) {
				hexBox.setValue(near);
				return true;
			}
		}
		Row was = editing;
		editing = null; // a click anywhere else ends the typing
		int found = owned(list()).size(), tx = takeX(found);
		if (found > 0 && !barShown() && x >= tx && x < tx + Ui.width(Ui.t(TAKE, Ui.SMALL)) && y >= FOOT_Y - 3 && y < FOOT_Y + 9) {
			takeOwned();
			if (was != null) rebuildWidgets();
			return true;
		}
		int i = scroll + (int) Math.floor((y - LY) / ROW);
		List<Row> list = list();
		int col = headAt(HEADS, HEAD_X, SORTABLE, x, y);
		if (col >= 0) {
			SORT.click(col);
			scroll = 0;
			if (was != null) rebuildWidgets();
			return true;
		}
		int head = y >= HEAD_Y + 3 && y < HEAD_Y + 17 ? tierAt(x, 1, TIERS_X) : -1;
		if (head >= 0) {
			tierAll(Tier.values()[head + 1]);
			if (was != null) rebuildWidgets();
			return true;
		}
		if (overAll(x, y)) {
			// The box over the rows: all of those shown ticked, or none.
			if (picked().size() < list.size()) selected.addAll(list);
			else list.forEach(selected::remove);
			if (was != null) rebuildWidgets();
			return true;
		}
		if (y < LY || !onRow(pw, x) || i >= list.size() || i >= scroll + rows()) {
			if (was != null) rebuildWidgets();
			return was != null;
		}
		Row r = list.get(i);
		Db d = r.db();
		int b = tierAt(x, y - LY - (i - scroll) * ROW, TIERS_X);
		if (overRemove(pw, x, y, LY + (i - scroll) * ROW)) {
			remove(r);
		} else if (overHex(x)) {
			edit(r);
			return true;
		} else if (b >= 0 && d.tiers()) {
			Tier t = Tier.values()[b + 1];
			if (r.entry() == null) Bounty.toggle(d, r.set(), r.slot(), r.piece(), r.hex(), t); // a set's slot: now an entry with that tier
			else {
				// One tier on or off; the last one stays (× takes the entry off).
				Set<Tier> tiers = EnumSet.noneOf(Tier.class);
				if (r.entry().tiers() != null) tiers.addAll(r.entry().tiers());
				if (!tiers.remove(t)) tiers.add(t);
				Bounty.Entry e = r.entry();
				if (!tiers.isEmpty()) Bounty.replace(e, new Bounty.Entry(e.set(), e.slot(), e.piece(), e.hex(), tiers, e.at(), e.db()));
			}
		} else if (b == 2 && d != Db.BLEACHED) Bounty.toggleAny(d, r.set(), r.slot(), r.piece(), r.hex());
		else if (!selected.remove(r)) selected.add(r); // anywhere else on it: picked for Export, or no longer
		if (was != null) rebuildWidgets();
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		int size = list().size();
		scroll = Math.max(0, Math.min(Math.max(0, size - rows()), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
