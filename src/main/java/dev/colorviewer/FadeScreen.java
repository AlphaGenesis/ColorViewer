package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.FadePlan;
import dev.colorviewer.core.FadePlan.Slot;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.ListMatch;
import dev.colorviewer.core.Piece;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
 * The fade builder, in two tabs, on one rule (FadePlan): a straight line from the set's first colour to its last, each
 * piece between the one of yours closest to it, within the footer's max ΔE. Custom: a colour per piece (left: the piece
 * being picked, ticked when the set has it, × clears its colour), each one of your own (hexagons: your hexes of that
 * piece, a green check and outline when it makes a fade whose pieces you all own, with the other end when it is picked,
 * else with any of your hexes for it; a red cross when it makes none; the family chips: how many such fades) or any on
 * the wheel; the set's first and last pieces need one, those between without one are worked out in equal steps. The
 * right shows the four pieces, yours outlined as usual, the missing ones in red with a "+" that puts them on the Bounty
 * list. Smart fade: every fade whose pieces you all own, exactly those Custom checks, lighter or darker from the helmet
 * down (either by default), counted by their largest step on the left.
 *
 * <p>Above, the kind of armour (Seymour, Exotic, Crystal…; those you have pieces of): its pieces, and only the colours it
 * comes in (Crystal's, Fairy's…: their palette instead of the wheel, the colours between snapped to it). Seymour: the tags
 * of your pieces it may use. Import list: someone's export pasted, its pieces taken instead of yours or with them (both
 * tabs, in blue). Under the preview: save (the fade in that kind's Custom sets, with the pieces you own, the others
 * waiting on the Wanted list: one of theirs in its very hex, to buy it), copy ("/armor hexes: …", helmet to boots), highlight.
 */
final class FadeScreen extends PanelScreen {
	private static final String[] NAMES = {"Helmet", "Chestplate", "Leggings", "Boots"};
	/** Panels: left, middle, right (the preview); all from y 60 to 270. */
	private static final int LX = 8, LW = 110, MX = 124, MW = 258, RX = 388, RW = 174, TOP = PanelScreen.TOP, BOTTOM = 264;
	/** Mosaic: hexagon circumradius, columns, rows shown, centre of the first, steps between centres (odd rows half a step right). */
	private static final float R = 16, HX = R * (float) Math.sqrt(3), HY = R * 1.5f;
	private static final int COLS = 8, ROWS = 6;
	private static final float X0 = MX + (MW - (COLS + 0.5f) * HX) / 2 + HX / 2, Y0 = TOP + 40 + R;
	/** Colour wheel: centre and radius; the lightness bar right of it; the swatch and hex field right of that. */
	private static final int WR = 72, WX = MX + 14 + WR, WY = (TOP + 22 + BOTTOM - 8) / 2, SX = MX + 170, SW = 10, CX = MX + 190, CW = 58,
		HEX_Y = WY - WR + 64;
	/** Smart fade list rows (the hexes, the steps under them); the buckets of the left: fades by their largest step, rounded up, 1 to 10. */
	private static final int ROW = 20, LIST_Y = TOP + 41;
	/** Custom, left: a row per piece, from PIECE_Y, PIECE_H high every PIECE_STEP. */
	private static final int PIECE_Y = TOP + 20, PIECE_H = 36, PIECE_STEP = 39;

	static boolean smartTab;
	/** Custom: the piece being picked (0 the helmet … 3 the boots), each piece's colour (null: none), and whether it is picked on the wheel. */
	static int at;
	static final String[] colours = new String[4];
	static final boolean[] custom = new boolean[4];
	/** The family of the hexagons shown; Smart fade's direction: 1 lighter towards the boots, -1 darker, 0 either. */
	static int family, dir;
	static double hue = 0, sat = 0.7, light = 0.4;
	/** Smart fade: the bucket shown (0: all), the family of the first piece shown (-1: all) and the fade chosen in them. */
	static int bucket, shade = -1, smartAt;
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
	/** The pieces of someone's list, pasted, and whose the fades are made of: 0 yours, 1 theirs, 2 both. Kept while the game runs. */
	static List<Piece> theirs = List.of();
	static int whose;
	private static final String[] WHOSE = {"My pieces", "Their list", "Both lists"}, OF = {"your own pieces", "their pieces", "both lists"},
		IN = {"your collection", "their list", "either list"}, HEXES = {"Owned hex", "Their hex", "Both lists"};
	/** A menu changed the kind, the tags or the list: the pools are made again once the click is done. */
	private boolean dirty;
	/** The preview as a 3D figure (your skin in the four pieces) instead of the slots, turned by dragging it. */
	static boolean view3d;
	private double dragX;
	/** The cards' icons, and the pieces of their list. */
	private static final int BLUE = 0xFF5AC8FA;
	/** The custom fade just saved (its name may still be changed), until another one is shown. */
	private static String savedAs;
	/** The name given to the fade shown, under it ("": its colours' when saved). */
	private static String fadeName = "";
	private EditBox nameBox;
	private TextButton dice;
	/** Footer: the tier toggles, right of the max ΔE; a palette's swatches per row. */
	private static final int TIER_X = 300, PAL_COLS = (MW - 20) / 26, CHIP = (MW - 20) / 7;

	/** Custom: the kind's free pieces of the tiers ticked; Smart fade: all of them. */
	private List<Piece> pool = List.of(), allPool = List.of();
	/** Your pieces of the pool, one per hex and slot: where the fades find theirs. */
	private FadePlan.Owned owned = new FadePlan.Owned(List.of());
	/** Custom: your hexes of the piece picked in the family, dark to light (one piece per hex), and the fades each makes whose pieces you all own (-1: unknown, no end picked). */
	private List<Piece> mosaic = List.of();
	private int[] combos = new int[0];
	/** Per family: those fades, on Smart fade those starting in it (the chips, in green when there are some); whether any is known. */
	private final long[] combosPerFamily = new long[FadePlan.FAMILIES.length];
	private boolean known;
	private int mosaicRow, listTop, dragging;
	/** The fade on the right, both tabs (null: none); once saved it stays there, while the lists are already without its pieces. */
	private List<Slot> fade;
	/** Smart fade: every fade found, and those of the bucket. */
	private List<FadePlan.Found> found = List.of(), listed = List.of();
	/** The preview's slots box: their step and height; the fade's name, then save, Copy and Highlight under them; when it last copied. */
	private static final int NAME_Y = TOP + 20, BOX_STEP = 39, BOX_H = 37, BOX_Y = TOP + 42, BTN_Y = BOX_Y + 4 * BOX_STEP;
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

	/** The last Smart fade searches, by what they depend on: the sidebar's (all your Seymour pieces) and this screen's are both kept. */
	private static final Map<Object, List<FadePlan.Found>> SMART = new LinkedHashMap<>(8, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Object, List<FadePlan.Found>> e) {
			return size() > 4;
		}
	};

	/** Every Seymour fade whose pieces of this pool you all own (the sidebar's count). */
	static List<FadePlan.Found> smart(List<Piece> pool) {
		return smart(pool, Db.SEYMOUR);
	}

	/** Every fade of this kind whose pieces of this pool you all own: the set's slots, the max ΔE, the direction; kept until one changes. */
	static List<FadePlan.Found> smart(List<Piece> pool, Db kind) {
		double maxDe = ColorViewer.config.builderMaxDe;
		List<String> slots = setSlots();
		return SMART.computeIfAbsent(List.of(pool.hashCode(), maxDe, slots, dir, kind, ColorMath.ciede2000), k -> FadePlan.smart(new FadePlan.Owned(pool), slots, maxDe, kind::snap, dir));
	}

	@Override
	protected void build() {
		if (!types().contains(type)) type = Db.SEYMOUR;
		// Again on coming back: the collection may have changed meanwhile. Yours first: of two with the same hex, yours is used.
		// Seymour: only the pieces with a tag ticked.
		allPool = Stream.concat(whose == 1 ? Stream.empty() : SetsScreen.pool(type, null).stream(), whose == 0 ? Stream.empty() : offered())
			.filter(p -> !type.tiers() || allowed(p)).toList();
		pool = allPool;
		owned = new FadePlan.Owned(pool);
		int x = 14;
		for (String t : new String[] {"Custom", "Smart fade"}) {
			boolean smart = t.equals("Smart fade");
			// Smart fade counts the fades your pieces make: "Smart fade (12)", "(99+)" past 99.
			int w = smart ? Math.max(108, Ui.width(Ui.t(t + " (99+)", Ui.BODY)) + 28) : 65;
			addRenderableWidget(new TextButton(x, TOOL_Y, w, 20, () -> {
				int n = smart ? smart(allPool, type).size() : 0;
				return n == 0 ? t : t + " (" + count(n) + ")";
			}, Look.TAB, () -> smartTab == smart, () -> {
				smartTab = smart;
				fadeName = "";
				rebuildWidgets();
			}).icon(smart ? "sparkle" : null, 0));
			x += w + 4;
		}
		// The toolbar's right: (Seymour) the tags of the pieces used, the kind of armour, then whose pieces.
		int kx = RIGHT - 108 - 6 - 104;
		Dropdown kind = drop(new Dropdown(kx, TOOL_Y, 104, null, () -> type.label, false)).width(150);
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
			Dropdown tag = drop(new Dropdown(kx - 6 - 96, TOOL_Y, 96, "filter",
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
		Dropdown list = drop(new Dropdown(RIGHT - 108, TOOL_Y, 108, "copy", () -> theirs.isEmpty() ? "Import list" : WHOSE[whose], true)).width(170)
			.action("Paste their list", "Copy their export first", this::paste);
		if (!theirs.isEmpty()) {
			list.head("Make fades with");
			for (int i = 0; i < WHOSE.length; i++) {
				int w = i;
				list.radio(WHOSE[w], w == 1 ? pieces(theirs.size()) : null, () -> whose == w, () -> {
					whose = w;
					dirty = true;
				});
			}
		}
		if (!slotsOn[at]) at = Catalog.SLOTS.indexOf(setSlots().getFirst());
		if (!smartTab) {
			x = MX + MW - 8;
			for (boolean c : new boolean[] {true, false}) {
				String t = !c ? HEXES[whose] : type.palette() == null ? "Custom hex" : "All hexes";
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
					if (syncing || !s.matches("[0-9A-Fa-fxX]{6}")) return;
					colours[at] = s.toUpperCase(Locale.ROOT);
					if (colours[at].contains("X")) {
						// A pattern (0x0x0x): the piece closest to it within the max ΔE, else only its shade on the wheel.
						Piece p = owned.matching(s, Catalog.SLOTS.get(at), ColorViewer.config.builderMaxDe);
						colours[at] = p != null ? p.hex() : FadePlan.middle(s);
						toast(p != null ? "Closest piece: #" + p.hex() : "No piece within " + SetsScreen.format(ColorViewer.config.builderMaxDe) + " ΔE: only the shade");
					}
					fromHex(colours[at]);
					refresh(false);
				});
			}
		}
		// Smart fade, right of the max ΔE: the directions shown, both at first; one click turns one off, or back on (one stays).
		x = DIR_X + 8;
		for (int d : smartTab ? new int[] {1, -1} : new int[0]) {
			String t = d == 1 ? "Dark → Bright" : "Bright → Dark";
			int w = (DIR_W - 21) / 2;
			addRenderableWidget(new TextButton(x, FOOT_Y + 24, w, 22, t, Look.TAB, () -> dir == 0 || dir == d, () -> {
				dir = dir == 0 ? -d : dir == -d ? 0 : dir;
				bucket = smartAt = listTop = 0;
				refresh(true);
			}).icon(d == 1 ? "sun" : "moon", 0));
			x += w + 5;
		}
		// The preview's view, top right: the slots, or a 3D figure (in a world only: it is drawn as an entity).
		if (Minecraft.getInstance().level != null) addRenderableWidget(new TextButton(RX + RW - 30, TOP + 5, 24, 14, () -> view3d ? "2D" : "3D", Look.GHOST, null, () -> view3d = !view3d));
		// Over the fade shown: its name, and the dice: another one from its colours. Once saved, both rename the set.
		nameBox = field(RX + 12, NAME_Y + 5, RW - 40, 48, fadeName, s -> {
			fadeName = s.strip();
			if (savedAs != null && !fadeName.equals(savedAs) && SetsScreen.rename(type, savedAs, fadeName)) savedAs = fadeName;
		});
		dice = addRenderableWidget(new TextButton(RX + RW - 24, NAME_Y + 1, 16, 16, "", Look.GHOST, null,
			() -> SetsScreen.roll(type, nameBox, shown().stream().map(s -> s == null ? null : s.hex()).toList())).icon("dice", 0));
		// Then save it (the icon, yellow; green once saved), clear the colours picked (Custom), copy its command, outline its pieces in your containers.
		int by = BTN_Y;
		addRenderableWidget(new TextButton(RX + 8, by, 20, 20, "", Look.GHOST, null, this::save).icon("save", () -> savedAs != null ? Ui.GOOD : Ui.GOLD));
		x = RX + 32;
		if (!smartTab) {
			addRenderableWidget(new TextButton(x, by, 20, 20, "", Look.GHOST, null, () -> {
				java.util.Arrays.fill(colours, null);
				fadeName = "";
				mosaicRow = 0;
				rebuildWidgets();
			}).icon("trash", () -> java.util.Arrays.stream(colours).allMatch(Objects::isNull) ? Ui.HINT : Ui.BAD_TEXT));
			x += 24;
		}
		addRenderableWidget(new TextButton(x, by, 55, 20, () -> System.currentTimeMillis() - copiedAt < 2000 ? "Copied" : "Copy", Look.GHOST, null, this::copyCommand)
			.icon("copy", 0));
		addRenderableWidget(new TextButton(x + 59, by, RX + RW - 8 - x - 59, 20, "Highlight", Look.GHOST, null,
			() -> Highlight.show(shown().stream().filter(Objects::nonNull).map(Slot::piece).filter(p -> p != null && !isTheirs(p)).toList())));
		refresh(true);
	}

		/** The list in the clipboard: the fades are made of its pieces from now on, until the menu says otherwise. */
		private void paste() {
			List<Piece> read = ListMatch.pieces(minecraft.keyboardHandler.getClipboard());
			toast(read.isEmpty() ? "No piece read: each line needs a piece and its hex" : "Their list: " + pieces(read.size()));
			if (read.isEmpty()) return;
			theirs = read;
			whose = 1;
			dirty = true;
		}

		private static String pieces(long n) {
			return n + (n == 1 ? " piece" : " pieces");
		}

		private static boolean isTheirs(Piece p) {
			return p.uuid().isEmpty();
		}

		/** Their pieces of this kind (or of a kind their list does not say), but those a saved fade already waits for: each is sold once. */
		static Stream<Piece> offered() {
			Set<String> asked = SavedSets.holes().stream().filter(h -> h.set().db() == type && SetsScreen.CUSTOM.equals(h.set().category()))
				.map(h -> h.slot() + h.hex()).collect(Collectors.toSet());
			return theirs.stream().filter(p -> (p.kind() == null || type.kinds.contains(p.kind())) && !asked.contains(p.slot() + p.hex()));
		}

		/** The kinds a fade can be made of: those you, or their list, have pieces of, but Bleached (no colour). */
		private static List<Db> types() {
			List<Db> yours = SetsScreen.dbs();
			return java.util.Arrays.stream(Db.values()).filter(d -> d != Db.BLEACHED && (yours.contains(d) || theirs.stream().anyMatch(p -> d.kinds.contains(p.kind())))).toList();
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

		/** The fade of these colours (one per slot, null for none) over the set's slots (see FadePlan.fade); null until its first and last pieces have one. */
		private List<Slot> fadeOf(String[] c) {
			return FadePlan.fade(c, setSlots(), ColorViewer.config.builderMaxDe, owned, type::snap);
		}

		private static final Map<String, String> TIER_OF = new java.util.HashMap<>();

		/** A Seymour piece's tier: PERFECT, T0… (none close: T3), worked out once per hex. */
		private static String tier(Piece p) {
			return TIER_OF.computeIfAbsent((ColorViewer.config.fades ? "" : "-") + (ColorMath.ciede2000 ? "+" : "") + p.hex(), k -> {
				Grade g = p.hex().length() != 6 ? null
					: Grade.of(p.hex(), ColorViewer.catalog.targets(), Grade.LIMITS, t -> t.source() == dev.colorviewer.core.Target.Source.FADE && !ColorViewer.config.fades);
				return g == null ? "T3" : g.tier().name();
			});
		}

		/** A piece the fades may use: no tag ticked (all of them), or its tier, its pattern or its word is ticked. */
		private static boolean allowed(Piece p) {
			if (tags.isEmpty() || tags.contains(tier(p))) return true;
			String pattern = dev.colorviewer.core.HexPattern.pattern(p.hex());
			var w = p.hex().length() == 6 ? dev.colorviewer.core.HexPattern.word(p.hex()) : null;
			// A word with digits for letters, whole, or inside (BEEF, CAFE…).
			return pattern != null && tags.contains(pattern) || w != null && tags.contains(w.fake() ? "Fake word" : w.word().length() == 6 ? "Word" : "Has a word");
		}

		/** Keeps the fade shown in its kind's Custom sets, saved with the pieces you own: the others wait on the Wanted list, one of theirs in its own hex. */
		private void save() {
			List<Slot> shown = shown();
			if (shown.isEmpty() || savedAs != null) return;
			Map<String, String> slots = new LinkedHashMap<>();
			List<dev.colorviewer.core.SetBuilder.Pick> picks = new ArrayList<>();
			for (int j = 0; j < 4; j++) {
				Slot s = shown.get(j);
				if (s == null) continue;
				Piece yours = s.piece() == null || isTheirs(s.piece()) ? null : s.piece();
				slots.put(Catalog.SLOTS.get(j), yours == null ? s.hex() : s.want());
				picks.add(new dev.colorviewer.core.SetBuilder.Pick(Catalog.SLOTS.get(j), yours, yours == null ? Double.NaN : ColorMath.deltaE(yours.hex(), s.want())));
			}
			String base = !fadeName.isEmpty() ? fadeName : "Fade " + type.colourName(slots.values().iterator().next()) + " → " + type.colourName(slots.values().stream().reduce((a, b) -> b).orElseThrow()), name = base;
			for (int k = 2; SetsScreen.taken(type, name); k++) name = base + " " + k;
			ColorViewer.config.custom.add(new Config.Custom(type, name, slots));
			SavedSets.save(type, SetsScreen.CUSTOM, new dev.colorviewer.core.Catalog.ArmorSet(name, SetsScreen.CUSTOM, slots), name, picks, k -> k.piece() != null);
			rebuildWidgets(); // its pieces are taken: no other fade is made with them
			fade = shown;
			smartAt = -1;
			savedAs = name;
			nameBox.setValue(name);
			nameBox.moveCursorToStart(false); // a long name shows from its start
			long missing = picks.stream().filter(p -> p.piece() == null).count();
			toast(missing == 0 ? "Saved" : "Saved. " + pieces(missing) + " to find in List › Missing");
		}

	/** Another fade than the one saved is shown from now on: without a name. */
	private void unsaved() {
		if (savedAs == null) return;
		savedAs = null;
		nameBox.setValue("");
	}

	/** Footer: the max ΔE (SetsScreen.maxDe, both tabs) at MAX_X, its track SL_W wide; Smart fade's direction card from DIR_X. */
	private static final int SL_W = 200, MAX_X = 18;
	private static final int FOOT_Y = 272, FOOT_H = 52, DIR_X = 314, DIR_W = RX + RW - DIR_X;

	/** Clicking ({@code which} 0) or dragging (5) on the max ΔE slider sets it under the mouse, by tenths. Returns 5, 0 if not on it. */
	private int slide(double x, double y, int which) {
		if (which == 0 && (x < MAX_X + 64 || x > MAX_X + 70 + SL_W + 6 || y < ph - 43 || y > ph - 23)) return 0;
		if (SetsScreen.setMaxDe(x, MAX_X)) {
			smartAt = listTop = 0;
			refresh(true);
		}
		return 5;
	}

	/** The fade shown and, with {@code all}, the mosaic's counts or the smart search too. */
	private void refresh(boolean all) {
		unsaved();
		if (smartTab) {
			if (!all) return;
			found = found();
			java.util.Arrays.fill(combosPerFamily, 0);
			known = true;
			for (FadePlan.Found f : found) if (bucket == 0 || bucketOf(f) == bucket) combosPerFamily[familyOf(f)]++;
			listed = found.stream().filter(f -> (bucket == 0 || bucketOf(f) == bucket) && (shade < 0 || familyOf(f) == shade)).toList();
			smartAt = Math.clamp(smartAt, 0, Math.max(0, listed.size() - 1));
			listTop = Math.clamp(listTop, 0, Math.max(0, listed.size() - listRows()));
			List<Slot> was = fade;
			fade = listed.isEmpty() ? null : listed.get(smartAt).slots();
			if (!Objects.equals(was, fade)) nameBox.setValue(""); // another fade: not its name
			return;
		}
		if (all && !custom[at]) {
			// Every hex of the piece (dark to light) with the fades it makes whose pieces you all own, added up per family for the chips.
			java.util.Arrays.fill(perFamily, 0);
			java.util.Arrays.fill(combosPerFamily, 0);
			known = false;
			List<String> slots = setSlots();
			double maxDe = ColorViewer.config.builderMaxDe;
			List<Piece> cells = new ArrayList<>();
			List<Integer> made = new ArrayList<>();
			for (Piece p : owned.of(Catalog.SLOTS.get(at))) {
				String[] with = colours.clone();
				with[at] = p.hex();
				int f = FadePlan.family(p.hex()), n = FadePlan.combos(with, slots, maxDe, owned, type::snap);
				perFamily[f]++;
				if (n >= 0) {
					known = true;
					combosPerFamily[f] += n;
				}
				if (f != family) continue;
				cells.add(p);
				made.add(n);
			}
			mosaic = List.copyOf(cells);
			combos = made.stream().mapToInt(Integer::intValue).toArray();
			mosaicRow = Math.clamp(mosaicRow, 0, maxRow());
		}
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
		return fade == null ? List.of() : fade;
	}

	/** The Smart fade list: every fade whose pieces you all own, in the direction, the closest to their line first. */
	private List<FadePlan.Found> found() {
		return smart(allPool, type);
	}

	/** "/armor hexes: DF2203 D8422F CF5850 C26A71", helmet to boots: your piece's hex, else the colour shown to find. */
	private void copyCommand() {
		String hexes = shown().stream().filter(Objects::nonNull).map(Slot::hex).collect(java.util.stream.Collectors.joining(" "));
		if (hexes.isEmpty()) return;
		minecraft.keyboardHandler.setClipboard("/armor hexes: " + hexes);
		copiedAt = System.currentTimeMillis();
	}

	/** The buckets' upper ends: ≤ 2, 2 – 4 … 15 – 20, then > 20 (the last bucket). */
	private static final int[] EDGES = {2, 4, 6, 8, 10, 15, 20};

	/** A fade's bucket, 1 to EDGES.length + 1, by its largest step. */
	private static int bucketOf(FadePlan.Found f) {
		for (int b = 0; b < EDGES.length; b++) if (f.hi() <= EDGES[b]) return b + 1;
		return EDGES.length + 1;
	}

	/** A fade's family: its first piece's, as on Custom when you pick that piece. */
	private static int familyOf(FadePlan.Found f) {
		return FadePlan.family(f.slots().stream().filter(Objects::nonNull).findFirst().orElseThrow().hex());
	}

	/** A count that fits a chip or a hexagon: "99+" past 99. */
	private static String count(long n) {
		return n > 99 ? "99+" : String.valueOf(n);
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
		if (mx >= RX + 8 && mx < RX + 28 && my >= BTN_Y && my < BTN_Y + 20) Ui.hover = savedAs != null ? "Saved" : "Save set";
		else if (!smartTab && mx >= RX + 32 && mx < RX + 52 && my >= BTN_Y && my < BTN_Y + 20) Ui.hover = "Clear every colour picked";
		// Footer, both tabs: how far a piece may be from the colour its slot wants (Smart fade finds what Custom would make).
		Ui.panel(g, 8, FOOT_Y, 300, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
		SetsScreen.maxDe(g, MAX_X, FOOT_Y + 14, mx, my, dragging == 5, type.tiers());
		if (!smartTab) return;
		// Smart fade: the directions shown, read from the set's first piece to its last.
		Ui.panel(g, DIR_X, FOOT_Y, DIR_W, FOOT_H, 14, Ui.CARD, Ui.CARD_EDGE);
		Component dirLabel = Ui.t("DIRECTION", Ui.BODY);
		Ui.text(g, dirLabel, DIR_X + 8, FOOT_Y + 8, Ui.TEXT);
		Ui.text(g, Ui.t(NAMES[endSlot(0)].toLowerCase(Locale.ROOT) + " → " + NAMES[endSlot(1)].toLowerCase(Locale.ROOT), Ui.SMALL), DIR_X + 13 + Ui.width(dirLabel), FOOT_Y + 8, Ui.MUTED);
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

	/** The family chips: a dot in its colour, how many fades whose pieces you all own it makes (green when some); on: the one chosen. */
	private void chips(GuiGraphicsExtractor g, int mx, int my, int on) {
		int chip = chipAt(mx, my);
		for (int f = 0; f < FadePlan.FAMILIES.length; f++) {
			int x = MX + 10 + f * CHIP, y = TOP + 22;
			boolean good = known && combosPerFamily[f] > 0;
			if (f == on) Ui.panel(g, x, y, CHIP - 2, 14, 4, Ui.ACCENT_SOFT, Ui.ACCENT_EDGE);
			else Ui.panel(g, x, y, CHIP - 2, 14, 4, f == chip ? Ui.GHOST_HOVER : Ui.GHOST, good ? Ui.GOOD_EDGE : Ui.FIELD_EDGE);
			Ui.circle(g, x + 6, y + 7, 3, f == FadePlan.GREYS ? 0xFF9A9A9A : 0xFF000000 | FadePlan.rgb(FadePlan.HUES[f], 0.75, 0.55));
			Ui.text(g, Ui.t(known ? count(combosPerFamily[f]) : "–", Ui.BODY), x + 12, y + 3, good ? Ui.GOOD : f == on ? Ui.ACCENT : Ui.SOFT);
		}
	}

	/** Custom, owned hex: the family chips, and your hexes in hexagons, each with how many fades you own whole it makes (green, outlined; a red 0 for none). */
	private void mosaic(GuiGraphicsExtractor g, int mx, int my) {
		int hover = cellAt(mx, my), chip = chipAt(mx, my);
		String head = hover >= 0 ? "#" + mosaic.get(hover).hex() + (combos[hover] >= 0 ? " · " + combos[hover] : "")
			: chip >= 0 ? FadePlan.FAMILIES[chip] + " · " + (known ? combosPerFamily[chip] : perFamily[chip] + " hex")
			: NAMES[at].toUpperCase(Locale.ROOT);
		Ui.text(g, Ui.fit(head, Ui.LABEL, 128), MX + 10, TOP + 8, hover >= 0 || chip >= 0 ? Ui.SOFT : Ui.DIM);
		chips(g, mx, my, family);
		if (mosaic.isEmpty()) {
			int n = Ui.wrap(g, "No " + FadePlan.FAMILIES[family].toLowerCase(Locale.ROOT) + " " + type.label + " " + NAMES[at].toLowerCase(Locale.ROOT)
				+ " in " + IN[whose] + ".", Ui.SMALL, MX + MW / 2f, TOP + 110, MW - 24, Ui.MUTED);
			Ui.wrap(g, (whose == 1 ? "Pick" : "Scan your chests, or pick") + " a custom hex.", Ui.SMALL, MX + MW / 2f, TOP + 112 + n * 10, MW - 24, Ui.DIM);
			return;
		}
		// Outlines first, the size of the tiling so neighbours' outlines touch, then every cell over them.
		for (int i = first(); i < last(); i++) {
			float cx = cx(i), cy = cy(i);
			if (mosaic.get(i).hex().equals(colours[at])) Ui.hexagon(g, cx, cy, R, Ui.ACCENT);
			else if (combos[i] > 0) Ui.hexagon(g, cx, cy, R, Ui.GOOD); // a fade you own whole
			else if (i == hover) Ui.hexagon(g, cx, cy, R, Ui.SOFT);
		}
		for (int i = first(); i < last(); i++) {
			float cx = cx(i), cy = cy(i);
			Ui.hexagon(g, cx, cy, R - 2, 0xFF000000 | Integer.parseInt(mosaic.get(i).hex(), 16));
			if (whose == 2 && isTheirs(mosaic.get(i))) {
				Ui.circle(g, cx, cy + 9.5f, 3, 0xFF000000); // edged, to show on any colour
				Ui.circle(g, cx, cy + 9.5f, 2, BLUE);
			}
			if (combos[i] < 0) continue; // no end picked yet: nothing to tell
			// On a dark pill, so the number reads on any colour.
			Component n = Ui.t(count(combos[i]), Ui.BODY);
			float w = Math.max(13, Ui.width(n) + 5);
			Ui.round(g, cx - w / 2, cy - 6.5f, w, 13, 6, Ui.alpha(0xFF000000, 0.62f));
			Ui.textMiddle(g, n, cx, cy, combos[i] > 0 ? Ui.GOOD : Ui.BAD);
		}
		Ui.scrollbar(g, MX + MW - 8, TOP + 40, ROWS * HY + R / 2, mosaicRow, ROWS, (mosaic.size() + COLS - 1) / COLS,
			v -> mosaicRow = (v + 1) / 2 * 2); // by two rows, as the wheel
		String hint = !known ? "Pick the " + NAMES[endSlot(0)].toLowerCase(Locale.ROOT) + " or " + NAMES[endSlot(1)].toLowerCase(Locale.ROOT) + " colour first"
			: "Number: fades with " + OF[whose] + (whose == 2 ? " (blue: theirs)" : "");
		Ui.text(g, Ui.fit(hint, Ui.SMALL, MW - 20), MX + 10, BOTTOM - 11, Ui.DIM);
	}

	/** Custom hex: the hue and saturation wheel, the lightness bar, the colour and its hex. */
	private void wheel(GuiGraphicsExtractor g) {
		Ui.text(g, Ui.t(NAMES[at].toUpperCase(Locale.ROOT), Ui.LABEL), MX + 10, TOP + 8, Ui.DIM);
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
			Ui.wrap(g, "Click the wheel or type 0x0x0x", Ui.SMALL, CX + CW / 2f, top + 88, CW, Ui.MUTED);
			return;
		}
		Ui.text(g, Ui.fit("Light " + Math.round(light * 100) + " %", Ui.SMALL, CW), CX, top + 88, Ui.MUTED);
		Ui.text(g, Ui.fit(FadePlan.FAMILIES[FadePlan.family(c)], Ui.SMALL, CW), CX, top + 100, Ui.DIM);
	}

	/** Custom, a kind that comes in only some colours: all of them (named on hover), one click picks it. */
	private void palette(GuiGraphicsExtractor g, int mx, int my) {
		List<String> p = type.palette();
		int over = paletteAt(mx, my);
		String head = over >= 0 ? "#" + p.get(over) + " · " + type.colourName(p.get(over)) : NAMES[at].toUpperCase(Locale.ROOT);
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
		int[] n = new int[EDGES.length + 2];
		for (FadePlan.Found f : found) if (shade < 0 || familyOf(f) == shade) n[bucketOf(f)]++;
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
			String label = b == 1 ? "≤ " + EDGES[0] : b > EDGES.length ? "> " + EDGES[EDGES.length - 1] : EDGES[b - 2] + " – " + EDGES[b - 1];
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

	/** 0 (all), then every bucket. */
	private static List<Integer> bucketRange() {
		List<Integer> out = new ArrayList<>(List.of(0));
		for (int b = 1; b <= EDGES.length + 1; b++) out.add(b);
		return out;
	}

	/** Smart fade, middle: the family chips (of the first piece; again: all), then the fades of the bucket and the family, the closest to their line first; one click shows it on the right. */
	private void list(GuiGraphicsExtractor g, int mx, int my) {
		int chip = chipAt(mx, my);
		String head = chip >= 0 ? FadePlan.FAMILIES[chip].toUpperCase(Locale.ROOT) + " · " + combosPerFamily[chip] + (combosPerFamily[chip] == 1 ? " FADE" : " FADES") : listed.size() + (found.size() >= FadePlan.MAX_FADES ? "+" : "") + (listed.size() == 1 ? " FADE" : " FADES")
			+ " · " + NAMES[endSlot(0)].toUpperCase(Locale.ROOT) + " → " + NAMES[endSlot(1)].toUpperCase(Locale.ROOT);
		Icons.draw(g, "cube", MX + 10, TOP + 7, 10, BLUE);
		Ui.text(g, Ui.fit(head, Ui.LABEL, MW - 36), MX + 25, TOP + 9, Ui.SOFT);
		chips(g, mx, my, shade);
		if (listed.isEmpty()) {
			Ui.wrap(g, !found.isEmpty() ? "No fade in this ΔE and this colour: click All, or the colour again to see them all."
				: "No fade with " + OF[whose] + ", each within " + SetsScreen.format(ColorViewer.config.builderMaxDe) + " ΔE of its line" + (dir != 0 ? ". Raise the max ΔE, or show both directions." : ". Raise the max ΔE."),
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
				if (sl == null) {
					Ui.text(g, Ui.t("—", Ui.BODY), x + hw / 2 - 3, y + 3, Ui.HINT); // not in the set
					continue;
				}
				Ui.text(g, Ui.t(sl.hex(), Ui.BODY), x, y + 3, sl.piece() == null ? Ui.BAD_TEXT : isTheirs(sl.piece()) ? BLUE : on ? Ui.TEXT : Ui.SOFT); // one you do not have yet: in red, one of theirs in blue
				Ui.swatch(g, x, y + 12, hw - 1, 3, sl.hex());
				if (j < 3 && f.slots().get(j + 1) != null) Ui.textCenter(g, Ui.t(SetsScreen.format(Math.round(ColorMath.deltaE(sl.hex(), f.slots().get(j + 1).hex()) * 10) / 10.0), Ui.SMALL),
					x + hw + gap / 2, y + 6, on ? Ui.ACCENT : Ui.MUTED);
			}
		}
		Ui.scrollbar(g, MX + MW - 9, LIST_Y, rows * ROW - 2, listTop, rows, listed.size(), v -> listTop = v);
	}

	/** Right: the four pieces in their colours. */
	private void preview(GuiGraphicsExtractor g, int mx, int my) {
		Ui.panel(g, RX, TOP, RW, BOTTOM - TOP, 14, Ui.CARD, Ui.CARD_EDGE);
		List<Slot> s = shown();
		nameBox.visible = dice.visible = !s.isEmpty();
		if (nameBox.visible) {
			Ui.panel(g, RX + 8, NAME_Y + 1, RW - 34, 16, 5, Ui.FIELD, nameBox.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
			if (nameBox.getValue().isEmpty()) Ui.text(g, Ui.t("Its name", Ui.SMALL), RX + 12, NAME_Y + 5, Ui.HINT);
		}
		// The colours side by side in the middle, to see the fade at a glance (the 3D button is top right).
		for (int j = 0; j < s.size(); j++) if (s.get(j) != null) Ui.swatch(g, RX + RW / 2f - 21 + j * 11, TOP + 8, 9, 9, s.get(j).hex());
		if (s.isEmpty()) {
			String hint = smartTab ? "No fade to show." : "Pick the first and last colours.";
			Ui.text(g, Ui.t(hint, Ui.SMALL), RX + 8, BOX_Y, Ui.MUTED);
			return;
		}
		if (view3d && Minecraft.getInstance().level != null) {
			Figure.draw(g, s.stream().map(x -> x == null ? null : x.hex()).toList(), RX + 4, BOX_Y + 4, RX + RW - 4, BOX_Y + 4 * BOX_STEP - 4);
			return;
		}
		for (int j = 0; j < 4; j++) box(g, s, j, BOX_Y + j * BOX_STEP, mx, my);
	}

	/**
	 * One slot: the piece in its colour, its hex, the ΔE from the slot below. Owned, or theirs: the usual outline; missing: a red one,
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
		boolean wanted = p == null && Bounty.get(type, Bounty.FROM_FADE, Catalog.SLOTS.get(j), slot.want()) != null, over = inBox(mx, my, y);
		int edge = p != null ? Ui.CARD_EDGE : wanted ? Ui.GOOD_EDGE : Ui.BAD;
		Ui.panel(g, RX + 4, y, RW - 8, BOX_H, 6, Ui.GHOST, edge);
		Ui.item(g, Ui.leather(j, slot.hex()), RX + 9, y + 3.5f, 1.75f);
		Ui.text(g, Ui.t(NAMES[j], Ui.SMALL), RX + 40, y + 4, Ui.DIM);
		int above = j - 1;
		while (above >= 0 && s.get(above) == null) above--;
		if (above >= 0) {
			// The step from the piece above (the fade reads from the helmet down).
			double d = ColorMath.deltaE(s.get(above).hex(), slot.hex());
			Ui.textRight(g, Ui.t("Δ " + SetsScreen.format(Math.round(d * 10) / 10.0), Ui.SMALL), RX + RW - 10, y + 4, Ui.SOFT);
		}
		Ui.text(g, Ui.t("#" + slot.hex(), Ui.BOLD), RX + 40, y + 14, Ui.TEXT);
		String line;
		int color;
		if (p != null) {
			// Custom: how far the piece is from the colour its slot wants.
			double off = ColorMath.deltaE(slot.want(), p.hex());
			line = (isTheirs(p) ? "theirs" : "owned") + (smartTab || off < 0.05 ? "" : " · ΔE " + SetsScreen.format(Math.round(off * 10) / 10.0));
			color = isTheirs(p) ? BLUE : Ui.GOOD_TEXT;
		} else {
			line = wanted ? "on Missing" : "not owned";
			color = wanted ? Ui.GOOD_TEXT : Ui.BAD_TEXT;
		}
		Ui.text(g, Ui.fit(line, Ui.SMALL, RW - 50), RX + 40, y + 23, color);
		if (p == null && over) {
			// Over a missing piece: "+" to add it, "−" to take it off.
			Ui.round(g, RX + 40, y + 4, RW - 46, BOX_H - 8, 5, wanted ? Ui.GOOD_BG : Ui.BAD_BG);
			int c = wanted ? Ui.GOOD_TEXT : Ui.BAD_TEXT;
			Ui.round(g, RX + 46, y + 16.5f, 9, 2, 0, c);
			if (!wanted) Ui.round(g, RX + 49.5f, y + 13, 2, 9, 0, c);
			Ui.text(g, Ui.fit(wanted ? "Remove from Missing" : "Add to Missing", Ui.SMALL, RW - 68), RX + 60, y + 14, c);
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
		if (!smartTab && custom[at] || y < TOP + 22 || y >= TOP + 36) return -1;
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
		if (dragging == 5) return slide(x, y, dragging) != 0;
		return !smartTab && custom[at] && dragging != 0 && pick(x, y, dragging) != 0;
	}

	/** The button let go: nothing is held any more (the max ΔE's handle stops glowing). */
	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
		dragging = 0;
		return super.mouseReleased(e);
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
			Bounty.Entry e = Bounty.get(type, Bounty.FROM_FADE, slot, want);
			if (e != null) Bounty.remove(e);
			else if (type.tiers()) {
				// The one tier the max ΔE reaches (T2 at 5), not all three.
				Tier t = Grade.tier(ColorViewer.config.builderMaxDe, Grade.LIMITS);
				Bounty.toggle(type, Bounty.FROM_FADE, slot, Bounty.SEYMOUR_BY_SLOT.get(slot), want, t == Tier.PERFECT ? Tier.T0 : t == Tier.T3 ? Tier.T2 : t);
			} else Bounty.toggleAny(type, Bounty.FROM_FADE, slot, type.label + " " + NAMES[j], want); // no tiers beyond Seymour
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
			int f = chipAt(x, y);
			if (f >= 0) {
				shade = f == shade ? -1 : f;
				smartAt = listTop = 0;
				refresh(true);
				return true;
			}
			int i = listTop + (int) Math.floor((y - LIST_Y) / ROW);
			if (x >= MX + 4 && x < MX + MW - 4 && y >= LIST_Y && i < Math.min(listed.size(), listTop + listRows())) {
				smartAt = i;
				fade = listed.get(i).slots();
				unsaved();
				nameBox.setValue("");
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
