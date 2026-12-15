package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.Option;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.FadePlan;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.HexPattern;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * /colorviewer config: a tab per subject in the toolbar (grading, display, Gamble, words, data), each a card of rows, every row
 * the same way: its name, a sentence on what it does, its control at the right (a box for on or off, tabs, a menu, a button).
 */
final class SettingsScreen extends PanelScreen {
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault());
	private static final String[] TABS = {"Grading", "Display", "Gamble", "Words", "Data"};
	/** The tab shown (kept while the game runs). */
	static int tab;
	/** The cards' left and full width; a row ROW_H high, its control RH high; the tabs' width. */
	private static final int L = 14, CW = W - 28, ROW_H = 34, RH = 18, TAB_W = 76;
	/**
	 * Display: under its rows, a card per mark (rare pieces, then your complete sets) KW wide from KY: its switch, its Light and
	 * Alpha bars (BAR_W × BAR_H from BAR_Y, centred LIGHT_X and ALPHA_X into the card), its preview; the sets' colour wheel.
	 */
	private static final int KY = TOP + 12 + 3 * ROW_H + 6, KW = (CW - 6) / 2, BAR_Y = KY + 62, BAR_H = 76, BAR_W = 10, LIGHT_X = 30, ALPHA_X = 76,
		WHEEL_R = 30, WHEEL_X = L + KW + 6 + 214, WHEEL_Y = KY + 102;
	/** Display: the piece of your sets in the preview, its colour. */
	private static final String SET_PIECE = "9B59D0";
	/** What a drag sets: 0 nothing, 1 the wheel, 2 + 2 × card + bar (bar 0 light, 1 alpha). */
	private int grab;
	/** Grading: the hex lookup's card, under the rows. */
	private static final int LOOKUP_Y = TOP + 12 + 4 * ROW_H + 6;
	/** Words: their card, under the rows; a chip's line. */
	private static final int CHIPS_Y = TOP + 12 + 2 * ROW_H + 6, CHIP_STEP = 15;
	/** "Delete" was pressed once: the next press deletes the collection. */
	private boolean confirmDelete;
	private EditBox wordBox, lookupBox;
	private int wordScroll;

	/** A row whose control is not a box: its name and sentence, drawn with the card (w: the room left of its control). */
	private record Line(int y, int w, String title, Supplier<String> text) {}

	private final List<Line> lines = new ArrayList<>();

	SettingsScreen() {
		super("ColorViewer · Settings");
	}

	@Override
	protected int section() {
		return 5;
	}

	private static int rowY(int i) {
		return TOP + 6 + i * ROW_H;
	}

	/** A row with a control controlW wide at its right (cardW the card's width); the control's top. */
	private int line(int i, int cardW, int controlW, String title, Supplier<String> text) {
		lines.add(new Line(rowY(i), cardW - controlW - 12, title, text));
		return rowY(i) + 8;
	}

	private void option(int i, int cardW, String title, String text, BooleanSupplier on, Runnable change) {
		addRenderableWidget(new Option(L, rowY(i), cardW, ROW_H, title, text, on, flip(change)));
	}

	@Override
	protected void build() {
		lines.clear();
		wordBox = lookupBox = null;
		for (int i = 0; i < TABS.length; i++) {
			int n = i;
			addRenderableWidget(new TextButton(L + i * (TAB_W + 6), TOOL_Y, TAB_W, 20, TABS[i], Look.TAB, () -> tab == n, () -> {
				tab = n;
				rebuildWidgets();
			}));
		}
		Config c = ColorViewer.config;
		switch (tab) {
			case 0 -> grading(c);
			case 1 -> display(c);
			case 2 -> gamble(c);
			case 3 -> words(c);
			default -> data(c);
		}
	}

	private void grading(Config c) {
		int right = L + CW - 12, y = line(0, CW, 172, "ΔE formula", () -> "How colours are compared: CIEDE2000 follows the eye best");
		addRenderableWidget(new TextButton(right - 172, y, 84, RH, "CIEDE2000", Look.TAB, () -> !c.cie76, () -> formula(false)));
		addRenderableWidget(new TextButton(right - 84, y, 84, RH, "CIE76", Look.TAB, () -> c.cie76, () -> formula(true)));
		option(1, CW, "Both ΔE on the info card", "The other formula's ΔE beside it; the tier still goes by the one above", () -> c.bothDe, () -> c.bothDe = !c.bothDe);
		option(2, CW, "Fade stages", "Grade pieces against each stage of the fade dyes too", () -> c.fades, () -> c.fades = !c.fades);
		option(3, CW, "Hex patterns", "Show quads, palindromes, words… on the info card", () -> c.patterns, () -> c.patterns = !c.patterns);
		// The lookup: a hex typed, its closest colours listed.
		int fy = LOOKUP_Y + 22;
		lookupBox = field(L + 22, fy + 5, 60, 6, lookup, v -> lookup = v.toUpperCase(Locale.ROOT));
		addRenderableWidget(new TextButton(L + 92, fy, 18, RH, "", Look.GHOST, null, () -> {
			lookupBox.setValue("");
			setFocused(lookupBox);
		}).icon("trash", () -> lookup.isEmpty() ? Ui.HINT : Ui.BAD_TEXT));
	}

	private void display(Config c) {
		int right = L + CW - 12, y = line(0, CW, 80, "Interface size", () -> "The ColorViewer screens, a pixel scale at a time");
		addRenderableWidget(new TextButton(right - 80, y, 18, RH, "−", Look.GHOST, null, () -> setUiScale(-1)));
		addRenderableWidget(new TextButton(right - 18, y, 18, RH, "+", Look.GHOST, null, () -> setUiScale(1)));
		y = line(1, CW, 64, "Info window", () -> "The card beside a piece, back to its place and size");
		addRenderableWidget(new TextButton(right - 64, y, 64, RH, "Reset", Look.GHOST, null, () -> {
			c.panelRight = c.panelY = -1;
			c.panelScale = 1;
			save();
		}));
		y = line(2, CW, 112, "Mark style", () -> "How the marks below look in chests and menus");
		Dropdown d = drop(new Dropdown(right - 112, y, 112, null, () -> Highlight.STYLES[Math.clamp(c.markerStyle, 0, 3)], false)).width(130);
		for (int i = 0; i < Highlight.STYLES.length; i++) {
			int n = i;
			d.radio(Highlight.STYLES[i], null, () -> c.markerStyle == n, () -> {
				c.markerStyle = n;
				save();
			});
		}
		addRenderableWidget(new Option(L, KY + 6, KW, ROW_H, "Mark rare pieces", "In their tier's, pattern's or kind's colour", () -> c.markers, flip(() -> c.markers = !c.markers)));
		addRenderableWidget(new Option(L + KW + 6, KY + 6, KW, ROW_H, "Mark your complete sets", "In each piece's colour, or one of yours", () -> c.setMarkers,
			flip(() -> c.setMarkers = !c.setMarkers)));
		addRenderableWidget(new TextButton(L + KW + 6 + 100, KY + 46, 76, 16, "Piece colour", Look.TAB, () -> !c.setOwnRgb, flip(() -> c.setOwnRgb = false)));
		addRenderableWidget(new TextButton(L + KW + 6 + 180, KY + 46, 76, 16, "Your own", Look.TAB, () -> c.setOwnRgb, flip(() -> c.setOwnRgb = true)));
	}

	private void gamble(Config c) {
		int right = L + CW - 12;
		option(0, CW, "Reveal", "After you buy a Seymour piece, its colour is revealed in an animation; off: a line in the chat", () -> c.animation,
			() -> c.animation = !c.animation);
		int y = line(1, CW, 120, "Style", () -> "How the reveal shows the piece");
		Dropdown d = drop(new Dropdown(right - 120, y, 120, null, () -> java.util.Objects.requireNonNullElse(c.gamble, RevealScreen.Style.CHEST).label, false)).width(140);
		for (RevealScreen.Style s : RevealScreen.Style.values())
			d.radio(s.label, null, () -> java.util.Objects.requireNonNullElse(c.gamble, RevealScreen.Style.CHEST) == s, () -> {
				c.gamble = s;
				save();
			});
		y = line(2, CW, 80, "Preview", () -> "Watch it with a random piece, then come back here");
		addRenderableWidget(new TextButton(right - 80, y, 80, RH, "Preview", Look.PRIMARY, null, () -> Reveal.test(minecraft, null, new SettingsScreen())));
	}

	private void words(Config c) {
		int right = L + CW - 12, y = line(0, CW, 140, "Add a word", () -> "3 to 6 letters a hex can hold: A to F, 0 to 9, and S for 5");
		wordBox = field(right - 140 + 6, y + 5, 80, 6, "", s -> {
			String t = s.toUpperCase(Locale.ROOT).replaceAll("[^0-9A-FS]", ""); // only what a hex can hold, or stand for: S is a 5
			if (!t.equals(s)) wordBox.setValue(t);
		});
		wordBox.setHint(Component.literal("A word…").withStyle(st -> st.withColor(Ui.DIM)));
		addRenderableWidget(new TextButton(right - 46, y, 46, RH, "Add", Look.PRIMARY, null, this::addWord));
		option(1, CW, "Fake words", "3 counts as E, 4 as A, 5 as S: D3CAD3 holds DECADE", () -> c.fakeWords, () -> c.fakeWords = !c.fakeWords);
	}

	private void data(Config c) {
		int right = L + CW - 12, y = line(0, CW, 72, "Colour list", () -> {
			var cat = ColorViewer.catalog;
			return cat.loaded() ? cat.targets().size() + " colours and " + cat.sets().size() + " sets, updated " + WHEN.format(Instant.ofEpochMilli(cat.updatedAt()))
				: "Not loaded yet: download it again";
		});
		addRenderableWidget(new TextButton(right - 72, y, 72, RH, "Refresh", Look.GHOST, null, () -> ColorViewer.refresh(true, true)));
		y = line(1, CW, 88, "Your files", () -> "Settings, collections, scans and exports, in the mod's folder");
		addRenderableWidget(new TextButton(right - 88, y, 88, RH, "Open folder", Look.GHOST, null, SettingsScreen::openConfigFolder));
		y = line(2, CW, 72, "Collection", () -> {
			int n = Collection.all().size();
			return n + " piece" + (n == 1 ? "" : "s") + (c.profile == null ? "" : " on " + c.profile) + ". Delete forgets them; a scan finds them again";
		});
		addRenderableWidget(new TextButton(right - 72, y, 72, RH, () -> confirmDelete ? "Sure?" : "Delete", Look.GHOST, null, () -> {
			if (!confirmDelete) {
				confirmDelete = true;
				return;
			}
			confirmDelete = false;
			Collection.clear();
			ColorViewer.chat(Lines.text("Collection deleted. Your saved sets no longer have their pieces.", Lines.WARN));
		}));
	}

	/** An option changed, then saved. */
	private static Runnable flip(Runnable change) {
		return () -> {
			change.run();
			save();
		};
	}

	private void addWord() {
		String word = wordBox.getValue().toUpperCase(Locale.ROOT);
		if (!HexPattern.spells(word)) {
			toast("3 to 6 characters a hex can have: A to F, 0 to 9 (or S, for 5)");
			return;
		}
		ColorViewer.config.words.add(word);
		save();
		wordBox.setValue("");
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (wordBox == null || !wordBox.isFocused() || !e.isConfirmation()) return super.keyPressed(e);
		addWord();
		return true;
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

	/** The hex typed in the lookup (kept while the game runs). */
	static String lookup = "";

	/** Saves the settings, and the pieces on screen are read again by them. */
	static void save() {
		ColorViewer.config.save();
		InfoPanel.invalidate();
	}

	/** A card: its frame and title (none: ""). */
	private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, String title) {
		Ui.panel(g, x, y, w, h, 9, Ui.CARD, Ui.CARD_EDGE);
		if (!title.isEmpty()) Ui.text(g, Ui.t(title, Ui.LABEL), x + 12, y + 8, Ui.DIM);
	}

	/** The card of n rows w wide, a line between two rows. */
	private static void rows(GuiGraphicsExtractor g, int w, int n) {
		card(g, L, TOP, w, 12 + n * ROW_H, "");
		for (int i = 1; i < n; i++) Ui.hline(g, L + 12, rowY(i), w - 24, Ui.CARD_EDGE);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		switch (tab) {
			case 0 -> {
				rows(g, CW, 4);
				lookup(g);
			}
			case 1 -> {
				rows(g, CW, 3);
				Ui.textCenter(g, Ui.t(Math.round(PanelScreen.uiScale() * 100) + "%", Ui.BODY), L + CW - 12 - 40, rowY(0) + 13, Ui.TEXT);
				marks(g, mx, my);
			}
			case 2 -> rows(g, CW, 3);
			case 3 -> {
				rows(g, CW, 2);
				Ui.panel(g, L + CW - 12 - 140, rowY(0) + 8, 90, RH, 6, Ui.FIELD, wordBox != null && wordBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
				chips(g, mx, my);
			}
			default -> rows(g, CW, 3);
		}
		for (Line l : lines) Widgets.SettingsRow.text(g, L, l.y(), l.w(), l.title(), l.text().get());
	}

	/**
	 * Display: the marks' cards (rare pieces, your complete sets), each its bars and its pieces in their slots, marked as they
	 * would be (twice their size); the wheel of the sets' colour, the colour ringed.
	 */
	private static void marks(GuiGraphicsExtractor g, int mx, int my) {
		Config c = ColorViewer.config;
		int t0 = Card.tierRgb(Tier.T0, false) & 0xFFFFFF, t1 = Card.tierRgb(Tier.T1, false) & 0xFFFFFF, sy = KY + 66;
		for (int k = 0; k < 2; k++) {
			int x0 = L + k * (KW + 6), rgb = k == 0 ? t0 : c.setOwnRgb ? c.setRgb : Integer.parseInt(SET_PIECE, 16);
			float light = k == 0 ? c.rareLight : c.setLight;
			card(g, x0, KY, KW, H - 10 - KY, "");
			Ui.hline(g, x0 + 12, KY + 6 + ROW_H, KW - 24, Ui.CARD_EDGE);
			bar(g, x0 + LIGHT_X, false, rgb, light, light, mx, my);
			bar(g, x0 + ALPHA_X, true, rgb, light, k == 0 ? c.rareAlpha : c.setAlpha, mx, my);
		}
		slot(g, L + 116, sy, Ui.leather(1, "2F6FD6"), c.markers ? List.of(t0) : List.of(), "CHESTPLATE", c.rareLight, c.rareAlpha);
		slot(g, L + 166, sy, Ui.leather(3, "8B5A2B"), c.markers ? List.of(t1) : List.of(), "BOOTS", c.rareLight, c.rareAlpha);
		slot(g, L + KW + 6 + 116, sy, Ui.leather(3, SET_PIECE), c.setMarkers ? List.of(c.setOwnRgb ? c.setRgb : Integer.parseInt(SET_PIECE, 16)) : List.of(), "BOOTS",
			c.setLight, c.setAlpha);
		Ui.textCenter(g, Ui.t("T0", Ui.SMALL), L + 116 + 18, sy + 44, c.markers ? Ui.SOFT : Ui.HINT);
		Ui.textCenter(g, Ui.t("T1", Ui.SMALL), L + 166 + 18, sy + 44, c.markers ? Ui.SOFT : Ui.HINT);
		Ui.textCenter(g, Ui.t("Your set's", Ui.SMALL), L + KW + 6 + 116 + 18, sy + 44, c.setMarkers ? Ui.SOFT : Ui.HINT);
		Ui.wheel(g, WHEEL_X, WHEEL_Y, WHEEL_R, c.setMarkers && c.setOwnRgb ? 0xFFFFFFFF : 0x55FFFFFF);
		float[] hsb = java.awt.Color.RGBtoHSB(c.setRgb >> 16 & 0xFF, c.setRgb >> 8 & 0xFF, c.setRgb & 0xFF, null);
		double ang = hsb[0] * 2 * Math.PI;
		float px = WHEEL_X + (float) (Math.cos(ang) * hsb[1] * WHEEL_R), py = WHEEL_Y + (float) (Math.sin(ang) * hsb[1] * WHEEL_R);
		Ui.circle(g, px, py, 4, 0xFF000000);
		Ui.circle(g, px, py, 3, 0xFF000000 | c.setRgb);
		String hex = String.format("%06X", c.setRgb);
		Ui.swatch(g, WHEEL_X - 28, WHEEL_Y + WHEEL_R + 8, 10, 10, hex);
		Ui.text(g, Ui.t("#" + hex, Ui.BOLD), WHEEL_X - 14, WHEEL_Y + WHEEL_R + 9, c.setOwnRgb ? Ui.TEXT : Ui.HINT);
		if (Math.hypot(mx - WHEEL_X, my - WHEEL_Y) <= WHEEL_R + 2) Ui.hover = "Click or drag: your sets' own colour";
	}

	/**
	 * A mark's bar centred at cx: Light (white at the top, the colour half-way, black at the bottom) or Alpha (the colour at that
	 * light, opaque at the top, gone at the bottom, over a checker); its value's line, and the value under it.
	 */
	private static void bar(GuiGraphicsExtractor g, int cx, boolean alpha, int rgb, float light, float value, int mx, int my) {
		int x = cx - BAR_W / 2;
		Ui.textCenter(g, Ui.t(alpha ? "ALPHA" : "LIGHT", Ui.LABEL), cx, KY + 48, Ui.DIM);
		Ui.round(g, x - 1, BAR_Y - 1, BAR_W + 2, BAR_H + 2, 3, Ui.FIELD_EDGE);
		for (int i = 0; i < BAR_H; i++) {
			double v = 1 - (i + 0.5) / BAR_H;
			if (alpha) {
				for (int j = 0; j < BAR_W; j += 5) g.fill(x + j, BAR_Y + i, x + j + 5, BAR_Y + i + 1, (i / 5 + j / 5) % 2 == 0 ? 0xFF9A9A9A : 0xFF5E5E5E);
				g.fill(x, BAR_Y + i, x + BAR_W, BAR_Y + i + 1, (int) Math.round(v * 255) << 24 | FadePlan.shade(rgb, light));
			} else g.fill(x, BAR_Y + i, x + BAR_W, BAR_Y + i + 1, 0xFF000000 | FadePlan.shade(rgb, v));
		}
		Ui.round(g, x - 3, BAR_Y + (1 - value) * BAR_H - 1, BAR_W + 6, 2, 0, Ui.TEXT);
		Ui.textCenter(g, Ui.t(Math.round(value * 100) + "%", Ui.SMALL), cx, BAR_Y + BAR_H + 6, Ui.SOFT);
		if (mx >= x - 4 && mx < x + BAR_W + 4 && my >= BAR_Y - 4 && my <= BAR_Y + BAR_H + 4)
			Ui.hover = alpha ? "Alpha: how much the mark shows; 0% hides it" : "Light: 50% is the colour itself, whiter up, darker down";
	}

	/** A container's slot at (x, y), twice its size: the piece on its mark. */
	private static void slot(GuiGraphicsExtractor g, int x, int y, net.minecraft.world.item.ItemStack stack, List<Integer> colours, String slot, float light, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + 2, y + 2);
		pose.scale(2, 2);
		g.fill(-1, -1, 17, 17, 0xFF373737); // as the game draws a slot: dark at the top left, light at the bottom right
		g.fill(0, 0, 17, 17, 0xFFFFFFFF);
		g.fill(0, 0, 16, 16, 0xFF8B8B8B);
		if (!colours.isEmpty()) Highlight.mark(g, 0, 0, colours, slot, light, alpha);
		if (stack != null) g.item(stack, 0, 0);
		pose.popMatrix();
	}

	/** Display: on the wheel, the sets' colour; on a bar, its value. What it set (0: neither), kept while dragging. */
	private int pick(double x, double y, int what) {
		if (tab != 1) return 0;
		Config c = ColorViewer.config;
		if (what == 0) {
			if (Math.hypot(x - WHEEL_X, y - WHEEL_Y) <= WHEEL_R + 2) what = 1;
			else if (y >= BAR_Y - 4 && y <= BAR_Y + BAR_H + 4)
				for (int k = 0; k < 2; k++)
					for (int b = 0; b < 2; b++) {
						int cx = L + k * (KW + 6) + (b == 0 ? LIGHT_X : ALPHA_X);
						if (x >= cx - BAR_W / 2 - 4 && x < cx + BAR_W / 2 + 4) what = 2 + 2 * k + b;
					}
			if (what == 0) return 0;
		}
		if (what == 1) {
			float hue = (float) ((Math.atan2(y - WHEEL_Y, x - WHEEL_X) / (2 * Math.PI) + 1) % 1);
			c.setRgb = java.awt.Color.HSBtoRGB(hue, (float) Math.min(1, Math.hypot(x - WHEEL_X, y - WHEEL_Y) / WHEEL_R), 1) & 0xFFFFFF;
			c.setOwnRgb = true;
			c.setMarkers = true;
		} else {
			float v = Math.clamp(Math.round((1 - (y - BAR_Y) / BAR_H) * 20) / 20f, 0, 1);
			switch (what) {
				case 2 -> c.rareLight = v;
				case 3 -> c.rareAlpha = v;
				case 4 -> c.setLight = v;
				default -> c.setAlpha = v;
			}
		}
		save();
		return what;
	}

	@Override
	protected boolean dragged(double x, double y) {
		return grab != 0 && pick(x, y, grab) != 0;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		grab = 0;
		return super.mouseReleased(e);
	}

	/** A word's chip, from (x, y), w wide: yours (with its × at the right) or one the mod knows. */
	private record Chip(String word, int x, int y, int w, boolean mine) {
		/** Whether (mx, my) is on its × (yours only). */
		boolean onDelete(double mx, double my) {
			return mine && mx >= x + w - 10 && mx < x + w && my >= y && my < y + 11;
		}
	}

	/** Your words, then on a line of their own those the mod knows (after a line saying you have none, if so). */
	private List<Chip> chips() {
		List<Chip> out = new ArrayList<>();
		var mine = ColorViewer.config.words;
		int x = L + 12, w = CW - 32, cx = x, line = 0, top = CHIPS_Y + 24;
		for (String word : (Iterable<String>) java.util.stream.Stream.concat(mine.stream(), HexPattern.known().stream().filter(k -> !mine.contains(k)))::iterator) {
			boolean own = mine.contains(word);
			int cw = Ui.width(Ui.t(word, Ui.LABEL)) + 8 + (own ? 10 : 0);
			boolean first = !own && (out.isEmpty() || out.getLast().mine());
			if (first || cx + cw > x + w && cx > x) {
				cx = x;
				if (!out.isEmpty() || first) line++;
			}
			out.add(new Chip(word, cx, top + line * CHIP_STEP, cw, own));
			cx += cw + 4;
		}
		return out;
	}

	/** The lines of chips the words card shows. */
	private static int wordLines() {
		return (H - 10 - 8 - (CHIPS_Y + 24)) / CHIP_STEP;
	}

	/** Words: yours, then the mod's; each green while it is looked for, grey while off: a click switches it. Yours have a × to delete them. */
	private void chips(GuiGraphicsExtractor g, int mx, int my) {
		int top = CHIPS_Y + 24;
		card(g, L, CHIPS_Y, CW, H - 10 - CHIPS_Y, "WORDS LOOKED FOR IN HEXES · GREEN ON, GREY OFF");
		List<Chip> chips = chips();
		var off = ColorViewer.config.wordsOff;
		boolean none = ColorViewer.config.words.isEmpty();
		Ui.textRight(g, Ui.t(none ? "click one to switch it" : "click one to switch it, × deletes yours", Ui.SMALL), L + CW - 12, CHIPS_Y + 8, Ui.HINT);
		int lines = (chips.getLast().y() - top) / CHIP_STEP + 1, shown = wordLines();
		wordScroll = Math.clamp(wordScroll, 0, Math.max(0, lines - shown));
		if (none && wordScroll == 0) Ui.text(g, Ui.t("None of yours yet: add one above. The mod's own:", Ui.SMALL), L + 12, top + 2, Ui.MUTED);
		for (Chip c : chips) {
			int y = c.y() - wordScroll * CHIP_STEP;
			if (y < top || y >= top + shown * CHIP_STEP) continue;
			boolean on = !off.contains(c.word()), over = mx >= c.x() && mx < c.x() + c.w() && my >= y && my < y + 11;
			boolean del = c.onDelete(mx, my + wordScroll * CHIP_STEP);
			Ui.panel(g, c.x(), y, c.w(), 11, 3, on ? Ui.soft(Ui.GOOD) : over ? Ui.GHOST_HOVER : Ui.GHOST, on ? Ui.edge(Ui.GOOD) : Ui.FIELD_EDGE);
			Ui.text(g, Ui.t(c.word(), Ui.LABEL), c.x() + 4, y + 2, on ? over && !del ? 0xFFFFFFFF : Ui.GOOD_TEXT : over && !del ? Ui.SOFT : Ui.HINT);
			if (c.mine()) Ui.icon(g, "×", c.x() + c.w() - 6, y + 5.5f, del ? Ui.BAD_TEXT : on ? Ui.GOOD_TEXT : Ui.HINT);
			if (over) Ui.hover = del ? "Delete " + c.word() : (c.word().contains("S") ? c.word().replace('S', '5') + " in a hex · " : "")
				+ (on ? "looked for: click to switch it off" : "off: click to look for it again");
		}
		Ui.scrollbar(g, L + CW - 9, top, shown * CHIP_STEP - 4, wordScroll, shown, lines, v -> wordScroll = v);
	}

	/** Grading: a hex typed, its closest colours (real and fade, as the cards grade them), each with its ΔE in its tier's colour. */
	private void lookup(GuiGraphicsExtractor g) {
		int x = L + 12, y0 = LOOKUP_Y + 22;
		card(g, L, LOOKUP_Y, CW, H - 10 - LOOKUP_Y, "TRY A HEX · GRADED AS THE INFO CARD WOULD");
		Ui.panel(g, x, y0, 74, RH, 6, Ui.FIELD, lookupBox != null && lookupBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		Ui.text(g, Ui.t("#", Ui.BODY), x + 6, y0 + 5, Ui.DIM);
		if (!lookup.matches("[0-9A-F]{6}")) {
			Ui.text(g, Ui.t("type 6 hex digits", Ui.SMALL), x + 108, y0 + 5, Ui.HINT);
			return;
		}
		Ui.swatch(g, x + 108, y0 + 1, 16, 16, lookup);
		Ui.text(g, Ui.t(HexPattern.axbxcx(lookup), Ui.BODY), x + 130, y0 + 5, Ui.MUTED);
		var cat = ColorViewer.catalog;
		List<Grade> near = cat.mergeSets(Grade.ranked(lookup, cat.targets(), Grade.LIMITS,
			t -> t.source() == dev.colorviewer.core.Target.Source.FADE && !ColorViewer.config.fades));
		int colW = (CW - 24 - 20) / 2;
		for (int i = 0; i < Math.min(6, near.size()); i++) {
			Grade gr = near.get(i);
			int cx = x + i / 3 * (colW + 20), y = y0 + 28 + i % 3 * 15;
			Ui.swatch(g, cx, y, 9, 9, gr.target().hex());
			String tier = (gr.tier() == Tier.PERFECT ? "PERFECT" : gr.tier().name()) + (gr.target().source() == dev.colorviewer.core.Target.Source.FADE ? " Fade" : "");
			Component d = Ui.t(String.format(Locale.ROOT, "%s  ΔE %.2f", tier, gr.dE()), Ui.SMALL);
			Ui.text(g, Ui.fit(Lines.name(gr.target()), Ui.SMALL, colW - 14 - Ui.width(d) - 8), cx + 14, y + 1, Ui.SOFT);
			Ui.textRight(g, d, cx + colW, y + 1, 0xFF000000 | Lines.tierColor(gr));
		}
	}

	@Override
	protected boolean clicked(double x, double y) {
		if ((grab = pick(x, y, 0)) != 0) return true;
		if (tab != 3) return false;
		int top = CHIPS_Y + 24;
		for (Chip c : chips()) {
			int cy = c.y() - wordScroll * CHIP_STEP;
			if (cy < top || cy >= top + wordLines() * CHIP_STEP || x < c.x() || x >= c.x() + c.w() || y < cy || y >= cy + 11) continue;
			Config cfg = ColorViewer.config;
			if (c.onDelete(x, y + wordScroll * CHIP_STEP)) {
				cfg.words.remove(c.word());
				cfg.wordsOff.remove(c.word());
			} else if (!cfg.wordsOff.remove(c.word())) cfg.wordsOff.add(c.word());
			save();
			return true;
		}
		return false;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		if (tab != 3 || y < CHIPS_Y) return false;
		wordScroll = Math.max(0, wordScroll - (int) Math.signum(amount));
		return true;
	}
}
