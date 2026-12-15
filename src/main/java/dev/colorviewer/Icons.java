package dev.colorviewer;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * The icons, as on a web page: drawn from shapes on a 24 × 24 grid (polygons, discs, rings, strokes, rounded boxes, each
 * adding or cutting), rendered smooth at the screen's own size (4 × 4 samples a pixel) once per size, then tinted. A shape
 * may be a shade darker (its faces: a cube's, a gem's).
 */
final class Icons {
	private Icons() {}

	/** A shape on the 24 × 24 grid; cut: it removes what is under it; shade: its brightness, 1 full. */
	private interface Shape {
		boolean in(double x, double y);
	}

	private record Op(Shape s, boolean cut, float shade) {}

	private static Op add(Shape s) {
		return new Op(s, false, 1);
	}

	private static Op add(Shape s, float shade) {
		return new Op(s, false, shade);
	}

	private static Op cut(Shape s) {
		return new Op(s, true, 0);
	}

	private static Shape poly(double... p) {
		return (x, y) -> {
			boolean in = false;
			for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
				if ((p[i + 1] > y) != (p[j + 1] > y) && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) in = !in;
			}
			return in;
		};
	}

	private static Shape disc(double cx, double cy, double r) {
		return (x, y) -> Math.hypot(x - cx, y - cy) <= r;
	}

	private static Shape ring(double cx, double cy, double r, double w) {
		return (x, y) -> Math.abs(Math.hypot(x - cx, y - cy) - r) <= w / 2;
	}

	/** A stroke from (x1, y1) to (x2, y2), w wide, round ends. */
	private static Shape line(double x1, double y1, double x2, double y2, double w) {
		return (x, y) -> {
			double dx = x2 - x1, dy = y2 - y1, t = Math.clamp(((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy), 0, 1);
			return Math.hypot(x - x1 - t * dx, y - y1 - t * dy) <= w / 2;
		};
	}

	private static Shape box(double x1, double y1, double x2, double y2, double r) {
		return (x, y) -> {
			double dx = Math.max(Math.max(x1 + r - x, x - (x2 - r)), 0), dy = Math.max(Math.max(y1 + r - y, y - (y2 - r)), 0);
			return x >= x1 && x <= x2 && y >= y1 && y <= y2 && Math.hypot(dx, dy) <= r;
		};
	}

	/** A box's edge, w wide. */
	private static Shape frame(double x1, double y1, double x2, double y2, double r, double w) {
		Shape out = box(x1, y1, x2, y2, r), in = box(x1 + w, y1 + w, x2 - w, y2 - w, Math.max(0, r - w));
		return (x, y) -> out.in(x, y) && !in.in(x, y);
	}

	private static final Map<String, List<Op>> ICONS = new HashMap<>();

	static {
		ICONS.put("home", List.of(add(poly(1.5, 11.5, 12, 2.5, 22.5, 11.5, 20, 11.5, 20, 21, 4, 21, 4, 11.5)), cut(box(9.8, 14, 14.2, 21.5, 1)),
			cut(poly(1.5, 11.5, 4, 11.5, 4, 9.4)), cut(poly(22.5, 11.5, 20, 11.5, 20, 9.4))));
		ICONS.put("wrench", List.of(add(line(4.5, 19.5, 13.5, 10.5, 4.4)), add(disc(15.8, 8.2, 5.6)), cut(disc(19.2, 4.8, 3.4)),
			cut(line(17.2, 6.8, 22, 2, 2.6))));
		ICONS.put("brush", List.of(add(line(20.5, 3.5, 12.5, 11.5, 3.2)), add(poly(10.4, 10.6, 13.4, 13.6, 11.4, 15.6, 8.4, 12.6)),
			add(poly(7.8, 13.6, 10.4, 16.2, 9.6, 19.6, 6, 21.4, 2.6, 21.4, 4.4, 18, 5.2, 15))));
		ICONS.put("cube", List.of(add(poly(12, 2.5, 21, 7, 12, 11.5, 3, 7), 1), add(poly(3, 7, 12, 11.5, 12, 21.5, 3, 17), 0.72f),
			add(poly(21, 7, 12, 11.5, 12, 21.5, 21, 17), 0.5f)));
		ICONS.put("gem", List.of(add(poly(2.5, 9, 7, 3.5, 17, 3.5, 21.5, 9), 1), add(poly(2.5, 9, 21.5, 9, 12, 21), 0.62f),
			add(poly(7, 9, 12, 9, 12, 21), 0.82f), add(poly(7, 3.5, 12, 9, 7, 9, 2.5, 9), 0.8f), add(poly(17, 3.5, 21.5, 9, 17, 9, 12, 9), 0.75f)));
		ICONS.put("search", List.of(add(ring(10, 10, 6.4, 2.8)), add(line(14.8, 14.8, 20.8, 20.8, 3.4))));
		ICONS.put("gear", gear());
		ICONS.put("filter", List.of(add(poly(2.5, 3.5, 21.5, 3.5, 14, 12.5, 14, 21, 10, 18.5, 10, 12.5))));
		ICONS.put("sparkle", List.of(add(poly(11, 2, 12.9, 9.1, 20, 11, 12.9, 12.9, 11, 20, 9.1, 12.9, 2, 11, 9.1, 9.1)),
			add(poly(19, 15, 19.8, 17.2, 22, 18, 19.8, 18.8, 19, 21, 18.2, 18.8, 16, 18, 18.2, 17.2))));
		ICONS.put("sun", sun());
		ICONS.put("moon", List.of(add(disc(12, 12, 9)), cut(disc(16.5, 8.5, 8))));
		ICONS.put("copy", List.of(add(frame(3.5, 2.5, 15.5, 16.5, 2, 2.2)), cut(box(7, 6, 21.5, 22.5, 2.5)), add(box(8.5, 7.5, 20.5, 21.5, 2))));
		ICONS.put("star", List.of(add(star())));
		ICONS.put("dice", List.of(add(box(3, 3, 21, 21, 4)), cut(disc(8, 8, 1.9)), cut(disc(16, 8, 1.9)), cut(disc(12, 12, 1.9)), cut(disc(8, 16, 1.9)), cut(disc(16, 16, 1.9))));
		ICONS.put("save", List.of(add(poly(3, 4.5, 4.5, 3, 17.5, 3, 21, 6.5, 21, 19.5, 19.5, 21, 4.5, 21, 3, 19.5)), cut(box(7, 3, 15, 8.5, 0.8)),
			add(box(12, 4, 14, 7.5, 0)), cut(box(6.5, 12.5, 17.5, 21, 1.2))));
		ICONS.put("trash", List.of(add(box(3.5, 4.6, 20.5, 7.2, 1)), add(box(9, 2.2, 15, 6, 1)), add(poly(5.2, 8.8, 18.8, 8.8, 17.6, 21.8, 6.4, 21.8)),
			cut(line(10, 12, 10, 18.4, 1.7)), cut(line(14, 12, 14, 18.4, 1.7))));
		ICONS.put("chevron", List.of(add(line(6, 9, 12, 15, 2.6)), add(line(12, 15, 18, 9, 2.6))));
		ICONS.put("back", List.of(add(line(15, 5.5, 8.5, 12, 2.6)), add(line(8.5, 12, 15, 18.5, 2.6))));
		ICONS.put("next", List.of(add(line(9, 5.5, 15.5, 12, 2.6)), add(line(15.5, 12, 9, 18.5, 2.6))));
		ICONS.put("sort", List.of(add(line(3, 6, 13.5, 6, 2.4)), add(line(3, 12, 10.5, 12, 2.4)), add(line(3, 18, 7.5, 18, 2.4)),
			add(line(18.5, 4.5, 18.5, 20, 2.4)), add(line(14.8, 16.3, 18.5, 20, 2.4)), add(line(22.2, 16.3, 18.5, 20, 2.4))));
		ICONS.put("download", List.of(add(line(12, 3, 12, 14.5, 2.6)), add(line(7, 9.5, 12, 14.5, 2.6)), add(line(17, 9.5, 12, 14.5, 2.6)),
			add(line(4.5, 20.5, 19.5, 20.5, 2.6))));
		ICONS.put("close", List.of(add(line(6.5, 6.5, 17.5, 17.5, 2.6)), add(line(17.5, 6.5, 6.5, 17.5, 2.6))));
	}

	private static List<Op> gear() {
		Shape g = (x, y) -> {
			double dx = x - 12, dy = y - 12, d = Math.hypot(dx, dy), a = Math.atan2(dy, dx);
			double tooth = Math.cos(8 * a) > 0.05 ? 10.5 : 8;
			return d <= tooth && d >= 3.6;
		};
		return List.of(add(g));
	}

	private static List<Op> sun() {
		List<Op> out = new java.util.ArrayList<>(List.of(add(disc(12, 12, 4.6))));
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4, c = Math.cos(a), s = Math.sin(a);
			out.add(add(line(12 + 7.4 * c, 12 + 7.4 * s, 12 + 10 * c, 12 + 10 * s, 2.2)));
		}
		return out;
	}

	private static Shape star() {
		double[] p = new double[20];
		for (int i = 0; i < 10; i++) {
			double a = -Math.PI / 2 + i * Math.PI / 5, r = i % 2 == 0 ? 10.5 : 4.4;
			p[2 * i] = 12 + r * Math.cos(a);
			p[2 * i + 1] = 12.8 + r * Math.sin(a);
		}
		return poly(p);
	}

	private static final Map<String, Identifier> TEXTURES = new HashMap<>();

	/** The icon {@code name}, size units square from (x, y), in argb (its darker faces darker). */
	static void draw(GuiGraphicsExtractor g, String name, float x, float y, float size, int argb) {
		List<Op> ops = ICONS.get(name);
		if (ops == null) return;
		float k = Ui.k;
		int px = Math.round(size * k);
		if (px <= 0) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k);
		g.blit(RenderPipelines.GUI_TEXTURED, texture(name, ops, px), Math.round(x * k), Math.round(y * k), 0, 0, px, px, px, px, argb);
		pose.popMatrix();
	}

	private static Identifier texture(String name, List<Op> ops, int px) {
		String key = name + "/" + px;
		Identifier hit = TEXTURES.get(key);
		if (hit != null) return hit;
		if (TEXTURES.size() > 256) { // resizing the window goes through many sizes
			TEXTURES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
			TEXTURES.clear();
		}
		NativeImage img = new NativeImage(px, px, false);
		double unit = 24.0 / px;
		for (int py = 0; py < px; py++) {
			for (int qx = 0; qx < px; qx++) {
				int in = 0;
				float shade = 0;
				for (int s = 0; s < 16; s++) {
					double sx = (qx + (s % 4 + 0.5) / 4) * unit, sy = (py + (s / 4 + 0.5) / 4) * unit;
					float here = -1;
					for (Op op : ops) if (op.s().in(sx, sy)) here = op.cut() ? -1 : op.shade();
					if (here >= 0) {
						in++;
						shade += here;
					}
				}
				int v = in == 0 ? 0 : Math.round(shade / in * 255);
				img.setPixel(qx, py, Math.round(in / 16f * 255) << 24 | v << 16 | v << 8 | v);
			}
		}
		Identifier id = Identifier.fromNamespaceAndPath("colorviewer", "icon/" + name + "_" + px);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
		TEXTURES.put(key, id);
		return id;
	}
}
