package dev.colorviewer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.colorviewer.core.Kind;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/** Settings, kept in config/colorviewer/config.json. */
final class Config {
	static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("colorviewer");
	private static final Path FILE = DIR.resolve("config.json");
	static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Fade dye stages count as targets. */
	boolean fades = true;
	/** A Seymour piece's hex pattern (palindrome, quad, word…) is shown on its card. */
	boolean patterns = true;
	/** The reveal after a Seymour purchase, "Gamble" in Settings (off: a chat line instead). */
	boolean animation = true;
	/** In containers, a rare piece is marked in its colour; how (Highlight.STYLES: fill, circle, outline, contour), how opaque. */
	boolean markers = true;
	int markerStyle;
	/** The marks' light (0.5 their colour, 1 white, 0 black) and opacity (0 hidden to 1), rare pieces' and your complete sets'. */
	float rareLight = 0.5f, rareAlpha = 1, setLight = 0.5f, setAlpha = 1;
	/** The pieces of your complete saved sets are marked in their own colour (rgb) instead. */
	boolean setMarkers;
	int setRgb = 0x00E5FF;
	/** Your complete sets' pieces marked in setRgb; else (the default) each in its own colour. */
	boolean setOwnRgb;
	/** How the reveal shows the piece. */
	RevealScreen.Style gamble = RevealScreen.Style.CHEST;
	/** Kinds ticked in the scan screen last time. */
	Set<Kind> exportKinds = EnumSet.allOf(Kind.class);
	/** Size of the ColorViewer screens relative to the GUI scale, rounded to a whole pixel scale. */
	float uiScale = 1;
	/** Info window's top-right corner in GUI pixels (a wider card grows to the left); -1: default place (left, centred). */
	int panelRight = -1, panelY = -1;
	/** Info window size relative to the GUI scale (its corner grip), rounded to a whole pixel scale when drawn. */
	float panelScale = 1;
	/** ΔE is CIE76 (off: CIEDE2000). */
	boolean cie76;
	/** The cards and the tooltip line show both ΔE; the tiers still go by the one above. */
	boolean bothDe;
	/** Your own words to find in the hexes (HexPattern.custom), and whether fake ones (3 for E…) count. */
	Set<String> words = new java.util.TreeSet<>();
	/** The words switched off, the mod's or yours (HexPattern.off). */
	Set<String> wordsOff = new java.util.TreeSet<>();
	/** Every name a set has had: the dice never gives one of them again. */
	Set<String> usedNames = new java.util.TreeSet<>();
	boolean fakeWords = true;
	/** The set builder only proposes pieces at most this far (ΔE) from the slot's colour. */
	double builderMaxDe = 5;
	/** The set builder leaves out the catalog's sets of a single piece, of two pieces. */
	boolean hideOnePiece, hideTwoPiece;
	/** The SkyBlock profile whose collection the screens show and the next scan fills; null before one is chosen. */
	String profile;
	/** Per profile ("" before profiles), the sets saved in the set builder. */
	java.util.Map<String, java.util.List<Saved>> saved = new java.util.HashMap<>();
	/** Sets of your own colours, per database. */
	java.util.List<Custom> custom = new java.util.ArrayList<>();
	/** Your SkyBlock profiles, as Hypixel named them (seen on joining, or in /profiles). */
	Set<String> profiles = new java.util.TreeSet<>();
	/** Before saved sets: the names of the sets marked built, per profile; moved into saved on loading. */
	private java.util.Map<String, Set<String>> built;

	/**
	 * A set saved in the set builder: its database and category (to open it again), its name (an armour set in a colour
	 * you chose: "Strong Dragon (3p) · Pure Black"), the colour each slot wants, the uuid of the piece in it (a slot
	 * without one is missing), and the set it was built from (null: its name).
	 */
	record Saved(Db db, String category, String name, java.util.Map<String, String> wanted, java.util.Map<String, String> pieces, long at, String set) {
		String base() {
			return set != null ? set : name;
		}
	}

	/** A chest of the world where Locate found pieces: their names; shown until cleared. */
	record Waypoint(int x, int y, int z, String label) {}

	/** The waypoints shown in the world (Highlight.waypoints). */
	java.util.List<Waypoint> waypoints = new java.util.ArrayList<>();

	/** A set of your own colours, built like the catalog's. */
	record Custom(Db db, String name, java.util.Map<String, String> slotHex) {}

	static Config load() {
		try {
			if (Files.exists(FILE)) {
				Config c = GSON.fromJson(Files.readString(FILE), Config.class);
				if (c != null) {
					if (c.exportKinds == null) c.exportKinds = EnumSet.allOf(Kind.class);
					if (c.saved == null) c.saved = new java.util.HashMap<>();
					if (c.custom == null) c.custom = new java.util.ArrayList<>();
					if (c.profiles == null) c.profiles = new java.util.TreeSet<>();
					if (c.words == null) c.words = new java.util.TreeSet<>();
					if (c.wordsOff == null) c.wordsOff = new java.util.TreeSet<>();
					if (c.usedNames == null) c.usedNames = new java.util.TreeSet<>();
					if (c.waypoints == null) c.waypoints = new java.util.ArrayList<>();
					if (c.built != null) {
						c.built.forEach((p, names) -> names.forEach(n -> c.saved.computeIfAbsent(p, k -> new java.util.ArrayList<>())
							.add(new Saved(Db.SEYMOUR, null, n, java.util.Map.of(), java.util.Map.of(), 0, null))));
						c.built = null;
					}
					return c;
				}
			}
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: config unreadable, defaults used", e);
		}
		return new Config();
	}

	/** What the core classes go by: at the start, and with every save. */
	void apply() {
		dev.colorviewer.core.ColorMath.ciede2000 = !cie76;
		dev.colorviewer.core.HexPattern.custom = words;
		dev.colorviewer.core.HexPattern.off = wordsOff;
		dev.colorviewer.core.HexPattern.fakes = fakeWords;
	}

	void save() {
		apply();
		try {
			Files.createDirectories(DIR);
			Files.writeString(FILE, GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: config not saved", e);
		}
	}
}
