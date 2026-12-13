package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.Widgets.Tile;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** /colorviewer config: the ΔE formula, fades, hex patterns, the reveal (Gamble) and its style, the colour list, the collection, sizes. */
final class SettingsScreen extends PanelScreen {
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault());
	/** Rows: the toolbar (the reveal's style, the ΔE formula ▾), the tag legend, the toggles, then on the left the colour list, the collection, the interface (the lookup at the right). */
	private static final int TAGS_Y = 66, TILES_Y = 128, LIST_Y = 174, COLL_Y = 222, UI_Y = 268;
	/** "Delete collection" was pressed once: the next press deletes. */
	private boolean confirmDelete;

	SettingsScreen() {
		super("ColorViewer · Settings");
	}

	@Override
	protected int section() {
		return 5;
	}

	@Override
	protected void build() {
		Config c = ColorViewer.config;
		int tw = (pw - 28 - 24) / 4;
		addRenderableWidget(new Tile(14, TILES_Y, tw, 36, "Fades", "Fade dye stages", Ui.ACCENT, () -> c.fades, () -> {
			c.fades = !c.fades;
			save();
		}));
		addRenderableWidget(new Tile(14 + tw + 8, TILES_Y, tw, 36, "Hex patterns", "Quads, words", Ui.ACCENT, () -> c.patterns, () -> {
			c.patterns = !c.patterns;
			save();
		}));
		addRenderableWidget(new Tile(14 + 2 * (tw + 8), TILES_Y, tw, 36, "Fake words", "3 = E, 4 = A", Ui.GOOD, () -> c.fakeWords, () -> {
			c.fakeWords = !c.fakeWords;
			save();
		}));
		addRenderableWidget(new Tile(14 + 3 * (tw + 8), TILES_Y, tw, 36, "Gamble", "Seymour reveals", Ui.GOLD, () -> c.animation, () -> {
			c.animation = !c.animation;
			save();
		}));
		// The toolbar: how the reveal shows the piece, and a try of it; the formula of every ΔE.
		int x = 14 + Ui.width(Ui.t("Gamble", Ui.BODY)) + 7;
		for (RevealScreen.Style s : RevealScreen.Style.values()) {
			int w = Ui.width(Ui.t(s.label, Ui.BODY)) + 14;
			addRenderableWidget(new TextButton(x, TOOL_Y, w, 20, s.label, Look.TAB, () -> java.util.Objects.requireNonNullElse(c.gamble, RevealScreen.Style.CHEST) == s, () -> {
				c.gamble = s;
				save();
			}));
			x += w + 4;
		}
		addRenderableWidget(new TextButton(x, TOOL_Y, 48, 20, "Try it", Look.GHOST, null, () -> Reveal.test(minecraft, null)));
		Dropdown formula = drop(new Dropdown(pw - 14 - 92, TOOL_Y, 92, null, () -> c.cie76 ? "CIE76" : "CIEDE2000", false)).width(210);
		formula.head("Colour difference").radio("CIEDE2000", "Closer to the eye", () -> !c.cie76, () -> formula(false))
			.radio("CIE76", "The plain distance", () -> c.cie76, () -> formula(true)).line()
			.check("Show both", () -> "on the info card", 0, () -> c.bothDe, () -> {
				c.bothDe = !c.bothDe;
				save();
			});
		addRenderableWidget(new TextButton(HALF - 10 - 64, LIST_Y + 10, 64, 18, "Refresh", Look.GHOST, null, () -> ColorViewer.refresh(true, true)));
		// Its files (config, collections, scans, exports), in the system's file browser; then forgetting the collection.
		addRenderableWidget(new TextButton(HALF - 10 - 64 - 4 - 76, COLL_Y + 10, 76, 18, "Open folder", Look.GHOST, null,
			SettingsScreen::openConfigFolder));
		addRenderableWidget(new TextButton(HALF - 10 - 64, COLL_Y + 10, 64, 18, () -> confirmDelete ? "Sure?" : "Delete", Look.GHOST, null, () -> {
			if (!confirmDelete) {
				confirmDelete = true;
				return;
			}
			confirmDelete = false;
			Collection.clear();
			ColorViewer.chat(Lines.text("Collection deleted. Your saved sets no longer have their pieces.", Lines.WARN));
		}));
		// The hex lookup: a hex typed, its closest colours listed.
		lookupBox = new net.minecraft.client.gui.components.EditBox(font, HALF + 26, LIST_Y + 25, 60, 10, net.minecraft.network.chat.Component.literal("hex"));
		lookupBox.setBordered(false);
		lookupBox.setMaxLength(6);
		lookupBox.setTextColor(Ui.TEXT);
		lookupBox.setValue(lookup);
		lookupBox.setResponder(v -> lookup = v.toUpperCase(Locale.ROOT));
		addRenderableWidget(lookupBox);
		addRenderableWidget(new TextButton(HALF + 8 + 88, LIST_Y + 20, 18, 18, "", Look.GHOST, null, () -> {
			lookupBox.setValue("");
			setFocused(lookupBox);
		}).icon("trash", () -> lookup.isEmpty() ? Ui.HINT : Ui.BAD_TEXT));
		// Interface size: one whole pixel scale per press, so the fonts stay sharp; the info window back where it starts.
		addRenderableWidget(new TextButton(HALF - 10 - 104 - 6 - 18 - 2 - 18, UI_Y + 10, 18, 18, "−", Look.GHOST, null, () -> setUiScale(-1)));
		addRenderableWidget(new TextButton(HALF - 10 - 104 - 6 - 18, UI_Y + 10, 18, 18, "+", Look.GHOST, null, () -> setUiScale(1)));
		addRenderableWidget(new TextButton(HALF - 10 - 104, UI_Y + 10, 104, 18, "Reset info window", Look.GHOST, null, () -> {
			c.panelRight = c.panelY = -1;
			c.panelScale = 1;
			save();
		}));
	}

	/** The system's file browser on the config folder (its own command: Minecraft's call for it changed in 26.3). */
	private static void openConfigFolder() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), dir = Config.DIR.toString();
		try {
			new ProcessBuilder(os.startsWith("windows") ? new String[] {"explorer", dir} : os.startsWith("mac") ? new String[] {"open", dir} : new String[] {"xdg-open", dir}).start();
		} catch (java.io.IOException e) {
			ColorViewer.LOG.warn("ColorViewer: could not open {}", dir, e);
		}
	}

	private void setUiScale(int step) {
		float gui = (float) minecraft.getWindow().getGuiScale();
		int k = Math.clamp(Math.round(gui * ColorViewer.config.uiScale) + step, 1, Math.round(gui * 2));
		ColorViewer.config.uiScale = k / gui;
		ColorViewer.config.save();
		rebuildWidgets(); // the panel's scale is set when it is built
	}

	/** Right of the colour list and the collection: the hex lookup's card, its left edge. */
	private static final int HALF = 290;
	/** The hex typed in the lookup (kept while the game runs). */
	static String lookup = "";
	private net.minecraft.client.gui.components.EditBox lookupBox;

	/** A hex typed: its closest colours (real and fade, as the cards grade them), each with its ΔE in its tier's colour. */
	private void lookup(GuiGraphicsExtractor g) {
		int x = HALF + 8, w = pw - 14 - x;
		Ui.panel(g, x, LIST_Y, w, UI_Y + 38 - LIST_Y, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.text(g, Ui.t("HEX LOOKUP", Ui.LABEL), x + 10, LIST_Y + 8, Ui.DIM);
		Ui.panel(g, x + 10, LIST_Y + 20, 74, 18, 8, Ui.FIELD, lookupBox != null && lookupBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		Ui.text(g, Ui.t("#", Ui.BODY), x + 14, LIST_Y + 25, Ui.DIM);
		if (!lookup.matches("[0-9A-F]{6}")) {
			Ui.text(g, Ui.t("type 6 hex digits", Ui.SMALL), x + 112, LIST_Y + 25, Ui.HINT);
			return;
		}
		Ui.swatch(g, x + 112, LIST_Y + 21, 16, 16, lookup);
		Ui.text(g, Ui.t(dev.colorviewer.core.HexPattern.axbxcx(lookup), Ui.BODY), x + 134, LIST_Y + 25, Ui.MUTED);
		var cat = ColorViewer.catalog;
		List<Grade> near = cat.mergeSets(Grade.ranked(lookup, cat.targets(), Grade.LIMITS,
			t -> t.source() == dev.colorviewer.core.Target.Source.FADE && !ColorViewer.config.fades));
		for (int i = 0; i < Math.min(6, near.size()); i++) {
			Grade gr = near.get(i);
			int y = LIST_Y + 44 + i * 13;
			Ui.swatch(g, x + 10, y, 9, 9, gr.target().hex());
			String tier = (gr.tier() == Tier.PERFECT ? "PERFECT" : gr.tier().name()) + (gr.target().source() == dev.colorviewer.core.Target.Source.FADE ? " Fade" : "");
			Component d = Ui.t(String.format(Locale.ROOT, "%s  ΔE %.2f", tier, gr.dE()), Ui.SMALL);
			Ui.text(g, Ui.fit(Lines.name(gr.target()), Ui.SMALL, w - 30 - Ui.width(d) - 8), x + 24, y + 1, Ui.SOFT);
			Ui.textRight(g, d, x + w - 10, y + 1, 0xFF000000 | Lines.tierColor(gr));
		}
	}

	/** Saves the settings, and the pieces on screen are read again by them. */
	static void save() {
		ColorViewer.config.save();
		InfoPanel.invalidate();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.text(g, Ui.t("Gamble", Ui.BODY), 14, TOOL_Y + 6, Ui.MUTED);
		// The legend: every tag a piece can get, as it shows on the cards. Fixed, nothing to set.
		Ui.panel(g, 14, TAGS_Y, pw - 28, 54, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.text(g, Ui.t("TAGS", Ui.LABEL), 24, TAGS_Y + 7, Ui.DIM);
		Ui.textRight(g, Ui.t(String.format(Locale.ROOT, "ΔE  T0 ≤ %.0f · T1 ≤ %.0f · T2 ≤ %.0f · above: T3", Grade.LIMITS[0], Grade.LIMITS[1], Grade.LIMITS[2]),
			Ui.SMALL), pw - 24, TAGS_Y + 7, Ui.DIM);
		float x = 24;
		x += Ui.chip(g, "PERFECT", x, TAGS_Y + 20, Ui.GOLD, Ui.soft(Ui.GOLD), Ui.edge(Ui.GOLD)) + 3;
		for (Tier t : new Tier[] {Tier.T0, Tier.T1, Tier.T2, Tier.T3}) {
			int c = Card.tierRgb(t, false);
			x += Ui.chip(g, t.name(), x, TAGS_Y + 20, c, Ui.soft(c), Ui.edge(c)) + 3;
		}
		for (Tier t : new Tier[] {Tier.T0, Tier.T1, Tier.T2}) {
			int c = Card.tierRgb(t, true);
			x += Ui.chip(g, t.name() + " Fade", x, TAGS_Y + 20, c, Ui.soft(c), Ui.edge(c)) + 3;
		}
		int f = Card.tierRgb(Tier.T1, false);
		Ui.chip(g, "Fake T1", x, TAGS_Y + 20, f, Ui.soft(f), Ui.edge(f));
		x = 24;
		for (String p : new String[] {"Paired", "Repeating", "Palindrome", "AxBxCx", "Quad", "Quint", "Sextuple"})
			x += Ui.chip(g, p, x, TAGS_Y + 36, Ui.ACCENT, Ui.soft(Ui.ACCENT), Ui.edge(Ui.ACCENT)) + 3;
		for (String w : new String[] {"Word", "Fake word"}) x += Ui.tag(g, w, x, TAGS_Y + 36, Ui.GOOD) + 3;
		Ui.panel(g, 14, LIST_Y, HALF - 14, 38, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.text(g, Ui.t("COLOUR LIST", Ui.LABEL), 24, LIST_Y + 8, Ui.DIM);
		var cat = ColorViewer.catalog;
		String state = cat.loaded() ? cat.targets().size() + " colours · " + cat.sets().size() + " sets · " + WHEN.format(Instant.ofEpochMilli(cat.updatedAt()))
			: "Not loaded yet (offline and no cache)";
		Ui.text(g, Ui.fit(state, Ui.SMALL, HALF - 24 - 64 - 18), 24, LIST_Y + 22, cat.loaded() ? Ui.SOFT : Ui.BAD_TEXT);
		Ui.panel(g, 14, COLL_Y, HALF - 14, 38, 9, Ui.CARD, Ui.CARD_EDGE);
		lookup(g);
		Ui.text(g, Ui.t("COLLECTION", Ui.LABEL), 24, COLL_Y + 8, Ui.DIM);
		int n = Collection.all().size();
		String on = ColorViewer.config.profile == null ? " recorded by scans" : " on " + ColorViewer.config.profile;
		Ui.text(g, Ui.fit(n + " piece" + (n == 1 ? "" : "s") + on, Ui.SMALL, HALF - 10 - 64 - 4 - 76 - 30), 24, COLL_Y + 22, Ui.SOFT);
		Ui.panel(g, 14, UI_Y, HALF - 14, 38, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.text(g, Ui.t("INTERFACE", Ui.LABEL), 24, UI_Y + 8, Ui.DIM);
		Ui.text(g, Ui.t("Size " + Math.round(PanelScreen.uiScale() * 100) + "%", Ui.SMALL), 24, UI_Y + 22, Ui.SOFT);
	}
}
