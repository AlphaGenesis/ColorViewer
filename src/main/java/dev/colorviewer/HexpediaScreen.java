package dev.colorviewer;

import static dev.colorviewer.BountyScreen.LX;

import dev.colorviewer.Config.Saved;
import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Family;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * /cv hexpedia: the profile's pieces as items, in a grid of slots that scrolls down (Collection), or its saved sets as
 * columns of armour slots, helmet to boots, side by side and scrolling across (Sets); as a gradient (by hue, then the
 * greys) or newest first, either way reversed by a second click; only the kinds ticked. A piece under the mouse shows its
 * card: hex, name, tags, closest colour, where it is. At the foot, each colour's share of the pieces shown.
 */
final class HexpediaScreen extends PanelScreen {
	/** The tab (0 Collection, 1 Sets), the order and its direction, the kinds shown: as they were left. */
	static int tab;
	static boolean gradient = true, reversed;
	static final Set<Kind> kinds = java.util.EnumSet.allOf(Kind.class);
	/** The colour families, round the wheel then the neutrals, and the colour their name is written in. */
	private static final String[] FAMILIES = {"Red", "Orange", "Brown", "Yellow", "Green", "Blue", "Purple", "Pink", "White", "Gray", "Black"};
	private static final int[] FAMILY_RGB = {0xFFE5484D, 0xFFF5A524, 0xFFB07A4A, 0xFFF5D90A, 0xFF46A758, 0xFF3E8EF7, 0xFFA06EE0, 0xFFE86BB0, 0xFFF0F0F0, 0xFF9A9A9A, 0xFF6A6A6A};
	/** Collection: a slot and its pitch; the grid from (GX, GY), COLS × ROWS shown. */
	private static final int SLOT = 20, PITCH = 22, GX = LX + 10, GY = TOP + 10, COLS = 23, ROWS = 11;
	/** Sets: a slot, its pitch down, a column's pitch across; the columns from (SX, SY), SHOWN of them. */
	private static final int S_SLOT = 44, S_PITCH = 48, S_COL = 52, SX = LX + 15, SY = TOP + 34, SHOWN = 10;
	/** The first row (Collection) or column (Sets) shown. */
	private int row, col;
	/** Under the mouse this frame, for its card: a piece, or a set's slot (its piece or, missing, the colour wanted). */
	private Piece hoverPiece;
	private Saved hoverSet;
	private String hoverWanted;
	/** The slot under the mouse: its left, top and size. */
	private float hoverX, hoverY, hoverSize;

	HexpediaScreen() {
		super("ColorViewer · Hexpedia");
	}

	@Override
	protected int section() {
		return 3;
	}

	@Override
	protected int sub() {
		return 1;
	}

	@Override
	protected void build() {
		String[] tabs = {"Collection", "Sets"};
		for (int i = 0; i < 2; i++) {
			int n = i;
			addRenderableWidget(new TextButton(LX + i * 92, TOOL_Y, 86, 20, tabs[i], Look.TAB, () -> tab == n, () -> {
				tab = n;
				row = col = 0;
			}));
		}
		// Kinds: those you have, each with how many.
		Dropdown k = drop(new Dropdown(LX + 184, TOOL_Y, BountyScreen.FILTER_W, "filter", () -> kinds.containsAll(Collection.kinds()) ? "All" : "Filtered", false)).width(170);
		k.head("Kinds");
		for (Kind kind : Collection.kinds()) {
			k.check(kind.label, () -> String.valueOf(Collection.all().stream().filter(p -> p.kind() == kind).count()), 0xFF000000 | kind.rgb,
				() -> kinds.contains(kind), () -> {
					if (!kinds.remove(kind)) kinds.add(kind);
				});
		}
		addRenderableWidget(new TextButton(RIGHT - 172, TOOL_Y, 84, 20, () -> "Gradient" + arrow(true), Look.TAB, () -> gradient, () -> order(true)));
		addRenderableWidget(new TextButton(RIGHT - 84, TOOL_Y, 84, 20, () -> "Newest" + arrow(false), Look.TAB, () -> !gradient, () -> order(false)));
	}

	/** An order chosen; chosen again, reversed (a third time, back). */
	private void order(boolean byGradient) {
		reversed = gradient == byGradient && !reversed;
		gradient = byGradient;
		row = col = 0;
	}

	/** The chosen order's direction: ▾ as it comes, ▴ reversed. */
	private static String arrow(boolean byGradient) {
		return gradient != byGradient ? "" : reversed ? " ▴" : " ▾";
	}

	@Override
	protected void changed() {
		row = col = 0;
	}

	List<Piece> pieces() {
		Comparator<Piece> newest = Comparator.comparingLong(Piece::seen).reversed(), by = gradient ? Comparator.comparing(Piece::hex, ColorMath.GRADIENT).thenComparing(newest) : newest;
		return Collection.all().stream().filter(p -> kinds.contains(p.kind())).sorted(reversed ? by.reversed() : by).toList();
	}

	List<Saved> sets() {
		Comparator<Saved> newest = Comparator.comparingLong(Saved::at).reversed(), by = gradient ? Comparator.comparing(HexpediaScreen::average, ColorMath.GRADIENT).thenComparing(newest) : newest;
		return SavedSets.all().stream().filter(s -> s.db().kinds.stream().anyMatch(kinds::contains)).sorted(reversed ? by.reversed() : by).toList();
	}

	/** A set's colour: the mean of its slots', each its piece's or, missing, the one wanted. */
	private static String average(Saved s) {
		int r = 0, g = 0, b = 0, n = 0;
		for (var e : s.wanted().entrySet()) {
			Piece p = piece(s, e.getKey());
			String hex = p != null ? p.hex() : e.getValue();
			if (hex == null || !hex.matches("[0-9A-Fa-f]{6}")) continue;
			int[] c = ColorMath.rgb(hex);
			r += c[0];
			g += c[1];
			b += c[2];
			n++;
		}
		return n == 0 ? "" : ColorMath.hex((r / n) << 16 | (g / n) << 8 | b / n);
	}

	/** The piece of the collection in a set's slot, or null. */
	private static Piece piece(Saved s, String slot) {
		String uuid = s.pieces().get(slot);
		return uuid == null ? null : Collection.get(uuid);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.panel(g, LX, TOP, pw - 28, ph - 10 - TOP, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.hline(g, LX + 6, FOOT_Y - 6, pw - 40, Ui.CARD_EDGE);
		hoverPiece = null;
		hoverSet = null;
		hoverWanted = null;
		if (tab == 0) {
			List<Piece> list = pieces();
			grid(g, list, mx, my);
			colours(g, list, mx, my);
		} else {
			List<Saved> list = sets();
			columns(g, list, mx, my);
			int all = SavedSets.all().size();
			CollectionScreen.foot(g, List.of(Ui.t((list.size() == all ? "" : list.size() + " of ") + all + (all == 1 ? " set" : " sets"), Ui.SMALL)), List.of(Ui.TEXT), pw - 24, mx, my);
		}
		// The order chosen, under the mouse: what a click does.
		if (my >= TOOL_Y && my < TOOL_Y + 20 && mx >= (gradient ? RIGHT - 172 : RIGHT - 84) && mx < (gradient ? RIGHT - 88 : RIGHT)) Ui.hover = reversed ? "Click: back" : "Click: reversed";
	}

	/** At the foot: the pieces shown (of how many) and each colour's share of them, the largest first; at the right, as a bar. */
	private void colours(GuiGraphicsExtractor g, List<Piece> list, int mx, int my) {
		int[] counts = new int[FAMILIES.length];
		List<String> names = List.of(FAMILIES);
		for (Piece p : list) if (p.hex().matches("[0-9A-Fa-f]{6}")) counts[names.indexOf(Family.of(p.hex()).name())]++;
		int total = java.util.Arrays.stream(counts).sum(), all = Collection.all().size();
		List<net.minecraft.network.chat.Component> parts = new ArrayList<>();
		List<Integer> rgb = new ArrayList<>();
		parts.add(Ui.t((list.size() == all ? "" : list.size() + " of ") + all + (all == 1 ? " piece" : " pieces"), Ui.SMALL));
		rgb.add(Ui.TEXT);
		java.util.stream.IntStream.range(0, FAMILIES.length).filter(i -> counts[i] > 0).boxed().sorted(Comparator.comparingInt(i -> -counts[i])).forEach(i -> {
			parts.add(Ui.t(Math.round(100f * counts[i] / total) + "% " + FAMILIES[i], Ui.SMALL));
			rgb.add(FAMILY_RGB[i]);
		});
		CollectionScreen.foot(g, parts, rgb, pw - BountyScreen.ROW_END - CollectionScreen.BAR_W - 12, mx, my);
		CollectionScreen.shareBar(g, pw - BountyScreen.ROW_END, names, java.util.Arrays.stream(counts).boxed().toList(),
			java.util.Arrays.stream(FAMILY_RGB).boxed().toList(), "Colours", mx, my);
	}

	/** One slot: nothing behind its piece but under the mouse, a light square; a missing piece's, tinted with {@code tint} (0: none). Whether the mouse is on it. */
	private static boolean slot(GuiGraphicsExtractor g, float x, float y, int size, int tint, int mx, int my) {
		boolean over = mx >= x && mx < x + size && my >= y && my < y + size;
		if (tint != 0 || over) Ui.round(g, x, y, size, size, 3, tint != 0 ? Ui.alpha(tint, over ? 0.5f : 0.3f) : Ui.ROW_HOVER);
		return over;
	}

	private void grid(GuiGraphicsExtractor g, List<Piece> list, int mx, int my) {
		int rows = (list.size() + COLS - 1) / COLS;
		row = Math.clamp(row, 0, Math.max(0, rows - ROWS));
		if (list.isEmpty()) Ui.text(g, Ui.t("Empty: scan your chests (the Scan tab).", Ui.SMALL), GX, GY + 4, Ui.MUTED);
		for (int i = row * COLS; i < Math.min(list.size(), (row + ROWS) * COLS); i++) {
			Piece p = list.get(i);
			float x = GX + (i % COLS) * PITCH, y = GY + (i / COLS - row) * PITCH;
			if (slot(g, x, y, SLOT, 0, mx, my)) hover(p, null, null, x, y, SLOT);
			Ui.item(g, Ui.leather(Math.max(0, Catalog.SLOTS.indexOf(p.slot())), p.hex()), x + 2, y + 2, 1);
		}
		Ui.scrollbar(g, pw - 21, GY, ROWS * PITCH - 2, row, ROWS, rows, v -> row = v);
	}

	private void columns(GuiGraphicsExtractor g, List<Saved> list, int mx, int my) {
		col = Math.clamp(col, 0, Math.max(0, list.size() - SHOWN));
		if (list.isEmpty()) Ui.text(g, Ui.t("No set saved yet: build one in the Set builder.", Ui.SMALL), GX, GY + 4, Ui.MUTED);
		for (int i = col; i < Math.min(list.size(), col + SHOWN); i++) {
			Saved s = list.get(i);
			float x = SX + (i - col) * S_COL;
			for (int k = 0; k < 4; k++) {
				String slot = Catalog.SLOTS.get(k), wanted = s.wanted().get(slot);
				Piece p = piece(s, slot);
				float y = SY + k * S_PITCH;
				// A slot the set wants but has no piece for: tinted with the colour wanted.
				int edge = p == null && wanted != null && wanted.matches("[0-9A-Fa-f]{6}") ? 0xFF000000 | Integer.parseInt(wanted, 16) : 0;
				boolean over = slot(g, x, y, S_SLOT, edge, mx, my);
				if (over && (p != null || wanted != null)) hover(p, s, wanted, x, y, S_SLOT);
				if (p != null) Ui.item(g, Ui.leather(k, p.hex()), x + 4, y + 4, 2.25f);
			}
		}
		Ui.scrollbarAcross(g, SX, SY + 4 * S_PITCH + 2, SHOWN * S_COL - 8, col, SHOWN, list.size(), v -> col = v);
	}

	private void hover(Piece p, Saved s, String wanted, float x, float y, float size) {
		hoverPiece = p;
		hoverSet = s;
		hoverWanted = wanted;
		hoverX = x;
		hoverY = y;
		hoverSize = size;
	}

	/** The card of what is under the mouse, beside it, kept inside the panel. */
	@Override
	protected void overlay(GuiGraphicsExtractor g, int mx, int my) {
		if (hoverPiece == null && hoverWanted == null) return;
		g.nextStratum(); // over the items
		record Line(String text, Ui.Face face) {}
		List<Line> lines = new ArrayList<>();
		if (hoverSet != null) lines.add(new Line(hoverSet.name() + " · " + hoverSet.db().label, Ui.BOLD));
		Piece p = hoverPiece;
		Grade gr = p == null ? null : CollectionScreen.gradeOf(p);
		String hex = p != null ? p.hex() : hoverWanted;
		lines.add(new Line(p != null ? p.name() : "Missing: wants #" + hex, Ui.BODY));
		if (gr != null) lines.add(new Line("Closest: " + gr.target().name() + " · ΔE " + String.format(Locale.ROOT, "%.2f", gr.dE()), Ui.SMALL));
		if (p != null && p.where() != null && !p.where().isEmpty()) lines.add(new Line(p.where(), Ui.SMALL));
		List<Card.Chip> chips = p == null ? List.of() : CollectionScreen.tags(p, gr);
		int chipsW = chips.stream().mapToInt(c -> Ui.width(Ui.t(c.text(), Ui.LABEL)) + 10).sum() + (p != null && Card.shows(p.clean()) ? 60 : 0);
		int w = 16 + Math.max(Math.max(chipsW, 80), lines.stream().mapToInt(l -> Ui.width(Ui.t(l.text(), l.face()))).max().orElse(0));
		w = Math.min(w, pw - 8);
		int h = 8 + 14 + lines.size() * 12 + (chips.isEmpty() ? 0 : 14);
		int x = Math.round(hoverX + hoverSize + 6 + w <= pw - 4 ? hoverX + hoverSize + 6 : hoverX - 6 - w); // right of the slot, else left
		int y = Math.round(Math.clamp(hoverY, 4, ph - 4 - h));
		Ui.panel(g, x, y, w, h, 8, Ui.SOLID, Ui.SOLID_EDGE);
		int ty = y + 6, title = hoverSet != null ? 1 : 0; // the set's name first, then the hex
		for (int i = 0; i < lines.size(); i++) {
			if (i == title) {
				Ui.swatch(g, x + 8, ty, 10, 10, hex);
				boolean any = hex != null && hex.length() == 6;
				Ui.text(g, Ui.t(any ? "#" + hex : "No colour", Ui.BOLD), any ? x + 22 : x + 8, ty + 1, any ? BountyScreen.hexColor(hex) : Ui.MUTED);
				ty += 14;
			}
			Line l = lines.get(i);
			Ui.text(g, Ui.fit(l.text(), l.face(), w - 16), x + 8, ty, i <= title ? Ui.TEXT : Ui.SOFT);
			ty += 12;
		}
		float cx = x + 8;
		for (Card.Chip c : chips) cx += Ui.tag(g, c.text(), cx, ty, c.argb()) + 2;
		if (p != null && Card.shows(p.clean())) Card.cleanChip(g, p.clean(), cx, ty);
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		if (tab == 0) row = Math.max(0, row - (int) Math.signum(amount));
		else col = Math.max(0, col - (int) Math.signum(amount)); // the wheel moves the sets across; draw() keeps it in range
		return true;
	}
}
