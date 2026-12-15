package dev.colorviewer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

/**
 * A centred panel, shrunk to fit small windows, with a short pop-in: a sidebar on the left (the logo, home and
 * every section, the profile at the bottom, as other SkyBlock mods' menus), then the screen itself, pw × ph panel units
 * with a header (back, its title, close). Widgets and drawing use the screen's coordinates (the sidebar is at negative x);
 * mouse events are mapped from the window.
 */
abstract class PanelScreen extends Screen {
	/** The size of every menu screen, sidebar aside: going from one to another, the window stays where it is. */
	static final int W = 570, H = 330, SIDE = 128;
	protected final int pw, ph;
	/** The pop-in plays when the menu opens, not from one of its screens to the next. */
	private final Ui.Ease pop = new Ui.Ease(Minecraft.getInstance().gui.screen() instanceof PanelScreen ? 1 : 0);
	private float scale = 1;
	/** Where the screen's (0, 0) is in the window: right of the sidebar. */
	private int ox, oy;
	/** The mouse in panel units, for {@link #frame}. */
	private int mouseX, mouseY;

	PanelScreen(String title) {
		super(Component.literal(title));
		this.pw = W;
		this.ph = H;
	}

	@Override
	protected final void init() {
		scale = Math.min(uiScale(), Math.min((width - 8) / (float) (pw + SIDE), (height - 8) / (float) ph));
		ox = Math.round((width - (pw + SIDE) * scale) / 2f + SIDE * scale);
		oy = Math.round((height - ph * scale) / 2f);
		// A menu open stays open when the screen is built again (a choice in it may do that).
		int open = drops.indexOf(drops.stream().filter(d -> d.open).findFirst().orElse(null));
		drops.clear();
		bar = null;
		build();
		if (open >= 0 && open < drops.size()) drops.get(open).open = true;
	}

	/** The toolbar's menus and the bar of the rows selected, made by build(): drawn over everything, given the mouse first. */
	private final java.util.List<Dropdown> drops = new java.util.ArrayList<>();
	SelectionBar bar;

	/**
	 * The header is the toolbar: search and menus from the left, the main action at the right, ending at RIGHT (the cards'
	 * right edge; Escape closes). The content starts at TOP under it; a list's counts are at its foot, on FOOT_Y.
	 */
	static final int TOOL_Y = 8, RIGHT = W - 14, TOP = 36, FOOT_Y = H - 24;

	Dropdown drop(Dropdown d) {
		drops.add(d);
		return d;
	}

	SelectionBar bar(SelectionBar b) {
		return bar = b;
	}

	/** Whether the selection bar shows (a list keeps its last row above it then). */
	boolean barShown() {
		return bar != null && bar.shown();
	}

	/** Something a menu of the toolbar changed (a filter, the order): lists go back to their top. */
	protected void changed() {}

	/** A line floating at the bottom for a few seconds: where an export went, what an action did. */
	static String toast;
	private static long toastAt;

	static void toast(String text) {
		toast = text;
		toastAt = System.currentTimeMillis();
	}

	/** The sections, in the sidebar and on the home tiles; then each one's sub-menus, shown under it in the sidebar while it is open. */
	static final String[] MENU = {"Set builder", "Custom fade", "List", "Collection", "Scan", "Settings"};

	/** A section's sub-menus: the set builder's databases (those you have pieces of), then its saved sets; Missing, Compare and Find pieces; the collection's list and Hexpedia. */
	static String[] kids(int section) {
		return switch (section) {
			case 0 -> java.util.stream.Stream.concat(SetsScreen.dbs().stream().map(d -> d.label), java.util.stream.Stream.of("Saved sets")).toArray(String[]::new);
			case 2 -> new String[] {"Missing", "Compare", "Find pieces"};
			case 3 -> new String[] {"Pieces", "Hexpedia"};
			default -> new String[0];
		};
	}

	/** A section at its start: the set builder of the database last open, the Missing list. */
	static Screen open(int section) {
		return switch (section) {
			case 0 -> SetsScreen.categories(SetsScreen.db);
			case 1 -> new FadeScreen();
			case 2 -> new BountyScreen();
			case 3 -> new CollectionScreen();
			case 4 -> new ScanScreen();
			case 5 -> new SettingsScreen();
			default -> new HelpScreen();
		};
	}

	/** One of a section's sub-menus. */
	static Screen open(int section, int kid) {
		if (section == 0) return kid < SetsScreen.dbs().size() ? SetsScreen.categories(SetsScreen.dbs().get(kid)) : new SavedScreen();
		if (section == 2) return kid == 0 ? new BountyScreen() : kid == 1 ? new CompareScreen() : new FindScreen();
		if (section == 3) return kid == 0 ? new CollectionScreen() : new HexpediaScreen();
		return open(section);
	}

	/**
	 * A section's icon, 16 units times scale from (x, y): a mace, a feather, paper, a diamond, a chest (items: none before
	 * a world is loaded), and for the settings a gear, drawn as there is no such item.
	 */
	static void icon(GuiGraphicsExtractor g, int section, float x, float y, float scale) {
		icon(g, section, x, y, scale, Ui.SOFT);
	}

	/** The icons of the sections (-1 home): a wrench, a brush, a cube, a gem, a magnifier, a gear. */
	static final String[] ICONS = {"wrench", "brush", "cube", "gem", "search", "gear"};

	static void icon(GuiGraphicsExtractor g, int section, float x, float y, float scale, int argb) {
		Icons.draw(g, section < 0 ? "home" : ICONS[section], x, y, 16 * scale, argb);
	}

	private static ItemStack plain(net.minecraft.world.item.Item item) {
		return item.builtInRegistryHolder().areComponentsBound() ? new ItemStack(item) : null;
	}

	/** What is ready in a section: sets your free pieces complete, fades they make; 0 for the others. */
	static int ready(int section) {
		return section == 0 ? SetsScreen.toBuild() : section == 1 ? FadeScreen.smart(SetsScreen.seymourPool()).size() : 0;
	}

	/** The settings' interface size, on a whole pixel scale so the fonts stay sharp (the window may still shrink it). */
	static float uiScale() {
		float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
		return Math.max(1, Math.round(gui * ColorViewer.config.uiScale)) / gui;
	}

	/** Which section of {@link #MENU} this screen is, -1 for none (home). */
	protected int section() {
		return -1;
	}

	/** A text field without a border (the screen draws its frame), added. */
	protected net.minecraft.client.gui.components.EditBox field(int x, int y, int w, int max, String value, java.util.function.Consumer<String> onChange) {
		var b = new net.minecraft.client.gui.components.EditBox(font, x, y, w, 10, Component.literal("field"));
		b.setBordered(false);
		b.setMaxLength(max);
		b.setTextColor(Ui.TEXT);
		b.setValue(value);
		b.setResponder(onChange);
		return addRenderableWidget(b);
	}

	/** addRenderableWidget, for helpers outside the screen's own class. */
	<T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable
		& net.minecraft.client.gui.narration.NarratableEntry> T add(T widget) {
		return addRenderableWidget(widget);
	}

	/** Which of its section's sub-menus this screen is, -1 for none. */
	protected int sub() {
		return -1;
	}

	/** A short line at the foot of the screen's list, at its right (a count), or null. */
	protected String status() {
		return null;
	}

	/** Adds the widgets, in panel coordinates. */
	protected abstract void build();

	/** Draws everything that is not a widget, in panel coordinates (mouse too). */
	protected abstract void draw(GuiGraphicsExtractor g, int mx, int my);

	/** Drawn over the widgets (a dropdown and its list), in panel coordinates. */
	protected void overlay(GuiGraphicsExtractor g, int mx, int my) {}

	/** A click before the widgets get it (on a dropdown or its list), in panel coordinates. */
	protected boolean menuClicked(double x, double y) {
		return false;
	}

	/** A click outside any widget, in panel coordinates. */
	protected boolean clicked(double x, double y) {
		return false;
	}

	protected boolean scrolled(double x, double y, double amount) {
		return false;
	}

	/** The mouse moved with a button held, outside any widget, in panel coordinates. */
	protected boolean dragged(double x, double y) {
		return false;
	}

	/** Sidebar rows from NAV_Y: home and the sections NAV_H high, the sub-menus KID_H high under their section when it is unfolded. */
	private static final int NAV_Y = 50, NAV_H = 19, KID_H = 13;
	/** Between the sidebar's card and the screen's. */
	private static final int GAP = 7;
	/** Where a section's name starts; its sub-menus', a little further. */
	private static final int LINE = 12, KID_X = 18;
	/**
	 * The sections whose sub-menus show (several may): a chevron folds or unfolds one; the section opened unfolds by itself
	 * and folds again when you leave it (auto), unless its chevron was used meanwhile.
	 */
	private static final java.util.Set<Integer> expanded = new java.util.HashSet<>();
	private static int unfolded = -2, auto = -1, navScroll;

	/** Where the rows stop: above the ΔE formula and the profile. */
	private int navEnd() {
		return ph - 72;
	}

	/** The ΔE formula's two halves, over the profile, in the order of the settings: CIEDE2000 up to FORMULA_X, CIE76 after. */
	private static final int FORMULA_H = 16, FORMULA_X = -SIDE + 5 + 66;

	private int formulaY() {
		return ph - 64;
	}

	/** Picks the formula of every ΔE: the tiers, sets and fades of the screen shown are worked out again. */
	void formula(boolean cie76) {
		ColorViewer.config.cie76 = cie76;
		SettingsScreen.save();
		rebuildWidgets();
	}

	/** A sidebar row: its section (-1 home) and sub-menu (-1 for the section itself), its top and height. */
	private record Nav(int section, int kid, int y, int h) {}

	/** Every row, scrolled: home, each section and, unfolded, its sub-menus. */
	private java.util.List<Nav> nav() {
		java.util.List<Nav> out = new java.util.ArrayList<>();
		int y = NAV_Y - navScroll;
		for (int i = -1; i < MENU.length; i++) {
			out.add(new Nav(i, -1, y, NAV_H));
			y += NAV_H;
			if (i < 0 || !expanded.contains(i)) continue;
			int kids = kids(i).length;
			for (int k = 0; k < kids; k++) out.add(new Nav(i, k, y + k * KID_H, KID_H));
			y += kids * KID_H + (kids > 0 ? 3 : 0);
		}
		return out;
	}

	/** The rows' whole height, scrolled or not. */
	private int navHeight(java.util.List<Nav> nav) {
		Nav last = nav.getLast();
		return last.y() + last.h() + navScroll - NAV_Y;
	}

	/** Whether a row shows whole between NAV_Y and the profile: no row is drawn cut. */
	private boolean shows(Nav n) {
		return n.y() >= NAV_Y - 1 && n.y() + n.h() <= navEnd() + 1;
	}

	/** The list of your profiles is open, above the profile shown at the sidebar's bottom. */
	private boolean profileMenu;
	private static final int PROFILE_ROW = 14;

	private boolean overProfile(double x, double y) {
		return x >= -SIDE + 5 && x < -GAP - 5 && y >= ph - 42 && y < ph - 6;
	}

	private int profileTop(int profiles) {
		return ph - 46 - Math.max(1, profiles) * PROFILE_ROW - 6;
	}

	/** A click while the list of profiles is open: one of them is shown from now on; anywhere else closes the list. */
	private boolean profileClicked(double x, double y) {
		if (!profileMenu) {
			if (!overProfile(x, y)) return false;
			profileMenu = true;
			return true;
		}
		profileMenu = false;
		java.util.List<String> all = Profiles.all();
		int top = profileTop(all.size()) + 3, i = (int) Math.floor((y - top) / PROFILE_ROW);
		if (x >= -SIDE + 5 && x < -GAP - 5 && y >= top && i < all.size() && !all.get(i).equals(ColorViewer.config.profile)) {
			Collection.use(all.get(i));
			rebuildWidgets(); // what the screen shows is that profile's
		}
		return true;
	}

	/** The help button, at the logo's right. */
	private static final float HELP_X = -GAP - 5 - 10, HELP_Y = 23;

	private static boolean overHelp(double x, double y) {
		return Math.hypot(x - HELP_X, y - HELP_Y) <= 9;
	}

	/** The sidebar row under (x, y), or null; over the logo: home's. */
	private Nav navAt(double x, double y) {
		if (x < -SIDE + 5 || x >= -GAP - 5 || overHelp(x, y)) return null;
		if (y >= 8 && y < 38) return new Nav(-1, -1, 8, 30);
		for (Nav n : nav()) if (shows(n) && y >= n.y() && y < n.y() + n.h()) return n;
		return null;
	}

	/** The panel, its sidebar and its header. */
	protected void frame(GuiGraphicsExtractor g) {
		// Two glass cards on the blurred world: the sidebar, and a gap away the screen itself.
		Ui.panel(g, -SIDE, 0, SIDE - GAP, ph, 15, Ui.PANEL, Ui.PANEL_EDGE);
		Ui.panel(g, 0, 0, pw, ph, 16, Ui.PANEL, Ui.PANEL_EDGE);
		if (section() != unfolded) {
			unfolded = section();
			if (auto >= 0) expanded.remove(auto);
			auto = section() >= 0 && expanded.add(section()) ? section() : -1;
		}
		Nav over = navAt(mouseX, mouseY);
		// The logo, "Color" white and "Viewer" orange, then a line.
		boolean home = over != null && over.y() == 8;
		// Help: "?" at the logo's right, lit on its page.
		boolean help = this instanceof HelpScreen, overHelp = overHelp(mouseX, mouseY);
		float dy = Ui.roundButton(g, HELP_X, HELP_Y, 7, help ? Ui.ORANGE : Ui.RAISED, help ? Ui.ORANGE_EDGE : overHelp ? Ui.ACCENT_EDGE : Ui.RAISED_EDGE, overHelp);
		Ui.textMiddle(g, Ui.t("?", Ui.BOLD), HELP_X, HELP_Y + dy, help || overHelp ? 0xFFFFFFFF : Ui.SOFT);
		if (overHelp) Ui.hover = "Help: the commands, the tags";
		Ui.logo(g, -SIDE + 21, 23, 13);
		Component color = Ui.t("Color", Ui.BODY);
		Ui.text(g, color, -SIDE + 40, 19, home ? 0xFFFFFFFF : Ui.TEXT);
		Ui.text(g, Ui.t("Viewer", Ui.BODY), -SIDE + 40 + Ui.width(color) - 1, 19, home ? Ui.mix(Ui.ACCENT, 0xFFFFFFFF, 0.3f) : Ui.ACCENT);
		int x = -SIDE + 5, w = SIDE - GAP - 10;
		Ui.hline(g, x + 5, 44, w - 10, Ui.PANEL_EDGE);
		java.util.List<Nav> nav = nav();
		int room = navEnd() - NAV_Y, height = navHeight(nav);
		if (navScroll > Math.max(0, height - room)) {
			navScroll = Math.max(0, height - room); // a section folded: no empty space at the bottom
			nav = nav();
		}
		String[][] names = new String[MENU.length][];
		for (Nav n : nav) {
			if (!shows(n)) continue;
			boolean hover = n.equals(over), open = n.section() == section();
			float cy = n.y() + n.h() / 2f;
			if (n.kid() >= 0) {
				// A sub-menu: under its section, a little further in, smaller; orange where you are.
				boolean on = open && n.kid() == sub();
				if (names[n.section()] == null) names[n.section()] = kids(n.section());
				if (on) Ui.round(g, x + KID_X - 6, n.y(), w - KID_X + 6, n.h(), 8, Ui.ACCENT_SOFT);
				else if (hover) Ui.round(g, x + KID_X - 6, n.y(), w - KID_X + 6, n.h(), 8, Ui.ROW_HOVER);
				Ui.text(g, Ui.fit(names[n.section()][n.kid()], Ui.SMALL, w - KID_X - 8), x + KID_X, Math.round(cy - 4), on ? Ui.ACCENT : hover ? Ui.TEXT : Ui.MUTED);
				continue;
			}
			// A section: the orange pill when it is where you are, its name; a chevron when it has sub-menus.
			boolean on = open && (n.section() < 0 || sub() < 0), folds = n.section() >= 0 && kids(n.section()).length > 0;
			if (on) Ui.accent(g, x, n.y(), w, n.h());
			else if (open) Ui.round(g, x, n.y(), w, n.h(), 10, Ui.ROW_HOVER);
			else if (hover) Ui.round(g, x, n.y(), w, n.h(), 10, Ui.GHOST_HOVER);
			int c = on ? 0xFFFFFFFF : open || hover ? Ui.TEXT : Ui.SOFT;
			if (folds) Icons.draw(g, expanded.contains(n.section()) ? "chevron" : "next", x + w - 15, cy - 4.5f, 9, on ? c : Ui.MUTED);
			String name = n.section() < 0 ? "Home" : MENU[n.section()];
			Ui.text(g, Ui.fit(name, Ui.BODY, w - LINE - (folds ? 18 : 4)), x + LINE, Math.round(cy - 4), c);
		}
		Ui.scrollbar(g, x + w + 1, NAV_Y, room, navScroll, room, height, v -> navScroll = v); // only when they do not all fit
		// The profile shown, at the bottom: your head in a frame, "Profile", its name; a click lists your profiles above it.
		String profile = ColorViewer.config.profile;
		Ui.hline(g, x + 5, ph - 69, w - 10, Ui.PANEL_EDGE);
		// Over it, the ΔE formula: the one used in the accent, a click on the other picks it.
		int fy = formulaY();
		Ui.panel(g, x, fy, w, FORMULA_H, 8, Ui.GHOST, Ui.FIELD_EDGE);
		for (boolean cie76 : new boolean[] {true, false}) {
			int bx = cie76 ? FORMULA_X : x, bw = cie76 ? x + w - FORMULA_X : FORMULA_X - x;
			boolean on = ColorViewer.config.cie76 == cie76, under = mouseX >= bx && mouseX < bx + bw && mouseY >= fy && mouseY < fy + FORMULA_H;
			if (on) Ui.accent(g, bx, fy, bw, FORMULA_H);
			Ui.textMiddle(g, Ui.t(cie76 ? "CIE76" : "CIEDE2000", Ui.BODY), bx + bw / 2f, fy + FORMULA_H / 2f, on ? 0xFFFFFFFF : under ? Ui.TEXT : Ui.MUTED);
		}
		if (profileMenu || overProfile(mouseX, mouseY)) Ui.round(g, x, ph - 42, w, 36, 10, profileMenu ? Ui.ACCENT_SOFT : Ui.ROW_HOVER);
		var player = Minecraft.getInstance().player;
		Ui.panel(g, x + 6, ph - 38, 27, 27, 7, Ui.GHOST, Ui.PANEL_EDGE);
		if (player != null) net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, player.getSkin(), x + 9, ph - 35, 21);
		Ui.text(g, Ui.t("Profile", Ui.SMALL), x + 41, ph - 34, Ui.MUTED);
		Ui.text(g, Ui.fit(profile != null ? profile : "None yet", Ui.BODY, w - 60), x + 41, ph - 21, profile != null ? Ui.TEXT : Ui.HINT);
		Icons.draw(g, "chevron", x + w - 18, ph - 28.5f, 9, Ui.SOFT);
		if (profileMenu) {
			java.util.List<String> all = Profiles.all();
			int top = profileTop(all.size());
			Ui.panel(g, x, top, w, Math.max(1, all.size()) * PROFILE_ROW + 6, 9, Ui.SOLID, Ui.SOLID_EDGE);
			if (all.isEmpty()) Ui.text(g, Ui.t("none seen yet", Ui.SMALL), x + 6, top + 6, Ui.HINT);
			for (int i = 0; i < all.size(); i++) {
				int ry = top + 3 + i * PROFILE_ROW;
				boolean on = all.get(i).equals(profile), under = mouseX >= x && mouseX < x + w && mouseY >= ry && mouseY < ry + PROFILE_ROW;
				if (on || under) Ui.round(g, x + 3, ry, w - 6, PROFILE_ROW, 7, on ? Ui.ACCENT_SOFT : Ui.ROW_HOVER);
				Ui.text(g, Ui.fit(all.get(i), Ui.BODY, w - 14), x + 7, ry + 3, on ? Ui.TEXT : Ui.SOFT);
			}
		}
		// The status, at the right of the list's foot.
		String status = status();
		if (status != null) Ui.textRight(g, Ui.t(status, Ui.SMALL), pw - 24, FOOT_Y, Ui.DIM);
	}



	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		float a = pop.to(1, 0.05f), s = scale * (0.96f + 0.04f * a);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.round((width - (pw + SIDE) * s) / 2f + SIDE * s), Math.round((height - ph * s) / 2f + (1 - a) * 4));
		pose.scale(s, s);
		Ui.k = (float) minecraft.getWindow().getGuiScale() * s;
		int mx = (int) Math.floor(localX(mouseX)), my = (int) Math.floor(localY(mouseY)), realX = mx, realY = my;
		Ui.mx = mx;
		Ui.my = my;
		Ui.hover = null;
		// Over a scroll bar (last frame's), only the bar answers: nothing behind it lights up. Over a menu open or the
		// selection bar, nothing behind them does either: they alone get the mouse.
		boolean onTop = drops.stream().anyMatch(d -> d.inMenu(realX, realY)) || barShown() && realY >= SelectionBar.top(ph) && realX >= 0 && realX < pw;
		if (onTop) Ui.mx = Ui.my = -1e9f;
		if (onTop || Ui.BARS.stream().anyMatch(b -> b.over(Ui.mx, Ui.my))) mx = my = -100000;
		this.mouseX = mx;
		this.mouseY = my;
		Ui.BARS.clear();
		draw(g, mx, my);
		super.extractRenderState(g, mx, my, dt);
		overlay(g, mx, my);
		g.nextStratum();
		Ui.mx = mx = realX;
		Ui.my = my = realY;
		if (bar != null) bar.draw(g, mx, my, pw, ph);
		drawToast(g);
		for (Dropdown d : drops) d.drawButton(g, mx, my);
		for (Dropdown d : drops) {
			if (!d.open) continue;
			g.nextStratum();
			Ui.BARS.clear(); // over the lists: only its own scroll bar can be dragged
			d.drawMenu(g, mx, my);
		}
		pose.popMatrix();
		if (Ui.hover != null) g.setTooltipForNextFrame(font, Component.literal(Ui.hover), mouseX, mouseY); // a cut text, whole
		Ui.mx = Ui.my = -1e9f;
	}

	/** The toast, above the selection bar when it shows; it fades out at its end. */
	private void drawToast(GuiGraphicsExtractor g) {
		long age = System.currentTimeMillis() - toastAt;
		if (toast == null || age > 3000) return;
		float a = Math.min(1, (3000 - age) / 400f);
		Component c = Ui.t(toast, Ui.BODY);
		int w = Math.min(pw - 40, Ui.width(c) + 20), top = (barShown() ? SelectionBar.top(ph) - 4 : ph - 10) - 20;
		float x = (pw - w) / 2f;
		Ui.panel(g, x, top, w, 20, 10, Ui.alpha(Ui.SOLID, a), Ui.alpha(Ui.GOOD_EDGE, a));
		Ui.textMiddle(g, Ui.fit(toast, Ui.BODY, w - 16), pw / 2f, top + 10, Ui.alpha(Ui.GOOD_TEXT, Math.max(0.05f, a)));
	}

	private double localX(double x) {
		return (x - ox) / scale;
	}

	private double localY(double y) {
		return (y - oy) / scale;
	}

	private MouseButtonEvent local(MouseButtonEvent e) {
		return new MouseButtonEvent(localX(e.x()), localY(e.y()), e.buttonInfo());
	}

	/** The scroll bar dragged, and where on its thumb the mouse holds it. */
	private Ui.Bar held;
	private double grab;

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		Ui.pressedAt = System.nanoTime();
		double x = localX(e.x()), y = localY(e.y());
		for (Ui.Bar b : Ui.BARS) {
			if (!b.over(x, y)) continue;
			held = b;
			double at = b.at(x, y);
			grab = at >= b.top() && at < b.top() + b.thumb() ? at - b.top() : b.thumb() / 2;
			b.drag(at - grab);
			return true;
		}
		if (profileClicked(x, y) || dropClicked(x, y) || bar != null && bar.clicked(x, y) || menuClicked(x, y)) return true;
		if (super.mouseClicked(local(e), doubleClick)) return true;
		if (x >= -SIDE + 5 && x < -GAP - 5 && y >= formulaY() && y < formulaY() + FORMULA_H) {
			if (x >= FORMULA_X != ColorViewer.config.cie76) formula(x >= FORMULA_X);
			return true;
		}
		if (overHelp(x, y)) {
			// Help, from where you are; on Help, back there (opened by /cv help: the menu closes).
			if (!(this instanceof HelpScreen h)) minecraft.gui.setScreen(new HelpScreen(this));
			else if (h.back != null) minecraft.gui.setScreen(h.back);
			else onClose();
			return true;
		}
		Nav nav = navAt(x, y);
		if (nav == null) return clicked(x, y);
		boolean folds = nav.kid() < 0 && nav.section() >= 0 && kids(nav.section()).length > 0;
		if (folds && (x >= -GAP - 5 - 20 || nav.section() == section())) {
			// The chevron, or the section you are in clicked again: its sub-menus fold or unfold, and stay so.
			if (!expanded.remove(nav.section())) expanded.add(nav.section());
			if (nav.section() == auto) auto = -1;
			return true;
		}
		if (nav.section() < 0) {
			if (!(this instanceof HomeScreen)) minecraft.gui.setScreen(new HomeScreen());
		} else if (nav.kid() >= 0) minecraft.gui.setScreen(open(nav.section(), nav.kid()));
		else if (nav.section() != section() || nav.section() == 0) minecraft.gui.setScreen(open(nav.section())); // a section leads to its start
		return true;
	}

	/**
	 * A click with the toolbar's menus: in the one open, its row; anywhere else closes it (another's button opens that one).
	 * Whether the click is taken.
	 */
	private boolean dropClicked(double x, double y) {
		Dropdown was = drops.stream().filter(d -> d.open).findFirst().orElse(null);
		if (was != null && was.inMenu(x, y)) {
			was.click(x, y);
			changed();
			return true;
		}
		if (was != null) was.open = false;
		for (Dropdown d : drops) {
			if (d != was && d.overButton(x, y)) return d.open = true;
		}
		return was != null;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		drops.forEach(Dropdown::released);
		held = null;
		return super.mouseReleased(local(e));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (held != null) {
			held.drag(held.at(localX(e.x()), localY(e.y())) - grab);
			return true;
		}
		for (Dropdown d : drops) {
			if (d.dragged(localX(e.x()))) {
				changed();
				return true;
			}
		}
		return super.mouseDragged(local(e), dx / scale, dy / scale) || dragged(localX(e.x()), localY(e.y()));
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		double lx = localX(x), ly = localY(y);
		for (Dropdown d : drops) if (d.scrolled(lx, ly, v) || d.inMenu(lx, ly)) return true; // a menu open: the list behind it stays
		if (lx < -GAP && ly >= NAV_Y && ly < navEnd()) {
			navScroll = Math.max(0, navScroll - (int) Math.signum(v) * KID_H * 2); // the sidebar; frame() keeps it in range
			return true;
		}
		return super.mouseScrolled(lx, ly, h, v) || scrolled(lx, ly, v);
	}

	@Override
	public void mouseMoved(double x, double y) {
		super.mouseMoved(localX(x), localY(y));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
