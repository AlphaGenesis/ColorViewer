package dev.colorviewer;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The info window: in any container, the card of the last rare piece hovered; on other screens (a profile viewer…), of
 * the last one whose tooltip was shown. Drag it anywhere with the mouse, resize
 * it by the grip in its bottom-right corner; its place and size are saved in the config. It is anchored by its
 * top-right corner, so a wider card grows to the left, away from the container.
 */
public final class InfoPanel {
	/** Analysis per stack (by identity: a slot that changes holds a new stack); empty = nothing to show. */
	private static final Map<ItemStack, Optional<Analysis>> CACHE = new WeakHashMap<>();
	private static Analysis shown;
	private static ItemStack shownStack;
	/** Screen place of the top-left corner; w and h in card units (times scale() on screen). */
	private static int x, y, w, h;
	private static boolean dragging, resizing;
	private static Analysis measured;
	private static float measuredK;
	private static boolean measuredShift;
	private static double grabX, grabY;
	/** Tab is held on a screen: the tooltips compare their piece with the collection. */
	static boolean compare;

	private InfoPanel() {}

	/** A new container: nothing shown until a piece is hovered. */
	static void reset() {
		shown = null;
		shownStack = null;
		dragging = resizing = false;
	}

	/** Settings or colour list changed: grade again. */
	static void invalidate() {
		CACHE.clear();
		reset();
	}

	/** The analysis of a stack, cached; null when it is not a rare piece, or off the game thread. */
	static Analysis analysis(ItemStack s) {
		// The cache is not thread-safe, and REI builds item tooltips on worker threads: two threads in it froze the game.
		if (!Minecraft.getInstance().isSameThread()) return null;
		return CACHE.computeIfAbsent(s, st -> Optional.ofNullable(Analysis.of(st))).orElse(null);
	}

	/** The last stack whose tooltip was built, and when: what a screen without slots shows under the mouse. */
	private static ItemStack tooltip;
	private static long tooltipAt;

	static void tooltip(ItemStack s) {
		if (!Minecraft.getInstance().isSameThread()) return;
		tooltip = s;
		tooltipAt = System.nanoTime();
	}

	/** The tooltip about to show, once every mod added its lines (TooltipMixin): its piece's kind above its hex (Lines.kind). */
	public static java.util.List<net.minecraft.network.chat.Component> tooltipLines(java.util.List<net.minecraft.network.chat.Component> lines) {
		ItemStack s = tooltip != null && System.nanoTime() - tooltipAt < 100_000_000L ? tooltip : null;
		return s == null ? lines : Lines.kind(analysis(s), lines, true);
	}

	/** The piece under the mouse: a container's hovered slot; elsewhere, the stack whose tooltip this frame showed. */
	static ItemStack hovered(Screen screen) {
		if (screen instanceof AbstractContainerScreen<?> cs) {
			Slot slot = cs.hoveredSlot;
			return slot != null && slot.hasItem() ? slot.getItem() : null;
		}
		return tooltip != null && System.nanoTime() - tooltipAt < 100_000_000L ? tooltip : null;
	}

	static void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my) {
		ItemStack hovered = hovered(screen);
		if (hovered != null && !dragging && !resizing) {
			ItemStack s = hovered;
			shown = analysis(s); // any other item hides the window; an empty spot keeps it, to reach and drag it
			shownStack = s;
			if (shown == null && !ColorViewer.catalog.loaded() && ItemReader.read(s, ColorViewer.catalog) != null) {
				Ui.screenScale();
				g.nextStratum();
				Ui.chip(g, "ColorViewer: colour list not loaded yet", 6, 6, Ui.MUTED, Ui.PANEL, Ui.PANEL_EDGE);
			}
		}
		if (shown == null) return;
		Ui.screenScale();
		g.nextStratum();
		Config c = ColorViewer.config;
		float s = scale();
		Ui.k = cardK(); // the card is drawn in its own units, s GUI units each
		boolean shift = Minecraft.getInstance().hasShiftDown();
		if (shown != measured || Ui.k != measuredK || shift != measuredShift) { // the layout only changes with these
			h = Card.height(shown);
			measured = shown;
			measuredK = Ui.k;
			measuredShift = shift;
		}
		w = Card.width(shown);
		int sw = Math.round(w * s), sh = Math.round(h * s);
		x = Math.clamp((c.panelRight < 0 ? 6 + sw : c.panelRight) - sw, 0, Math.max(0, screen.width - sw));
		y = Math.clamp(c.panelY < 0 ? (screen.height - sh) / 2 : c.panelY, 0, Math.max(0, screen.height - sh));
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		Card.draw(g, shown, shownStack, 0, 0);
		// The resize grip: a triangle of dots in the bottom-right corner, white under the mouse.
		int grip = resizing || corner(mx, my) ? Ui.TEXT : Ui.DIM;
		for (int i = 0; i < 3; i++) for (int j = 0; i + j < 3; j++) Ui.round(g, w - 5 - 2 * i, h - 5 - 2 * j, 1, 1, 0, grip);
		g.pose().popMatrix();
		Ui.screenScale();
	}

	private static float gui() {
		return (float) Minecraft.getInstance().getWindow().getGuiScale();
	}

	/** Largest card scale: 1.5 times the GUI's, at least 1, at most 6 (the fonts' largest raster). */
	private static float maxK() {
		return Math.clamp(gui() * 1.5f, 1, 6);
	}

	/**
	 * Screen pixels per card unit, to the pixel. Never under 1: the fonts are rasterised for whole scales (1 is the
	 * smallest) and drawn without smoothing, so text below it loses strokes; between two whole scales it is drawn with
	 * the nearest raster, a little less sharp than on a whole scale.
	 */
	private static float cardK() {
		return Math.clamp(gui() * ColorViewer.config.panelScale, 1, maxK());
	}

	/** GUI units per card unit. */
	private static float scale() {
		return cardK() / gui();
	}

	private static boolean over(double mx, double my) {
		return shown != null && mx >= x && mx <= x + w * scale() && my >= y && my <= y + h * scale();
	}

	/** On the grip: the bottom-right corner, at least 6 GUI units square. */
	private static boolean corner(double mx, double my) {
		double z = Math.max(6, 10 * scale());
		return over(mx, my) && mx >= x + w * scale() - z && my >= y + h * scale() - z;
	}

	/** A click on the window: on its grip starts a resize, elsewhere a move; true swallows the click. */
	static boolean press(MouseButtonEvent e) {
		if (!over(e.x(), e.y())) return false;
		resizing = corner(e.x(), e.y());
		dragging = !resizing;
		grabX = e.x() - x;
		grabY = e.y() - y;
		return true;
	}

	static boolean drag(MouseButtonEvent e) {
		Config c = ColorViewer.config;
		if (resizing) {
			// Along the card's diagonal, so it keeps its shape: the scale whose corner is nearest the mouse. Top-left stays.
			double dx = e.x() - x, dy = e.y() - y;
			double s = (dx * w + dy * h) / ((double) w * w + (double) h * h);
			c.panelScale = (float) Math.clamp(s * gui(), 1, maxK()) / gui();
			c.panelRight = x + Math.round(w * scale());
			c.panelY = y;
			return true;
		}
		if (!dragging) return false;
		c.panelRight = (int) Math.round(e.x() - grabX) + Math.round(w * scale());
		c.panelY = (int) Math.round(e.y() - grabY);
		return true;
	}

	static boolean release() {
		if (!dragging && !resizing) return false;
		dragging = resizing = false;
		ColorViewer.config.save();
		return true;
	}
}
