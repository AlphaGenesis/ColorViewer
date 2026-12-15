package dev.colorviewer;

import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** /cv help, and the "?" by the sidebar's logo: how to start, every command and what it does, what each tag means. Scrolls. */
final class HelpScreen extends PanelScreen {
	/** The commands, as a table: the command, then what it does. */
	static final String[][] COMMANDS = {
		{"/cv", "Opens the menu (/colorviewer works the same)"},
		{"/cv sets", "Opens the set builder"},
		{"/cv missing", "Opens List › Missing: what your sets still need"},
		{"/cv hexpedia", "Opens Collection › Hexpedia: your pieces and sets, as items"},
		{"/cv config", "Opens the settings"},
		{"/cv help", "Opens this page"},
		{"/cv scan start", "Records the chests, backpacks and ender chest pages you open"},
		{"/cv scan stop", "Stops recording"},
		{"/cv locate <hex>", "Lights up that hex, or a 0x0x0x pattern, like Find pieces"},
		{"/cv clear", "Removes the highlights and waypoints"},
		{"/cv refresh", "Downloads the colour lists again"}};

	/** How to start, a step a line. */
	private static final String[] STEPS = {
		"Scan: pick your SkyBlock profile and the kinds to keep, press Start the scan, then open your chests, backpacks and ender chest pages.",
		"Hover a leather piece: its info card shows its closest colour, the ΔE to it, its tier and its tags.",
		"Set builder: the sets your pieces complete, by database. Best Match saves all of them at once.",
		"Custom fade: pick a first and a last colour, or let Smart fade find the fades among your pieces.",
		"List: Missing keeps what your sets still need, Compare checks a list against yours, Find pieces lights up a pasted list.",
		"Collection: every piece scanned, to filter, sort, export or locate."};

	private static final int X = 24, ROW = 14, COL = 120;
	private int scroll;

	/** The screen Help was opened from: its "?" again goes back there (null: it closes). */
	final PanelScreen back;

	HelpScreen() {
		this(null);
	}

	HelpScreen(PanelScreen back) {
		super("ColorViewer · Help");
		this.back = back;
	}

	@Override
	protected int section() {
		return -2; // none of the sidebar's: its "?" button
	}

	@Override
	protected void build() {}

	/** A line of the page: its height, and how it draws from (x, y). */
	private record Line(int h, BiConsumer<GuiGraphicsExtractor, Integer> draw) {}

	private int textW() {
		return pw - X - 34;
	}

	/** Words wrapped to w from the left, a line each. */
	private static List<String> wrap(String s, Ui.Face face, int w) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : s.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && Ui.width(Ui.t(next, face)) > w) {
				out.add(line);
				line = word;
			} else line = next;
		}
		if (!line.isEmpty()) out.add(line);
		return out;
	}

	private List<Line> lines() {
		List<Line> out = new ArrayList<>();
		heading(out, "GETTING STARTED");
		for (int i = 0; i < STEPS.length; i++) {
			List<String> ls = wrap(STEPS[i], Ui.SMALL, textW() - 14);
			String n = (i + 1) + ".";
			for (int j = 0; j < ls.size(); j++) {
				String l = ls.get(j);
				boolean first = j == 0;
				out.add(new Line(11, (g, y) -> {
					if (first) Ui.text(g, Ui.t(n, Ui.SMALL), X, y, Ui.ACCENT);
					Ui.text(g, Ui.t(l, Ui.SMALL), X + 14, y, Ui.SOFT);
				}));
			}
			out.add(new Line(3, (g, y) -> {}));
		}
		heading(out, "COMMANDS");
		out.add(new Line(ROW, (g, y) -> {
			Ui.text(g, Ui.t("COMMAND", Ui.LABEL), X, y + 3, Ui.DIM);
			Ui.text(g, Ui.t("WHAT IT DOES", Ui.LABEL), X + COL, y + 3, Ui.DIM);
			Ui.hline(g, X - 4, y + ROW - 1, textW() + 8, Ui.CARD_EDGE);
		}));
		for (String[] c : COMMANDS) out.add(new Line(ROW, (g, y) -> {
			Ui.text(g, Ui.t(c[0], Ui.BODY), X, y + 3, Ui.ACCENT);
			Ui.text(g, Ui.fit(c[1], Ui.SMALL, textW() - COL), X + COL, y + 4, Ui.SOFT);
			Ui.hline(g, X - 4, y + ROW - 1, textW() + 8, Ui.alpha(Ui.CARD_EDGE, 0.5f));
		}));
		out.add(new Line(6, (g, y) -> {}));
		heading(out, "TAGS");
		out.add(new Line(16, (g, y) -> Ui.text(g, Ui.t(String.format(Locale.ROOT, "Tiers by ΔE to the closest colour:  T0 ≤ %.0f · T1 ≤ %.0f · T2 ≤ %.0f · above: T3",
			Grade.LIMITS[0], Grade.LIMITS[1], Grade.LIMITS[2]), Ui.SMALL), X, y + 3, Ui.SOFT)));
		out.add(new Line(16, (g, y) -> {
			float x = X;
			x += Ui.chip(g, "PERFECT", x, y, Ui.GOLD, Ui.soft(Ui.GOLD), Ui.edge(Ui.GOLD)) + 3;
			for (Tier t : new Tier[] {Tier.T0, Tier.T1, Tier.T2, Tier.T3}) {
				int c = Card.tierRgb(t, false);
				x += Ui.chip(g, t.name(), x, y, c, Ui.soft(c), Ui.edge(c)) + 3;
			}
			for (Tier t : new Tier[] {Tier.T0, Tier.T1, Tier.T2}) {
				int c = Card.tierRgb(t, true);
				x += Ui.chip(g, t.name() + " Fade", x, y, c, Ui.soft(c), Ui.edge(c)) + 3;
			}
			int f = Card.tierRgb(Tier.T1, false);
			Ui.chip(g, "Fake T1", x, y, f, Ui.soft(f), Ui.edge(f));
		}));
		for (String s : wrap("PERFECT: the very hex. Fade: close to a fade dye stage. Fake: the colour of another slot (a helmet's colour on boots).", Ui.SMALL, textW()))
			out.add(new Line(11, (g, y) -> Ui.text(g, Ui.t(s, Ui.SMALL), X, y, Ui.MUTED)));
		out.add(new Line(4, (g, y) -> {}));
		out.add(new Line(16, (g, y) -> {
			float x = X;
			for (String p : new String[] {"Paired", "Repeating", "Palindrome", "AxBxCx", "Quad", "Quint", "Sextuple"}) x += Ui.tag(g, p, x, y, Ui.PATTERN) + 3;
			for (String w : new String[] {"Word", "Fake word"}) x += Ui.tag(g, w, x, y, Ui.GOOD) + 3;
		}));
		for (String s : wrap("Hex patterns: repeated digits in the hex. Words: a word in it (yours are set in Settings); fake words read 3 as E, 4 as A, 5 as S.", Ui.SMALL, textW()))
			out.add(new Line(11, (g, y) -> Ui.text(g, Ui.t(s, Ui.SMALL), X, y, Ui.MUTED)));
		return out;
	}

	private static void heading(List<Line> out, String s) {
		out.add(new Line(18, (g, y) -> Ui.text(g, Ui.t(s, Ui.LABEL), X, y + 6, Ui.DIM)));
	}

	/** The room for lines: inside the card, under its top and over its bottom. */
	private int room() {
		return ph - 10 - 8 - (TOP + 4);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.panel(g, 14, TOP, pw - 28, ph - 10 - TOP, 9, Ui.CARD, Ui.CARD_EDGE);
		List<Line> lines = lines();
		int total = lines.stream().mapToInt(Line::h).sum();
		scroll = Math.clamp(scroll, 0, Math.max(0, total - room()));
		// Only the lines whole in the card: none is drawn cut.
		int y = TOP + 4 - scroll;
		for (Line l : lines) {
			if (y >= TOP + 4 && y + l.h() <= TOP + 4 + room()) l.draw().accept(g, y);
			y += l.h();
		}
		Ui.scrollbar(g, pw - 21, TOP + 6, room() - 4, scroll, room(), total, v -> scroll = v);
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		scroll = Math.max(0, scroll - (int) Math.signum(amount) * 22);
		return true;
	}
}
