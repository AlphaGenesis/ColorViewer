package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.ListMatch;
import dev.colorviewer.core.Piece;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * List › Compare: someone's list pasted from the clipboard against your collection (a buyer's wanted hexes, a Seymour café
 * post) or your Bounty (what someone sells, their export): a line per piece of yours within the max ΔE (closest first, or
 * farthest), or of the AxBxCx family of their hex (in their order). Ticked pieces of yours get Locate in the selection
 * bar; Locate all shows every one found.
 */
final class CompareScreen extends PanelScreen {
	/**
	 * The list pasted (kept while the game runs), matched with your Bounty rather than your pieces, the way to match, the
	 * ΔE, whether their hexes nothing of yours fits are hidden, the order.
	 */
	static List<ListMatch.Want> wants = List.of();
	static boolean vsBounty, byFamily, matchingOnly, desc;
	static double maxDe = 2;
	/** Your pieces ticked, for Locate. */
	final Set<Piece> picked = new LinkedHashSet<>();
	private static final int LX = BountyScreen.LX, LY = BountyScreen.LY, ROW = 18, MAX_DE = 10;
	/** The columns: theirs (slot, hex), then yours (slot letter and name, hex, ΔE, where it is). */
	private static final int C_PIECE = LX + 24, C_HEX = LX + 72, C_MINE = LX + 138, C_HEX2 = LX + 300, C_DE = LX + 362, C_WHERE = LX + 400;
	private static final String[] HEADS = {"PIECE", "HEX", "MATCHING PIECES", "HEX", "ΔE", "LOCATION"},
		BOUNTY_HEADS = {"PIECE", "HEX", "YOUR BOUNTY", "HEX", "ΔE", "FOR SET"};
	private static final int[] COLS = {C_PIECE, C_HEX, C_MINE, C_HEX2, C_DE, C_WHERE};
	private int scroll;
	private TextButton locateAll;

	/** A line: their hex, and one of your pieces that fits it (null: none). */
	private record Line(ListMatch.Want want, ListMatch.Hit hit) {}

	CompareScreen() {
		super("ColorViewer · Compare");
	}

	@Override
	protected int section() {
		return 2;
	}

	@Override
	protected int sub() {
		return 1;
	}

	@Override
	protected String title() {
		return "List › Compare";
	}

	@Override
	protected String status() {
		if (wants.isEmpty()) return null;
		List<Piece> mine = mine();
		long found = wants.stream().filter(w -> !ListMatch.hits(w, mine, maxDe, byFamily).isEmpty()).count();
		return found + " of " + wants.size() + (vsBounty ? " you need" : " found");
	}

	/** What their list is matched with: your pieces, or your Bounty's (its set where a piece's place would be). */
	private static List<Piece> mine() {
		if (!vsBounty) return Collection.all();
		return Bounty.all().stream().map(e -> new Piece(null, null, Objects.requireNonNullElse(e.piece(), e.set()), e.hex(), e.slot(), null, e.set(), e.at(), null))
			.toList();
	}

	/**
	 * Every line, in their order (descending: from their last); by ΔE, the closest of yours first (descending: the
	 * farthest), their hexes nothing of yours fits last either way.
	 */
	private List<Line> lines() {
		List<Piece> mine = mine();
		List<Line> out = new ArrayList<>();
		for (ListMatch.Want w : wants) {
			List<ListMatch.Hit> hits = ListMatch.hits(w, mine, maxDe, byFamily);
			if (hits.isEmpty() && !matchingOnly) out.add(new Line(w, null));
			hits.forEach(h -> out.add(new Line(w, h)));
		}
		if (byFamily && desc) java.util.Collections.reverse(out);
		if (!byFamily) out.sort(Comparator.comparing((Line l) -> l.hit() == null).thenComparing(l -> l.hit() == null ? 0 : l.hit().dE(),
			desc ? Comparator.<Double>reverseOrder() : Comparator.<Double>naturalOrder()));
		return out;
	}

	/** Your pieces in the lines, once each. */
	private List<Piece> found() {
		return lines().stream().map(Line::hit).filter(Objects::nonNull).map(ListMatch.Hit::piece).distinct().toList();
	}

	private void locate(List<Piece> pieces) {
		if (pieces.isEmpty()) return;
		Highlight.show(pieces);
		onClose(); // the chat says where each one is; your containers and the world show them
	}

	@Override
	protected void build() {
		// Left: what their list is matched with, then how; right: Locate all, Clear, Paste list.
		int x = LX;
		for (boolean b : new boolean[] {false, true}) {
			addRenderableWidget(new TextButton(x, TOOL_Y, 70, 20, b ? "Bounty" : "Collection", Look.TAB, () -> vsBounty == b, () -> {
				vsBounty = b;
				locateAll.visible = !b; // your Bounty's pieces are not anywhere yet
				picked.clear();
				scroll = 0;
			}));
			x += 72;
		}
		Dropdown sort = drop(new Dropdown(x + 4, TOOL_Y, 116, "sort", () -> "Sort · " + (byFamily ? "AxBxCx" : "ΔE " + SetsScreen.format(maxDe)), false)).width(206);
		sort.head("Match by").radio("ΔE", "within the max", () -> !byFamily, () -> byFamily = false)
			.slider("Max ΔE", () -> SetsScreen.format(maxDe), MAX_DE, () -> maxDe, v -> {
				byFamily = false;
				maxDe = v;
			})
			.radio("AxBxCx", "1st, 3rd, 5th digits", () -> byFamily, () -> byFamily = true).line()
			.check("Matching only", () -> "hide the others", 0, () -> matchingOnly, () -> matchingOnly = !matchingOnly)
			.head("Order").order(() -> desc, () -> desc = !desc);
		addRenderableWidget(new TextButton(pw - 14 - 96, TOOL_Y, 96, 20, "Paste list", Look.PRIMARY, null, () -> {
			wants = ListMatch.parse(minecraft.keyboardHandler.getClipboard());
			picked.clear();
			scroll = 0;
		}).icon("copy", 0));
		addRenderableWidget(new TextButton(pw - 14 - 96 - 6 - 60, TOOL_Y, 60, 20, "Clear", Look.GHOST, null, () -> {
			wants = List.of();
			picked.clear();
			scroll = 0;
		}).icon("close", 0));
		locateAll = addRenderableWidget(new TextButton(pw - 14 - 96 - 6 - 60 - 6 - 84, TOOL_Y, 84, 20, "Locate all", Look.GHOST, null, () -> locate(found()))
			.icon("search", 0));
		locateAll.visible = !vsBounty;
		bar(new SelectionBar(picked::size, picked::clear).action("Locate", "search", () -> locate(List.copyOf(picked))));
	}

	@Override
	protected void changed() {
		scroll = 0;
	}

	private int rows() {
		return ((barShown() ? SelectionBar.top(ph) - 2 : ph - 12) - LY) / ROW;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		List<Line> lines = lines();
		List<Piece> found = vsBounty ? List.of() : found();
		BountyScreen.listFrame(g, this, vsBounty ? BOUNTY_HEADS : HEADS, COLS, vsBounty || wants.isEmpty() ? -1 : BountyScreen.boxState(picked.size(), found.size()));
		if (wants.isEmpty()) {
			Ui.wrap(g, (vsBounty ? "Copy what someone sells (their export, their hexes" : "Copy someone's list (their hexes")
				+ ", or AxBxCx patterns, a slot name on the line if any), then press Paste list.", Ui.SMALL, pw / 2f, LY + 60, pw - 80, Ui.MUTED);
			return;
		}
		if (lines.isEmpty())
			Ui.wrap(g, (vsBounty ? "Nothing your Bounty wants" : "None of your pieces fit") + ": widen the ΔE in Sort.", Ui.SMALL, pw / 2f, LY + 60, pw - 80, Ui.MUTED);
		for (int i = scroll; i < Math.min(lines.size(), scroll + rows()); i++) {
			Line l = lines.get(i);
			ListMatch.Want w = l.want();
			int y = LY + (i - scroll) * ROW;
			boolean on = l.hit() != null && picked.contains(l.hit().piece());
			if (on) Ui.round(g, LX + 3, y, pw - 2 * LX - 6, ROW, 6, Ui.alpha(Ui.ACCENT, 0.16f));
			else if (mx >= LX && mx < pw - LX && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, pw - 2 * LX - 6, ROW, 6, Ui.ROW_HOVER);
			if (l.hit() != null && !vsBounty) Dropdown.box(g, LX + 8, y + 4, on ? 1 : 0);
			// Theirs, once over its pieces: the slot, the colour or the pattern.
			if (i == scroll || !lines.get(i - 1).want().equals(w)) {
				String slot = w.slot() == null ? "Any" : switch (w.slot()) {
					case "CHESTPLATE" -> "Chest";
					case "LEGGINGS" -> "Legs";
					default -> w.slot().charAt(0) + w.slot().substring(1).toLowerCase(Locale.ROOT);
				};
				Ui.text(g, Ui.t(slot, Ui.SMALL), C_PIECE, y + 5, Ui.MUTED);
				if (!w.pattern()) Ui.swatch(g, C_HEX, y + 4, 10, 10, w.hex());
				Ui.text(g, Ui.t((w.pattern() ? "" : "#") + w.hex(), Ui.BODY), C_HEX + 14, y + 5, Ui.TEXT);
			}
			if (l.hit() == null) {
				Ui.text(g, Ui.t(vsBounty ? "not in your Bounty" : "none of yours", Ui.SMALL), C_MINE, y + 5, Ui.HINT);
				continue;
			}
			// Yours: H/C/L/B and its name, its colour, how far it is, where it is.
			Piece p = l.hit().piece();
			Ui.text(g, Ui.t(p.slot().substring(0, 1), Ui.BOLD), C_MINE, y + 5, Ui.DIM);
			Ui.text(g, Ui.fit(p.name(), Ui.BODY, C_HEX2 - C_MINE - 18), C_MINE + 10, y + 5, Ui.GOOD_TEXT);
			Ui.swatch(g, C_HEX2, y + 4, 10, 10, p.hex());
			Ui.text(g, Ui.t("#" + p.hex(), Ui.BODY), C_HEX2 + 14, y + 5, Ui.TEXT);
			double d = l.hit().dE();
			Ui.text(g, Ui.t(Double.isNaN(d) ? "-" : String.format(Locale.ROOT, "%.2f", d), Ui.BODY), C_DE, y + 5, Ui.SOFT);
			if (p.where() != null) Ui.text(g, Ui.fit(p.where(), Ui.SMALL, pw - LX - 8 - C_WHERE), C_WHERE, y + 5, Ui.DIM);
		}
		Ui.scrollbar(g, pw - LX - 7, LY, rows() * ROW - 2, scroll, rows(), lines.size(), v -> scroll = v);
	}

	@Override
	protected boolean clicked(double x, double y) {
		if (!vsBounty && !wants.isEmpty() && BountyScreen.overAll(x, y)) {
			// The box over the rows: every piece of yours found ticked, or none.
			List<Piece> found = found();
			if (picked.containsAll(found)) picked.clear();
			else picked.addAll(found);
			return true;
		}
		List<Line> lines = lines();
		int i = scroll + (int) Math.floor((y - LY) / ROW);
		if (y < LY || x < LX || x >= pw - LX || i >= Math.min(lines.size(), scroll + rows())) return false;
		// A piece of yours picked for Locate, or no longer.
		ListMatch.Hit h = lines.get(i).hit();
		if (h != null && !vsBounty && !picked.remove(h.piece())) picked.add(h.piece());
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		scroll = Math.max(0, Math.min(Math.max(0, lines().size() - rows()), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
