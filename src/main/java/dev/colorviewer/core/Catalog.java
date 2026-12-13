package dev.colorviewer.core;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.colorviewer.core.Sources.Item;
import dev.colorviewer.core.Target.Source;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Everything grading needs: leather items, targets and sets. Built at launch from Hypixel + NEU + SeymourAnalyzer, cached on disk. */
public final class Catalog {
	public static final List<String> SLOTS = List.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");
	public static final Catalog EMPTY = new Catalog(List.of(), List.of(), null, 0);

	private static final String HYPIXEL = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final String NEU_TREE = "https://api.github.com/repos/NotEnoughUpdates/NotEnoughUpdates-REPO/git/trees/master?recursive=1";
	private static final String NEU_RAW = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/";
	/** SeymourAnalyzer's colour list (GPL-3.0, Schnerry): every fade stage, kept up to date by its authors. */
	private static final String SEYMOUR = "https://raw.githubusercontent.com/Schnerry/SeymourAnalyzerFabric/HEAD/src/main/resources/data/seymouranalyzer/colors.json";
	/** shortcut: a cache younger than this is used without asking the network; /colorviewer refresh forces it. */
	private static final long FRESH_MS = 6 * 3600_000L;

	/** One set to build: the colour wanted on each of its slots (only the slots it has). */
	public record ArmorSet(String name, String category, Map<String, String> slotHex) {}

	private record Cache(long updatedAt, List<Item> items, List<Target> dyes) {}

	private final Map<String, Item> items;
	private final List<Target> targets;
	private final List<ArmorSet> sets;
	private final Map<String, ArmorSet> setOfItem = new java.util.HashMap<>();
	private final Known known;
	private final long updatedAt;

	private Catalog(List<Item> items, List<Target> dyes, Known known, long updatedAt) {
		this.items = items.stream().collect(Collectors.toMap(Item::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
		this.known = known;
		this.updatedAt = updatedAt;
		this.targets = known == null ? List.of() : targets(items, dyes, known);
		this.sets = known == null ? List.of() : sets(items, targets, setOfItem);
	}

	public static Catalog build(List<Item> items, List<Target> dyes, Known known, long updatedAt) {
		return new Catalog(items, dyes, known, updatedAt);
	}

	public boolean loaded() {
		return !items.isEmpty();
	}

	public Item item(String id) {
		return items.get(id);
	}

	public List<Target> targets() {
		return targets;
	}

	public List<ArmorSet> sets() {
		return sets;
	}

	/** Kuudra armour's tier prefix: the same piece and colour at every tier, so the card does without it. */
	private static final java.util.regex.Pattern KUUDRA_TIER = java.util.regex.Pattern.compile("^(Hot|Burning|Fiery|Infernal) (?=(Aurora|Crimson|Terror|Hollow|Fervor) )");

	/** The name to show for a known item: its plain name, without Kuudra's tier ("Infernal Fervor Chestplate" → "Fervor Chestplate"). */
	public static String shortName(String name) {
		return KUUDRA_TIER.matcher(name).replaceFirst("");
	}

	/** The armor set a leather item belongs to, or null. */
	public ArmorSet setOf(String itemId) {
		return setOfItem.get(itemId);
	}

	/**
	 * Grades of one set's pieces sharing a hex (Angler: three pieces, one colour) become one, named after the set
	 * ("Angler (3p)", no single item) at the first one's place; the others pass unchanged.
	 */
	public List<Grade> mergeSets(List<Grade> grades) {
		Map<String, Integer> count = new java.util.HashMap<>();
		for (Grade g : grades) {
			String k = setKey(g);
			if (k != null) count.merge(k, 1, Integer::sum);
		}
		List<Grade> out = new ArrayList<>();
		java.util.Set<String> done = new java.util.HashSet<>();
		for (Grade g : grades) {
			String k = setKey(g);
			Target t = g.target();
			if (k == null || count.get(k) == 1) out.add(g);
			else if (done.add(k)) out.add(new Grade(new Target(setOf(t.itemId()).name(), t.hex(), t.source()), g.dE(), g.abs(), g.tier()));
		}
		return out;
	}

	/**
	 * Whether a piece of {@code slot} matched to {@code t} is a fake: t is an armour colour (or one of its phases) and no
	 * piece of that slot has it (a helmet in a chestplate's colour). Merged set colours count through their pieces.
	 */
	public boolean wrongSlot(Target t, String slot) {
		if (t.source() != Source.ARMOR && t.source() != Source.PHASE) return false;
		return targets.stream().noneMatch(o -> o.itemId() != null && o.hex().equals(t.hex()) && items.get(o.itemId()).slot().equals(slot));
	}

	private String setKey(Grade g) {
		ArmorSet s = g.target().itemId() == null ? null : setOf(g.target().itemId());
		return s == null ? null : s.name() + '\0' + g.target().hex();
	}

	public Known known() {
		return known;
	}

	public long updatedAt() {
		return updatedAt;
	}

	/** Colours of every leather item (to spot a piece wearing another item's colour). */
	public Map<String, Item> items() {
		return items;
	}

	// Order matters: on an exact hex shared by several targets, the first one names the match (Pure Black before Obsidian).
	private static List<Target> targets(List<Item> items, List<Target> dyes, Known k) {
		List<Target> out = new ArrayList<>();
		k.pure.forEach((n, h) -> out.add(new Target(n, h, Source.PURE)));
		k.minecraft.forEach((n, h) -> out.add(new Target(n, h, Source.MINECRAFT)));
		dyes.stream().filter(t -> t.source() == Source.DYE).forEach(out::add);
		for (Item i : items) out.add(new Target(i.name(), i.hex(), Source.ARMOR, i.id()));
		for (Item i : items) {
			int n = 1;
			for (String h : k.normal(i.id())) if (!h.equals(i.hex())) out.add(new Target(i.name() + " — phase " + ++n, h, Source.PHASE, i.id()));
		}
		k.fairy.forEach(h -> out.add(new Target("Fairy (" + h + ")", h, Source.FAIRY)));
		k.crystal.forEach(h -> out.add(new Target("Crystal (" + h + ")", h, Source.CRYSTAL)));
		k.spook.forEach(h -> out.add(new Target("Great Spook (" + h + ")", h, Source.SPOOK)));
		// SeymourAnalyzer's colours we have nowhere else (Ghostly Boots phases, Tentacle Dye…): ours name the rest.
		java.util.Set<String> hexes = out.stream().map(Target::hex).collect(Collectors.toSet());
		dyes.stream().filter(t -> t.source() == Source.SEYMOUR && hexes.add(t.hex())).forEach(out::add);
		dyes.stream().filter(t -> t.source() == Source.FADE).forEach(out::add);
		return List.copyOf(out);
	}

	/** Also fills setOfItem: item id → its set. */
	private static List<ArmorSet> sets(List<Item> items, List<Target> targets, Map<String, ArmorSet> setOfItem) {
		Map<String, List<Item>> bySet = new LinkedHashMap<>();
		for (Item i : items) bySet.computeIfAbsent(i.set(), s -> new ArrayList<>()).add(i);
		List<ArmorSet> out = new ArrayList<>();
		bySet.forEach((key, pieces) -> {
			Map<String, String> slots = new LinkedHashMap<>();
			for (String s : SLOTS) pieces.stream().filter(p -> p.slot().equals(s)).findFirst().ifPresent(p -> slots.put(s, p.hex()));
			String name = pieces.size() == 1 ? pieces.getFirst().name() : pretty(key) + (slots.size() < 4 ? " (" + slots.size() + "p)" : "");
			ArmorSet set = new ArmorSet(name, pretty(pieces.getFirst().category()), slots);
			out.add(set);
			pieces.forEach(p -> setOfItem.put(p.id(), set));
		});
		for (Target t : targets) {
			String category = switch (t.source()) {
				case PURE -> "Pure";
				case MINECRAFT -> "Minecraft";
				case DYE -> "Dyes";
				case FAIRY -> "Fairy";
				case CRYSTAL -> "Crystal";
				case SPOOK -> "Great Spook";
				default -> null;
			};
			if (category == null) continue;
			Map<String, String> slots = new LinkedHashMap<>();
			SLOTS.forEach(s -> slots.put(s, t.hex()));
			out.add(new ArmorSet(t.name(), category, slots));
		}
		return List.copyOf(out);
	}

	/** "HOLY_DRAGON" → "Holy Dragon". */
	static String pretty(String key) {
		return java.util.Arrays.stream(key.toLowerCase().split("_")).filter(w -> !w.isEmpty())
			.map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1)).collect(Collectors.joining(" "));
	}

	/**
	 * Blocking (run it off the main thread): downloads both sources unless the cache is fresh, writes the cache,
	 * and falls back to the cache on any failure. No cache and no network → {@link #EMPTY}.
	 */
	public static Catalog load(Path dir, HttpClient http, boolean force, String userAgent) {
		Known known = Known.load();
		Path file = dir.resolve("catalog-cache.json");
		Gson gson = new Gson();
		Cache cache = null;
		try {
			if (Files.exists(file)) cache = gson.fromJson(Files.readString(file), Cache.class);
		} catch (Exception e) {
			cache = null; // a broken cache is just ignored
		}
		if (cache != null && !force && System.currentTimeMillis() - cache.updatedAt() < FRESH_MS)
			return build(cache.items(), cache.dyes(), known, cache.updatedAt());
		try {
			List<Item> items = Sources.parseHypixel(get(http, HYPIXEL, userAgent));
			List<Target> dyes = neuDyes(http, userAgent);
			Cache fresh = new Cache(System.currentTimeMillis(), items, dyes);
			Files.createDirectories(dir);
			Path tmp = dir.resolve("catalog-cache.json.tmp");
			Files.writeString(tmp, gson.toJson(fresh), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return build(items, dyes, known, fresh.updatedAt());
		} catch (Exception e) {
			if (cache == null) return new Catalog(List.of(), List.of(), known, 0);
			return build(cache.items(), cache.dyes(), known, cache.updatedAt());
		}
	}

	private static List<Target> neuDyes(HttpClient http, String ua) throws IOException, InterruptedException {
		JsonObject tree = JsonParser.parseString(get(http, NEU_TREE, ua)).getAsJsonObject();
		List<CompletableFuture<List<Target>>> jobs = new ArrayList<>();
		for (JsonElement e : tree.getAsJsonArray("tree")) {
			String path = e.getAsJsonObject().get("path").getAsString();
			if (!path.matches("items/DYE_[A-Z0-9_]+\\.json")) continue;
			jobs.add(http.sendAsync(request(NEU_RAW + path, ua), HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
				if (r.statusCode() != 200) return List.<Target>of();
				JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
				List<String> lore = new ArrayList<>();
				o.getAsJsonArray("lore").forEach(l -> lore.add(l.getAsString()));
				return Sources.parseNeuDye(o.get("displayname").getAsString(), lore);
			}).exceptionally(t -> List.of()));
		}
		List<Target> out = new ArrayList<>();
		for (var j : jobs) out.addAll(j.join());
		if (out.isEmpty()) throw new IOException("no dye read from NEU-REPO");
		try {
			return Sources.withSeymour(out, get(http, SEYMOUR, ua));
		} catch (Exception e) {
			return out; // SeymourAnalyzer's list unreachable: NEU's two ends per fade
		}
	}

	private static String get(HttpClient http, String url, String ua) throws IOException, InterruptedException {
		HttpResponse<String> r = http.send(request(url, ua), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) throw new IOException(url + " answered " + r.statusCode());
		return r.body();
	}

	private static HttpRequest request(String url, String ua) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", ua).build();
	}
}
