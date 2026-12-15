package dev.colorviewer;

import dev.colorviewer.core.Sort;
import static dev.colorviewer.BountyScreen.LX;
import static dev.colorviewer.BountyScreen.LY;
import static dev.colorviewer.BountyScreen.ROW;
import static dev.colorviewer.BountyScreen.SEARCH_W;

import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.Sheet;
import dev.colorviewer.core.Target.Source;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

/**
 * Every piece your scans recorded on the profile shown (the sidebar's bottom switches it), with all its tags (tier, Fade,
 * hex pattern; the kind and cleanliness of the others) and where it was; "×" forgets one. The toolbar: search, the kinds
 * shown (only those you have), the tags a piece must have one of, the order (newest, rarity: PERFECT, T0, T1, T2, T3 then
 * the other kinds, or ΔE; ascending or descending), Export (those shown). The header breaks the pieces down by kind, over a
 * bar of how your Seymour pieces spread over the tiers. Rows ticked (to sell) get the selection bar's exports: text for
 * the Seymour café, or copied for Google Sheets; and Locate.
 */
final class CollectionScreen extends PanelScreen {
	/** The order: newest first, or by a column: the piece (helmet to boots), the hex (by AxBxCx), the tier (rarest first), the location. */
	static final Sort SORT = new Sort();
	private static final boolean[] SORTABLE = {true, true, true, true};
	/** The kinds shown (ticked). */
	static final java.util.Set<Kind> kinds = java.util.EnumSet.allOf(Kind.class);
	/** The slots shown. */
	static final java.util.Set<String> slots = new java.util.LinkedHashSet<>(BountyScreen.SLOTS);
	/** The pieces in your saved sets are left out (they are taken). */
	static boolean hideBuilt = true;
	/** Tags ▾, in its groups, each tag and an example: a piece shows when it has one of those ticked (none ticked: all). */
	private static final String[][][] TAGS = {
		{{"Hex patterns"}, {"Paired", "AABBCC"}, {"Repeating", "ABCABC"}, {"Palindrome", "ABCCBA"}, {"AxBxCx", "A1A2A3"}},
		{{"Runs"}, {"Quad", "555586"}, {"Quint", "555558"}, {"Sextuple", "555555"}},
		{{"Other rarities"}, {"Word in the hex", "FADE, DEAD…"}, {"1:1 exact", "ΔE 0"}, {"Duplicates", "same hex"}}};
	static final java.util.Set<String> tags = new java.util.LinkedHashSet<>();
	/** The pieces ticked (by uuid), to sell: what the selection bar exports. */
	static final java.util.Set<String> selected = new java.util.HashSet<>();
	private static final String[] HEADS = {"PIECE", "HEX", "TIER · TAGS", "LOCATION"};
	private static final int C_HEX = LX + 156, C_TAGS = LX + 212, C_WHERE = W - 14 - 140;
	private static final int[] HEAD_X = {LX + 24, C_HEX, C_TAGS, C_WHERE};
	private int scroll;
	private EditBox search;
	/** Grades are slow to work out for a whole list every frame: once per piece while the screen is open. */
	private final Map<String, Grade> grades = new HashMap<>();

	CollectionScreen() {
		super("ColorViewer · Collection");
	}

	@Override
	protected int sub() {
		return 0;
	}

	@Override
	protected int section() {
		return 3;
	}

	private int rows() {
		return BountyScreen.visible(this);
	}

	/** The pieces ticked, shown or not. */
	private List<Piece> selection() {
		return Collection.all().stream().filter(p -> selected.contains(p.uuid())).toList();
	}

	private static String slotName(String slot) {
		return slot.charAt(0) + slot.substring(1).toLowerCase(Locale.ROOT);
	}

	/**
	 * The text export: each piece "1. Helmet | #00FF00 | 0xFx0x" then "Closest : … | ΔE 1.5 | ABS 20" (the other kinds:
	 * their kind and tags); for the collection, then the pieces your saved sets still miss.
	 */
	private String exportText(List<Piece> pieces, boolean withMissing) {
		String text = dev.colorviewer.core.SetExport.listing(pieces.stream().map(p -> {
			Grade gr = grade(p);
			String detail = gr != null ? String.format(Locale.ROOT, "Closest : %s | ΔE %.2f | ABS %d", Lines.name(gr.target()), gr.dE(), gr.abs())
				: "Kind : " + p.kind().label + (Card.shows(p.clean()) ? " | " + Card.badge(p.clean()) : "");
			List<String> more = tags(p).stream().skip(1).map(Card.Chip::text).toList();
			return new dev.colorviewer.core.SetExport.Listed(slotName(p.slot()), p.hex(), detail + (more.isEmpty() ? "" : " | " + String.join(" ", more)));
		}).toList());
		if (!withMissing || SavedSets.holes().isEmpty()) return text;
		return text + "\nMISSING FOR YOUR SETS\n\n" + dev.colorviewer.core.SetExport.listing(SavedSets.holes().stream()
			.map(h -> new dev.colorviewer.core.SetExport.Listed(slotName(h.slot()), h.hex(), "For : " + h.set().name())).toList());
	}

	/**
	 * The Google Sheets export, a row per piece under its columns' names: Name and Bid (yours to fill: who bids, how much),
	 * the piece, its hex and AxBxCx on its colour, the closest on its colour (its tier first, "Fake" in the wrong slot; none
	 * at T3), ΔE on its tier's colour, ABS, the other tags (Fade, the hex pattern, the cleanliness; the other kinds: theirs).
	 */
	private List<List<Sheet.Cell>> exportSheet(List<Piece> pieces) {
		List<List<Sheet.Cell>> rows = new java.util.ArrayList<>();
		rows.add(java.util.stream.Stream.of("Name", "Bid", "Piece", "Hex", "Closest", "ΔE", "ABS", "Tags").map(Sheet.Cell::of).toList());
		Sheet.Cell none = Sheet.Cell.of("");
		for (Piece p : pieces) {
			Grade gr = grade(p);
			List<Card.Chip> all = tags(p);
			List<String> more = all.stream().skip(gr != null ? 1 : 0).map(Card.Chip::text).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
			if (Card.shows(p.clean())) more.add(Card.badge(p.clean()));
			rows.add(List.of(none, none, Sheet.Cell.of(slotName(p.slot())), Sheet.hex(p.hex()),
				gr == null ? none : new Sheet.Cell((gr.tier() == Tier.T3 ? "" : all.getFirst().text() + " ") + Lines.name(gr.target()), gr.target().hex()),
				gr == null ? none : Sheet.number(gr.dE(), 2, String.format("%06X", Lines.tierColor(gr))),
				gr == null ? none : Sheet.number(gr.abs(), 0, null), Sheet.Cell.of(String.join(" - ", more))));
		}
		return rows;
	}

	/** Exports pieces: copied as a sheet, else written as text (those shown: the collection, with what your sets miss; else a sale). */
	private void export(boolean sheet, List<Piece> pieces, boolean all) {
		if (sheet) {
			Exports.copy(exportSheet(pieces));
			BountyScreen.exported(true, null);
		} else BountyScreen.exported(false, Exports.write(all ? "collection" : "sale", exportText(pieces, all)));
	}

	/** At the list's foot, right: a bar of how your Seymour pieces spread over the tiers, each in its colour; hovered, in words. */
	private void tierBar(GuiGraphicsExtractor g, int mx, int my) {
		List<Piece> sey = Collection.all().stream().filter(p -> p.kind() == Kind.SEYMOUR).toList();
		if (sey.isEmpty()) return;
		Map<Tier, Integer> by = new java.util.EnumMap<>(Tier.class);
		for (Piece p : sey) {
			Grade gr = grade(p);
			by.merge(gr == null ? Tier.T3 : gr.tier(), 1, Integer::sum);
		}
		List<String> names = new java.util.ArrayList<>();
		List<Integer> counts = new java.util.ArrayList<>(), colours = new java.util.ArrayList<>();
		for (Tier t : Tier.values()) {
			names.add(t == Tier.PERFECT ? "PERFECT" : t.name());
			counts.add(by.getOrDefault(t, 0));
			colours.add(Card.tierRgb(t, false));
		}
		shareBar(g, pw - BountyScreen.ROW_END, names, counts, colours, "Seymour", mx, my);
	}

	/** At a list's foot, ending at right: a bar of the counts' shares, each in its colour; hovered, each name and its share, after title. */
	static void shareBar(GuiGraphicsExtractor g, float right, List<String> names, List<Integer> counts, List<Integer> colours, String title, int mx, int my) {
		int total = counts.stream().mapToInt(Integer::intValue).sum();
		if (total == 0) return;
		float x = right - BAR_W;
		List<String> words = new java.util.ArrayList<>();
		for (int i = 0; i < counts.size(); i++) {
			int n = counts.get(i);
			if (n == 0) continue;
			float w = (float) BAR_W * n / total;
			Ui.round(g, x, FOOT_Y + 1.5f, Math.max(1, w - 1), 4, 2, colours.get(i));
			x += w;
			words.add(names.get(i) + " " + Math.round(100f * n / total) + "%");
		}
		if (mx >= right - BAR_W && mx < right && my >= FOOT_Y - 3 && my < FOOT_Y + 9) Ui.hover = title + ": " + String.join(" · ", words);
	}

	@Override
	protected void build() {
		grades.clear(); // the sidebar may have changed the ΔE formula
		search = addRenderableWidget(BountyScreen.search(s -> scroll = 0));
		int x = LX + SEARCH_W + 6;
		// Kinds: those you have, each with how many.
		Dropdown k = drop(new Dropdown(x, TOOL_Y, BountyScreen.FILTER_W, "filter",
			() -> kinds.containsAll(Collection.kinds()) && slots.size() == 4 ? "All" : "Filtered", false)).width(170);
		k.head("Kinds");
		for (Kind kind : Collection.kinds()) {
			k.check(kind.label, () -> String.valueOf(Collection.all().stream().filter(p -> p.kind() == kind).count()), 0xFF000000 | kind.rgb,
				() -> kinds.contains(kind), () -> {
					if (!kinds.remove(kind)) kinds.add(kind);
				});
		}
		BountyScreen.pieceChecks(k, slots, slot -> Collection.all().stream().filter(p -> p.slot().equals(slot)).count());
		k.line().check("Hide pieces in sets", () -> String.valueOf(Collection.all().stream().filter(p -> inSets().contains(p.uuid())).count()), 0, () -> hideBuilt, () -> hideBuilt = !hideBuilt);
		// Tags: in their groups, each with an example.
		Dropdown t = drop(new Dropdown(x + BountyScreen.FILTER_W + 6, TOOL_Y, 84, "filter", () -> tags.isEmpty() ? "Tags" : "Tags · " + tags.size(), false)).width(216);
		t.head("Pieces with any of");
		for (String[][] group : TAGS) {
			t.group(group[0][0]);
			for (int i = 1; i < group.length; i++) {
				String tag = group[i][0], example = group[i][1];
				t.check(tag, () -> example, 0, () -> tags.contains(tag), () -> {
					if (!tags.remove(tag)) tags.add(tag);
				});
			}
		}
		BountyScreen.exportDrop(this, () -> export(true, list(), true), () -> export(false, list(), true));
		bar(new SelectionBar(() -> selection().size(), selected::clear).action("Copy for Sheets", "copy", () -> export(true, selection(), false))
			.action("Save as text", "save", () -> export(false, selection(), false)).action("Locate", "search", () -> {
				Highlight.show(selection());
				onClose(); // the chat says where each one is; your containers and the world show them
			}));
	}

	@Override
	protected void changed() {
		scroll = 0;
	}

	private List<Piece> list() {
		Map<String, Long> twins = Collection.all().stream().collect(java.util.stream.Collectors.groupingBy(Piece::hex, java.util.stream.Collectors.counting()));
		java.util.Set<String> built = hideBuilt ? inSets() : java.util.Set.of();
		return SORT.sort(Collection.all().stream().filter(p -> kinds.contains(p.kind()) && slots.contains(p.slot()) && !built.contains(p.uuid()) && (tags.isEmpty() || tags.stream().anyMatch(t -> has(p, t, twins)))
			&& BountyScreen.matches(search.getValue(), p.hex(), p.name() + " " + p.where())), Comparator.comparingLong(Piece::seen).reversed(), c -> switch (c) {
				case 0 -> Comparator.comparingInt((Piece p) -> BountyScreen.SLOTS.indexOf(p.slot()));
				case 1 -> Comparator.comparing((Piece p) -> HexPattern.axbxcx(p.hex())).thenComparing(Piece::hex);
				case 2 -> Comparator.comparingInt(this::rarity).thenComparingDouble(this::dE);
				default -> Comparator.comparing((Piece p) -> p.where() == null ? "~" : p.where(), String.CASE_INSENSITIVE_ORDER);
			});
	}

	/** Whether a piece has a tag of Tags ▾; twins: how many pieces have each hex. */
	private boolean has(Piece p, String tag, Map<String, Long> twins) {
		return switch (tag) {
			case "1:1 exact" -> grade(p) != null && grade(p).tier() == Tier.PERFECT;
			case "Duplicates" -> twins.getOrDefault(p.hex(), 0L) > 1;
			case "Word in the hex" -> HexPattern.all(p.hex()).contains("word");
			default -> HexPattern.all(p.hex()).contains(tag.toLowerCase(Locale.ROOT));
		};
	}

	/** Rarest first: PERFECT, T0, T1, T2 (each real, then fade, then fake), T3, then the other kinds in their order. */
	private int rarity(Piece p) {
		Grade g = grade(p);
		if (g == null) return 100 + p.kind().ordinal();
		boolean fake = g.tier() != Tier.T3 && ColorViewer.catalog.wrongSlot(g.target(), p.slot());
		return g.tier().ordinal() * 4 + (g.target().source() == Source.FADE ? 1 : 0) + (fake ? 2 : 0);
	}

	/** Its ΔE to the closest colour; pieces without a grade last. */
	private double dE(Piece p) {
		Grade g = grade(p);
		return g == null ? Double.MAX_VALUE : g.dE();
	}

	/** The uuids of the pieces in your saved sets. */
	private static java.util.Set<String> inSets() {
		return SavedSets.all().stream().flatMap(s -> s.pieces().values().stream()).collect(java.util.stream.Collectors.toSet());
	}

	/** At the list's foot: "139 pieces | 50 Seymour | 50 Exotic | 39 Fairy", each kind in its colour ("12 of 139" while some are hidden); what does not fit before the tier bar, "+N" (hovered, in words). */
	private void breakdown(GuiGraphicsExtractor g, int shown, int mx, int my) {
		List<Piece> all = Collection.all();
		Map<Kind, Integer> by = new java.util.EnumMap<>(Kind.class);
		all.forEach(p -> by.merge(p.kind(), 1, Integer::sum));
		List<net.minecraft.network.chat.Component> parts = new java.util.ArrayList<>();
		List<Integer> colours = new java.util.ArrayList<>();
		parts.add(Ui.t((shown == all.size() ? "" : shown + " of ") + all.size() + (all.size() == 1 ? " piece" : " pieces"), Ui.SMALL));
		colours.add(Ui.TEXT);
		by.forEach((k, n) -> {
			parts.add(Ui.t(n + " " + k.label, Ui.SMALL));
			colours.add(0xFF000000 | k.rgb);
		});
		foot(g, parts, colours, pw - BountyScreen.ROW_END - BAR_W - 12, mx, my);
	}

	/** At a list's foot, from its left to end: the parts with a "|" between, each in its colour; those that do not fit, "+N" (hovered, in words). */
	static void foot(GuiGraphicsExtractor g, List<net.minecraft.network.chat.Component> parts, List<Integer> colours, int end, int mx, int my) {
		int x = LX + 10, n = fits(parts.stream().map(Ui::width).toList(), end - x);
		for (int i = 0; i < n; i++) {
			if (i > 0) {
				Ui.textCenter(g, Ui.t("|", Ui.SMALL), x + SEP / 2f, FOOT_Y, Ui.HINT);
				x += SEP;
			}
			Ui.text(g, parts.get(i), x, FOOT_Y, colours.get(i));
			x += Ui.width(parts.get(i));
		}
		if (n < parts.size()) {
			net.minecraft.network.chat.Component more = Ui.t("+" + (parts.size() - n), Ui.SMALL);
			Ui.text(g, more, x + SEP / 2, FOOT_Y, Ui.DIM);
			if (mx >= x && mx < x + SEP + Ui.width(more) && my >= FOOT_Y - 3 && my < FOOT_Y + 9)
				Ui.hover = String.join(" · ", parts.subList(n, parts.size()).stream().map(net.minecraft.network.chat.Component::getString).toList());
		}
	}

	/** Between two parts of the breakdown: room for its "|"; the tier bar's width. */
	static final int SEP = 12, BAR_W = 100;

	/** How many parts of these widths fit in max, with a "|" between them and room for a "+N" after them when not all do. */
	static int fits(List<Integer> widths, int max) {
		int x = -SEP;
		for (int i = 0; i < widths.size(); i++) {
			x += SEP + widths.get(i);
			if (x > (i < widths.size() - 1 ? max - SEP - 18 : max)) return i; // the last needs no room for a "+N"
		}
		return widths.size();
	}

	private Grade grade(Piece p) {
		return p.kind() != Kind.SEYMOUR || p.hex().length() != 6 ? null : grades.computeIfAbsent(p.uuid(), u -> gradeOf(p));
	}

	/** A Seymour piece's grade, as its card works it out (not kept: slow for a whole list); null for the other kinds. */
	static Grade gradeOf(Piece p) {
		return p.kind() != Kind.SEYMOUR || p.hex().length() != 6 ? null
			: Grade.of(p.hex(), ColorViewer.catalog.targets(), Grade.LIMITS, t -> t.source() == Source.FADE && !ColorViewer.config.fades);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		List<Piece> list = list();
		int all = Collection.all().size();
		frame(g);
		breakdown(g, list.size(), mx, my);
		tierBar(g, mx, my);
		BountyScreen.searchFrame(g, search);
		BountyScreen.listFrame(g, this, HEADS, HEAD_X, BountyScreen.boxState(list.stream().filter(p -> selected.contains(p.uuid())).count(), list.size()),
			SORTABLE, SORT, "newest first", mx, my);
		if (list.isEmpty()) {
			String why = all == 0 ? "Empty: scan your chests (the Scan tab)." : "Nothing matches the search and the filters.";
			Ui.text(g, Ui.fit(why, Ui.SMALL, pw - 48), LX + 10, LY + 6, Ui.MUTED);
		}
		for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++) {
			Piece p = list.get(i);
			int y = LY + (i - scroll) * ROW;
			BountyScreen.rowBack(g, this, y, selected.contains(p.uuid()), mx, my);
			Ui.swatch(g, LX + 24, y + 3, 10, 10, p.hex());
			Ui.text(g, Ui.fit(p.name(), Ui.BODY, C_HEX - LX - 44), LX + 38, y + 4, Ui.TEXT);
			Ui.text(g, Ui.t("#" + p.hex(), Ui.BOLD), C_HEX, y + 4, BountyScreen.hexColor(p.hex()));
			tags(g, p, C_TAGS, y + 3, C_WHERE - 6);
			Ui.text(g, Ui.fit(p.where() == null ? "" : p.where(), Ui.SMALL, pw - BountyScreen.ROW_END - 20 - C_WHERE), C_WHERE, y + 4, Ui.DIM);
			BountyScreen.removeButton(g, pw, y, mx, my);
		}
		Ui.scrollbar(g, pw - 21, LY, rows() * ROW - 2, scroll, rows(), list.size(), v -> scroll = v);
	}

	/**
	 * Every tag of a piece, as its card shows them, from x: its tier (Fake when the colour belongs to another slot) and Fade
	 * (Seymour), its hex pattern and its word, else its kind; and how clean it is; those that fit before right.
	 */
	private void tags(GuiGraphicsExtractor g, Piece p, float x, int y, int right) {
		for (Card.Chip t : tags(p)) {
			if (x + Ui.width(Ui.t(t.text(), Ui.LABEL)) + 8 > right) return;
			x += Ui.tag(g, t.text(), x, y, t.argb()) + 2;
		}
		if (Card.shows(p.clean()) && x + 40 <= right) Card.cleanChip(g, p.clean(), x, y);
	}

	/** A piece's tags but its cleanliness, each in its colour. */
	private List<Card.Chip> tags(Piece p) {
		return tags(p, grade(p));
	}

	/** The same, its grade {@code gr} given. */
	static List<Card.Chip> tags(Piece p, Grade gr) {
		List<Card.Chip> out = new java.util.ArrayList<>();
		if (gr != null) {
			boolean fake = gr.tier() != Tier.T3 && ColorViewer.catalog.wrongSlot(gr.target(), p.slot()), fade = gr.target().source() == Source.FADE;
			int c = Card.tierRgb(gr.tier(), fade);
			out.add(new Card.Chip((fake ? "Fake " : "") + (gr.tier() == Tier.PERFECT ? "PERFECT" : gr.tier().name()), c));
			if (fade) out.add(new Card.Chip("Fade", c));
		} else out.add(new Card.Chip(p.kind().label.toUpperCase(Locale.ROOT), 0xFF000000 | p.kind().rgb));
		if (p.kind() == Kind.SEYMOUR) out.addAll(Card.patterns(p.hex()));
		return out;
	}

	@Override
	protected boolean clicked(double x, double y) {
		List<Piece> list = list();
		int col = BountyScreen.headAt(HEADS, HEAD_X, SORTABLE, x, y);
		if (col >= 0) {
			SORT.click(col);
			scroll = 0;
			return true;
		}
		if (BountyScreen.overAll(x, y)) {
			// The box over the rows: all of those shown ticked, or none.
			if (list.stream().allMatch(p -> selected.contains(p.uuid()))) list.forEach(p -> selected.remove(p.uuid()));
			else list.forEach(p -> selected.add(p.uuid()));
			return true;
		}
		if (y < LY || !BountyScreen.onRow(pw, x)) return false;
		int i = scroll + (int) ((y - LY) / ROW);
		if (i >= list.size() || i >= scroll + rows()) return false;
		String uuid = list.get(i).uuid();
		if (BountyScreen.overRemove(pw, x, y, LY + (i - scroll) * ROW)) {
			Collection.remove(uuid);
			selected.remove(uuid);
		} else if (!selected.remove(uuid)) selected.add(uuid); // a click selects it, to sell
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		scroll = Math.max(0, Math.min(Math.max(0, list().size() - rows()), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
