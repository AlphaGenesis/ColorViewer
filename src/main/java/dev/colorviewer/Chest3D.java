package dev.colorviewer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

/**
 * Minecraft's chest in 3D, drawn with the GUI: under an orthographic view every flat face of a box lands on screen as a
 * parallelogram, so each face is one blit of the vanilla texture through an affine pose. Faces are drawn back to front.
 * Model units are texture pixels (a block is 16), y up, the lock on the +z side.
 */
final class Chest3D {
	private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/chest/normal.png");
	/** The lid turns around its back top edge. */
	private static final double HINGE_Y = 10, HINGE_Z = 1;

	/** One face: texture region (u, v, w, h) laid on corner o with edges eu (texture x) and ev (texture y). */
	private record Face(double[] o, double[] eu, double[] ev, int u, int v, int w, int h, double[] normal, boolean lid) {}

	private final List<Face> faces = new ArrayList<>();
	/** Faces from this index on are the lock's. */
	private final int lockFrom;

	Chest3D() {
		// Base: 14 × 10 × 14 at texture (0, 19); lid: 14 × 5 × 14 at (0, 0); lock: 2 × 4 × 1 at (0, 0).
		box(1, 0, 1, 14, 10, 14, 0, 19, false);
		box(1, 10, 1, 14, 5, 14, 0, 0, true);
		lockFrom = faces.size();
		box(7, 8, 15, 2, 4, 1, 0, 0, true); // y 8 to 12: a pixel higher than vanilla's, more of it on the lid
	}

	/**
	 * The six faces of a box. In this texture the side rows run bottom to top, the world top uses the right square of
	 * the first row and the underside the left one (the base's top is the dark inside, the lid's underside too).
	 */
	private void box(double x, double y, double z, int dx, int dy, int dz, int u, int v, boolean lid) {
		double x1 = x + dx, y1 = y + dy, z1 = z + dz;
		faces.add(new Face(p(x, y1, z), p(dx, 0, 0), p(0, 0, dz), u + dz + dx, v, dx, dz, p(0, 1, 0), lid));      // top
		faces.add(new Face(p(x, y, z1), p(dx, 0, 0), p(0, 0, -dz), u + dz, v, dx, dz, p(0, -1, 0), lid));         // underside
		faces.add(new Face(p(x, y, z1), p(dx, 0, 0), p(0, dy, 0), u + 2 * dz + dx, v + dz, dx, dy, p(0, 0, 1), lid)); // front (lock side)
		faces.add(new Face(p(x1, y, z), p(-dx, 0, 0), p(0, dy, 0), u + dz, v + dz, dx, dy, p(0, 0, -1), lid));    // back
		faces.add(new Face(p(x, y, z), p(0, 0, dz), p(0, dy, 0), u, v + dz, dz, dy, p(-1, 0, 0), lid));           // left
		faces.add(new Face(p(x1, y, z1), p(0, 0, -dz), p(0, dy, 0), u + dz + dx, v + dz, dz, dy, p(1, 0, 0), lid)); // right
	}

	private static double[] p(double x, double y, double z) {
		return new double[] {x, y, z};
	}

	/**
	 * @param cx    screen x of the chest's centre
	 * @param cy    screen y of the chest's centre
	 * @param scale screen units per model pixel
	 * @param yaw   turn around the vertical axis (radians); pitch: tilt toward the viewer (radians)
	 * @param lid   lid opening (radians, 0 closed)
	 */
	void draw(GuiGraphicsExtractor g, float cx, float cy, float scale, double yaw, double pitch, double lid) {
		View view = new View(cx, cy, scale, yaw, pitch);
		record Drawn(Face f, double[] o, double[] eu, double[] ev, double depth, int shade) {}
		List<Drawn> list = new ArrayList<>();
		// The lock sits on the lid's front: painted last while that front faces the viewer, hidden behind the lid otherwise.
		// (By face centres alone, the lid's big front, whose centre is nearer under a downward view, covered the lock's top.)
		boolean lockShows = view.rotate(hinge(p(0, 0, 1), lid, false))[2] > 1e-4;
		for (int i = 0; i < faces.size(); i++) {
			Face f = faces.get(i);
			boolean lock = i >= lockFrom;
			if (lock && !lockShows) continue;
			// The inside of the base only shows once the lid has moved.
			if (!f.lid() && f.normal()[1] > 0 && lid < 0.05) continue;
			double[] o = f.lid() ? hinge(f.o(), lid, true) : f.o();
			double[] eu = f.lid() ? hinge(f.eu(), lid, false) : f.eu();
			double[] ev = f.lid() ? hinge(f.ev(), lid, false) : f.ev();
			double[] n = f.lid() ? hinge(f.normal(), lid, false) : f.normal();
			double[] nv = view.rotate(n);
			if (nv[2] <= 1e-4) continue; // facing away
			double[] centre = {o[0] + (eu[0] + ev[0]) / 2, o[1] + (eu[1] + ev[1]) / 2, o[2] + (eu[2] + ev[2]) / 2};
			// Light from above and slightly in front: tops brightest, undersides darkest.
			double light = 0.55 + 0.3 * n[1] + 0.15 * n[2] - 0.05 * n[0];
			int c = (int) Math.round(255 * Math.max(0.35, Math.min(1, light)));
			double depth = lock ? Double.MAX_VALUE : view.rotate(sub(centre, View.CENTRE))[2];
			list.add(new Drawn(f, o, eu, ev, depth, 0xFF000000 | c << 16 | c << 8 | c));
		}
		list.sort(Comparator.comparingDouble(Drawn::depth));
		Matrix3x2fStack pose = g.pose();
		for (Drawn d : list) {
			float[] o = view.screen(d.o());
			float[] u = view.vector(d.eu()), v = view.vector(d.ev());
			Face f = d.f();
			// The GUI drops quads that land mirrored on screen: then start from the other edge and read the texture upside down.
			int tv = f.v(), th = f.h();
			if (u[0] * v[1] - u[1] * v[0] < 0) {
				o = new float[] {o[0] + v[0], o[1] + v[1]};
				v = new float[] {-v[0], -v[1]};
				tv = f.v() + f.h();
				th = -f.h();
			}
			pose.pushMatrix();
			pose.mul(new Matrix3x2f(u[0] / f.w(), u[1] / f.w(), v[0] / f.h(), v[1] / f.h(), o[0], o[1]));
			g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, f.u(), tv, f.w(), f.h(), f.w(), th, 64, 64, d.shade());
			pose.popMatrix();
		}
	}

	/** Where the open chest's mouth is on screen (top centre of the base), for the light beam. */
	static float[] mouth(float cx, float cy, float scale, double yaw, double pitch) {
		return new View(cx, cy, scale, yaw, pitch).screen(p(8, 10, 8));
	}

	/** Rotates a lid point (around the hinge) or a direction (around the origin) by the opening angle. */
	private static double[] hinge(double[] q, double a, boolean point) {
		double y = point ? q[1] - HINGE_Y : q[1], z = point ? q[2] - HINGE_Z : q[2];
		double ny = y * Math.cos(a) + z * Math.sin(a), nz = z * Math.cos(a) - y * Math.sin(a);
		return point ? p(q[0], ny + HINGE_Y, nz + HINGE_Z) : p(q[0], ny, nz);
	}

	private static double[] sub(double[] a, double[] b) {
		return p(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
	}

	/** Orthographic camera: yaw around y, then pitch around x; the viewer looks down -z, screen y goes down. */
	private record View(float cx, float cy, float scale, double yaw, double pitch) {
		static final double[] CENTRE = {8, 7.5, 8};

		double[] rotate(double[] q) {
			double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
			double x = q[0] * cy + q[2] * sy, z = -q[0] * sy + q[2] * cy;
			double y = q[1] * cp - z * sp, z2 = q[1] * sp + z * cp;
			return p(x, y, z2);
		}

		float[] screen(double[] q) {
			double[] r = rotate(sub(q, CENTRE));
			return new float[] {(float) (cx + r[0] * scale), (float) (cy - r[1] * scale)};
		}

		float[] vector(double[] d) {
			double[] r = rotate(d);
			return new float[] {(float) (r[0] * scale), (float) (-r[1] * scale)};
		}
	}
}
