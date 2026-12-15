package dev.colorviewer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A toolbar button and the menu it drops (Filter, Sort, Settings, Export), as on a web page: choices, check boxes (in groups
 * that fold, a box for the whole group), a slider, ascending / descending, actions. Texts are cut to the menu; a menu taller
 * than the room under it scrolls. PanelScreen draws it over everything and gives it the mouse first.
 */
final class Dropdown {
	static final int H = 20;

	private enum Kind {RADIO, CHECK, GROUP, SLIDER, ORDER, ACTION, LINE, HEAD}

	private static final class Row {
		final Kind kind;
		final String label;
		Supplier<String> note;
		/** A dot's colour left of a check box's label, 0 for none. */
		int argb;
		BooleanSupplier on;
		Runnable act;
		/** The group a check box is in, or null. */
		Row group;
		final List<Row> kids = new ArrayList<>();
		DoubleSupplier value;
		DoubleConsumer set;
		double max;

		Row(Kind kind, String label) {
			this.kind = kind;
			this.label = label;
		}

		int h() {
			return switch (kind) {
				case SLIDER -> 36;
				case ORDER -> 22;
				case ACTION -> note == null ? 16 : 26;
				case LINE -> 5;
				case HEAD -> 14;
				default -> 15;
			};
		}
	}

	/** The groups folded, by name: kept while the game runs. */
	private static final Set<String> FOLDED = new HashSet<>();
	final int x, y, w;
	private final String icon;
	private final Supplier<String> label;
	private final boolean primary;
	private int menuW = 170;
	private final List<Row> rows = new ArrayList<>();
	/** The group check boxes go in while one is being added. */
	private Row group;
	boolean open;
	private int scroll;
	/** The slider held, and its track (x, width) when it was taken. */
	private Row held;
	private float trackX, trackW;

	/** A button w wide at (x, y): an icon (Icons' name, or null), its label as it is each frame; primary: in the accent. */
	Dropdown(int x, int y, int w, String icon, Supplier<String> label, boolean primary) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.icon = icon;
		this.label = label;
		this.primary = primary;
	}

	Dropdown width(int menuW) {
		this.menuW = menuW;
		return this;
	}

	private Dropdown add(Row r) {
		if (r.kind == Kind.CHECK && group != null) {
			r.group = group;
			group.kids.add(r);
		} else group = r.kind == Kind.GROUP ? r : null;
		rows.add(r);
		return this;
	}

	/** A small title over the rows after it. */
	Dropdown head(String text) {
		return add(new Row(Kind.HEAD, text.toUpperCase(java.util.Locale.ROOT)));
	}

	Dropdown line() {
		return add(new Row(Kind.LINE, ""));
	}

	/** One choice of several: a dot when it is the one; note, at the right, may be null. */
	Dropdown radio(String label, String note, BooleanSupplier on, Runnable pick) {
		Row r = new Row(Kind.RADIO, label);
		r.note = note == null ? null : () -> note;
		r.on = on;
		r.act = pick;
		return add(r);
	}

	/** A dot of colour argb left of the last row's label (a kind's colour). */
	Dropdown dot(int argb) {
		rows.getLast().argb = argb;
		return this;
	}

	/** A check box, a dot of colour argb (0: none) and its label, a note (a count…) at the right; in the group above if any. */
	Dropdown check(String label, Supplier<String> note, int argb, BooleanSupplier on, Runnable flip) {
		Row r = new Row(Kind.CHECK, label);
		r.note = note;
		r.argb = argb;
		r.on = on;
		r.act = flip;
		return add(r);
	}

	/** A group: the check boxes added after it, until another row that is not one, fold under it; its own box ticks them all. */
	Dropdown group(String label) {
		return add(new Row(Kind.GROUP, label));
	}

	/** A slider 0..max by tenths: its label, the value as note shows it, at the right. */
	Dropdown slider(String label, Supplier<String> note, double max, DoubleSupplier value, DoubleConsumer set) {
		Row r = new Row(Kind.SLIDER, label);
		r.note = note;
		r.max = max;
		r.value = value;
		r.set = set;
		return add(r);
	}

	/** Ascending | Descending: descending is on; a click on the other half flips it. */
	Dropdown order(BooleanSupplier descending, Runnable flip) {
		Row r = new Row(Kind.ORDER, "");
		r.on = descending;
		r.act = flip;
		return add(r);
	}

	/** Something to do, a line of explanation under it (or null); the menu closes. */
	Dropdown action(String label, String note, Runnable run) {
		Row r = new Row(Kind.ACTION, label);
		r.note = note == null ? null : () -> note;
		r.act = run;
		return add(r);
	}

	private int menuX() {
		return x + menuW <= PanelScreen.W - 8 ? x : x + w - menuW;
	}

	private int menuY() {
		return y + H + 3;
	}

	private List<Row> shown() {
		return rows.stream().filter(r -> r.group == null || !FOLDED.contains(r.group.label)).toList();
	}

	private int content() {
		return 8 + shown().stream().mapToInt(Row::h).sum();
	}

	private int menuH() {
		return Math.min(content(), PanelScreen.H - 8 - menuY());
	}

	/** The rows' width: the menu's but its edges and, when it scrolls, its bar. */
	private int rowW() {
		return menuW - 8 - (content() > menuH() ? 5 : 0);
	}

	boolean overButton(double mx, double my) {
		return mx >= x && mx < x + w && my >= y && my < y + H;
	}

	boolean inMenu(double mx, double my) {
		return open && mx >= menuX() && mx < menuX() + menuW && my >= menuY() && my < menuY() + menuH();
	}

	void drawButton(GuiGraphicsExtractor g, int mx, int my) {
		boolean over = overButton(mx, my);
		// Raised as the buttons; open, tinted orange and sunk.
		float dy = Ui.button(g, x, y, w, H, 8, primary ? Ui.ORANGE : open ? Ui.mix(Ui.RAISED, Ui.ACCENT, 0.18f) : Ui.RAISED,
			primary ? Ui.ORANGE_EDGE : open ? Ui.ACCENT_EDGE : Ui.RAISED_EDGE, over || open);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0, dy);
		int c = primary ? 0xFFFFFFFF : over || open ? 0xFFFFFFFF : Ui.TEXT, tx = x + 8;
		if (icon != null) {
			Icons.draw(g, icon, x + 7, y + 5.5f, 9, primary ? c : Ui.SOFT);
			tx = x + 20;
		}
		Ui.text(g, Ui.fit(label.get(), Ui.BODY, x + w - 17 - tx), tx, y + 6, c);
		Icons.draw(g, "chevron", x + w - 15, y + 5.5f, 9, primary ? c : Ui.SOFT);
		pose.popMatrix();
	}

	void drawMenu(GuiGraphicsExtractor g, int mx, int my) {
		int x0 = menuX(), y0 = menuY(), h = menuH(), total = content();
		scroll = Math.clamp(scroll, 0, Math.max(0, total - h));
		Ui.round(g, x0 - 2, y0 + 2, menuW + 4, h + 4, 12, 0x50000000); // a soft shadow
		Ui.panel(g, x0, y0, menuW, h, 9, Ui.SOLID, Ui.SOLID_EDGE);
		int rx = x0 + 4, rw = rowW(), ry = y0 + 4 - scroll;
		for (Row r : shown()) {
			// Only whole rows: a cut one would spill out of the menu.
			if (ry >= y0 + 1 && ry + r.h() <= y0 + h - 1) draw(g, r, rx, ry, rw, mx, my);
			ry += r.h();
		}
		if (total > h) Ui.scrollbar(g, x0 + menuW - 7, y0 + 5, h - 10, scroll, h - 8, total - 8, v -> scroll = v);
	}

	/** A check box 10 units square: 0 empty, 1 ticked, 2 partly (some of a group). */
	static void box(GuiGraphicsExtractor g, float x, float y, int state) {
		if (state == 0) {
			Ui.panel(g, x, y, 10, 10, 3, Ui.FIELD, Ui.mix(Ui.FIELD_EDGE, 0xFFFFFFFF, 0.1f));
			return;
		}
		Ui.gradient(g, x, y, 10, 10, 3, 0xFFFF9A34, 0xFFEE6A10);
		if (state == 1) Ui.check(g, x + 1.25f, y + 2.25f, 1, 0xFFFFFFFF);
		else Ui.round(g, x + 2.5f, y + 4.25f, 5, 1.5f, 0, 0xFFFFFFFF);
	}

	private static int state(Row group) {
		long on = group.kids.stream().filter(k -> k.on.getAsBoolean()).count();
		return on == 0 ? 0 : on == group.kids.size() ? 1 : 2;
	}

	private void draw(GuiGraphicsExtractor g, Row r, int rx, int ry, int rw, int mx, int my) {
		boolean over = mx >= rx && mx < rx + rw && my >= ry && my < ry + r.h();
		switch (r.kind) {
			case HEAD -> Ui.text(g, Ui.fit(r.label, Ui.SMALL, rw - 8), rx + 4, ry + 4, Ui.DIM);
			case LINE -> Ui.hline(g, rx + 2, ry + 2, rw - 4, Ui.CARD_EDGE);
			case RADIO -> {
				boolean on = r.on.getAsBoolean();
				if (over) Ui.round(g, rx, ry, rw, r.h(), 7, Ui.ROW_HOVER);
				Ui.circle(g, rx + 8.5f, ry + 7.5f, 4.5f, Ui.FIELD);
				Ui.ring(g, rx + 8.5f, ry + 7.5f, 4.5f, on ? Ui.ACCENT : Ui.mix(Ui.FIELD_EDGE, 0xFFFFFFFF, 0.1f));
				if (on) Ui.circle(g, rx + 8.5f, ry + 7.5f, 2.5f, Ui.ACCENT);
				int tx = rx + 18;
				if (r.argb != 0) {
					Ui.circle(g, tx + 2.5f, ry + 7.5f, 3, r.argb);
					tx += 9;
				}
				label(g, r, tx, ry, rx + rw, on);
			}
			case CHECK, GROUP -> {
				if (over) Ui.round(g, rx, ry, rw, r.h(), 7, Ui.ROW_HOVER);
				int bx = rx + 3 + (r.group != null ? 24 : 0);
				if (r.kind == Kind.GROUP) {
					Icons.draw(g, FOLDED.contains(r.label) ? "next" : "chevron", rx + 1, ry + 3, 9, Ui.MUTED);
					bx += 11;
				}
				int state = r.kind == Kind.GROUP ? state(r) : r.on.getAsBoolean() ? 1 : 0;
				box(g, bx, ry + 2.5f, state);
				int tx = bx + 15;
				if (r.argb != 0) {
					Ui.circle(g, tx + 2.5f, ry + 7.5f, 3, r.argb);
					tx += 9;
				}
				label(g, r, tx, ry, rx + rw, state > 0 || r.kind == Kind.GROUP);
			}
			case SLIDER -> {
				Ui.text(g, Ui.fit(r.label, Ui.BODY, rw - 60), rx + 4, ry + 3, Ui.TEXT);
				if (r.note != null) Ui.textRight(g, Ui.fit(r.note.get(), Ui.BOLD, 56), rx + rw - 4, ry + 3, Ui.ACCENT);
				Ui.slider(g, rx + 10, ry + 16, rw - 20, r.max, Double.NaN, Math.min(r.value.getAsDouble(), r.max), mx, my, held == r);
			}
			case ORDER -> {
				boolean desc = r.on.getAsBoolean();
				int half = (rw - 6) / 2;
				for (int i = 0; i < 2; i++) {
					boolean on = (i == 1) == desc;
					int bx = rx + 2 + i * (half + 2);
					boolean in = mx >= bx && mx < bx + half && my >= ry + 3 && my < ry + 19;
					if (on) Ui.accent(g, bx, ry + 3, half, 16);
					else Ui.panel(g, bx, ry + 3, half, 16, 7, in ? Ui.GHOST_HOVER : Ui.GHOST, Ui.FIELD_EDGE);
					int c = on ? 0xFFFFFFFF : in ? Ui.TEXT : Ui.SOFT;
					var text = Ui.fit(i == 0 ? "Ascending" : "Descending", Ui.BODY, half - 16);
					float cx = bx + half / 2f + 4;
					Ui.icon(g, i == 0 ? "▴" : "▾", cx - (Ui.width(text) - 1) / 2f - 6, ry + 11, c);
					Ui.textMiddle(g, text, cx, ry + 11, c);
				}
			}
			case ACTION -> {
				if (over) Ui.round(g, rx, ry, rw, r.h(), 7, Ui.ROW_HOVER);
				Ui.text(g, Ui.fit(r.label, Ui.BODY, rw - 12), rx + 6, ry + 4, over ? 0xFFFFFFFF : Ui.TEXT);
				if (r.note != null) Ui.text(g, Ui.fit(r.note.get(), Ui.SMALL, rw - 12), rx + 6, ry + 15, Ui.DIM);
			}
		}
	}

	/** A row's label from tx, its note right-aligned at right; both cut to fit. */
	private static void label(GuiGraphicsExtractor g, Row r, int tx, int ry, int right, boolean on) {
		String note = r.note == null ? null : r.note.get();
		int nw = note == null ? 0 : Math.min(Ui.width(Ui.t(note, Ui.SMALL)), (right - tx) / 2) + 6;
		Ui.text(g, Ui.fit(r.label, Ui.BODY, right - tx - nw - 4), tx, ry + 4, on ? Ui.TEXT : Ui.SOFT);
		if (note != null) Ui.textRight(g, Ui.fit(note, Ui.SMALL, nw - 6), right - 4, ry + 4, Ui.DIM);
	}

	/** A click in the open menu: what the row under it does; an action also closes the menu. */
	void click(double mx, double my) {
		int rx = menuX() + 4, rw = rowW(), ry = menuY() + 4 - scroll;
		for (Row r : shown()) {
			if (my >= ry && my < ry + r.h()) {
				switch (r.kind) {
					case RADIO, CHECK -> r.act.run();
					case GROUP -> {
						if (mx < rx + 13) {
							if (!FOLDED.remove(r.label)) FOLDED.add(r.label);
						} else {
							boolean all = state(r) == 1; // all ticked: untick them all; else tick the rest
							for (Row k : r.kids) if (k.on.getAsBoolean() == all) k.act.run();
						}
					}
					case SLIDER -> {
						held = r;
						trackX = rx + 10;
						trackW = rw - 20;
						dragged(mx);
					}
					case ORDER -> {
						if ((mx >= rx + rw / 2f) != r.on.getAsBoolean()) r.act.run();
					}
					case ACTION -> {
						open = false;
						r.act.run();
					}
					default -> {}
				}
				return;
			}
			ry += r.h();
		}
	}

	/** The slider held follows the mouse; whether one is held. */
	boolean dragged(double mx) {
		if (held == null) return false;
		held.set.accept(Ui.sliderValue(mx, trackX, trackW, held.max));
		return true;
	}

	void released() {
		held = null;
	}

	boolean scrolled(double mx, double my, double amount) {
		if (!inMenu(mx, my)) return false;
		scroll = Math.clamp(scroll - (int) Math.signum(amount) * 15, 0, Math.max(0, content() - menuH()));
		return true;
	}
}
