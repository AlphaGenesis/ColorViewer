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
