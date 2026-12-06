package dev.colorviewer.core;

import dev.colorviewer.core.Catalog.ArmorSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Picks pieces of the collection for a set: the closest to each slot's colour. */
public final class SetBuilder {
	/** piece is null when the collection has nothing for that slot. dE: to the slot's target. */
	public record Pick(String slot, Piece piece, double dE) {}

	/**
	 * Pieces of one colour, one per slot (a slot may lack one): the colour they gather round (their mean in L*a*b*) and
	 * the ΔE between the two most different.
	 */
	public record Combo(Map<String, Piece> pieces, String hex, double spread) {}

	/** Within this ΔE of the closest piece, a cleaner piece of the slot is taken instead. */
	static final double CLEAN_SLACK = 0.5;
	/** What a step less clean costs a group, in ΔE of spread. */
	public static final double CLEAN_STEP = 0.25;

	private SetBuilder() {}

	/**
	 * The pool's pieces grouped by look: around each piece, the piece of every other slot closest to its colour (a
	 * cleaner one, by {@code rank}, when about as close). Complete ones first, then the most even (smallest spread, the
	 * cleaner when about as even); each group of pieces once.
	 */
	public static List<Combo> coherent(java.util.Collection<String> slots, List<Piece> pool, ToIntFunction<Piece> rank) {
		List<Combo> out = new java.util.ArrayList<>();
		Set<Set<String>> seen = new HashSet<>();
		for (Piece anchor : pool) {
			if (anchor.hex().length() != 6 || !slots.contains(anchor.slot())) continue;
			Map<String, Piece> pick = new LinkedHashMap<>();
			for (String slot : slots) {
				if (slot.equals(anchor.slot())) {
					pick.put(slot, anchor);
					continue;
				}
				List<Piece> near = pool.stream().filter(p -> p.slot().equals(slot) && p.hex().length() == 6)
					.sorted(java.util.Comparator.comparingDouble(p -> ColorMath.deltaE(anchor.hex(), p.hex()))).toList();
				if (near.isEmpty()) continue;
				double closest = ColorMath.deltaE(anchor.hex(), near.getFirst().hex());
				near.stream().filter(p -> ColorMath.deltaE(anchor.hex(), p.hex()) <= closest + CLEAN_SLACK)
					.min(java.util.Comparator.comparingInt(rank)).ifPresent(p -> pick.put(slot, p));
			}
			if (!seen.add(pick.values().stream().map(Piece::uuid).collect(java.util.stream.Collectors.toSet()))) continue;
			double[] mean = new double[3];
			for (Piece p : pick.values()) for (int i = 0; i < 3; i++) mean[i] += ColorMath.lab(p.hex())[i] / pick.size();
			double spread = 0;
			for (Piece a : pick.values()) for (Piece b : pick.values()) spread = Math.max(spread, ColorMath.deltaE(a.hex(), b.hex()));
			out.add(new Combo(pick, ColorMath.hex(ColorMath.rgbOf(mean)), spread));
		}
		// Complete first; then the most even, each step less clean costing CLEAN_STEP ΔE (a cleaner set wins when about as even).
		out.sort(java.util.Comparator.comparingInt((Combo c) -> -c.pieces().size())
			.thenComparingDouble(c -> c.spread() + CLEAN_STEP * c.pieces().values().stream().mapToInt(rank).sum()));
		return out;
	}

	/**
	 * Best Match: which sets to build and with which pieces, so that as many as can be are complete, then at the lowest
	 * total cost. {@code options}: per set, per slot, the pieces that may fill it and what each costs (its ΔE…); a piece
	 * fills one slot of one set. Returns, per set, its pieces by slot, or null when it is not built.
	 * Searched exactly in each group of sets that share pieces (groups do not touch one another).
	 * shortcut: a group's search stops after SEARCH_STEPS and keeps the best found so far (the first is the cheapest-first
	 * greedy pick); upgrade to an integer program if a group that big is seen.
	 */
	public static List<Map<String, Piece>> pack(List<Map<String, Map<Piece, Double>>> options) {
		List<Integer> order = new java.util.ArrayList<>();
		for (int i = 0; i < options.size(); i++) if (!options.get(i).isEmpty() && options.get(i).values().stream().noneMatch(Map::isEmpty)) order.add(i);
		order.sort(java.util.Comparator.comparingDouble(i -> floor(options.get(i))));
		// The groups: two sets that may take the same piece are in one.
		int[] root = new int[options.size()];
		for (int i = 0; i < root.length; i++) root[i] = i;
		Map<Piece, Integer> seenIn = new java.util.HashMap<>();
		for (int i : order) for (Map<Piece, Double> m : options.get(i).values()) for (Piece p : m.keySet()) {
			Integer j = seenIn.putIfAbsent(p, i);
			if (j != null) root[find(root, i)] = find(root, j);
		}
		Map<Integer, List<Integer>> groups = new LinkedHashMap<>();
		for (int i : order) groups.computeIfAbsent(find(root, i), k -> new java.util.ArrayList<>()).add(i);
		List<Integer> built = new java.util.ArrayList<>();
		for (List<Integer> g : groups.values()) {
			Search s = new Search(options, g);
			s.run(0, 0);
			built.addAll(s.best);
		}
		List<Map<String, Piece>> out = new java.util.ArrayList<>(java.util.Collections.nCopies(options.size(), null));
		Map<Integer, Map<String, Piece>> got = new java.util.HashMap<>();
		cost(options, built, got);
		got.forEach(out::set);
		return out;
	}

	/** Steps a group's search may take. */
	static final int SEARCH_STEPS = 200_000;

	/** Include-or-skip over a group's sets, cheapest first; keeps the most sets, then the lowest total cost. */
	private static final class Search {
		final List<Map<String, Map<Piece, Double>>> options;
		final List<Integer> sets;
		final Map<Piece, Integer> owner = new java.util.HashMap<>();
		/** Each change to owner, the piece and its owner before: undone back to where a set was tried. */
		final java.util.ArrayDeque<Map.Entry<Piece, Integer>> log = new java.util.ArrayDeque<>();
		final List<Integer> chosen = new java.util.ArrayList<>();
		List<Integer> best = List.of();
		double bestCost = Double.MAX_VALUE;
		int steps;

		Search(List<Map<String, Map<Piece, Double>>> options, List<Integer> sets) {
			this.options = options;
			this.sets = sets;
		}

		/** From the k-th set on; low: what the sets chosen cost at least (each on its cheapest pieces). */
		void run(int k, double low) {
			int n = chosen.size(), most = n + sets.size() - k;
			if (++steps > SEARCH_STEPS || most < best.size() || most == best.size() && low >= bestCost) return;
			if (k == sets.size()) {
				double c = cost(options, chosen, null);
				if (n > best.size() || c < bestCost) {
					best = List.copyOf(chosen);
					bestCost = c;
				}
				return;
			}
			int i = sets.get(k);
			int mark = log.size();
			if (options.get(i).keySet().stream().allMatch(slot -> augment(options, i, slot, owner, new HashSet<>(), log))) {
				chosen.add(i);
				run(k + 1, low + floor(options.get(i)));
				chosen.removeLast();
			}
			while (log.size() > mark) {
				Map.Entry<Piece, Integer> e = log.pop();
				if (e.getValue() == null) owner.remove(e.getKey());
				else owner.put(e.getKey(), e.getValue());
			}
			run(k + 1, low);
		}
	}

	/** What a set costs at least: each slot on its cheapest piece. */
	private static double floor(Map<String, Map<Piece, Double>> o) {
		return o.values().stream().mapToDouble(m -> java.util.Collections.min(m.values())).sum();
	}

	private static int find(int[] root, int i) {
		while (root[i] != i) i = root[i] = root[root[i]];
		return i;
	}

	/** The lowest total cost of the sets together, slot by slot (the Hungarian method); into {@code got}, if given, each set's pieces. */
	private static double cost(List<Map<String, Map<Piece, Double>>> options, List<Integer> built, Map<Integer, Map<String, Piece>> got) {
		double total = 0;
		for (String slot : built.stream().flatMap(i -> options.get(i).keySet().stream()).distinct().toList()) {
			List<Integer> rows = built.stream().filter(i -> options.get(i).containsKey(slot)).toList();
			List<Piece> cols = rows.stream().flatMap(i -> options.get(i).get(slot).keySet().stream()).distinct().toList();
			double[][] cost = new double[rows.size()][cols.size()];
			for (int r = 0; r < rows.size(); r++) for (int c = 0; c < cols.size(); c++) cost[r][c] = options.get(rows.get(r)).get(slot).getOrDefault(cols.get(c), 1e6);
			int[] a = assign(cost);
			for (int r = 0; r < rows.size(); r++) {
				total += cost[r][a[r]];
				if (got != null) got.computeIfAbsent(rows.get(r), k -> new LinkedHashMap<>()).put(slot, cols.get(a[r]));
			}
		}
		if (got != null) for (int i : built) { // helmet to boots, as the set lists them
			Map<String, Piece> m = new LinkedHashMap<>();
			for (String slot : options.get(i).keySet()) m.put(slot, got.get(i).get(slot));
			got.put(i, m);
		}
		return total;
	}

	/** Kuhn's augmenting path: gives set i a piece of the slot, moving the sets in the way to other pieces of theirs. */
	private static boolean augment(List<Map<String, Map<Piece, Double>>> options, int i, String slot, Map<Piece, Integer> owner, Set<Piece> seen,
		java.util.ArrayDeque<Map.Entry<Piece, Integer>> log) {
		for (Piece p : options.get(i).get(slot).keySet()) {
			if (!seen.add(p)) continue;
			Integer j = owner.get(p);
			if (j == null || augment(options, j, slot, owner, seen, log)) {
				log.push(new java.util.AbstractMap.SimpleEntry<>(p, owner.put(p, i)));
				return true;
			}
		}
		return false;
	}

	/** The Hungarian method: each row to its own column (rows ≤ columns) at the lowest total cost; each row's column. */
	static int[] assign(double[][] a) {
		int n = a.length, m = n == 0 ? 0 : a[0].length;
		double[] u = new double[n + 1], v = new double[m + 1];
		int[] p = new int[m + 1], way = new int[m + 1];
		for (int i = 1; i <= n; i++) {
			p[0] = i;
			int j0 = 0;
			double[] minv = new double[m + 1];
			java.util.Arrays.fill(minv, Double.MAX_VALUE);
			boolean[] used = new boolean[m + 1];
			do {
				used[j0] = true;
				int i0 = p[j0], j1 = 0;
				double delta = Double.MAX_VALUE;
				for (int j = 1; j <= m; j++) {
					if (used[j]) continue;
					double cur = a[i0 - 1][j - 1] - u[i0] - v[j];
					if (cur < minv[j]) {
						minv[j] = cur;
						way[j] = j0;
					}
					if (minv[j] < delta) {
						delta = minv[j];
						j1 = j;
					}
				}
				for (int j = 0; j <= m; j++) {
					if (used[j]) {
						u[p[j]] += delta;
						v[j] -= delta;
					} else minv[j] -= delta;
				}
				j0 = j1;
			} while (p[j0] != 0);
			do {
				int j1 = way[j0];
				p[j0] = p[j1];
				j0 = j1;
			} while (j0 != 0);
		}
		int[] out = new int[n];
		for (int j = 1; j <= m; j++) if (p[j] != 0) out[p[j] - 1] = j - 1;
		return out;
	}

	/** For each slot of the set, in order, the unused piece of that slot with the lowest ΔE to the slot's colour. */
	public static Map<String, Pick> best(ArmorSet set, List<Piece> pool) {
		return best(set, pool, Double.MAX_VALUE, p -> 0);
	}

	/**
	 * The same, but among the pieces within maxDe the one with the lowest {@code rank} wins (then the lowest ΔE): the
	 * cleanest exotic piece, say. With none within maxDe, the closest one.
	 */
	public static Map<String, Pick> best(ArmorSet set, List<Piece> pool, double maxDe, ToIntFunction<Piece> rank) {
		Map<String, Pick> out = new LinkedHashMap<>();
		Set<String> used = new HashSet<>();
		set.slotHex().forEach((slot, hex) -> {
			Piece best = null;
			double bestDe = Double.MAX_VALUE;
			for (Piece p : pool) {
				if (!p.slot().equals(slot) || used.contains(p.uuid()) || p.hex().length() != 6) continue;
				double d = ColorMath.deltaE(p.hex(), hex);
				boolean in = d <= maxDe, bestIn = bestDe <= maxDe;
				int c = best == null ? -1 : in != bestIn ? (in ? -1 : 1) : in ? Integer.compare(rank.applyAsInt(p), rank.applyAsInt(best)) : 0;
				if (c < 0 || c == 0 && d < bestDe) {
					bestDe = d;
					best = p;
				}
			}
			if (best != null) used.add(best.uuid());
			out.put(slot, new Pick(slot, best, best == null ? Double.NaN : bestDe));
		});
		return out;
	}
}
