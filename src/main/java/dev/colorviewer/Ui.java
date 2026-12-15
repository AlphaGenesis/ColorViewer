package dev.colorviewer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import org.joml.Matrix3x2fStack;

/** Look of the mod: dark warm palette, one orange accent in gradients, Minecraft's font, cut corners. */
final class Ui {
	static final Face BODY = new Face(false), BOLD = new Face(true), SMALL = new Face(false), LABEL = new Face(false), TITLE = new Face(true);

	static final int TEXT = 0xFFF5F1ED, SOFT = 0xFFD3CEC8, MUTED = 0xFF9C9690, DIM = 0xFF8E8882, HINT = 0xFF6E6A66;
	// Dark glass over the blurred world: the window lets a little of it through, its cards a shade lighter, thin light edges.
	static final int PANEL = 0xE0131218, PANEL_EDGE = 0x24FFFFFF, CARD = 0x5C242231, CARD_EDGE = 0x1CFFFFFF;
	static final int FIELD = 0x8C0F0E14, FIELD_EDGE = 0x24FFFFFF, GHOST = 0x701E1D27, GHOST_HOVER = 0x9A2C2A37, ROW_HOVER = 0x40FFFFFF;
	/** Opaque, for what lies over other things: menus, lists that drop down, the info window. */
	static final int SOLID = 0xFF1B1A22, SOLID_EDGE = 0xFF34323E;
	static final int GOOD = 0xFF4ADE80, GOOD_BG = 0xFF152423, GOOD_EDGE = 0xFF1E4634, GOOD_TEXT = 0xFFB6F0C9;
	static final int BAD = 0xFFF87171, BAD_BG = 0xFF231B22, BAD_EDGE = 0xFF4A2B30, BAD_TEXT = 0xFFFCA5A5;
	static final int WARN = 0xFFFBBF24, WARN_BG = 0xFF2A2214, WARN_EDGE = 0xFF4D3B16;
	static final int GOLD = 0xFFFFD700, GOLD_BG = 0xFF2B2510, GOLD_EDGE = 0xFF6B5A12;
	static final int ACCENT = 0xFFFF8A1F, ACCENT_SOFT = mix(PANEL, ACCENT, 0.16f), ACCENT_EDGE = mix(PANEL, ACCENT, 0.44f);
	/** Hex patterns (Paired, AxBxCx…): far from every tier's colour. */
	static final int PATTERN = 0xFFA855F7;
	/** Marks: something is ready. */
	static final int RED = 0xFFEF4444;

	/** Screen pixels per unit of the current pose. Set it before drawing. */
	static float k = 2;

	private Ui() {}

	/** A text style in Minecraft's font: plain or bold. */
	record Face(boolean bold) {}

	/** k for drawing straight on a screen (no extra pose scale). */
	static void screenScale() {
		k = (float) Minecraft.getInstance().getWindow().getGuiScale();
	}

	static Component t(String s, Face face) {
		return face.bold() ? Component.literal(s).withStyle(st -> st.withBold(true)) : Component.literal(s);
	}

	static int width(Component c) {
		return Minecraft.getInstance().font.width(c);
	}

	static void text(GuiGraphicsExtractor g, Component c, int x, int y, int argb) {
		g.text(Minecraft.getInstance().font, c, x, y, argb, false);
		hovered(c, x, y);
	}

	/** The mouse in the current pose's units, set by PanelScreen while it draws; far away otherwise. */
	static float mx = -1e9f, my = -1e9f;
	/** The whole text of a cut one under the mouse this frame (PanelScreen shows it as a tooltip), else null. */
	static String hover;
	/** Texts {@link #fit} cut, to their whole text. */
	private static final java.util.Map<Component, String> CUT = new java.util.IdentityHashMap<>();

	private static void hovered(Component c, float x, float y) {
		String full = CUT.get(c);
		if (full != null && mx >= x && mx < x + width(c) && my >= y - 1 && my < y + 9) hover = full;
	}

	static void textRight(GuiGraphicsExtractor g, Component c, int right, int y, int argb) {
		text(g, c, right - width(c), y, argb);
	}

	/** Text centred on cx. Minecraft's font leaves one empty pixel after the last letter: it does not count. */
	static void textCenter(GuiGraphicsExtractor g, Component c, float cx, float y, int argb) {
		textAt(g, c, cx - (width(c) - 1) / 2f, y, argb);
	}

	/** Text centred on cx from y, its words broken into lines no wider than maxW, 10 units apart; returns how many lines. */
	static int wrap(GuiGraphicsExtractor g, String s, Face face, float cx, float y, int maxW, int argb) {
		java.util.List<String> lines = new java.util.ArrayList<>();
		String line = "";
		for (String word : s.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && width(t(next, face)) > maxW) {
				lines.add(line);
				line = word;
			} else line = next;
		}
		if (!line.isEmpty()) lines.add(line);
		for (int i = 0; i < lines.size(); i++) textCenter(g, fit(lines.get(i), face, maxW), cx, y + i * 10, argb);
		return lines.size();
	}

	/** Cut texts already measured: cutting re-measures the string once per character, too slow for every frame. */
	private static final java.util.Map<String, Component> FIT = new java.util.HashMap<>();

	/** Text centred on (cx, cy): its letters (7 pixels high, the empty pixel after them left out) around that point. */
	static void textMiddle(GuiGraphicsExtractor g, Component c, float cx, float cy, int argb) {
		textAt(g, c, cx - (width(c) - 1) / 2f, cy - 3.5f, argb);
	}

	/** Text at (x, y) in units, moved onto whole screen pixels so the font stays sharp. */
	static void textAt(GuiGraphicsExtractor g, Component c, float x, float y, int argb) {
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.round(x * k) / k, Math.round(y * k) / k);
		g.text(Minecraft.getInstance().font, c, 0, 0, argb, false);
		pose.popMatrix();
		hovered(c, x, y);
	}

	/**
	 * The icons of square buttons, in pixels and centred on (cx, cy): × + − ‹ ›; false for any other label (drawn as text).
	 * A glyph of the font would sit a pixel off: its width counts an empty column.
	 */
	static boolean icon(GuiGraphicsExtractor g, String s, float cx, float cy, int argb) {
		float x = Math.round((cx - 2.5f) * k) / k, y = Math.round((cy - 2.5f) * k) / k; // the 5 × 5 box, on whole pixels
		switch (s) {
			case "×" -> {
				for (int i = 0; i < 5; i++) {
					round(g, x + i, y + i, 1, 1, 0, argb);
					round(g, x + 4 - i, y + i, 1, 1, 0, argb);
				}
			}
			case "+" -> {
				round(g, x, y + 2, 5, 1, 0, argb);
				round(g, x + 2, y, 1, 5, 0, argb);
			}
			case "−" -> round(g, x, y + 2, 5, 1, 0, argb);
			case "▾", "▴" -> {
				for (int i = 0; i < 3; i++) round(g, x + i, y + 1 + (s.equals("▾") ? i : 2 - i), 5 - 2 * i, 1, 0, argb);
			}
			case "‹", "›" -> {
				for (int i = 0; i < 3; i++) {
					float px = s.equals("‹") ? x + 3 - i : x + 1 + i;
					round(g, px, y + i, 1, 1, 0, argb);
					round(g, px, y + 4 - i, 1, 1, 0, argb);
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Text cut with "…" to fit maxW; in a menu, hovering it shows it whole. */
	static Component fit(String s, Face face, int maxW) {
		String key = s + '\0' + face.bold() + '\0' + maxW;
		Component hit = FIT.get(key);
		if (hit != null) return hit;
		Component c = t(s, face);
		if (FIT.size() > 2000) {
			FIT.clear();
			CUT.clear();
		}
		if (width(c) > maxW) {
			int n = s.length();
			while (n > 1 && width(t(s.substring(0, n) + "…", face)) > maxW) n--;
			c = t(s.substring(0, n) + "…", face);
			CUT.put(c, s);
		}
		FIT.put(key, c);
		return c;
	}

	/**
	 * Rectangle with rounded corners, smoothed (r about 0.6 r units of radius; tiny ones are cut by a pixel); x, y, w, h, r in
	 * units of the current pose.
	 */
	static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int argb) {
		if (w <= 0 || h <= 0) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		int l = Math.round(x * k), t = Math.round(y * k);
		int rt = Math.max(l + 1, Math.round((x + w) * k)), b = Math.max(t + 1, Math.round((y + h) * k));
		int c = corner(r, rt - l, b - t);
		if (c <= 1) {
			g.fill(l, t + c, rt, b - c, argb);
			if (c > 0) {
				g.fill(l + c, t, rt - c, t + c, argb);
				g.fill(l + c, b - c, rt - c, b, argb);
			}
		} else {
			// The middle, the sides, then each corner a quarter of a smooth disc.
			g.fill(l + c, t, rt - c, b, argb);
			g.fill(l, t + c, l + c, b - c, argb);
			g.fill(rt - c, t + c, rt, b - c, argb);
			corners(g, l, t, rt, b, c, argb, argb);
		}
		pose.popMatrix();
	}

	/** A corner's radius in screen pixels: 0.6 r units, at most half the side. */
	private static int corner(float r, int wpx, int hpx) {
		return r <= 0 ? 0 : Math.min(Math.max(1, Math.round(r * k * 0.6f)), Math.min(wpx, hpx) / 2);
	}

	/** The four quarter discs of radius c (screen pixels) of the rectangle l, t, rt, b: the top ones in top, the bottom ones in bottom. */
	private static void corners(GuiGraphicsExtractor g, int l, int t, int rt, int b, int c, int top, int bottom) {
		Identifier disc = shape(DISC, 2 * c);
		g.blit(RenderPipelines.GUI_TEXTURED, disc, l, t, 0, 0, c, c, 2 * c, 2 * c, top);
		g.blit(RenderPipelines.GUI_TEXTURED, disc, rt - c, t, c, 0, c, c, 2 * c, 2 * c, top);
		g.blit(RenderPipelines.GUI_TEXTURED, disc, l, b - c, 0, c, c, c, 2 * c, 2 * c, bottom);
		g.blit(RenderPipelines.GUI_TEXTURED, disc, rt - c, b - c, c, c, c, c, 2 * c, 2 * c, bottom);
	}

	/** The accent, as what is chosen wears it: a rounded gradient, bright orange at the top, deep at the bottom, lit along its top. */
	static void accent(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		gradient(g, x, y, w, h, 8, 0xFFFF9A34, 0xFFEE6A10);
		round(g, x + 3, y, w - 6, 1 / k, 0, alpha(0xFFFFFFFF, 0.3f));
	}

	/** A button's face: dark, or orange (the main thing, what is chosen); their edges. */
	static final int RAISED = 0xFF2C2A36, RAISED_EDGE = 0x2EFFFFFF, ORANGE = 0xFFFF8E26, ORANGE_EDGE = 0x66FFD2A8;
	/** Where a button's face sits flat over its rim; how much of the rim shows: at rest (raised), under the mouse (it sinks), pressed (all the way). */
	static final float RIM = 1, RIM_UP = 2.5f, RIM_HOVER = 0.5f, RIM_PRESS = 0;
	/** The hover and press of buttons their screens draw, eased, by where they are. */
	private static final java.util.Map<Long, Ease[]> EASES = new java.util.HashMap<>();
	/** When the mouse last went down on a screen of the mod: the button under it sinks, even for a quick click. */
	static long pressedAt;

	/** As below, eased from whether the mouse is on it (and pressed). */
	static float button(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int edge, boolean over) {
		float[] e = eased(x, y, w, over);
		return button(g, x, y, w, h, r, fill, edge, e[0], e[1]);
	}

	/** Under the mouse and pressed, eased (0 to 1), for the button at (x, y), w wide. */
	private static float[] eased(float x, float y, float w, boolean over) {
		if (EASES.size() > 400) EASES.clear(); // rows scrolled away
		Ease[] e = EASES.computeIfAbsent((long) Math.round(x * 2) << 42 ^ (long) Math.round(y * 2) << 21 ^ Math.round(w * 2), key -> new Ease[] {new Ease(), new Ease()});
		boolean down = over && (Minecraft.getInstance().mouseHandler.isLeftPressed() || System.nanoTime() - pressedAt < 150_000_000L);
		return new float[] {e[0].to(over ? 1 : 0, 0.06f), e[1].to(down ? 1 : 0, 0.03f)};
	}

	/**
	 * A raised button in the box x, y, w, h (corner r): its face in fill, lit at the top and darker at the bottom, with its edge
	 * and a light line along its top, over its rim (the fill in shade) and a soft shadow. Under the mouse (hover 0 to 1) it
	 * sinks, less of the rim showing; pressed (0 to 1) it sinks all the way. Returns how far to move what is on it (drawn as for
	 * the whole box).
	 */
	static float button(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int edge, float hover, float press) {
		float rim = RIM_UP + (RIM_HOVER - RIM_UP) * hover;
		rim += (RIM_PRESS - rim) * press;
		int base = 0xFF000000 | fill;
		float fh = h - RIM, top = y + RIM - rim;
		for (int i = 2; i >= 0; i--) round(g, x - i * 0.6f, y + RIM + 0.6f + i * 0.5f + rim * 0.3f, w + i * 1.2f, fh, r + i, 0x26000000);
		panel(g, x, y + RIM, w, fh, r, mix(base, 0xFF000000, 0.5f), alpha(edge, 0.7f));
		gradient(g, x, top, w, fh, r, mix(base, 0xFFFFFFFF, 0.06f + 0.10f * hover), mix(base, 0xFF000000, 0.12f - 0.08f * hover));
		outline(g, x, top, w, fh, r, mix(edge, 0xFFFFFFFF, 0.25f * hover));
		round(g, x + r * 0.6f + 1, top + 1 / k, w - r * 1.2f - 2, 1 / k, 0, alpha(0xFFFFFFFF, 0.12f + 0.16f * hover));
		return top - y - RIM / 2f;
	}

	/** A round button centred on (cx, cy), radius r, as {@link #button}: returns how far to move what is on it. */
	static float roundButton(GuiGraphicsExtractor g, float cx, float cy, float r, int fill, int edge, boolean over) {
		float[] e = eased(cx - r, cy - r, 2 * r, over);
		float rim = RIM_UP + (RIM_HOVER - RIM_UP) * e[0];
		rim += (RIM_PRESS - rim) * e[1];
		int base = 0xFF000000 | fill;
		float fy = cy + RIM / 2f - rim;
		circle(g, cx, cy + RIM / 2f + 0.8f + rim * 0.3f, r + 0.6f, 0x40000000);
		circle(g, cx, cy + RIM / 2f, r, mix(base, 0xFF000000, 0.5f));
		circle(g, cx, fy, r, mix(base, 0xFFFFFFFF, 0.06f + 0.12f * e[0]));
		ring(g, cx, fy, r, mix(edge, 0xFFFFFFFF, 0.25f * e[0]));
		return fy - cy;
	}

	/** A slightly rounded rectangle filled from {@code top} to {@code bottom}. */
	static void gradient(GuiGraphicsExtractor g, float x, float y, float w, float h, int top, int bottom) {
		gradient(g, x, y, w, h, 1, top, bottom);
	}

	/** A rectangle with rounded corners (as {@link #round}) filled from {@code top} to {@code bottom}. */
	static void gradient(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int top, int bottom) {
		if (w <= 0 || h <= 0) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		int l = Math.round(x * k), t = Math.round(y * k);
		int rt = Math.max(l + 1, Math.round((x + w) * k)), b = Math.max(t + 1, Math.round((y + h) * k));
		int c = corner(r, rt - l, b - t);
		float f = c / (float) (b - t);
		int a = mix(top, bottom, f), z = mix(top, bottom, 1 - f);
		g.fillGradient(l + c, t, rt - c, b, top, bottom);
		if (c > 0) {
			g.fillGradient(l, t + c, l + c, b - c, a, z);
			g.fillGradient(rt - c, t + c, rt, b - c, a, z);
			if (c > 1) corners(g, l, t, rt, b, c, mix(top, bottom, f / 2), mix(top, bottom, 1 - f / 2));
		}
		pose.popMatrix();
	}

	/** Small icons, 7 × 7 pixels: '#' drawn. */
	private static final java.util.Map<String, String[]> GLYPHS = java.util.Map.ofEntries(
		java.util.Map.entry("star", new String[] {"...#...", "..###..", "#######", ".#####.", "..###..", ".##.##.", "##...##"}),
		java.util.Map.entry("sun", new String[] {"...#...", ".#...#.", "..###..", "#.###.#", "..###..", ".#...#.", "...#..."}),
		java.util.Map.entry("moon", new String[] {"..####.", ".##....", "##.....", "##.....", "##.....", ".##....", "..####."}),
		java.util.Map.entry("search", new String[] {".###...", "#...#..", "#...#..", "#...#..", ".###...", "....##.", ".....##"}),
		java.util.Map.entry("save", new String[] {"######.", "#.##.##", "#.##..#", "#.....#", "#.###.#", "#.###.#", "#######"}),
		java.util.Map.entry("copy", new String[] {"..###..", "##...##", "#.....#", "#.###.#", "#.....#", "#.###.#", "#######"}),
		java.util.Map.entry("sparkle", new String[] {"...#...", "...#...", "..###..", "#######", "..###..", "...#...", "...#..."}),
		java.util.Map.entry("filter", new String[] {"#######", ".#####.", "..###..", "...#...", "...#...", "...#...", "...##.."}),
		java.util.Map.entry("gem", new String[] {".......", ".#####.", "#######", ".#####.", "..###..", "...#...", "......."}),
		java.util.Map.entry("cube", new String[] {"...#...", ".##.##.", "#.....#", "##...##", "#.##.##", "#..#..#", ".#####."}));

	/** A 7 × 7 icon ("star", "sun", "moon", "search", "save", "copy", "sparkle", "filter", "gem", "cube") from (x, y), a unit a pixel. */
	static void glyph(GuiGraphicsExtractor g, String name, float x, float y, int argb) {
		String[] rows = GLYPHS.get(name);
		if (rows == null) return;
		for (int j = 0; j < rows.length; j++) {
			for (int i = 0; i < 7; i++) {
				if (rows[j].charAt(i) != '#') continue;
				int run = i;
				while (run < 7 && rows[j].charAt(run) == '#') run++;
				round(g, x + i, y + j, run - i, 1, 0, argb);
				i = run;
			}
		}
	}

	/** Rounded rectangle and its one-pixel edge, the edge drawn as a ring: a see-through fill never shows it twice. */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int edge) {
		round(g, x, y, w, h, r, fill);
		outline(g, x, y, w, h, r, edge);
	}

	/** The one-pixel edge of a {@link #round} rectangle. */
	static void outline(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int argb) {
		if (w <= 0 || h <= 0) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		int l = Math.round(x * k), t = Math.round(y * k);
		int rt = Math.max(l + 1, Math.round((x + w) * k)), b = Math.max(t + 1, Math.round((y + h) * k));
		int c = Math.max(1, corner(r, rt - l, b - t));
		g.fill(l + c, t, rt - c, t + 1, argb);
		g.fill(l + c, b - 1, rt - c, b, argb);
		g.fill(l, t + c, l + 1, b - c, argb);
		g.fill(rt - 1, t + c, rt, b - c, argb);
		Identifier ring = shape(RING, 2 * c);
		g.blit(RenderPipelines.GUI_TEXTURED, ring, l, t, 0, 0, c, c, 2 * c, 2 * c, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, ring, rt - c, t, c, 0, c, c, 2 * c, 2 * c, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, ring, l, b - c, 0, c, c, c, 2 * c, 2 * c, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, ring, rt - c, b - c, c, c, c, c, 2 * c, 2 * c, argb);
		pose.popMatrix();
	}

	/** A one-pixel circle of radius r centred on (cx, cy). */
	static void ring(GuiGraphicsExtractor g, float cx, float cy, float r, int argb) {
		shape(g, RING, cx, cy, r, argb);
	}

	static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, int argb) {
		shape(g, DISC, cx, cy, r, argb);
	}

	/** A gear (eight teeth, a hole in the middle) of radius r centred on (cx, cy): the settings' icon. */
	static void gear(GuiGraphicsExtractor g, float cx, float cy, float r, int argb) {
		shape(g, GEAR, cx, cy, r, argb);
	}

	private static final int DISC = 0, HEXAGON = 1, GEAR = 2, RING = 3;
	private static final String[] SHAPE_NAMES = {"disc", "hexagon", "gear", "ring"};
	/** White anti-aliased shapes, a texture per kind and size in screen pixels: one quad each, smooth edges. */
	private static final java.util.Map<Integer, Identifier> SHAPES = new java.util.HashMap<>();

	/** A shape of radius r (a hexagon's: its circumradius) centred on (cx, cy) in the colour argb; drawn texel for pixel. */
	private static void shape(GuiGraphicsExtractor g, int kind, float cx, float cy, float r, int argb) {
		int size = Math.round(2 * r * k);
		if (size <= 0) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		g.blit(RenderPipelines.GUI_TEXTURED, shape(kind, size), Math.round(cx * k - size / 2f), Math.round(cy * k - size / 2f), 0, 0, size, size,
			size, size, argb);
		pose.popMatrix();
	}

	private static Identifier shape(int kind, int size) {
		Identifier hit = SHAPES.get(size * 4 + kind);
		if (hit != null) return hit;
		if (SHAPES.size() > 64) { // resizing the window goes through many sizes
			SHAPES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
			SHAPES.clear();
		}
		NativeImage img = new NativeImage(size, size, false);
		double r = size / 2.0, apothem = r * Math.sqrt(3) / 2;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double cover;
				if (kind == GEAR) {
					// Its teeth and hole have sides across the radius: 4 × 4 samples per pixel smooth them.
					int in = 0;
					for (int i = 0; i < 16; i++) {
						double dx = x + (i % 4 + 0.5) / 4 - r, dy = y + (i / 4 + 0.5) / 4 - r, d = Math.hypot(dx, dy);
						double edge = Math.cos(8 * Math.atan2(dy, dx)) > -0.2 ? r : r * 0.74; // a tooth reaches the edge, a gap stops short
						if (d <= edge && d >= r * 0.3) in++;
					}
					cover = in / 16.0;
				} else {
					double dx = Math.abs(x + 0.5 - r), dy = Math.abs(y + 0.5 - r);
					// Signed distance to the edge (negative inside); a pixel is covered by how far inside its centre is.
					double d = kind == HEXAGON ? Math.max(dx, dx / 2 + dy * Math.sqrt(3) / 2) - apothem : Math.hypot(dx, dy) - r;
					cover = Math.clamp(0.5 - d, 0, 1);
					if (kind == RING) cover -= Math.clamp(0.5 - (d + 1), 0, 1); // the disc but its inside, a pixel in
				}
				img.setPixel(x, y, (int) Math.round(cover * 255) << 24 | 0xFFFFFF);
			}
		}
		Identifier id = Identifier.fromNamespaceAndPath("colorviewer", "shape/" + SHAPE_NAMES[kind] + size);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
		SHAPES.put(size * 4 + kind, id);
		return id;
	}

	private static Identifier wheel;

	/** A colour wheel of radius r centred on (cx, cy): the hue around it, white in its middle; argb tints it (its alpha fades it). */
	static void wheel(GuiGraphicsExtractor g, float cx, float cy, float r, int argb) {
		int size = 128;
		if (wheel == null) {
			NativeImage img = new NativeImage(size, size, false);
			double half = size / 2.0;
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					double dx = x + 0.5 - half, dy = y + 0.5 - half, d = Math.hypot(dx, dy);
					float hue = (float) ((Math.atan2(dy, dx) / (2 * Math.PI) + 1) % 1);
					int rgb = java.awt.Color.HSBtoRGB(hue, (float) Math.min(1, d / half), 1) & 0xFFFFFF;
					img.setPixel(x, y, (int) Math.round(Math.clamp(half - d + 0.5, 0, 1) * 255) << 24 | rgb);
				}
			}
			wheel = Identifier.fromNamespaceAndPath("colorviewer", "shape/wheel");
			Minecraft.getInstance().getTextureManager().register(wheel, new DynamicTexture(wheel::toString, img));
		}
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx - r, cy - r);
		pose.scale(2 * r / size, 2 * r / size);
		g.blit(RenderPipelines.GUI_TEXTURED, wheel, 0, 0, 0, 0, size, size, size, size, argb);
		pose.popMatrix();
	}

	/** A thin bar h high from (x, y): where the rows shown (first, shown of total) are in the list; nothing when all fit. */
	static void scrollbar(GuiGraphicsExtractor g, float x, float y, float h, int first, int shown, int total, java.util.function.IntConsumer to) {
		if (total <= shown) return;
		Bar b = new Bar(x, y, h, first, shown, total, to, false);
		BARS.add(b);
		round(g, x, y, 3, h, 2, FIELD_EDGE);
		round(g, x, b.top(), 3, b.thumb(), 2, b.over(mx, my) ? TEXT : SOFT);
	}

	/** The same bar lying across, w wide from (x, y): where the columns shown are among all. */
	static void scrollbarAcross(GuiGraphicsExtractor g, float x, float y, float w, int first, int shown, int total, java.util.function.IntConsumer to) {
		if (total <= shown) return;
		Bar b = new Bar(x, y, w, first, shown, total, to, true);
		BARS.add(b);
		round(g, x, y, w, 3, 2, FIELD_EDGE);
		round(g, b.top(), y, b.thumb(), 3, 2, b.over(mx, my) ? TEXT : SOFT);
	}

	/** The scroll bars drawn this frame: PanelScreen drags them. */
	static final java.util.List<Bar> BARS = new java.util.ArrayList<>();

	/** A scroll bar, h long (across: from x, else from y); {@code to} gets the first row (column) to show when it is dragged. */
	record Bar(float x, float y, float h, int first, int shown, int total, java.util.function.IntConsumer to, boolean across) {
		/** Where the mouse is along the bar. */
		double at(double px, double py) {
			return across ? px : py;
		}

		private float start() {
			return across ? x : y;
		}

		float thumb() {
			return Math.max(10, h * shown / total);
		}

		float top() {
			return start() + (h - thumb()) * Math.min(first, total - shown) / (total - shown);
		}

		/** On it, or close enough to grab it: it is thin. */
		boolean over(double px, double py) {
			if (across) return py >= y - 3 && py < y + 6 && px >= x && px < x + h;
			return px >= x - 3 && px < x + 6 && py >= y && py < y + h;
		}

		/** Scrolls its list so the thumb's top is there. */
		void drag(double top) {
			to.accept(Math.clamp(Math.round((top - start()) / (h - thumb()) * (total - shown)), 0, total - shown));
		}
	}

	static void hline(GuiGraphicsExtractor g, float x, float y, float w, int argb) {
		round(g, x, y, w, 1 / k, 0, argb);
	}

	/** A colour sample with a thin dark edge. */
	static void swatch(GuiGraphicsExtractor g, float x, float y, float w, float h, String hex) {
		if (hex == null || hex.length() != 6) return;
		panel(g, x, y, w, h, 2, 0xFF000000 | Integer.parseInt(hex, 16), 0xFF4A454D); // a light edge, so dark colours show on dark cards
	}

	/** A small label on a tinted background: kinds, tiers, badges. Returns its width. */
	static int chip(GuiGraphicsExtractor g, String s, float x, float y, int fg, int bg, int edge) {
		Component c = t(s, LABEL);
		int w = width(c) + 8;
		panel(g, x, y, w, 11, 3, bg, edge);
		text(g, c, Math.round(x) + 4, Math.round(y) + 2, fg);
		return w;
	}

	/**
	 * A slider on a 0..max track at (x, y), w wide: the range from..to in the accent, a handle at each end (only at
	 * {@code to} when {@code from} is NaN, the accent then starting at 0), a tick per unit and its number every 2 (every 5 past 10).
	 */
	static void slider(GuiGraphicsExtractor g, float x, float y, float w, double max, double from, double to, int mx, int my, boolean held) {
		round(g, x, y, w, 4, 4, FIELD_EDGE);
		float a = x + (float) ((Double.isNaN(from) ? 0 : from) / max * w), b = x + (float) (to / max * w);
		gradient(g, a, y, Math.max(1, b - a), 4, 4, 0xFFFFA23C, 0xFFF0690E);
		int step = max > 10 ? 5 : 2; // a number every step, far enough apart not to run into each other
		for (int i = 0; i <= max; i++) {
			float tx = x + (float) (i * w / max);
			round(g, tx - 0.5f, y + 7, 1, i % step == 0 ? 4 : 2, 0, HINT);
			if (i % step == 0) textMiddle(g, t(String.valueOf(i), SMALL), tx, y + 17, DIM);
		}
		for (float h : Double.isNaN(from) ? new float[] {b} : new float[] {a, b}) {
			// A white knob ringed in the accent.
			boolean over = Math.abs(mx - h) <= 5 && my >= y - 6 && my <= y + 10;
			if (over || held) circle(g, h, y + 2, 7, alpha(ACCENT, 0.3f));
			circle(g, h, y + 2, 5, ACCENT);
			circle(g, h, y + 2, 3.5f, 0xFFFFFFFF);
		}
	}

	/** The value under the mouse on a {@link #slider}, by tenths. */
	static double sliderValue(double mx, float x, float w, double max) {
		return Math.clamp(Math.round((mx - x) / w * max * 10) / 10.0, 0, max);
	}

	/** Leather helmet to boots, in the order of Catalog.SLOTS. */
	static final Item[] LEATHER = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
	private static final java.util.Map<String, ItemStack> DYED = new java.util.HashMap<>();

	/** A leather piece in this colour (undyed for a piece without one: Bleached), to draw; null before a world is loaded (no item can be made until then). */
	static ItemStack leather(int slot, String hex) {
		if (hex == null || !LEATHER[slot].builtInRegistryHolder().areComponentsBound()) return null;
		if (DYED.size() > 128) DYED.clear();
		return DYED.computeIfAbsent(slot + hex, x -> {
			ItemStack s = new ItemStack(LEATHER[slot]);
			if (hex.matches("[0-9A-Fa-f]{6}")) s.set(DataComponents.DYED_COLOR, new DyedItemColor(Integer.parseInt(hex, 16)));
			return s;
		});
	}

	/** An item drawn {@code scale} times its 16 units, its top left at (x, y); nothing for null. */
	static void item(GuiGraphicsExtractor g, ItemStack s, float x, float y, float scale) {
		if (s == null) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.item(s, 0, 0);
		g.pose().popMatrix();
	}

	private static final Identifier LOGO = Identifier.fromNamespaceAndPath("colorviewer", "logo");
	private static int logoSize;

	/** The logo (the mod's icon.png), 2r units high, centred on (cx, cy): shrunk to its size on screen once, averaging its pixels, to stay smooth. */
	static void logo(GuiGraphicsExtractor g, float cx, float cy, float r) {
		int size = Math.round(2 * r * k);
		if (size <= 0) return;
		if (size != logoSize) {
			try (java.io.InputStream in = Ui.class.getResourceAsStream("/assets/colorviewer/icon.png"); NativeImage src = NativeImage.read(in)) {
				NativeImage img = new NativeImage(size, size, false);
				for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
					int x1 = x * src.getWidth() / size, x2 = (x + 1) * src.getWidth() / size, y1 = y * src.getHeight() / size, y2 = (y + 1) * src.getHeight() / size;
					long a = 0, red = 0, green = 0, blue = 0;
					for (int sy = y1; sy < y2; sy++) for (int sx = x1; sx < x2; sx++) {
						int p = src.getPixel(sx, sy), pa = p >>> 24;
						a += pa;
						red += pa * (p >> 16 & 255);
						green += pa * (p >> 8 & 255);
						blue += pa * (p & 255);
					}
					img.setPixel(x, y, a == 0 ? 0 : (int) (a / ((x2 - x1) * (y2 - y1))) << 24 | (int) (red / a) << 16 | (int) (green / a) << 8 | (int) (blue / a));
				}
				Minecraft.getInstance().getTextureManager().register(LOGO, new DynamicTexture(LOGO::toString, img));
				logoSize = size;
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e); // it is in the jar
			}
		}
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, Math.round(cx * k - size / 2f), Math.round(cy * k - size / 2f), 0, 0, size, size, size, size, 0xFFFFFFFF);
		pose.popMatrix();
	}

	/** A pixel crown 9 × 7 pixels of size u: the Perfect mark. */
	static void crown(GuiGraphicsExtractor g, float x, float y, float u, int argb) {
		int[][] px = {{0, 5, 9, 2}, {0, 1, 1, 4}, {4, 0, 1, 5}, {8, 1, 1, 4}, {1, 3, 7, 2}, {2, 2, 1, 1}, {6, 2, 1, 1}};
		for (int[] p : px) round(g, x + p[0] * u, y + p[1] * u, p[2] * u, p[3] * u, 0, argb);
	}

	/** A pointy-top hexagon of circumradius r centred on (cx, cy), with smooth edges. */
	static void hexagon(GuiGraphicsExtractor g, float cx, float cy, float r, int argb) {
		shape(g, HEXAGON, cx, cy, r, argb);
	}

	/** Whether (px, py) lies in the hexagon of {@link #hexagon}. */
	static boolean inHexagon(double px, double py, float cx, float cy, float r) {
		double dx = Math.abs(px - cx), dy = Math.abs(py - cy);
		return dx <= r * Math.sqrt(3) / 2 && dy <= r - dx / Math.sqrt(3);
	}

	/** A pixel check mark 7 × 5 pixels of size u: the piece is in the collection. */
	static void check(GuiGraphicsExtractor g, float x, float y, float u, int argb) {
		int[][] px = {{0, 2}, {1, 3}, {2, 4}, {3, 3}, {4, 2}, {5, 1}, {6, 0}};
		for (int[] p : px) round(g, x + p[0] * u, y + p[1] * u, 1.5f * u, 1.5f * u, 0, argb);
	}

	static int alpha(int argb, float f) {
		int a = Math.round(((argb >>> 24) & 0xFF) * Math.min(1, Math.max(0, f)));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	static int mix(int a, int b, float t) {
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
			out |= Math.round(ca + (cb - ca) * t) << shift;
		}
		return out;
	}

	/** Soft background and edge for a colour (chips). */
	/** A piece's tag, a chip in its colour; a word's (GOOD): on full green. Returns its width. */
	static int tag(GuiGraphicsExtractor g, String s, float x, float y, int argb) {
		return argb == GOOD ? chip(g, s, x, y, 0xFF06210F, GOOD, GOOD) : chip(g, s, x, y, argb, soft(argb), edge(argb));
	}

	static int soft(int rgb) {
		return mix(PANEL, 0xFF000000 | rgb, 0.18f);
	}

	static int edge(int rgb) {
		return mix(PANEL, 0xFF000000 | rgb, 0.45f);
	}

	/** Frame-rate independent easing toward a target. */
	static final class Ease {
		float v;
		private long last = System.nanoTime();

		Ease() {}

		Ease(float start) {
			v = start;
		}

		float to(float target, float seconds) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			v += (target - v) * (1 - (float) Math.exp(-dt / seconds));
			if (Math.abs(target - v) < 0.002f) v = target;
			return v;
		}
	}
}
