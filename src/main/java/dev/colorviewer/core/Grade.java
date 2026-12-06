package dev.colorviewer.core;

import dev.colorviewer.core.Target.Source;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** How close a hex is to its closest target. */
public record Grade(Target target, double dE, int abs, Tier tier) {
	public enum Tier {PERFECT, T0, T1, T2, T3}

	/** Default upper ΔE of T0, T1, T2; anything above is T3. */
	public static final double[] LIMITS = {1, 2, 5};

	/**
	 * The target the piece is read as (see {@link #pick}), among those {@code skip} does not reject.
	 * @return null when no target is left
	 */
	public static Grade of(String hex, List<Target> targets, double[] limits, Predicate<Target> skip) {
		return pick(ranked(hex, targets, limits, skip));
	}

	/** Every target {@code skip} does not reject, closest first; on equal ΔE the earlier target stays first. */
	public static List<Grade> ranked(String hex, List<Target> targets, double[] limits, Predicate<Target> skip) {
		List<Grade> out = new ArrayList<>();
		for (Target t : targets) {
			if (skip.test(t)) continue;
			double d = t.hex().equals(hex) ? 0 : ColorMath.deltaE(hex, t.hex());
			out.add(new Grade(t, d, ColorMath.abs(hex, t.hex()), tier(d, limits)));
		}
		out.sort(Comparator.comparingDouble(Grade::dE));
		return out;
	}

	/**
	 * The closest, except that a real colour still in a tier (T2 or better) wins over a closer fade stage.
	 * An exact hex wins over everything (Perfect); callers list normal colours before fades so they name it.
	 * @return null when ranked is empty
	 */
	public static Grade pick(List<Grade> ranked) {
		if (ranked.isEmpty()) return null;
		Grade best = ranked.getFirst();
		if (best.tier() == Tier.PERFECT || best.target().source() != Source.FADE) return best;
		return ranked.stream().filter(g -> g.target().source() != Source.FADE && g.tier() != Tier.T3).findFirst().orElse(best);
	}

	public static Tier tier(double dE, double[] limits) {
		if (dE == 0) return Tier.PERFECT;
		return dE <= limits[0] ? Tier.T0 : dE <= limits[1] ? Tier.T1 : dE <= limits[2] ? Tier.T2 : Tier.T3;
	}
}
