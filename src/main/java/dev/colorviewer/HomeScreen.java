package dev.colorviewer;

import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.Target.Source;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Where the ColorViewer menu opens: your numbers. Four at the top (a click opens their section), then three cards: how your
 * Seymour pieces spread over the tiers, your pieces by kind, your best Seymour pieces.
 */
final class HomeScreen extends PanelScreen {
	private static final int TOP = PanelScreen.TOP, GAP = 10, L = 14, KPI_H = 50, STEP = 20;
	private static final int BLUE = 0xFF60A5FA;

	/** A number at the top: what it counts (one, more), a line under it, its colour, the section a click opens. */
	private record Kpi(String one, String what, IntSupplier n, Supplier<String> note, int argb, int section) {}

	private final List<Kpi> kpis = List.of(
		new Kpi("piece", "pieces", () -> Collection.all().size(), () -> Scan.running() ? "scan running" : Collection.kinds().size() + " kinds", BLUE, 3),
		new Kpi("set complete", "sets complete", () -> (int) SavedSets.all().stream().filter(SavedSets::complete).count(), () -> "of " + SavedSets.all().size() + " saved", SetsScreen.COMPLETE, 0),
		new Kpi("missing", "missing", () -> BountyScreen.rows(null).size(), () -> {
			int n = BountyScreen.owned(BountyScreen.rows(null)).size();
			return n == 0 ? "none owned yet" : n + " already owned";
		}, Ui.GOLD, 2),
		new Kpi("fade ready", "fades ready", () -> ready(1), () -> "from your pieces", Ui.ACCENT, 1));

	/** Grades are slow to work out every frame: once per piece while the screen is open. */
	private final Map<String, Grade> grades = new HashMap<>();

	HomeScreen() {
		super("ColorViewer");
	}

	@Override
	protected void build() {
		grades.clear(); // the ΔE formula may have changed: the tiers are worked out again
	}

	private Grade grade(Piece p) {
		return p.hex().length() != 6 ? null : grades.computeIfAbsent(p.uuid(),
			u -> Grade.of(p.hex(), ColorViewer.catalog.targets(), Grade.LIMITS, t -> t.source() == Source.FADE && !ColorViewer.config.fades));
	}

	private int kpiW() {
		return (pw - 2 * L - 3 * GAP) / 4;
	}

	private int cardW() {
		return (pw - 2 * L - 2 * GAP) / 3;
	}

	/** The number at the top under (x, y), or -1. */
	private int kpiAt(double x, double y) {
		if (y < TOP || y >= TOP + KPI_H) return -1;
		for (int i = 0; i < kpis.size(); i++) {
			int kx = L + i * (kpiW() + GAP);
			if (x >= kx && x < kx + kpiW()) return i;
		}
		return -1;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		int over = kpiAt(mx, my), w = kpiW();
		for (int i = 0; i < kpis.size(); i++) {
			Kpi k = kpis.get(i);
			int x = L + i * (w + GAP);
			boolean on = i == over;
			float dy = Ui.button(g, x, TOP, w, KPI_H, 10, 0xFF22212B, on ? Ui.ACCENT_EDGE : Ui.RAISED_EDGE, on); // a button: it opens its page
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(0, dy);
			int count = k.n().getAsInt();
			var n = Ui.t(String.valueOf(count), Ui.TITLE);
			Ui.text(g, n, x + 10, TOP + 10, k.argb());
			Ui.text(g, Ui.fit(count == 1 ? k.one() : k.what(), Ui.BODY, w - 20 - Ui.width(n)), x + 14 + Ui.width(n), TOP + 10, on ? Ui.TEXT : Ui.SOFT);
			Ui.text(g, Ui.fit(k.note().get(), Ui.SMALL, w - 20), x + 10, TOP + 30, Ui.DIM);
			if (on) Ui.hover = "Open " + MENU[k.section()];
			pose.popMatrix();
		}
		List<Piece> all = Collection.all();
		List<Piece> sey = all.stream().filter(p -> p.kind() == Kind.SEYMOUR).toList();
		int cw = cardW(), cy = TOP + KPI_H + GAP, ch = ph - 10 - cy;
		// Seymour tiers.
		int x = L;
		card(g, "Seymour tiers", x, cy, cw, ch);
		if (sey.isEmpty()) empty(g, x, cy, "No Seymour piece yet");
		else {
			Map<Tier, Integer> by = new java.util.EnumMap<>(Tier.class);
			sey.forEach(p -> by.merge(grade(p) == null ? Tier.T3 : grade(p).tier(), 1, Integer::sum));
			int most = by.values().stream().max(Integer::compare).orElse(1), row = 0;
			for (Tier t : Tier.values()) bar(g, x, cy + 26 + row++ * STEP, cw, t == Tier.PERFECT ? "PERFECT" : t.name(), by.getOrDefault(t, 0), most, Card.tierRgb(t, false));
		}
		// Pieces by kind.
		x += cw + GAP;
		card(g, "By kind", x, cy, cw, ch);
		if (all.isEmpty()) empty(g, x, cy, "Scan your chests to fill this");
		else {
			Map<Kind, Long> by = new java.util.EnumMap<>(Kind.class);
			all.forEach(p -> by.merge(p.kind(), 1L, Long::sum));
			long most = by.values().stream().max(Long::compare).orElse(1L);
			int row = 0;
			for (var e : by.entrySet()) bar(g, x, cy + 26 + row++ * STEP, cw, e.getKey().label, e.getValue(), most, 0xFF000000 | e.getKey().rgb);
		}
		// Your best Seymour pieces: the closest to a colour first; then how many have a word or a hex pattern.
		x += cw + GAP;
		card(g, "Best pieces", x, cy, cw, ch);
		List<Piece> best = sey.stream().filter(p -> grade(p) != null).sorted(Comparator.comparingDouble(p -> grade(p).dE())).limit(6).toList();
		if (best.isEmpty()) empty(g, x, cy, "No Seymour piece yet");
		for (int i = 0; i < best.size(); i++) {
			Piece p = best.get(i);
			Grade gr = grade(p);
			int y = cy + 26 + i * STEP;
			Ui.swatch(g, x + 10, y, 10, 10, p.hex());
			Ui.text(g, Ui.t("#" + p.hex(), Ui.BOLD), x + 26, y + 1, BountyScreen.hexColor(p.hex()));
			Ui.textRight(g, Ui.t(String.format(java.util.Locale.ROOT, "ΔE %.2f", gr.dE()), Ui.SMALL), x + cw - 10, y + 1, Card.tierRgb(gr.tier(), false));
			if (mx >= x && mx < x + cw && my >= y - 4 && my < y + 14) Ui.hover = Lines.name(gr.target()) + (p.where() == null ? "" : " · " + p.where());
		}
		if (!all.isEmpty()) {
			long words = all.stream().filter(p -> HexPattern.word(p.hex()) != null).count(), patterns = all.stream().filter(p -> HexPattern.pattern(p.hex()) != null).count();
			int y = cy + ch - 20;
			Ui.hline(g, x + 8, y - 6, cw - 16, Ui.CARD_EDGE);
			Ui.text(g, Ui.t(words + (words == 1 ? " word" : " words"), Ui.SMALL), x + 10, y, Ui.GOOD_TEXT);
			Ui.textRight(g, Ui.t(patterns + (patterns == 1 ? " hex pattern" : " hex patterns"), Ui.SMALL), x + cw - 10, y, Ui.PATTERN);
		}
	}

	/** A card and its title. */
	private static void card(GuiGraphicsExtractor g, String title, int x, int y, int w, int h) {
		Ui.panel(g, x, y, w, h, 10, Ui.CARD, Ui.CARD_EDGE);
		Ui.text(g, Ui.t(title.toUpperCase(java.util.Locale.ROOT), Ui.LABEL), x + 10, y + 9, Ui.DIM);
	}

	private static void empty(GuiGraphicsExtractor g, int x, int y, String why) {
		Ui.text(g, Ui.t(why, Ui.SMALL), x + 10, y + 28, Ui.MUTED);
	}

	/** A row of a card: its name, a bar as long as n is of most (in its colour), n. */
	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, String name, long n, long most, int argb) {
		Ui.text(g, Ui.t(name, Ui.SMALL), x + 10, y + 1, Ui.SOFT);
		int bx = x + 64, bw = w - 64 - 40;
		Ui.round(g, bx, y + 2, bw, 6, 3, Ui.FIELD);
		if (n > 0) Ui.round(g, bx, y + 2, Math.max(6, bw * n / (float) most), 6, 3, argb);
		Ui.textRight(g, Ui.t(String.valueOf(n), Ui.BOLD), x + w - 10, y + 1, n > 0 ? Ui.TEXT : Ui.HINT);
	}

	@Override
	protected boolean clicked(double x, double y) {
		int i = kpiAt(x, y);
		if (i < 0) return false;
		minecraft.gui.setScreen(open(kpis.get(i).section()));
		return true;
	}
}
