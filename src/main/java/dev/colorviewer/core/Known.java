package dev.colorviewer.core;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fixed game colours and rules shipped in the jar (colorviewer/known.json, eligible.json and kinds.json). */
public final class Known {
	public Map<String, String> pure = Map.of(), minecraft = Map.of();
	public List<String> crystal = List.of(), fairy = List.of(), ogFairy = List.of(), spook = List.of(), animated = List.of(), seymour = List.of();
	public Map<String, List<String>> ogFairySlot = Map.of(), normal = Map.of();
	public Map<String, String> glitched = Map.of();
	/** Leather ids that existed at the snapshot: the only ones that can be exotic. */
	public Set<String> eligible = Set.of();
	/** Per kind of the set builder (EXOTIC, CRYSTAL, FAIRY, SPOOK, GLITCHED, BLEACHED), the leather ids seen so on players: its sets are theirs. */
	public Map<String, Set<String>> kinds = Map.of();

	private record Eligible(List<String> ids) {}

	public static Known load() {
		Gson gson = new Gson();
		Known k = gson.fromJson(reader("/colorviewer/known.json"), Known.class);
		k.eligible = Set.copyOf(gson.fromJson(reader("/colorviewer/eligible.json"), Eligible.class).ids());
		Map<String, Object> seen = gson.fromJson(reader("/colorviewer/kinds.json"), new com.google.gson.reflect.TypeToken<Map<String, Object>>() {}.getType());
		Map<String, Set<String>> kinds = new java.util.HashMap<>();
		seen.forEach((kind, ids) -> {
			if (ids instanceof List<?> l) kinds.put(kind, l.stream().map(String::valueOf).collect(java.util.stream.Collectors.toUnmodifiableSet()));
		});
		k.kinds = Map.copyOf(kinds);
		return k;
	}

	private static Reader reader(String path) {
		InputStream in = Known.class.getResourceAsStream(path);
		if (in == null) throw new UncheckedIOException(new IOException(path + " is missing from the jar"));
		return new InputStreamReader(in, StandardCharsets.UTF_8);
	}

	public boolean animated(String id) {
		return animated.stream().anyMatch(p -> matches(p, id));
	}

	/** Hexes that are normal on this id (extra phases), from every matching key. */
	public List<String> normal(String id) {
		return normal.entrySet().stream().filter(e -> matches(e.getKey(), id)).flatMap(e -> e.getValue().stream()).toList();
	}

	/** "FOO_*" matches every id starting with "FOO_"; anything else must be equal. */
	static boolean matches(String pattern, String id) {
		return pattern.endsWith("*") ? id.startsWith(pattern.substring(0, pattern.length() - 1)) : pattern.equals(id);
	}
}
