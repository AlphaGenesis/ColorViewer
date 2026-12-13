package dev.colorviewer;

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
 * the Seymour café, or copied for Google Sheets.
 */
final class CollectionScreen extends PanelScreen {
	private static final String[] SORTS = {"Newest", "Rarity", "ΔE"};
	static int sort;
	/** The order: descending (newest first) or ascending (rarest first, closest first: the other sorts' own). */
	static boolean desc = true;
	/** The kinds shown (ticked). */
	static final java.util.Set<Kind> kinds = java.util.EnumSet.allOf(Kind.class);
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
	private int scroll;
	private EditBox search;
	/** Grades are slow to work out for a whole list every frame: once per piece while the screen is open. */
	private final Map<String, Grade> grades = new HashMap<>();

	CollectionScreen() {
		super("ColorViewer · Collection");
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

	/** Under the header's breakdown: a bar of how your Seymour pieces spread over the tiers, each in its colour; hovered, in words. */
	private void tierBar(GuiGraphicsExtractor g, int mx, int my) {
		List<Piece> sey = Collection.all().stream().filter(p -> p.kind() == Kind.SEYMOUR).toList();
		if (sey.isEmpty()) return;
		Map<Tier, Integer> by = new java.util.EnumMap<>(Tier.class);
		for (Piece p : sey) {
			Grade gr = grade(p);
			by.merge(gr == null ? Tier.T3 : gr.tier(), 1, Integer::sum);
		}
		float right = pw - 40, x = right - 150;
		List<String> words = new java.util.ArrayList<>();
		for (Tier t : Tier.values()) {
			int n = by.getOrDefault(t, 0);
			if (n == 0) continue;
			float w = 150f * n / sey.size();
			Ui.round(g, x, 26, Math.max(1, w - 1), 4, 2, Card.tierRgb(t, false));
			x += w;
			words.add((t == Tier.PERFECT ? "PERFECT" : t.name()) + " " + Math.round(100f * n / sey.size()) + "%");
		}
		if (mx >= right - 150 && mx < right && my >= 23 && my < 33) Ui.hover = "Seymour: " + String.join(" · ", words);
	}

	@Override
	protected void build() {
		grades.clear(); // the sidebar may have changed the ΔE formula
		search = addRenderableWidget(BountyScreen.search(s -> scroll = 0));
		int x = LX + SEARCH_W + 6;
		// Kinds: those you have, each with how many.
		Dropdown k = drop(new Dropdown(x, TOOL_Y, 80, "filter",
			() -> kinds.containsAll(Collection.kinds()) ? "All kinds" : "Kinds · " + Collection.kinds().stream().filter(kinds::contains).count(), false)).width(170);
		k.head("Show these kinds");
		for (Kind kind : Collection.kinds()) {
			k.check(kind.label, () -> String.valueOf(Collection.all().stream().filter(p -> p.kind() == kind).count()), 0xFF000000 | kind.rgb,
				() -> kinds.contains(kind), () -> {
					if (!kinds.remove(kind)) kinds.add(kind);
				});
		}
		k.line().check("Hide pieces in sets", null, 0, () -> hideBuilt, () -> hideBuilt = !hideBuilt);
		// Tags: in their groups, each with an example.
		Dropdown t = drop(new Dropdown(x + 86, TOOL_Y, 84, "filter", () -> tags.isEmpty() ? "Tags" : "Tags · " + tags.size(), false)).width(216);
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
		// Sort, then the order: picking a sort takes its own (newest first; rarest, closest first).
		Dropdown so = drop(new Dropdown(x + 176, TOOL_Y, 108, "sort", () -> "Sort · " + SORTS[sort], false)).width(170);
		so.head("Sort by");
		for (int i = 0; i < SORTS.length; i++) {
			int n = i;
			so.radio(SORTS[i], null, () -> sort == n, () -> {
				sort = n;
				desc = n == 0;
			});
		}
		so.head("Order").order(() -> desc, () -> desc = !desc);
		BountyScreen.exportDrop(this, () -> export(true, list(), true), () -> export(false, list(), true));
		bar(new SelectionBar(() -> selection().size(), selected::clear).action("Copy for Sheets", "copy", () -> export(true, selection(), false))
			.action("Save as text", "save", () -> export(false, selection(), false)));
	}

	@Override
	protected void changed() {
		scroll = 0;
	}

	private List<Piece> list() {
		Comparator<Piece> by = switch (sort) {
			case 1 -> Comparator.comparingInt(this::rarity).thenComparingDouble(this::dE);
			case 2 -> Comparator.comparing((Piece p) -> grade(p) == null).thenComparing(this::dE, desc ? Comparator.<Double>reverseOrder() : Comparator.<Double>naturalOrder());
			default -> Comparator.comparingLong(Piece::seen);
		};
		if (desc && sort != 2) by = by.reversed(); // ΔE keeps the pieces without one last either way
		Map<String, Long> twins = Collection.all().stream().collect(java.util.stream.Collectors.groupingBy(Piece::hex, java.util.stream.Collectors.counting()));
		java.util.Set<String> built = hideBuilt ? inSets() : java.util.Set.of();
		return Collection.all().stream().filter(p -> kinds.contains(p.kind()) && !built.contains(p.uuid()) && (tags.isEmpty() || tags.stream().anyMatch(t -> has(p, t, twins)))
			&& BountyScreen.matches(search.getValue(), p.hex(), p.name() + " " + p.where())).sorted(by).toList();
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

	/** In the header: "139 pieces | 50 Seymour | 50 Exotic | 39 Fairy", each kind in its colour ("12 of 139" while some are hidden). */
	private void breakdown(GuiGraphicsExtractor g, int shown) {
		List<Piece> all = Collection.all();
		Map<Kind, Integer> by = new java.util.EnumMap<>(Kind.class);
		all.forEach(p -> by.merge(p.kind(), 1, Integer::sum));
		List<net.minecraft.network.chat.Component> parts = new java.util.ArrayList<>();
		List<Integer> colours = new java.util.ArrayList<>();
		parts.add(Ui.t((shown == all.size() ? "" : shown + " of ") + all.size() + (all.size() == 1 ? " piece" : " pieces"), Ui.SMALL));
		colours.add(Ui.TEXT);
		// Say why pieces are missing: those of your saved sets are hidden (Kinds ▾).
		java.util.Set<String> built = hideBuilt ? inSets() : java.util.Set.of();
		long hidden = all.stream().filter(p -> built.contains(p.uuid())).count();
		if (hidden > 0) {
			parts.add(Ui.t(hidden + " in sets, hidden", Ui.SMALL));
			colours.add(Ui.HINT);
		}
		by.forEach((k, n) -> {
			parts.add(Ui.t(n + " " + k.label, Ui.SMALL));
			colours.add(0xFF000000 | k.rgb);
		});
		float x = pw - 14 - 18 - 8;
		for (int i = parts.size() - 1; i >= 0; i--) {
			x -= Ui.width(parts.get(i));
			Ui.text(g, parts.get(i), Math.round(x), 13, colours.get(i));
			if (i > 0) {
				x -= 12;
				Ui.textCenter(g, Ui.t("|", Ui.SMALL), x + 6, 13, Ui.HINT);
			}
		}
	}

	private Grade grade(Piece p) {
		return p.kind() != Kind.SEYMOUR || p.hex().length() != 6 ? null : grades.computeIfAbsent(p.uuid(),
			u -> Grade.of(p.hex(), ColorViewer.catalog.targets(), Grade.LIMITS, t -> t.source() == Source.FADE && !ColorViewer.config.fades));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		List<Piece> list = list();
		int all = Collection.all().size();
		frame(g);
		breakdown(g, list.size());
		tierBar(g, mx, my);
		BountyScreen.searchFrame(g, search);
		BountyScreen.listFrame(g, this, HEADS, new int[] {LX + 24, C_HEX, C_TAGS, C_WHERE},
			BountyScreen.boxState(list.stream().filter(p -> selected.contains(p.uuid())).count(), list.size()));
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
			Ui.text(g, Ui.fit(p.where() == null ? "" : p.where(), Ui.SMALL, pw - 14 - 30 - C_WHERE), C_WHERE, y + 4, Ui.DIM);
			BountyScreen.removeButton(g, pw, y, mx, my);
		}
		Ui.scrollbar(g, pw - 21, LY, rows() * ROW - 2, scroll, rows(), list.size(), v -> scroll = v);
	}

	/**
	 * Every tag of a piece, as its card shows them, from x: its tier (Fake when the colour belongs to another slot) and Fade
	 * (Seymour), its hex pattern (Word, Fake word, Paired…), else its kind; and how clean it is; those that fit before right.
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
		List<Card.Chip> out = new java.util.ArrayList<>();
		Grade gr = grade(p);
		if (gr != null) {
			boolean fake = gr.tier() != Tier.T3 && ColorViewer.catalog.wrongSlot(gr.target(), p.slot()), fade = gr.target().source() == Source.FADE;
			int c = Card.tierRgb(gr.tier(), fade);
			out.add(new Card.Chip((fake ? "Fake " : "") + (gr.tier() == Tier.PERFECT ? "PERFECT" : gr.tier().name()), c));
			if (fade) out.add(new Card.Chip("Fade", c));
		} else out.add(new Card.Chip(p.kind().label.toUpperCase(Locale.ROOT), 0xFF000000 | p.kind().rgb));
		Card.Chip pattern = p.kind() == Kind.SEYMOUR ? Card.pattern(p.hex()) : null;
		if (pattern != null) out.add(pattern);
		return out;
	}

	@Override
	protected boolean clicked(double x, double y) {
		List<Piece> list = list();
		if (BountyScreen.overAll(x, y)) {
			// The box over the rows: all of those shown ticked, or none.
			if (list.stream().allMatch(p -> selected.contains(p.uuid()))) list.forEach(p -> selected.remove(p.uuid()));
			else list.forEach(p -> selected.add(p.uuid()));
			return true;
		}
		if (y < LY) return false;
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
