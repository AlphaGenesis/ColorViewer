package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HueOrderTest {
	private static List<String> sorted(String... hexes) {
		List<String> list = new ArrayList<>(List.of(hexes));
		list.sort(ColorMath.GRADIENT);
		return list;
	}

	@Test
	void huesRunRoundTheWheelThenGreysDarkToLight() {
		assertEquals(List.of("FF0080", "FF0000", "FFFF00", "00FF00", "0000FF", "202020", "808080", "FFFFFF"),
			sorted("FFFFFF", "0000FF", "808080", "FF0000", "202020", "FF0080", "00FF00", "FFFF00"));
	}

	@Test
	void aHueBandRunsLightToDarkAndTheNextDarkToLightSoTheirDarksMeet() {
		// Reds (hue 30° to 60°): light to dark; then oranges (60° to 90°): dark to light.
		assertEquals(List.of("FF0000", "C00000", "800000", "604020", "C08040", "FFC080"),
			sorted("C08040", "800000", "FFC080", "FF0000", "604020", "C00000"));
	}

	@Test
	void aNearBlackColourGoesWithTheGreys() {
		// 200810 is a red by its hue (1°) but black to the eye: with the greys, by lightness.
		assertEquals(List.of("FFFF00", "200810", "202020", "808080"), sorted("808080", "200810", "FFFF00", "202020"));
	}

	@Test
	void anInvalidHexGoesLast() {
		assertEquals("FF0000", sorted("", "FF0000", "ZZZ").getFirst());
	}
}
