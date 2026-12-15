package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.ListMatch;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.Sort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * List › Find pieces: a list pasted (text, a Google Sheets copy: a piece and its hex on each line) lights its pieces up until
 * cleared (Highlight.find): yours of the same hex at once, with where they are, waypoints on chests of the world and, in
 * Storage, the pages and backpacks that hold them; the others wherever you open them.
 */
final class FindScreen extends PanelScreen {
	private static final int LX = BountyScreen.LX, LY = BountyScreen.LY, ROW = 18;
	private static final int C_PIECE = LX + 10, C_HEX = LX + 58, C_MINE = LX + 140, C_WHERE = LX + 340;
	private static final String[] HEADS = {"PIECE", "HEX", "YOURS", "LOCATION"};
	private static final int[] HEAD_X = {C_PIECE, C_HEX, C_MINE, C_WHERE};
	private static final boolean[] SORTABLE = {true, true, true, true};
	/** The order: the list's own, or by a column (the pieces not scanned last). */
	static final Sort SORT = new Sort();
	private int scroll;

	/** A line: a piece of the list, and one of yours of its hex (null: none scanned). */
	private record Line(ListMatch.Want want, Piece piece) {}

	FindScreen() {
		super("ColorViewer · Find pieces");
	}

	@Override
	protected int section() {
		return 2;
	}

	@Override
	protected int sub() {
		return 2;
	}


	@Override
	protected String status() {
		List<ListMatch.Want> wants = Highlight.wants();
		if (wants.isEmpty()) return null;
		long found = wants.stream().filter(w -> !ListMatch.hits(w, Collection.all(), 0, false).isEmpty()).count();
		return found + " of " + wants.size() + " in your collection";
	}

	private static List<Line> lines() {
		List<Line> out = new ArrayList<>();
		for (ListMatch.Want w : Highlight.wants()) {
			List<ListMatch.Hit> hits = ListMatch.hits(w, Collection.all(), 0, false);
			if (hits.isEmpty()) out.add(new Line(w, null));
			hits.forEach(h -> out.add(new Line(w, h.piece())));
		}
		return SORT.sort(out.stream(), (a, b) -> 0, c -> switch (c) { // a sort is stable: (a, b) -> 0 keeps the list's order
			case 0 -> Comparator.comparingInt((Line l) -> l.want().slot() == null ? -1 : Catalog.SLOTS.indexOf(l.want().slot()));
			case 1 -> Comparator.comparing((Line l) -> HexPattern.axbxcx(l.want().hex())).thenComparing(l -> l.want().hex());
			case 2 -> Comparator.comparing((Line l) -> l.piece() == null ? "~" : l.piece().name(), String.CASE_INSENSITIVE_ORDER);
			default -> Comparator.comparing((Line l) -> l.piece() == null || l.piece().where() == null ? "~" : l.piece().where(), String.CASE_INSENSITIVE_ORDER);
		});
	}

	private int rows() {
		return BountyScreen.visible(this);
	}

	@Override
	protected void build() {
		addRenderableWidget(new TextButton(RIGHT - 96, TOOL_Y, 96, 20, "Paste list", Look.PRIMARY, null, () -> {
			List<ListMatch.Want> read = ListMatch.parse(minecraft.keyboardHandler.getClipboard());
			if (read.isEmpty()) {
				toast("No hex read: copy a list with a hex on each line");
				return;
			}
			Highlight.find(read);
			scroll = 0;
		}).icon("copy", 0));
		addRenderableWidget(new TextButton(RIGHT - 96 - 6 - 60, TOOL_Y, 60, 20, "Clear", Look.GHOST, null, () -> {
			Highlight.clear();
			scroll = 0;
		}).icon("close", 0));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		BountyScreen.listFrame(g, this, HEADS, HEAD_X, -1, SORTABLE, SORT, "the list's order", mx, my);
		List<Line> lines = lines();
		if (lines.isEmpty()) {
			Ui.wrap(g, "Copy a list (text, or cells of Google Sheets) with a piece and its hex on each line, then press Paste list. Its pieces light up in "
				+ "your containers, and in Storage the pages and backpacks that hold them, until you press Clear.", Ui.SMALL, pw / 2f, LY + 50, pw - 100, Ui.MUTED);
			return;
		}
		for (int i = scroll; i < Math.min(lines.size(), scroll + rows()); i++) {
			Line l = lines.get(i);
			ListMatch.Want w = l.want();
			int y = LY + (i - scroll) * ROW;
			if (BountyScreen.onRow(pw, mx) && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, pw - BountyScreen.ROW_END - LX - 3, ROW, 6, Ui.ROW_HOVER);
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
			Piece p = l.piece();
			if (p == null) {
				Ui.text(g, Ui.fit("not scanned: lit when you open where it is", Ui.SMALL, pw - BountyScreen.ROW_END - 4 - C_MINE), C_MINE, y + 5, Ui.HINT);
				continue;
			}
			Ui.text(g, Ui.fit(p.name(), Ui.BODY, C_WHERE - C_MINE - 8), C_MINE, y + 5, Ui.GOOD_TEXT);
			Ui.text(g, Ui.fit(p.where() == null ? "unknown" : p.where(), Ui.SMALL, pw - BountyScreen.ROW_END - 4 - C_WHERE), C_WHERE, y + 5, Ui.DIM);
		}
		Ui.scrollbar(g, pw - LX - 7, LY, rows() * ROW - 2, scroll, rows(), lines.size(), v -> scroll = v);
	}

	@Override
	protected boolean clicked(double x, double y) {
		int col = BountyScreen.headAt(HEADS, HEAD_X, SORTABLE, x, y);
		if (col < 0) return false;
		SORT.click(col);
		scroll = 0;
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		scroll = Math.max(0, Math.min(Math.max(0, lines().size() - rows()), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
