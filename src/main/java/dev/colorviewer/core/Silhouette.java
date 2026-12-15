package dev.colorviewer.core;

/** An item's outline: the pixels around its shape (16 × 16, [y][x]), each next to it on a side. */
public final class Silhouette {
	private Silhouette() {}

	/** The pixels out of the shape that touch it by a side, on a grid one wider on each side: [y + 1][x + 1]. */
	public static boolean[][] edge(boolean[][] mask) {
		boolean[][] out = new boolean[18][18];
		for (int y = -1; y <= 16; y++)
			for (int x = -1; x <= 16; x++)
				out[y + 1][x + 1] = !in(mask, x, y) && (in(mask, x - 1, y) || in(mask, x + 1, y) || in(mask, x, y - 1) || in(mask, x, y + 1));
		return out;
	}

	private static boolean in(boolean[][] mask, int x, int y) {
		return y >= 0 && y < 16 && x >= 0 && x < 16 && mask[y][x];
	}
}
