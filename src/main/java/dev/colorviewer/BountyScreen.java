package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Grade;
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
	/** A list: its card from HEAD_Y (its columns' names, a line), its rows from LY; the search field SEARCH_W wide in the toolbar. */
	static final int ROW = 16, LX = 14, HEAD_Y = 66, LY = 86, SEARCH_W = 136;
	/** A row's hex, a click edits it there; Seymour's tier toggles after it; where it comes from. */
	static final int HEX_X = LX + 156, HEX_W = 52, TIERS_X = LX + 214, FROM_X = LX + 270, BTN_W = 13, BTN_STEP = 15;
	private static final String[] HEADS = {"PIECE", "HEX", "TIERS", "FROM"};
	private static final int[] HEAD_X = {LX + 24, HEX_X, TIERS_X, FROM_X};
	/** The database shown, null for all of them. */
	static Db only;
	/** The rows picked, for the selection bar's exports. */
	static final Set<Row> selected = new java.util.HashSet<>();
	private int scroll;
	private EditBox search;

	BountyScreen() {
		super("ColorViewer · Wanted");
	}

	@Override
	protected int section() {
		return 2;
	}

	@Override
	protected int sub() {
		return 0;
	}

	@Override
	protected String title() {
		return "List › Wanted";
	}

	private int rows() {
		return visible(this);
	}

	/** How many rows a list shows: down to the card's bottom, or above the selection bar while it shows. */
	static int visible(PanelScreen s) {
		return ((s.barShown() ? SelectionBar.top(s.ph) - 2 : s.ph - 12) - LY) / ROW;
	}

	/** A list's card, its columns' names (at xs) over a line; box ≥ 0: a box at the left for every row shown (0 none, 1 all, 2 some). */
	static void listFrame(GuiGraphicsExtractor g, PanelScreen s, String[] heads, int[] xs, int box) {
		Ui.panel(g, LX, HEAD_Y, s.pw - 28, s.ph - 10 - HEAD_Y, 9, Ui.CARD, Ui.CARD_EDGE);
		if (box >= 0) Dropdown.box(g, LX + 8, HEAD_Y + 5, box);
		for (int i = 0; i < heads.length; i++) Ui.text(g, Ui.t(heads[i], Ui.LABEL), xs[i], HEAD_Y + 6, Ui.DIM);
		Ui.hline(g, LX + 6, LY - 3, s.pw - 40, Ui.CARD_EDGE);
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
		if (ticked) Ui.round(g, LX + 3, y, s.pw - 34, ROW, 6, Ui.alpha(Ui.ACCENT, 0.16f));
		else if (mx >= LX && mx < s.pw - 14 && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, s.pw - 34, ROW, 6, Ui.ROW_HOVER);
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
		dbDrop(this, LX + SEARCH_W + 6, () -> only, d -> only = d);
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
		addRenderableWidget(new TextButton(pw - 14 - 108 - 6 - 84, TOOL_Y, 84, 20, "Clear added", Look.GHOST, null, () -> {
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
		return s.drop(new Dropdown(s.pw - 14 - 108, TOOL_Y, 108, "download", () -> "Export shown", true)).width(196)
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

	/** Exports rows: copied as a sheet, else written to wanted-profile.txt. */
	private void export(boolean sheet, List<Row> rows) {
		if (sheet) {
			Exports.copy(sheetRows(rows));
			exported(true, null);
			return;
		}
		exported(false, Exports.write("wanted", dev.colorviewer.core.SetExport.missing(rows.stream().map(r -> new dev.colorviewer.core.SetExport.Wanted(r.set(),
			r.slot(), r.piece(), r.hex(), r.entry() == null ? null : r.entry().tiers())).toList())));
	}

	/**
	 * The Google Sheets export, a row per piece under its columns' names: the piece, its hex and AxBxCx on its colour, the
	 * tiers wanted (Any: none ticked) and how far from the hex a piece may be (the highest tier's limit; Any: the max ΔE).
	 */
	static List<List<Sheet.Cell>> sheetRows(List<Row> rows) {
		List<List<Sheet.Cell>> out = new java.util.ArrayList<>();
		out.add(java.util.stream.Stream.of("Piece", "Hex", "Tier", "ΔE max").map(Sheet.Cell::of).toList());
		for (Row r : rows) {
			List<Tier> tiers = r.entry() == null || r.entry().tiers() == null ? List.of()
				: r.entry().tiers().stream().filter(t -> t.ordinal() >= Tier.T0.ordinal() && t.ordinal() <= Tier.T2.ordinal()).sorted().toList();
			double max = tiers.isEmpty() ? ColorViewer.config.builderMaxDe : Grade.LIMITS[tiers.getLast().ordinal() - Tier.T0.ordinal()];
			out.add(List.of(Sheet.Cell.of(r.slot().charAt(0) + r.slot().substring(1).toLowerCase(Locale.ROOT)), Sheet.hex(r.hex()),
				Sheet.Cell.of(tiers.isEmpty() ? "Any" : tiers.stream().map(Tier::name).collect(java.util.stream.Collectors.joining(", "))),
				Sheet.number(max, 1, null)));
		}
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

	/** A list's database menu in the toolbar at x: All, then each database. */
	static Dropdown dbDrop(PanelScreen s, int x, java.util.function.Supplier<Db> get, java.util.function.Consumer<Db> set) {
		Dropdown d = s.drop(new Dropdown(x, TOOL_Y, 118, "filter", () -> get.get() == null ? "All databases" : get.get().label, false)).width(150);
		d.head("Database").radio("All", null, () -> get.get() == null, () -> set.accept(null));
		for (Db db : Db.values()) d.radio(db.label, null, () -> get.get() == db, () -> set.accept(db));
		return d;
	}

	/** The search field of a list (Bounty list, collection), at the top left; {@code onChange} sees each new query. */
	static EditBox search(java.util.function.Consumer<String> onChange) {
		EditBox b = new EditBox(net.minecraft.client.Minecraft.getInstance().font, LX + 22, TOOL_Y + 6, SEARCH_W - 30, 10, Component.literal("search"));
		b.setBordered(false);
		b.setMaxLength(32);
		b.setTextColor(Ui.TEXT);
		b.setHint(Component.literal("Hex or name…").withStyle(st -> st.withColor(Ui.DIM)));
		b.setResponder(onChange);
		return b;
	}

	/** Draws the search field's frame and magnifier. */
	static void searchFrame(GuiGraphicsExtractor g, EditBox b) {
		Ui.panel(g, LX, TOOL_Y, SEARCH_W, 20, 8, Ui.FIELD, b.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		int c = b.isFocused() ? Ui.ACCENT : Ui.MUTED;
		Ui.circle(g, LX + 10, 48, 3.5f, c); // the lens: a ring, then the handle
		Ui.circle(g, LX + 10, 48, 2, Ui.FIELD);
		Ui.round(g, LX + 12.5f, 50.5f, 1.5f, 1.5f, 0, c);
		Ui.round(g, LX + 13.5f, 51.5f, 1.5f, 1.5f, 0, c);
	}

	/**
	 * Whether a piece fits the search: its hex contains the query (an x stands for any character: CxCxCx), or its name
	 * does. An empty query fits everything.
	 */
	static boolean matches(String query, String hex, String name) {
		String q = query.strip().toUpperCase(Locale.ROOT).replace("#", "");
		if (q.isEmpty()) return true;
		if (q.matches("[0-9A-FX]{1,6}") && Pattern.compile(q.replace("X", "[0-9A-F]")).matcher(hex).find()) return true;
		return name.toUpperCase(Locale.ROOT).contains(q);
	}

	/** A hex in a list: green when it spells a word. */
	static int hexColor(String hex) {
		return HexPattern.word(hex) != null ? Ui.GOOD : Ui.SOFT;
	}

	private List<Row> list() {
		return rows(only).stream().filter(r -> matches(search.getValue(), r.hex(), r.piece() + " " + r.set())).toList();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		List<Row> list = list();
		int all = rows(null).size();
		frame(g);
		searchFrame(g, search);
		listFrame(g, this, HEADS, HEAD_X, boxState(picked().size(), list.size()));
		Ui.textRight(g, Ui.t("click a hex or tier to edit it", Ui.SMALL), pw - 14 - 10, HEAD_Y + 6, Ui.HINT);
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
			// Where it comes from: a set it completes (missing from it) or the name it was added under.
			String from = (only == null ? r.db().label + " · " : "") + (r.hole() != null ? "missing from " : "") + r.set();
			Ui.text(g, Ui.fit(from, Ui.SMALL, pw - 14 - 30 - FROM_X), FROM_X, y + 4, r.hole() != null ? Ui.MUTED : Ui.DIM);
			removeButton(g, pw, y, mx, my);
		}
		if (hexBox != null) placeHex(g, hexBox, at);
		if (editing != null) drawNear(g, this, hexBox.getValue().toUpperCase(Locale.ROOT), mx, my);
	}

	@Override
	protected String status() {
		return count(list().size(), rows(null).size(), "wanted");
	}

	/** "12 pieces to find", or "3 of 12" while searching. */
	static String count(int shown, int all, String what) {
		return shown == all ? all + " piece" + (all == 1 ? " " : "s ") + what : shown + " of " + all;
	}

	/** The "×" at the end of a row, while the mouse is on the row. */
	static void removeButton(GuiGraphicsExtractor g, int pw, int y, int mx, int my) {
		if (mx < LX || mx >= pw - 14 || my < y || my >= y + ROW) return;
		boolean over = overRemove(pw, mx, my, y);
		Ui.panel(g, pw - 14 - 26, y + 2, 14, 12, 3, over ? Ui.BAD_BG : Ui.GHOST, over ? Ui.BAD_EDGE : Ui.FIELD_EDGE);
		Ui.icon(g, "×", pw - 14 - 19, y + 8, over ? Ui.BAD_TEXT : Ui.MUTED);
	}

	static boolean overRemove(int pw, double x, double y, int rowY) {
		return x >= pw - 14 - 26 && x < pw - 14 - 12 && y >= rowY + 2 && y < rowY + 14;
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
		int i = scroll + (int) Math.floor((y - LY) / ROW);
		List<Row> list = list();
		if (overAll(x, y)) {
			// The box over the rows: all of those shown ticked, or none.
			if (picked().size() < list.size()) selected.addAll(list);
			else list.forEach(selected::remove);
			if (was != null) rebuildWidgets();
			return true;
		}
		if (y < LY || x < LX || x >= pw - 14 || i >= list.size() || i >= scroll + rows()) {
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
