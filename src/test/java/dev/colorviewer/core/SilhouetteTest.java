package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SilhouetteTest {
	@Test
	void edgeRingsTheShapeOutsideIt() {
		boolean[][] mask = new boolean[16][16];
		mask[0][0] = true; // one pixel in the corner
		mask[5][5] = mask[5][6] = true; // two side by side
		boolean[][] edge = Silhouette.edge(mask);
		assertEquals(18, edge.length); // one more pixel on each side: [y + 1][x + 1]
		assertTrue(edge[0][1] && edge[1][0] && edge[1][2] && edge[2][1]);
		assertFalse(edge[1][1]); // the shape itself is not its edge
		assertFalse(edge[0][0]); // nor its corners
		int n = 0;
		for (boolean[] row : edge) for (boolean b : row) n += b ? 1 : 0;
		assertEquals(4 + 6, n);
	}
}
