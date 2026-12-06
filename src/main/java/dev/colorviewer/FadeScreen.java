package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.FadePlan;
import dev.colorviewer.core.FadePlan.Slot;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Piece;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * The fade builder, in two tabs. Custom: a colour per piece (left: the piece being picked, ticked when the set has it, ×
 * clears its colour), each one of your own (hexagons: your hexes of that piece, each with how many of the fade's other
 * pieces you own, in green when all, then outlined green with a red "!") or any on the wheel; the set's first and last
 * pieces need one, those between without one are worked out in equal steps. The right shows the four pieces, yours
 * outlined as usual (within the footer's max ΔE), the missing ones in red with a "+" that puts them on the Bounty list.
 * Smart fade: every fade of four pieces you own, each step within the footer's ΔE range and lighter or darker from the
 * helmet down, counted per ΔE on the left; each fade reads from the helmet to the boots, with the ΔE of every step.
 *
 * <p>Above, the kind of armour (Seymour, Exotic, Crystal…; those you have pieces of): its pieces, and only the colours it
 * comes in (Crystal's, Fairy's…: their palette instead of the wheel, the colours between snapped to it). Seymour: the tags
 * of your pieces it may use. Under the preview: save (the fade in that kind's Custom sets, with the pieces you own, the
 * others waiting on the Missing list), copy ("/armor hexes: …", helmet to boots), highlight.
 */
final class FadeScreen extends PanelScreen {
	private static final String[] NAMES = {"Helmet", "Chestplate", "Leggings", "Boots"};
	private static final String BOUNTY = "Bounty";
	/** Panels: left, middle, right (the preview); all from y 60 to 270. */
	private static final int LX = 8, LW = 110, MX = 124, MW = 258, RX = 388, RW = 174, TOP = 70, BOTTOM = 264;
	/** Mosaic: hexagon circumradius, columns, rows shown, centre of the first, steps between centres (odd rows half a step right). */
	private static final float R = 16, HX = R * (float) Math.sqrt(3), HY = R * 1.5f;
	private static final int COLS = 8, ROWS = 6;
	private static final float X0 = MX + (MW - (COLS + 0.5f) * HX) / 2 + HX / 2, Y0 = TOP + 40 + R;
	/** Colour wheel: centre and radius; the lightness bar right of it; the swatch and hex field right of that. */
	private static final int WR = 72, WX = MX + 14 + WR, WY = (TOP + 22 + BOTTOM - 8) / 2, SX = MX + 170, SW = 10, CX = MX + 190, CW = 58,
		HEX_Y = WY - WR + 64;
	/** Smart fade list rows (the hexes, the steps under them); the buckets of the left: fades by their largest step, rounded up, 1 to 10. */
	private static final int ROW = 20, LIST_Y = TOP + 25;
	/** Custom, left: a row per piece, from PIECE_Y, PIECE_H high every PIECE_STEP. */
	private static final int PIECE_Y = TOP + 20, PIECE_H = 36, PIECE_STEP = 39;

	static boolean smartTab;
	/** Custom: the piece being picked (0 the helmet … 3 the boots), each piece's colour (null: none), and whether it is picked on the wheel. */
	static int at;
	static final String[] colours = new String[4];
	static final boolean[] custom = new boolean[4];
	static int family, dir = 1;
	static double lo = 2, hi = 4;
	static double hue = 0, sat = 0.7, light = 0.4;
	/** Smart fade: the bucket shown (0: all) and the fade chosen in it. */
	static int bucket, smartAt;
	/** The kind of armour the fade is made of, and the slots its set has, helmet to boots. */
	static Db type = Db.SEYMOUR;
	static final boolean[] slotsOn = {true, true, true, true};
	private static final String[] SHORT = {"Helmet", "Chest", "Legs", "Boots"};
	/** Seymour: the tags of your pieces the fades may use (a piece with any one ticked), in their dropdown at the top. */
	static final List<String> TAGS = List.of("PERFECT", "T0", "T1", "T2", "T3", "Paired", "Repeating", "Palindrome", "AxBxCx", "Quad", "Quint", "Sextuple",
		"Word", "Fake word", "Has a word");
	static final Set<String> tags = new java.util.LinkedHashSet<>(TAGS.subList(0, 5));
	/** Tags ▾'s groups: their name, then how many of TAGS (in order) each one has. */
	private static final String[] TAG_GROUPS = {"Tiers", "Hex patterns", "Runs", "Words"};
	private static final int[] TAG_SIZES = {5, 4, 3, 3};
	/** A menu changed the kind or the tags: the pools are made again once the click is done. */
	private boolean dirty;
	/** The preview as a 3D figure (your skin in the four pieces) instead of the slots, turned by dragging it. */
	static boolean view3d;
	private double dragX;
	/** The cards' icons. */
	private static final int BLUE = 0xFF5AC8FA;
	/** The custom fade just saved, named over the preview until it changes. */
	private static String savedAs;
	/** Footer: the tier toggles, right of the max ΔE; a palette's swatches per row. */
	private static final int TIER_X = 300, PAL_COLS = (MW - 20) / 26, CHIP = (MW - 20) / 7;

	/** Custom: the kind's free pieces of the tiers ticked; Smart fade: all of them. */
	private List<Piece> pool = List.of(), allPool = List.of();
	/** Custom: your hexes of the piece picked in the family, dark to light (one piece per hex); of the fade each makes, the other pieces you own (-1: no fade yet), and whether you own them all. */
	private List<Piece> mosaic = List.of();
	private int[] counts = new int[0];
	private boolean[] whole = new boolean[0];
	/** Per family: the hexes of the piece picked whose fade you own whole (the chips in green). */
	private final int[] fullPerFamily = new int[FadePlan.FAMILIES.length];
	private int mosaicRow, listTop, dragging;
	private List<Slot> fade;
	/** Smart fade: every fade found, and those of the bucket. */
	private List<FadePlan.Found> found = List.of(), listed = List.of();
	/** Check for sets was pressed: the list also has your fades along a straight line, the most even first. */
	static boolean checking;
	private static Object foundKey;
	private static List<FadePlan.Found> foundAll = List.of();
	/** The preview's slots box: their step and height; save, Copy and Highlight under them; when it last copied. */
	private static final int BOX_STEP = 37, BOX_H = 35, BOX_Y = TOP + 20;
	private long copiedAt;
	private EditBox hexBox;
	/** Your hexes of the piece picked per family (the chips). */
	private final long[] perFamily = new long[FadePlan.FAMILIES.length];
	private boolean syncing;

	FadeScreen() {
		super("ColorViewer · Custom fade");
	}

	@Override
	protected int section() {
		return 1;
	}

	private static Object smartKey;
	private static List<FadePlan.Fade> smart = List.of();

	/** Every fade of four pieces of this pool within the footer's range and direction (counted on the Smart fade tab); kept until either changes. */
	static List<FadePlan.Fade> smart(List<Piece> pool) {
		Object key = List.of(pool.hashCode(), lo, hi, dir);
		if (!key.equals(smartKey)) {
			smartKey = key;
			smart = FadePlan.smart(pool, dir, Math.min(lo, hi), Math.max(lo, hi)); // down the slots: from the helmet
		}
		return smart;
	}

	@Override
	protected void build() {
		if (!types().contains(type)) type = Db.SEYMOUR;
		// Again on coming back: the collection may have changed meanwhile. Seymour: only the pieces with a tag ticked.
		allPool = SetsScreen.pool(type, null).stream().filter(p -> !type.tiers() || allowed(p)).toList();
		pool = allPool;
		int x = 14;
		for (String t : new String[] {"Custom", "Smart fade"}) {
			boolean smart = t.equals("Smart fade");
			// Smart fade counts the fades your pieces make: "Smart fade (12)", "(99+)" past 99.
			int w = smart ? Math.max(108, Ui.width(Ui.t(t + " (99+)", Ui.BODY)) + 28) : 65;
			addRenderableWidget(new TextButton(x, TOOL_Y, w, 20, () -> {
				int n = smart ? smart(allPool).size() : 0;
				return n == 0 ? t : t + " (" + (n > 99 ? "99+" : n) + ")";
			}, Look.TAB, () -> smartTab == smart, () -> {
				smartTab = smart;
				rebuildWidgets();
			}).icon(smart ? "sparkle" : null, 0));
			x += w + 4;
		}
		// The toolbar's right: (Seymour) the tags of the pieces used, then the kind of armour.
		Dropdown kind = drop(new Dropdown(pw - 14 - 104, TOOL_Y, 104, null, () -> type.label, false)).width(150);
		kind.head("Armour");
		for (Db d : types()) {
			// Each piece's colour moves to the closest the kind comes in.
			kind.radio(d.label, null, () -> type == d, () -> {
				type = d;
				for (int j = 0; j < 4; j++) if (colours[j] != null) colours[j] = type.snap(colours[j]);
				dirty = true;
			}).dot(d.rgb());
		}
		if (type.tiers()) {
			Dropdown tag = drop(new Dropdown(pw - 14 - 104 - 6 - 96, TOOL_Y, 96, "filter",
				() -> tags.isEmpty() ? "All pieces" : tags.equals(new java.util.LinkedHashSet<>(TAGS.subList(0, 5))) ? "All tiers" : tags.size() + (tags.size() == 1 ? " tag" : " tags"), false)).width(180);
			tag.head("Pieces with any of");
			for (int gi = 0, i = 0; gi < TAG_GROUPS.length; gi++) {
				tag.group(TAG_GROUPS[gi]);
				for (int end = i + TAG_SIZES[gi]; i < end; i++) {
					String t = TAGS.get(i);
					tag.check(t, null, 0, () -> tags.contains(t), () -> {
						if (!tags.remove(t)) tags.add(t);
						dirty = true;
					});
				}
			}
		}
		if (!slotsOn[at]) at = Catalog.SLOTS.indexOf(setSlots().getFirst());
		if (!smartTab) {
			x = MX + MW - 8;
			for (String t : new String[] {type.palette() == null ? "Custom hex" : "All hexes", "Owned hex"}) {
				boolean c = !t.equals("Owned hex");
				int w = Ui.width(Ui.t(t, Ui.BOLD)) + 12;
				x -= w;
				addRenderableWidget(new TextButton(x, TOP + 4, w, 14, t, Look.TAB, () -> custom[at] == c, () -> {
					custom[at] = c;
					rebuildWidgets();
				}));
				x -= 2;
			}
			if (custom[at] && type.palette() == null) {
				// On the wheel: it starts from the piece's colour, if it has one.
				if (colours[at] != null) fromHex(colours[at]);
				hexBox = field(CX + 12, HEX_Y + 5, CW - 16, 6, colours[at] == null ? "" : colours[at], s -> {
					if (syncing || !s.matches("[0-9A-Fa-f]{6}")) return;
					colours[at] = s.toUpperCase(Locale.ROOT);
					fromHex(colours[at]);
					refresh(false);
				});
			}
		}
		int fy = FOOT_Y + 24;
		x = 14;
		for (int d : smartTab ? new int[] {1, -1} : new int[0]) {
			String t = d == 1 ? "Dark → Bright" : "Bright → Dark";
			int w = 94;
			addRenderableWidget(new TextButton(x, fy, w, 22, t, Look.TAB, () -> dir == d, () -> {
				dir = d;
				refresh(true);
			}).icon(d == 1 ? "sun" : "moon", 0));
			x += w + 5;
		}
		// Smart fade, right of the footer: each press searches again (your collection may have changed) and shows the most even fade.
		if (smartTab) addRenderableWidget(new TextButton(BTN_X, FOOT_Y + 15, BTN_W, 22, "Check for sets", Look.GHOST, null, () -> {
			checking = true;
			foundKey = null;
			bucket = smartAt = listTop = 0;
			refresh(true);
		}).icon("search", 0));
		// The preview's view, top left: the slots, or a 3D figure (in a world only: it is drawn as an entity).
		if (Minecraft.getInstance().level != null) addRenderableWidget(new TextButton(RX + 6, TOP + 5, 24, 14, () -> view3d ? "2D" : "3D", Look.GHOST, null, () -> view3d = !view3d));
		// Under the fade shown: save it (the icon, yellow; green once saved), copy its command, outline its pieces in your containers.
		int by = BOX_Y + 4 * BOX_STEP + 2;
		addRenderableWidget(new TextButton(RX + 8, by, 20, 20, "", Look.GHOST, null, this::save).icon("save", () -> savedAs != null ? Ui.GOOD : Ui.GOLD));
		addRenderableWidget(new TextButton(RX + 32, by, 62, 20, () -> System.currentTimeMillis() - copiedAt < 2000 ? "Copied" : "Copy", Look.GHOST, null, this::copyCommand)
			.icon("copy", 0));
		addRenderableWidget(new TextButton(RX + 98, by, RW - 106, 20, "Highlight", Look.GHOST, null,
			() -> Highlight.show(shown().stream().filter(Objects::nonNull).map(Slot::piece).filter(Objects::nonNull).toList())).icon("star", Ui.ACCENT));
		refresh(true);
	}

		/** The kinds a fade can be made of: those you have pieces of, but Bleached (no colour). */
		private static List<Db> types() {
			return SetsScreen.dbs().stream().filter(d -> d != Db.BLEACHED).toList();
		}

		/** The slots the set has, helmet to boots. */
		private static List<String> setSlots() {
			List<String> out = new ArrayList<>();
			for (int j = 0; j < 4; j++) if (slotsOn[j]) out.add(Catalog.SLOTS.get(j));
			return out;
		}

		/** The set's first (0) or last (1) piece, 0 the helmet … 3 the boots: those need a colour. */
		private static int endSlot(int e) {
			List<String> s = setSlots();
			return Catalog.SLOTS.indexOf(e == 0 ? s.getFirst() : s.getLast());
		}

		/**
		 * The fade of these colours (one per slot, null for none) over the set's slots: four slots, null for those it has
		 * not; between two pieces with a colour, the others in equal steps. Null until its first and last pieces have one.
		 */
		private List<Slot> fadeOf(String[] c) {
			List<String> s = setSlots();
			int[] idx = s.stream().mapToInt(Catalog.SLOTS::indexOf).toArray();
			if (c[idx[0]] == null || c[idx[idx.length - 1]] == null) return null;
			List<Slot> out = new ArrayList<>(java.util.Collections.nCopies(4, (Slot) null));
			for (int a = 0, b = 1; b < idx.length; b++) {
				if (c[idx[b]] == null) continue;
				List<Slot> g = FadePlan.gradient(c[idx[a]], c[idx[b]], s.subList(a, b + 1), ColorViewer.config.builderMaxDe, pool, type::snap);
				for (int k = 0; k < g.size(); k++) out.set(idx[a + k], g.get(k));
				a = b;
			}
			return out;
		}

		private static final Map<String, String> TIER_OF = new java.util.HashMap<>();

		/** A Seymour piece's tier: PERFECT, T0… (none close: T3), worked out once per hex. */
		private static String tier(Piece p) {
			return TIER_OF.computeIfAbsent((ColorViewer.config.fades ? "" : "-") + p.hex(), k -> {
				Grade g = p.hex().length() != 6 ? null
					: Grade.of(p.hex(), ColorViewer.catalog.targets(), Grade.LIMITS, t -> t.source() == dev.colorviewer.core.Target.Source.FADE && !ColorViewer.config.fades);
				return g == null ? "T3" : g.tier().name();
			});
		}

		/** Its hex's pattern, as the tags name it ("Paired", "Word", "Has a word"…), or null. */
		static String pattern(String hex) {
			if (hex.length() != 6) return null;
			dev.colorviewer.core.HexPattern.Word w = dev.colorviewer.core.HexPattern.word(hex);
			if (w != null) return w.fake() ? "Fake word" : "Word";
			String p = dev.colorviewer.core.HexPattern.of(hex);
			if (p == null) return null;
			if (p.equals(p.toUpperCase(Locale.ROOT)) && !p.equals("AxBxCx")) return "Has a word"; // a word inside: BEEF, CAFE…
			return p.equals("AxBxCx") ? p : Character.toUpperCase(p.charAt(0)) + p.substring(1);
		}

		/** A piece the fades may use: no tag ticked (all of them), or its tier or its pattern is ticked. */
		private static boolean allowed(Piece p) {
			String pat = pattern(p.hex());
			return tags.isEmpty() || tags.contains(tier(p)) || pat != null && tags.contains(pat);
		}

		/** Keeps the fade shown in its kind's Custom sets, saved with the pieces you own: the others wait on the Missing list. */
		private void save() {
			List<Slot> shown = shown();
			if (shown.isEmpty() || savedAs != null) return;
			Map<String, String> slots = new LinkedHashMap<>();
			List<dev.colorviewer.core.SetBuilder.Pick> picks = new ArrayList<>();
			for (int j = 0; j < 4; j++) {
				Slot s = shown.get(j);
				if (s == null) continue;
				slots.put(Catalog.SLOTS.get(j), s.want());
				picks.add(new dev.colorviewer.core.SetBuilder.Pick(Catalog.SLOTS.get(j), s.piece(), s.piece() == null ? Double.NaN : ColorMath.deltaE(s.piece().hex(), s.want())));
			}
			String base = "Fade " + type.colourName(slots.values().iterator().next()) + " → " + type.colourName(slots.values().stream().reduce((a, b) -> b).orElseThrow()), name = base;
			for (int k = 2; taken(name); k++) name = base + " " + k;
			ColorViewer.config.custom.add(new Config.Custom(type, name, slots));
			SavedSets.save(type, SetsScreen.CUSTOM, new dev.colorviewer.core.Catalog.ArmorSet(name, SetsScreen.CUSTOM, slots), name, picks, k -> k.piece() != null);
			savedAs = name;
		}

		private static boolean taken(String name) {
			return ColorViewer.config.custom.stream().anyMatch(c -> c.db() == type && c.name().equals(name));
	}

	/** Footer: Smart fade's ΔE range slider, 0 to 10, its track's left and width; Custom's max ΔE (SetsScreen.maxDe) at MAX_X. */
	private static final int SL_X = 232, SL_W = 194, MAX_DE = 10, MAX_X = 18;
	/** The footer's cards: the direction, the ΔE (Custom: the max ΔE), the buttons from BTN_X. */
	private static final int FOOT_Y = 272, FOOT_H = 52, BTN_X = 450, BTN_W = 106;

	private int slY() {
		return FOOT_Y + 28;
	}

	private EditBox field(int x, int y, int w, int max, String value, java.util.function.Consumer<String> onChange) {
		EditBox b = new EditBox(font, x, y, w, 10, Component.literal("field"));
		b.setBordered(false);
		b.setMaxLength(max);
		b.setTextColor(Ui.TEXT);
		b.setValue(value);
		b.setResponder(onChange);
		return addRenderableWidget(b);
	}

	/**
	 * Clicking or dragging on the ΔE slider moves the nearer handle ({@code which}: 3 the low one, 4 the high one, 0 the
	 * nearer) to the mouse, by tenths; the low one stops at the high one and back. Returns the handle moved, 0 if none.
	 */
	private int slide(double x, double y, int which) {
		if (!smartTab) {
			// Custom: the max ΔE (handle 5).
			if (which == 0 && (x < MAX_X + 64 || x > MAX_X + 70 + SL_W + 6 || y < ph - 43 || y > ph - 23)) return 0;
			if (SetsScreen.setMaxDe(x, MAX_X)) refresh(true);
			return 5;
		}
		if (which == 0) {
			if (x < SL_X - 6 || x > SL_X + SL_W + 6 || y < slY() - 8 || y > slY() + 12) return 0;
			double at = (x - SL_X) / SL_W * MAX_DE;
			which = Math.abs(at - lo) < Math.abs(at - hi) || at < lo ? 3 : 4;
		}
		double v = Ui.sliderValue(x, SL_X, SL_W, MAX_DE);
		double was = which == 3 ? lo : hi;
		if (which == 3) lo = Math.min(v, hi);
		else hi = Math.max(v, lo);
		if ((which == 3 ? lo : hi) != was) refresh(true);
		return which;
	}

	/** The fade shown and, with {@code all}, the mosaic's counts or the smart search too. */
	private void refresh(boolean all) {
		if (smartTab) {
			if (!all) return;
			found = found();
			listed = bucket == 0 ? found : found.stream().filter(f -> bucketOf(f) == bucket).toList();
			smartAt = Math.clamp(smartAt, 0, Math.max(0, listed.size() - 1));
			listTop = Math.clamp(listTop, 0, Math.max(0, listed.size() - listRows()));
			return;
		}
		String slot = Catalog.SLOTS.get(at);
		int others = setSlots().size() - 1;
		if (all && !custom[at]) {
			// Every hex of the piece with how many of the others its fade has you own, so each family chip knows if one is whole.
			Map<String, Piece> one = new LinkedHashMap<>();
			pool.stream().filter(p -> p.slot().equals(slot)).sorted(Comparator.comparingDouble(p -> ColorMath.lab(p.hex())[0]))
				.forEach(p -> one.putIfAbsent(p.hex(), p));
			java.util.Arrays.fill(perFamily, 0);
			java.util.Arrays.fill(fullPerFamily, 0);
			List<Piece> cells = new ArrayList<>();
			List<Integer> owned = new ArrayList<>();
			List<Boolean> all4 = new ArrayList<>();
			for (Piece p : one.values()) {
				String[] with = colours.clone();
				with[at] = p.hex();
				List<Slot> g = fadeOf(with);
				int f = FadePlan.family(p.hex()), n = g == null ? -1 : (int) g.stream().filter(s -> s != null && s.piece() != null).count() - 1; // itself aside
				boolean w = n == others;
				perFamily[f]++;
				if (w) fullPerFamily[f]++;
				if (f != family) continue;
				cells.add(p);
				owned.add(n);
				all4.add(w);
			}
			mosaic = List.copyOf(cells);
			counts = owned.stream().mapToInt(Integer::intValue).toArray();
			whole = new boolean[all4.size()];
			for (int i = 0; i < whole.length; i++) whole[i] = all4.get(i);
			mosaicRow = Math.clamp(mosaicRow, 0, maxRow());
		}
		savedAs = null;
		fade = fadeOf(colours);
	}

	private static String wheelHex() {
		return ColorMath.hex(FadePlan.rgb(hue, sat, light));
	}

	/** The wheel and the lightness bar on this colour. */
	private static void fromHex(String hex) {
		double[] c = FadePlan.hsl(Integer.parseInt(hex, 16));
		hue = c[0];
		sat = c[1];
		light = c[2];
	}

	/** The four slots shown on the right: the chosen smart fade, or the custom fade (empty: nothing chosen yet). */
	private List<Slot> shown() {
		if (smartTab) return listed.isEmpty() ? List.of() : listed.get(smartAt).slots();
		return fade == null ? List.of() : fade;
	}

	/** The Smart fade list: your fades of four pieces, then (Check for sets) those through two of them; kept until something changes. */
	private List<FadePlan.Found> found() {
		Object key = List.of(allPool.hashCode(), lo, hi, dir, checking, type, ColorViewer.config.builderMaxDe);
		if (!key.equals(foundKey)) {
			foundKey = key;
			Map<String, FadePlan.Found> all = new LinkedHashMap<>();
			for (FadePlan.Fade f : smart(allPool)) {
				FadePlan.Found x = FadePlan.Found.of(f.pieces().stream().map(p -> new Slot(p.hex(), p)).toList());
				all.put(x.key(), x);
			}
			// Check for sets: also your fades whose pieces lie near a straight line (within the max ΔE), not only step by step; yours only.
			if (checking) for (FadePlan.Found x : FadePlan.check(allPool, dir, Math.min(lo, hi), Math.max(lo, hi), ColorViewer.config.builderMaxDe, type::snap))
				if (x.owned() == 4) all.putIfAbsent(x.key(), x);
			// The most even first, then the smallest steps: the first is the best.
			foundAll = all.values().stream().sorted(Comparator.comparingDouble((FadePlan.Found f) -> f.hi() - f.lo()).thenComparingDouble(FadePlan.Found::hi)).toList();
		}
		return foundAll;
	}

	/** "/armor hexes: DF2203 D8422F CF5850 C26A71", helmet to boots: your piece's hex, else the colour shown to find. */
	private void copyCommand() {
		String hexes = shown().stream().filter(Objects::nonNull).map(Slot::hex).collect(java.util.stream.Collectors.joining(" "));
		if (hexes.isEmpty()) return;
		minecraft.keyboardHandler.setClipboard("/armor hexes: " + hexes);
		copiedAt = System.currentTimeMillis();
	}

	private static int bucketOf(FadePlan.Found f) {
		return Math.clamp((int) Math.ceil(f.hi()), 1, 10);
	}

	private int maxRow() {
		int rows = (mosaic.size() + COLS - 1) / COLS;
		return Math.max(0, (rows - ROWS + 1) / 2 * 2); // by two rows, so the odd rows stay offset
	}

	private int listRows() {
		return (BOTTOM - 6 - LIST_Y) / ROW;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.panel(g, LX, TOP, LW, BOTTOM - TOP, 14, Ui.CARD, Ui.CARD_EDGE);
		Ui.panel(g, MX, TOP, MW, BOTTOM - TOP, 14, Ui.CARD, Ui.CARD_EDGE);
		if (smartTab) {
			buckets(g, mx, my);
			list(g, mx, my);
		} else {
			pieces(g, mx, my);
			if (custom[at] && type.palette() == null) wheel(g);
			else if (custom[at]) palette(g, mx, my);
			else mosaic(g, mx, my);
		}
		preview(g, mx, my);
		if (mx >= RX + 8 && mx < RX + 28 && my >= BOX_Y + 4 * BOX_STEP + 2 && my < BOX_Y + 4 * BOX_STEP + 22) Ui.hover = savedAs != null ? "Saved: " + savedAs : "Save set";
		if (!smartTab) {
			// Footer: how far a piece may be from the colour its slot wants.
			Ui.panel(g, 8, FOOT_Y, 300, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
			SetsScreen.maxDe(g, MAX_X, FOOT_Y + 14, mx, my, dragging == 5, type.tiers());
			return;
		}
		// Footer, three cards: the direction (read from the helmet down), the ΔE range slider, Check for sets.
		Ui.panel(g, 8, FOOT_Y, 204, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
		Component dirLabel = Ui.t("DIRECTION", Ui.BODY);
		Ui.text(g, dirLabel, 16, FOOT_Y + 8, Ui.TEXT);
		Ui.text(g, Ui.t("helmet → boots", Ui.SMALL), 21 + Ui.width(dirLabel), FOOT_Y + 8, Ui.MUTED);
		Ui.panel(g, 218, FOOT_Y, 220, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
		Ui.panel(g, 444, FOOT_Y, 118, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
		slider(g, mx, my);
	}

	/** Two handles on a 0-10 track, the range between them in the accent, a tick per ΔE and a number every 2. */
	private void slider(GuiGraphicsExtractor g, int mx, int my) {
		int y = slY();
		Ui.text(g, Ui.t("ΔE OF EACH STEP", Ui.BODY), 226, FOOT_Y + 8, Ui.TEXT);
		Ui.textRight(g, Ui.t(SetsScreen.format(lo) + " – " + SetsScreen.format(hi), Ui.BODY), SL_X + SL_W + 2, FOOT_Y + 8, Ui.ACCENT);
		Ui.slider(g, SL_X, y, SL_W, MAX_DE, lo, hi, mx, my, dragging >= 3);
	}

	/** Custom, left: a row per piece (the one clicked is picked in the middle); its box: in the set; ×: its colour cleared. */
	private void pieces(GuiGraphicsExtractor g, int mx, int my) {
		Ui.text(g, Ui.t("PIECES", Ui.LABEL), LX + 8, TOP + 8, Ui.DIM);
		for (int j = 0; j < 4; j++) {
			int y = PIECE_Y + j * PIECE_STEP;
			boolean in = slotsOn[j], on = in && j == at, over = mx >= LX + 4 && mx < LX + LW - 4 && my >= y && my < y + PIECE_H;
			if (on) Ui.panel(g, LX + 4, y, LW - 8, PIECE_H, 6, Ui.ACCENT_SOFT, Ui.ACCENT_EDGE);
			else if (over) Ui.round(g, LX + 4, y, LW - 8, PIECE_H, 6, Ui.ROW_HOVER);
			Ui.panel(g, LX + 8, y + 13.5f, 9, 9, 2, in ? Ui.GOOD_BG : Ui.GHOST, in ? Ui.GOOD_EDGE : Ui.FIELD_EDGE);
			if (in) Ui.round(g, LX + 10.5f, y + 16, 4, 4, 1, Ui.GOOD);
			// Its colour: picked, else worked out between the pieces around it ("auto"), else none yet.
			String c = colours[j], hex = c != null ? c : fade != null && fade.get(j) != null ? fade.get(j).hex() : null;
			boolean end = j == endSlot(0) || j == endSlot(1);
			Ui.item(g, Ui.leather(j, in && hex != null ? hex : "8A8A8A"), LX + 21, y + 8, 1.25f);
			Ui.text(g, Ui.t(SHORT[j], on ? Ui.BOLD : Ui.BODY), LX + 45, y + 8, !in ? Ui.HINT : on ? Ui.TEXT : Ui.SOFT);
			String line = !in ? "not in set" : hex != null ? "#" + hex : end ? "pick it" : "auto";
			Ui.text(g, Ui.fit(line, Ui.SMALL, LW - 53), LX + 45, y + 20, !in ? Ui.HINT : c != null ? on ? Ui.ACCENT : Ui.DIM : end ? Ui.BAD_TEXT : Ui.MUTED);
			boolean overX = over && mx >= LX + LW - 20 && my < y + 15;
			if (in && c != null) Icons.draw(g, "close", LX + LW - 16, y + 5, 7, overX ? Ui.BAD_TEXT : Ui.HINT);
			else if (in && !end) Ui.textRight(g, Ui.t("auto", Ui.SMALL), LX + LW - 9, y + 8, Ui.HINT);
			if (over && mx < LX + 20) Ui.hover = in ? "In the set: click to take it out" : "Not in the set: click to add it";
			else if (overX && in && c != null) Ui.hover = "Clear its colour";
		}
	}

	/** Custom, owned hex: the family chips and your hexes in hexagons, each with the fade's other pieces you own. */
	private void mosaic(GuiGraphicsExtractor g, int mx, int my) {
		int hover = cellAt(mx, my), chip = chipAt(mx, my), others = setSlots().size() - 1;
		String head = hover >= 0 ? "#" + mosaic.get(hover).hex() + (counts[hover] >= 0 ? " · " + counts[hover] + "/" + others + " others owned" : "")
			: chip >= 0 ? FadePlan.FAMILIES[chip] + " · " + familyCount(chip) + " " + NAMES[at].toLowerCase(Locale.ROOT)
			: NAMES[at].toUpperCase(Locale.ROOT) + " COLOUR";
		Ui.text(g, Ui.fit(head, Ui.LABEL, 128), MX + 10, TOP + 8, hover >= 0 || chip >= 0 ? Ui.SOFT : Ui.DIM);
		for (int f = 0; f < FadePlan.FAMILIES.length; f++) {
			int x = MX + 10 + f * CHIP, y = TOP + 22;
			// Green: one of its hexes makes a whole fade.
			if (f == family) Ui.panel(g, x, y, CHIP - 2, 14, 4, Ui.ACCENT_SOFT, Ui.ACCENT_EDGE);
			else Ui.panel(g, x, y, CHIP - 2, 14, 4, f == chip ? Ui.GHOST_HOVER : Ui.GHOST, fullPerFamily[f] > 0 ? Ui.GOOD_EDGE : Ui.FIELD_EDGE);
			Ui.circle(g, x + 7, y + 7, 3, f == FadePlan.GREYS ? 0xFF9A9A9A : 0xFF000000 | FadePlan.rgb(FadePlan.HUES[f], 0.75, 0.55));
			Ui.text(g, Ui.fit(String.valueOf(familyCount(f)), Ui.BOLD, CHIP - 16), x + 13, y + 3, f == family ? Ui.ACCENT : fullPerFamily[f] > 0 ? Ui.GOOD : Ui.SOFT);
		}
		if (mosaic.isEmpty()) {
			int n = Ui.wrap(g, "No " + FadePlan.FAMILIES[family].toLowerCase(Locale.ROOT) + " " + type.label + " " + NAMES[at].toLowerCase(Locale.ROOT)
				+ " in your collection.", Ui.SMALL, MX + MW / 2f, TOP + 110, MW - 24, Ui.MUTED);
			Ui.wrap(g, "Scan your chests, or pick a custom hex.", Ui.SMALL, MX + MW / 2f, TOP + 112 + n * 10, MW - 24, Ui.DIM);
			return;
		}
		// Outlines first, the size of the tiling so neighbours' outlines touch, then every cell over them.
		for (int i = first(); i < last(); i++) {
			float cx = cx(i), cy = cy(i);
			if (mosaic.get(i).hex().equals(colours[at])) Ui.hexagon(g, cx, cy, R, Ui.ACCENT);
			else if (whole[i]) Ui.hexagon(g, cx, cy, R, Ui.GOOD); // you own its whole fade
			else if (i == hover) Ui.hexagon(g, cx, cy, R, Ui.SOFT);
		}
		for (int i = first(); i < last(); i++) {
			float cx = cx(i), cy = cy(i);
			int rgb = Integer.parseInt(mosaic.get(i).hex(), 16);
			Ui.hexagon(g, cx, cy, R - 2, 0xFF000000 | rgb);
			boolean lightCell = ColorMath.lab(mosaic.get(i).hex())[0] > 62;
			// The fade's other pieces you own: all of them, in green, and the fade is there.
			if (counts[i] >= 0) Ui.textMiddle(g, Ui.t(String.valueOf(counts[i]), Ui.BOLD), cx, cy, counts[i] == others ? Ui.GOOD : lightCell ? 0xFF1A1214 : Ui.TEXT);
			if (whole[i]) Ui.textMiddle(g, Ui.t("!", Ui.BOLD), cx + 6, cy - 6.5f, Ui.RED); // inside the cell, top right
		}
		Ui.scrollbar(g, MX + MW - 8, TOP + 40, ROWS * HY + R / 2, mosaicRow, ROWS, (mosaic.size() + COLS - 1) / COLS);
		int need = colours[endSlot(0)] == null && endSlot(0) != at ? endSlot(0) : colours[endSlot(1)] == null && endSlot(1) != at ? endSlot(1) : -1;
		String hint = need >= 0 ? "Then pick the " + NAMES[need].toLowerCase(Locale.ROOT) + " colour"
			: "Number: other pieces you own (green: all)";
		Ui.text(g, Ui.fit(hint, Ui.SMALL, MW - 20), MX + 10, BOTTOM - 11, Ui.DIM);
	}


	private long familyCount(int f) {
		return perFamily[f];
	}

	/** Custom hex: the hue and saturation wheel, the lightness bar, the colour and its hex. */
	private void wheel(GuiGraphicsExtractor g) {
		Ui.text(g, Ui.t(NAMES[at].toUpperCase(Locale.ROOT) + " COLOUR", Ui.LABEL), MX + 10, TOP + 8, Ui.DIM);
		float k = Ui.k;
		int size = Math.round(2 * WR * k);
		wheelTexture(size);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.scale(1 / k, 1 / k); // one texel per screen pixel: sharp, and a single quad to draw
		g.blit(RenderPipelines.GUI_TEXTURED, WHEEL, Math.round((WX - WR) * k), Math.round((WY - WR) * k), 0, 0, size, size, size, size);
		pose.popMatrix();
		double a = Math.toRadians(hue);
		float px = WX + (float) (Math.cos(a) * sat * WR), py = WY - (float) (Math.sin(a) * sat * WR);
		Ui.circle(g, px, py, 4, Ui.TEXT);
		Ui.circle(g, px, py, 2.5f, 0xFF000000 | FadePlan.rgb(hue, sat, 0.5));
		// The lightness bar: white at the top, black at the bottom.
		int top = WY - WR, h = 2 * WR;
		Ui.round(g, SX - 1, top - 1, SW + 2, h + 2, 3, Ui.FIELD_EDGE);
		for (int i = 0; i < h; i++) Ui.round(g, SX, top + i, SW, 1, 0, 0xFF000000 | FadePlan.rgb(hue, sat, 1 - (i + 0.5) / h));
		float ly = top + (float) (1 - light) * h;
		Ui.round(g, SX - 3, ly - 1, SW + 6, 2, 0, Ui.TEXT);
		// The colour and its hex.
		Ui.text(g, Ui.t("COLOUR", Ui.LABEL), CX, top, Ui.DIM);
		String c = colours[at];
		Ui.panel(g, CX, top + 12, CW, 34, 5, c == null ? Ui.FIELD : 0xFF000000 | Integer.parseInt(c, 16), 0xFF4A454D);
		Ui.text(g, Ui.t("HEX", Ui.LABEL), CX, top + 54, Ui.DIM);
		Ui.panel(g, CX, HEX_Y, CW, 18, 5, Ui.FIELD, hexBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		Ui.text(g, Ui.t("#", Ui.BOLD), CX + 5, HEX_Y + 5, Ui.DIM);
		if (c == null) {
			Ui.wrap(g, "Click the wheel", Ui.SMALL, CX + CW / 2f, top + 88, CW, Ui.MUTED);
			return;
		}
		Ui.text(g, Ui.fit("Light " + Math.round(light * 100) + " %", Ui.SMALL, CW), CX, top + 88, Ui.MUTED);
		Ui.text(g, Ui.fit(FadePlan.FAMILIES[FadePlan.family(c)], Ui.SMALL, CW), CX, top + 100, Ui.DIM);
	}

	/** Custom, a kind that comes in only some colours: all of them (named on hover), one click picks it. */
	private void palette(GuiGraphicsExtractor g, int mx, int my) {
		List<String> p = type.palette();
		int over = paletteAt(mx, my);
		String head = over >= 0 ? "#" + p.get(over) + " · " + type.colourName(p.get(over)) : NAMES[at].toUpperCase(Locale.ROOT) + " COLOUR";
		Ui.text(g, Ui.fit(head, Ui.LABEL, 128), MX + 10, TOP + 8, over >= 0 ? Ui.SOFT : Ui.DIM);
		for (int i = 0; i < p.size(); i++) {
			float x = MX + 10 + i % PAL_COLS * 26, y = TOP + 26 + i / PAL_COLS * 26;
			boolean on = p.get(i).equals(colours[at]);
			if (on || i == over) Ui.round(g, x - 2, y - 2, 26, 26, 4, on ? Ui.ACCENT : Ui.SOFT);
			Ui.swatch(g, x, y, 22, 22, p.get(i));
		}
	}

	private int paletteAt(double x, double y) {
		List<String> p = type.palette();
		if (smartTab || !custom[at] || p == null || x < MX + 10 || y < TOP + 26) return -1;
		int c = (int) ((x - MX - 10) / 26), i = (int) ((y - TOP - 26) / 26) * PAL_COLS + c;
		return c < PAL_COLS && (x - MX - 10) % 26 < 22 && (y - TOP - 26) % 26 < 22 && i < p.size() ? i : -1;
	}

	private static final Identifier WHEEL = Identifier.fromNamespaceAndPath("colorviewer", "wheel");
	/** The size, in screen pixels, the wheel's texture was made for. */
	private static int wheelPx;

	/** The hue (round) and saturation (outwards) disc at half lightness, made once per size, its edge smoothed over a pixel. */
	private static void wheelTexture(int size) {
		if (size == wheelPx) return;
		NativeImage img = new NativeImage(size, size, false);
		double r = size / 2.0;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double dx = x + 0.5 - r, dy = y + 0.5 - r, d = Math.hypot(dx, dy), alpha = Math.clamp(r - d, 0, 1);
				int rgb = FadePlan.rgb(Math.toDegrees(Math.atan2(-dy, dx)), Math.min(1, d / r), 0.5);
				img.setPixel(x, y, (int) Math.round(alpha * 255) << 24 | rgb);
			}
		}
		Minecraft.getInstance().getTextureManager().register(WHEEL, new DynamicTexture(() -> "colorviewer wheel", img));
		wheelPx = size;
	}

	/** Smart fade, left: how many fades per ΔE (their largest step), a row per bucket of the range; one click shows only it. */
	private void buckets(GuiGraphicsExtractor g, int mx, int my) {
		Icons.draw(g, "gem", LX + 8, TOP + 7, 10, BLUE);
		Ui.text(g, Ui.t("FADES BY ΔE", Ui.LABEL), LX + 22, TOP + 9, Ui.TEXT);
		int[] n = new int[11];
		for (FadePlan.Found f : found) n[bucketOf(f)]++;
		List<Integer> range = bucketRange();
		for (int i = 0; i < range.size(); i++) {
			int b = range.get(i), y = bucketY(i), h = i == 0 ? 19 : bucketH();
			boolean on = b == bucket, over = mx >= LX + 5 && mx < LX + LW - 5 && my >= y && my < y + h;
			int count = b == 0 ? found.size() : n[b];
			if (i == 0) {
				// "All" in a box, the filter's icon at its right.
				Ui.panel(g, LX + 5, y, LW - 10, h, 11, on ? Ui.FIELD : over ? Ui.GHOST_HOVER : Ui.FIELD, on ? Ui.mix(Ui.FIELD_EDGE, Ui.ACCENT, 0.35f) : Ui.FIELD_EDGE);
				Ui.text(g, Ui.t("All", Ui.BODY), LX + 11, y + 6, Ui.TEXT);
				Icons.draw(g, "filter", LX + LW - 19, y + 5, 9, Ui.ACCENT);
				continue;
			}
			// A row per bucket, a thin line between two.
			if (on) Ui.round(g, LX + 5, y, LW - 10, h, 7, Ui.alpha(Ui.ACCENT, 0.16f));
			else if (over) Ui.round(g, LX + 5, y, LW - 10, h, 7, Ui.ROW_HOVER);
			else if (i > 1 && range.get(i - 1) != bucket) Ui.hline(g, LX + 9, y, LW - 18, Ui.CARD_EDGE);
			String label = b == 1 ? "≤ 1" : (b - 1) + " – " + b;
			Ui.text(g, Ui.t(label, Ui.BODY), LX + 11, y + h / 2 - 4, on ? Ui.TEXT : count > 0 ? Ui.TEXT : Ui.SOFT);
			Ui.textRight(g, Ui.t(String.valueOf(count), Ui.BODY), LX + LW - 11, y + h / 2 - 4, count > 0 ? Ui.GOOD : Ui.SOFT);
		}
	}

	/** The top of the i-th row of the buckets: "All" first, in its box. */
	private static int bucketY(int i) {
		return i == 0 ? TOP + 23 : TOP + 47 + (i - 1) * bucketH();
	}

	/** A bucket row's height: 16, less when the range has too many to fit the card. */
	private static int bucketH() {
		return Math.min(16, (BOTTOM - 4 - TOP - 47) / Math.max(1, bucketRange().size() - 1));
	}

	/** 0 (all), then the buckets the range covers. */
	private static List<Integer> bucketRange() {
		List<Integer> out = new ArrayList<>(List.of(0));
		int from = Math.max(1, (int) Math.floor(Math.min(lo, hi)) + 1), to = Math.clamp((int) Math.ceil(Math.max(lo, hi)), 1, 10);
		for (int b = from; b <= to; b++) out.add(b);
		return out;
	}

	/** Smart fade, middle: the fades of the bucket, most even first; one click shows it on the right. */
	private void list(GuiGraphicsExtractor g, int mx, int my) {
		String head = listed.size() + (found.size() >= FadePlan.MAX_FADES ? "+" : "") + (listed.size() == 1 ? " FADE" : " FADES")
			+ " · HELMET → BOOTS, ΔE OF EACH STEP";
		Icons.draw(g, "cube", MX + 10, TOP + 7, 10, BLUE);
		Ui.text(g, Ui.fit(head, Ui.LABEL, MW - 36), MX + 25, TOP + 9, Ui.SOFT);
		if (listed.isEmpty()) {
			Ui.wrap(g, "No fade of 4 pieces you own with every step between " + SetsScreen.format(Math.min(lo, hi)) + " and " + SetsScreen.format(Math.max(lo, hi))
				+ " ΔE. " + (checking ? "Widen the range, flip the direction or raise the max ΔE (Custom tab)." : "Check for sets also finds them along a straight line."),
				Ui.SMALL, MX + MW / 2f, TOP + 100, MW - 24, Ui.MUTED);
			return;
		}
		int rows = listRows();
		int hw = Ui.width(Ui.t("DDDDDD", Ui.BODY));
		float gap = (MW - 24 - 4 * hw) / 3f; // the ΔE of a step sits in the gap between its two hexes
		for (int i = listTop; i < Math.min(listed.size(), listTop + rows); i++) {
			FadePlan.Found f = listed.get(i);
			int y = LIST_Y + (i - listTop) * ROW;
			boolean on = i == smartAt, over = mx >= MX + 4 && mx < MX + MW - 4 && my >= y && my < y + ROW - 2;
			if (on) Ui.round(g, MX + 5, y, MW - 18, ROW - 2, 8, Ui.alpha(0xFFFFFFFF, 0.09f));
			else if (over) Ui.round(g, MX + 5, y, MW - 18, ROW - 2, 8, Ui.alpha(0xFFFFFFFF, 0.05f));
			for (int j = 0; j < 4; j++) {
				int x = Math.round(MX + 10 + j * (hw + gap));
				Slot sl = f.slots().get(j);
				Ui.text(g, Ui.t(sl.hex(), Ui.BODY), x, y + 3, sl.piece() == null ? Ui.BAD_TEXT : on ? Ui.TEXT : Ui.SOFT); // one you do not have yet: in red
				Ui.swatch(g, x, y + 12, hw - 1, 3, sl.hex());
				if (j < 3) Ui.textCenter(g, Ui.t(SetsScreen.format(Math.round(ColorMath.deltaE(sl.hex(), f.slots().get(j + 1).hex()) * 10) / 10.0), Ui.SMALL),
					x + hw + gap / 2, y + 6, on ? Ui.ACCENT : Ui.MUTED);
			}
		}
		Ui.scrollbar(g, MX + MW - 9, LIST_Y, rows * ROW - 2, listTop, rows, listed.size());
	}

	/** Right: the four pieces in their colours. */
	private void preview(GuiGraphicsExtractor g, int mx, int my) {
		Ui.panel(g, RX, TOP, RW, BOTTOM - TOP, 14, Ui.CARD, Ui.CARD_EDGE);
		List<Slot> s = shown();
		// The colours side by side in the middle, to see the fade at a glance (the 3D button is top left).
		for (int j = 0; j < s.size(); j++) if (s.get(j) != null) Ui.swatch(g, RX + RW / 2f - 21 + j * 11, TOP + 8, 9, 9, s.get(j).hex());
		if (s.isEmpty()) {
			String hint = smartTab ? "No fade to show." : "Pick the first and last colours.";
			Ui.text(g, Ui.t(hint, Ui.SMALL), RX + 8, TOP + 26, Ui.MUTED);
			return;
		}
		if (view3d && Minecraft.getInstance().level != null) {
			Figure.draw(g, s.stream().map(x -> x == null ? null : x.hex()).toList(), RX + 4, BOX_Y + 4, RX + RW - 4, BOX_Y + 4 * BOX_STEP - 4);
			return;
		}
		for (int j = 0; j < 4; j++) box(g, s, j, BOX_Y + j * BOX_STEP, mx, my);
	}

	/**
	 * One slot: the piece in its colour, its hex, the ΔE from the slot below. Owned: the usual outline; missing: a red one,
	 * and on hover a "+" that adds it to the Bounty list (green once it is on it).
	 */
	private void box(GuiGraphicsExtractor g, List<Slot> s, int j, int y, int mx, int my) {
		Slot slot = s.get(j);
		if (slot == null) {
			Ui.panel(g, RX + 4, y, RW - 8, BOX_H, 6, Ui.GHOST, Ui.CARD_EDGE);
			Ui.text(g, Ui.t(NAMES[j], Ui.SMALL), RX + 40, y + 4, Ui.HINT);
			Ui.text(g, Ui.t("not in the set", Ui.SMALL), RX + 44, y + 17, Ui.HINT);
			return;
		}
		Piece p = slot.piece();
		boolean wanted = p == null && Bounty.get(type, BOUNTY, Catalog.SLOTS.get(j), slot.want()) != null, over = inBox(mx, my, y);
		int edge = p != null ? Ui.CARD_EDGE : wanted ? Ui.GOOD_EDGE : Ui.BAD;
		Ui.panel(g, RX + 4, y, RW - 8, BOX_H, 6, Ui.GHOST, edge);
		Ui.item(g, Ui.leather(j, slot.hex()), RX + 9, y + 3.5f, 1.75f);
		Ui.text(g, Ui.t(NAMES[j], Ui.SMALL), RX + 40, y + 4, Ui.DIM);
		int above = j - 1;
		while (above >= 0 && s.get(above) == null) above--;
		if (above >= 0) {
			// The step from the piece above (the fade reads from the helmet down); on Smart fade, green within the range.
			double d = ColorMath.deltaE(s.get(above).hex(), slot.hex());
			boolean in = d >= Math.min(lo, hi) - 0.005 && d <= Math.max(lo, hi) + 0.005;
			Ui.textRight(g, Ui.t("Δ " + SetsScreen.format(Math.round(d * 10) / 10.0), Ui.SMALL), RX + RW - 10, y + 4, !smartTab ? Ui.SOFT : in ? Ui.GOOD_TEXT : Ui.WARN);
		}
		Ui.text(g, Ui.t("#" + slot.hex(), Ui.BOLD), RX + 40, y + 14, Ui.TEXT);
		String line;
		int color;
		if (p != null) {
			// Custom: how far the piece is from the colour its slot wants.
			double off = ColorMath.deltaE(slot.want(), p.hex());
			line = smartTab || off < 0.05 ? "owned" : "owned · ΔE " + SetsScreen.format(Math.round(off * 10) / 10.0);
			color = Ui.GOOD_TEXT;
		} else {
			line = wanted ? "in Bounty list" : "not owned";
			color = wanted ? Ui.GOOD_TEXT : Ui.BAD_TEXT;
		}
		Ui.text(g, Ui.fit(line, Ui.SMALL, RW - 50), RX + 40, y + 24, color);
		if (p == null && over) {
			// Over a missing piece: "+" to add it, "−" to take it off.
			Ui.round(g, RX + 40, y + 2, RW - 46, BOX_H - 4, 5, wanted ? Ui.GOOD_BG : Ui.BAD_BG);
			int c = wanted ? Ui.GOOD_TEXT : Ui.BAD_TEXT;
			Ui.round(g, RX + 46, y + 20, 9, 2, 0, c);
			if (!wanted) Ui.round(g, RX + 49.5f, y + 16.5f, 2, 9, 0, c);
			Ui.text(g, Ui.fit(wanted ? "Remove from Bounty list" : "Add to Bounty list", Ui.SMALL, RW - 68), RX + 60, y + 18, c);
		}
	}

	private static boolean inFigure(double x, double y) {
		return Minecraft.getInstance().level != null && x >= RX + 4 && x < RX + RW - 4 && y >= BOX_Y && y < BOX_Y + 4 * BOX_STEP - 4;
	}

	private static boolean inBox(double mx, double my, int y) {
		return mx >= RX + 4 && mx < RX + RW - 4 && my >= y && my < y + BOX_H;
	}

	private int first() {
		return mosaicRow * COLS;
	}

	private int last() {
		return Math.min(mosaic.size(), (mosaicRow + ROWS) * COLS);
	}

	private float cx(int i) {
		return X0 + (i % COLS) * HX + (i / COLS % 2) * HX / 2;
	}

	private float cy(int i) {
		return Y0 + (i / COLS - mosaicRow) * HY;
	}

	private int cellAt(double x, double y) {
		if (smartTab || custom[at]) return -1;
		for (int i = first(); i < last(); i++) if (Ui.inHexagon(x, y, cx(i), cy(i), R)) return i;
		return -1;
	}

	private int chipAt(double x, double y) {
		if (smartTab || custom[at] || y < TOP + 22 || y >= TOP + 36) return -1;
		int f = (int) Math.floor((x - MX - 10) / CHIP);
		return f >= 0 && f < FadePlan.FAMILIES.length && x - MX - 10 - f * CHIP < CHIP - 2 ? f : -1;
	}

	/** On the wheel: hue and saturation; on the bar: lightness. 1 wheel, 2 bar, 0 neither. */
	private int pick(double x, double y, int what) {
		if (what == 0) what = Math.hypot(x - WX, y - WY) <= WR ? 1 : x >= SX - 3 && x < SX + SW + 3 && y >= WY - WR && y <= WY + WR ? 2 : 0;
		if (what == 1) {
			hue = (Math.toDegrees(Math.atan2(-(y - WY), x - WX)) + 360) % 360;
			sat = Math.min(1, Math.hypot(x - WX, y - WY) / WR);
		} else if (what == 2) light = Math.clamp(1 - (y - (WY - WR)) / (2.0 * WR), 0, 1);
		if (what != 0) {
			colours[at] = wheelHex();
			syncing = true;
			hexBox.setValue(colours[at]);
			syncing = false;
			refresh(false);
		}
		return what;
	}

	@Override
	protected boolean dragged(double x, double y) {
		if (dragging == 7) {
			Figure.turn(x - dragX);
			dragX = x;
			return true;
		}
		if (dragging >= 3) return slide(x, y, dragging) != 0;
		return !smartTab && custom[at] && dragging != 0 && pick(x, y, dragging) != 0;
	}

	/** The kind or the tags changed: the pools again (their menu stays open). */
	@Override
	protected void changed() {
		if (!dirty) return;
		dirty = false;
		smartAt = listTop = 0;
		rebuildWidgets();
	}

	@Override
	protected boolean clicked(double x, double y) {
		if (view3d && inFigure(x, y)) {
			// Dragging the figure turns it.
			dragging = 7;
			dragX = x;
			return true;
		}
		dragging = slide(x, y, 0);
		if (dragging != 0) return true;
		// A missing piece of the fade shown: on the Bounty list, or off it.
		List<Slot> shown = shown();
		for (int j = 0; j < shown.size(); j++) {
			if (view3d || shown.get(j) == null || shown.get(j).piece() != null || !inBox(x, y, BOX_Y + j * BOX_STEP)) continue;
			String slot = Catalog.SLOTS.get(j), want = shown.get(j).want();
			Bounty.Entry e = Bounty.get(type, BOUNTY, slot, want);
			if (e != null) Bounty.remove(e);
			else if (type.tiers()) {
				// The one tier the max ΔE reaches (T2 at 5), not all three.
				Tier t = Grade.tier(ColorViewer.config.builderMaxDe, Grade.LIMITS);
				Bounty.toggle(type, BOUNTY, slot, Bounty.SEYMOUR_BY_SLOT.get(slot), want, t == Tier.PERFECT ? Tier.T0 : t == Tier.T3 ? Tier.T2 : t);
			} else Bounty.toggleAny(type, BOUNTY, slot, type.label + " " + NAMES[j], want); // no tiers beyond Seymour
			return true;
		}
		if (smartTab) {
			List<Integer> range = bucketRange();
			for (int i = 0; i < range.size(); i++) {
				if (x >= LX + 5 && x < LX + LW - 5 && y >= bucketY(i) && y < bucketY(i) + (i == 0 ? 19 : bucketH())) {
					bucket = range.get(i);
					smartAt = listTop = 0;
					refresh(true);
					return true;
				}
			}
			int i = listTop + (int) Math.floor((y - LIST_Y) / ROW);
			if (x >= MX + 4 && x < MX + MW - 4 && y >= LIST_Y && i < Math.min(listed.size(), listTop + listRows())) {
				smartAt = i;
				savedAs = null;
				return true;
			}
			return false;
		}
		for (int j = 0; j < 4; j++) {
			int py = PIECE_Y + j * PIECE_STEP;
			if (x < LX + 4 || x >= LX + LW - 4 || y < py || y >= py + PIECE_H) continue;
			// A piece: its box takes it out of the set (two stay), × clears its colour, elsewhere it is picked (and in the set).
			if (slotsOn[j] && x < LX + 20) slotsOn[j] = setSlots().size() <= 2;
			else if (slotsOn[j] && colours[j] != null && x >= LX + LW - 20 && y < py + 15) colours[j] = null;
			else {
				slotsOn[j] = true;
				at = j;
			}
			mosaicRow = 0;
			rebuildWidgets(); // its own picker: owned or on the wheel
			return true;
		}
		if (custom[at] && type.palette() != null) {
			// A colour of the palette; the one it has again: cleared.
			int i = paletteAt(x, y);
			if (i < 0) return false;
			colours[at] = type.palette().get(i).equals(colours[at]) ? null : type.palette().get(i);
			refresh(false);
			return true;
		}
		if (custom[at]) return (dragging = pick(x, y, 0)) != 0;
		int f = chipAt(x, y);
		if (f >= 0) {
			family = f;
			mosaicRow = 0;
			refresh(true);
			return true;
		}
		int i = cellAt(x, y);
		if (i >= 0) {
			// One of your hexes; the one it has again: cleared.
			colours[at] = mosaic.get(i).hex().equals(colours[at]) ? null : mosaic.get(i).hex();
			refresh(false);
			return true;
		}
		return false;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		int d = (int) -Math.signum(amount);
		if (smartTab && x >= MX && x < MX + MW) listTop = Math.clamp(listTop + d * 3, 0, Math.max(0, listed.size() - listRows()));
		else if (!smartTab && !custom[at] && x >= MX && x < MX + MW) mosaicRow = Math.clamp(mosaicRow + d * 2, 0, maxRow());
		else return false;
		return true;
	}
}
