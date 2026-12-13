package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Target.Source;
import java.util.List;
import org.junit.jupiter.api.Test;

class GradeTest {
	private static final List<Target> TARGETS = List.of(
		new Target("Pure Black", "000000", Source.PURE),
		new Target("Necron's Chestplate", "E7413C", Source.ARMOR, "POWER_WITHER_CHESTPLATE"),
		new Target("Pure White", "FFFFFF", Source.PURE));

	@Test
	void maths() {
		assertEquals(0, ColorMath.deltaE("FFFFFF", "FFFFFF"));
		assertEquals(100, ColorMath.deltaE("000000", "FFFFFF"), 0.01);
		assertEquals(1, ColorMath.abs("1A2B3C", "1A2B3D"));
		assertEquals(3 * 255, ColorMath.abs("000000", "FFFFFF"));
	}

	/** Pairs of Sharma, Wu and Dalal's test data (2005): L*a*b*, L*a*b*, ΔE00. */
	@Test
	void ciede2000() {
		double[][] pairs = {
			{50, 2.6772, -79.7751, 50, 0, -82.7485, 2.0425}, {50, 0, 0, 50, -1, 2, 2.3669},
			{50, 2.49, -0.001, 50, -2.49, 0.0009, 7.1792}, {50, 2.49, -0.001, 50, -2.49, 0.0011, 7.2195}, {50, -0.001, 2.49, 50, 0.0011, -2.49, 4.7461},
			{50, 2.5, 0, 73, 25, -18, 27.1492}, {50, 2.5, 0, 58, 24, 15, 19.4535},
			{60.2574, -34.0099, 36.2677, 60.4626, -34.1751, 39.4387, 1.2644}, {63.0109, -31.0961, -5.8663, 62.8187, -29.7946, -4.0864, 1.2630},
			{22.7233, 20.0904, -46.694, 23.0331, 14.973, -42.5619, 2.0373}, {36.4612, 47.858, 18.3852, 36.2715, 50.5065, 21.2231, 1.4146},
			{6.7747, -0.2908, -2.4247, 5.8714, -0.0985, -2.2286, 0.6377}, {2.0776, 0.0795, -1.135, 0.9033, -0.0636, -0.5514, 0.9082}};
		for (double[] p : pairs) {
			double[] a = {p[0], p[1], p[2]}, b = {p[3], p[4], p[5]};
			assertEquals(p[6], ColorMath.de2000(a, b), 0.0001);
			assertEquals(p[6], ColorMath.de2000(b, a), 0.0001);
		}
	}

	@Test
	void exactHexIsPerfect() {
		Grade g = Grade.of("E7413C", TARGETS, Grade.LIMITS, t -> false);
		assertEquals(Tier.PERFECT, g.tier());
		assertEquals("Necron's Chestplate", g.target().name());
		assertEquals(0, g.abs());
	}

	@Test
	void nearHexGetsItsTier() {
		Grade g = Grade.of("010101", TARGETS, Grade.LIMITS, t -> false);
		assertEquals("Pure Black", g.target().name());
		assertEquals(Tier.T0, g.tier());
		assertEquals(3, g.abs());
		assertEquals(Tier.T1, Grade.tier(1.5, Grade.LIMITS));
		assertEquals(Tier.T2, Grade.tier(5, Grade.LIMITS));
		assertEquals(Tier.T3, Grade.tier(5.01, Grade.LIMITS));
	}

	@Test
	void skipRemovesTheItemsOwnColour() {
		Grade g = Grade.of("E7413C", TARGETS, Grade.LIMITS, t -> "POWER_WITHER_CHESTPLATE".equals(t.itemId()));
		assertNotEquals("Necron's Chestplate", g.target().name());
		assertNotEquals(Tier.PERFECT, g.tier());
	}

	@Test
	void realColourInATierBeatsACloserFade() {
		Target fade = new Target("Fade — stage 1", "848484", Source.FADE); // ΔE 1.56 from 808080: T1
		Grade g = Grade.of("808080", List.of(new Target("Grey", "888888", Source.DYE), fade), Grade.LIMITS, t -> false); // ΔE 3.12: T2
		assertEquals("Grey", g.target().name());
		assertEquals(Tier.T2, g.tier());
		// a real colour out of the tiers (T3) leaves the fade
		assertEquals(fade, Grade.of("808080", List.of(new Target("Far", "8E8E8E", Source.DYE), fade), Grade.LIMITS, t -> false).target());
		List<Grade> r = Grade.ranked("808080", List.of(new Target("Grey", "888888", Source.DYE), fade), Grade.LIMITS, t -> false);
		assertEquals(fade, r.getFirst().target());
	}

	@Test
	void noTargetGivesNull() {
		assertNull(Grade.of("123456", List.of(), Grade.LIMITS, t -> false));
	}
}
