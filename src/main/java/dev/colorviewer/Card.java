package dev.colorviewer;

import dev.colorviewer.core.Cleanliness.Badge;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Family;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Target;
import dev.colorviewer.core.Target.Source;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The card of one piece, drawn in the info window and in the Seymour reveal (units of the current pose).
 * Header: the item, its name and hex; on the right, by the name its tier and Fade (Seymour) or its kind (others), by the
 * hex its pattern and its word. Body: the ΔE formula, the closest colour's hex and name with its ΔE (in its tier's colour) and ABS under it, the
 * others close to it the same way while Shift is held, then family, date and cleanliness (other kinds). As narrow as its
 * content allows; the thick border wears the tier's colour (Seymour) or the kind's colour.
 */
final class Card {
	/** Width bounds; a text that would go past MAX_W is cut. */
	private static final int MIN_W = 120, MAX_W = 300; // 300: room for long names in the Minecraft font
	/** Border thickness. */
	private static final int B = 2;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

	record Chip(String text, int argb) {}

	private Card() {}

	static int height(Analysis a) {
		return layout(null, a, null, 0, 0);
	}

	static void draw(GuiGraphicsExtractor g, Analysis a, ItemStack stack, int x, int y) {
		layout(g, a, stack, x, y);
	}

	static int tierRgb(Tier t, boolean fade) {
		return 0xFF000000 | Lines.tierColor(t, fade);
	}

	private static int tierRgb(Grade g) {
		return 0xFF000000 | Lines.tierColor(g);
	}

	/** The widest of the header, the closest row, the Shift rows and the cleanliness rows, within MIN_W..MAX_W. */
	static int width(Analysis a) {
		String hex = a.read().hex();
		int nameW = Ui.width(Ui.t(a.read().name(), Ui.BOLD)) + (Collection.has(a.read().uuid()) ? 14 : 0);
		List<List<Chip>> chips = chips(a);
		int need = 30 + Math.max(nameW + rowWidth(chips.get(0)), (hex == null ? 0 : 16 + Ui.width(Ui.t("#" + hex, Ui.BODY))) + rowWidth(chips.get(1))) + 20;
		for (Grade c : closest(a)) need = Math.max(need, 38 + Math.max(Ui.width(CLOSEST) + colourWidth(c.target()), Ui.width(Lines.distance(c, hex))));
		if (a.named() != null) need = Math.max(need, 38 + colourWidth(a.named()));
		if (a.clean() != null) {
			String fam = family(a);
			if (fam != null) need = Math.max(need, 64 + Ui.width(Ui.t(fam, Ui.SMALL)));
			Badge b = a.clean().badge();
			if (shows(b)) need = Math.max(need, 26 + chipWidth(badge(b)) + (note(b) == null ? 0 : 6 + Ui.width(Ui.t(note(b), Ui.SMALL))));
		}
		return Math.clamp(need, MIN_W, MAX_W);
	}

	/** Draws when g is set; always returns the card's height. */
	private static int layout(GuiGraphicsExtractor g, Analysis a, ItemStack stack, int x, int y) {
		int w = width(a);
		Grade grade = a.grade();
		boolean perfect = grade != null && grade.tier() == Tier.PERFECT;
		int border = grade != null ? tierRgb(grade) : 0xFF000000 | a.kind().rgb;
		String hex = a.read().hex();
		List<List<Chip>> chips = chips(a);
		int head = 36;
		int h = head + 4;
		List<Runnable> body = new ArrayList<>();

		if (grade != null) {
			int fy = y + h + 2;
			body.add(() -> Ui.text(g, Ui.t(ColorMath.ciede2000 ? "CIEDE2000" : "CIE76", Ui.SMALL), x + 10, fy, Ui.DIM));
			h += 12;
			for (Grade c : closest(a)) {
				int cy = y + h + 2;
				body.add(() -> closest(g, c, hex, x, cy, w));
				h += 25;
			}
		}
		if (a.named() != null) {
			int cy = y + h + 2;
			body.add(() -> named(g, a.named(), x, cy, w));
			h += 26;
		}
		if (a.clean() != null) {
			h = sep(body, g, x, y, h, w);
			String fam = family(a);
			if (fam != null) {
				int fy = y + h + 2;
				body.add(() -> {
					Ui.text(g, Ui.t("Family", Ui.SMALL), x + 10, fy, Ui.DIM);
					Ui.text(g, Ui.t(fam, Ui.SMALL), x + 54, fy, Ui.SOFT);
				});
				h += 12;
			}
			if (a.read().created() > 0) {
				int dy = y + h + 2;
				body.add(() -> {
					Ui.text(g, Ui.t("Created", Ui.SMALL), x + 10, dy, Ui.DIM);
					Ui.text(g, Ui.t(DATE.format(Instant.ofEpochMilli(a.read().created())), Ui.SMALL), x + 54, dy, Ui.SOFT);
				});
				h += 12;
			}
			Badge b = a.clean().badge();
			if (shows(b)) {
				int cy = y + h + 4;
				body.add(() -> {
					int cw = cleanChip(g, b, x + 10, cy);
					if (note(b) != null) Ui.text(g, Ui.t(note(b), Ui.SMALL), x + 16 + cw, cy + 2, Ui.DIM);
				});
				h += 16;
			}
			if (b != Badge.HYPERCLEAN) {
				for (String line : wrap(a.clean().defects(), w - 22)) {
					int ly = y + h + 2;
					body.add(() -> Ui.text(g, Ui.t(line, Ui.SMALL), x + 10, ly, b == Badge.NONE ? Ui.BAD_TEXT : Ui.MUTED));
					h += 11;
				}
			}
		}
		h = body.isEmpty() ? head + B : h + 6;

		if (g != null) {
			// Thick coloured border, then the card inside it.
			Ui.round(g, x, y, w, h, 10, border);
			Ui.round(g, x + B, y + B, w - 2 * B, h - 2 * B, 8, Ui.SOLID);
			Ui.round(g, x + B, y + B, w - 2 * B, head - B, 8, perfect ? Ui.GOLD_BG : Ui.GHOST);
			if (!body.isEmpty()) Ui.hline(g, x + B, y + head, w - 2 * B, Ui.mix(Ui.SOLID, border, 0.5f));
			if (stack != null) g.item(stack, x + 9, y + 10);
			int right = x + w - 10, firstW = rowWidth(chips.get(0));
			for (int i = 0; i < 2; i++) {
				float cx = right - rowWidth(chips.get(i));
				for (Chip c : chips.get(i)) cx += Ui.tag(g, c.text(), cx, y + 7 + 13 * i, c.argb()) + CHIP_GAP;
			}
			boolean saved = Collection.has(a.read().uuid());
			Component n = Ui.fit(a.read().name(), Ui.BOLD, right - firstW - 8 - (x + 30) - (saved ? 14 : 0));
			Ui.text(g, n, x + 30, y + 8, perfect ? Ui.GOLD : Ui.TEXT);
			if (saved) Ui.check(g, x + 35 + Ui.width(n), y + 9.5f, 1, Ui.GOOD); // a scan recorded it
			if (hex != null) {
				Ui.swatch(g, x + 30, y + 20, 12, 9, hex);
				Ui.text(g, Ui.t("#" + hex, Ui.BODY), x + 46, y + 20, BountyScreen.hexColor(hex));
			}
			body.forEach(Runnable::run);
		}
		return h;
	}

	/** Two rows: by the name the tier and Fade for Seymour, the kind for the others; by the hex its pattern and its word (Seymour). */
	private static List<List<Chip>> chips(Analysis a) {
		Grade grade = a.grade();
		Kind kind = a.kind();
		String hex = a.read().hex();
		List<Chip> chips = new ArrayList<>();
		if (grade != null) {
			chips.add(new Chip((a.fake() ? "Fake " : "") + (grade.tier() == Tier.PERFECT ? "PERFECT" : grade.tier().name()), tierRgb(grade)));
			if (grade.target().source() == Source.FADE) chips.add(new Chip("Fade", tierRgb(grade)));
		}
		if (kind != Kind.SEYMOUR) chips.add(new Chip(kind.label.toUpperCase(Locale.ROOT), 0xFF000000 | kind.rgb));
		return List.of(chips, kind == Kind.SEYMOUR && hex != null ? patterns(hex) : List.of());
	}

	private static final int CHIP_GAP = 3;

	/** Chips side by side. */
	private static int rowWidth(List<Chip> row) {
		return row.stream().mapToInt(c -> chipWidth(c.text()) + CHIP_GAP).sum() - (row.isEmpty() ? 0 : CHIP_GAP);
	}

	/** A hex's pattern then its word (in green: Ui.tag fills it), each as a chip; none with the patterns off. */
	static List<Chip> patterns(String hex) {
		List<Chip> out = new ArrayList<>();
		if (hex.length() != 6 || !ColorViewer.config.patterns) return out;
		String pattern = HexPattern.pattern(hex);
		HexPattern.Word word = HexPattern.word(hex);
		if (pattern != null) out.add(new Chip(pattern, Ui.PATTERN));
		if (word != null) out.add(new Chip(word.toString(), Ui.GOOD));
		return out;
	}

	private static int chipWidth(String s) {
		return Ui.width(Ui.t(s, Ui.LABEL)) + 8;
	}

	/** Seymour: the closest colour and, while Shift is held, the others close to it, as many as the window has room for; none for the other kinds. */
	private static List<Grade> closest(Analysis a) {
		if (a.grade() == null) return List.of();
		List<Grade> out = new ArrayList<>(List.of(a.grade()));
		if (Minecraft.getInstance().hasShiftDown()) out.addAll(a.others());
		int room = (int) ((Minecraft.getInstance().getWindow().getHeight() / Ui.k - 70) / 25); // 70: the header, the formula, the edges
		return out.subList(0, Math.clamp(room, 1, out.size()));
	}

	private static String family(Analysis a) {
		String hex = a.read().hex();
		if (hex == null || a.kind() == Kind.BLEACHED) return null;
		Family f = Family.of(hex);
		return f.name() + "  ·  rank " + f.rank() + "/4";
	}

	/** A badge to show: HYPERCLEAN, CLEAN, CER. A modified piece has none: its visible changes are listed instead. */
	static boolean shows(Badge b) {
		return b != null && b != Badge.NONE;
	}

	/** How clean a piece is, as a chip (see {@link #shows}): HYPERCLEAN and CLEAN in green, CER in amber. Returns its width. */
	static int cleanChip(GuiGraphicsExtractor g, Badge b, float x, float y) {
		boolean green = b == Badge.HYPERCLEAN || b == Badge.CLEAN;
		return Ui.chip(g, badge(b), x, y, green ? Ui.GOOD_TEXT : Ui.WARN, green ? Ui.GOOD_BG : Ui.WARN_BG, green ? Ui.GOOD_EDGE : Ui.WARN_EDGE);
	}

	static String badge(Badge b) {
		return b.name();
	}

	private static String note(Badge b) {
		return switch (b) {
			case CLEAN -> "remove the enchant → Hyperclean";
			case CER -> "clean except reforge";
			default -> null;
		};
	}

	private static final Component CLOSEST = Ui.t("Closest : ", Ui.BODY), DASH = Ui.t(" - ", Ui.BODY);

	/** A thin line before the next part of the body, when something is above it; returns the new h. */
	private static int sep(List<Runnable> body, GuiGraphicsExtractor g, int x, int y, int h, int w) {
		if (body.isEmpty()) return h;
		int sy = y + h;
		body.add(() -> Ui.hline(g, x + 8, sy, w - 16, Ui.CARD_EDGE));
		return h + 6;
	}

	/** Its swatch, "Closest : #330066 - Fairy", and under it how far it is from the piece's hex (Lines.distance). */
	private static void closest(GuiGraphicsExtractor g, Grade c, String hex, int x, int y, int w) {
		Ui.swatch(g, x + 10, y, 12, 9, c.target().hex());
		Ui.text(g, CLOSEST, x + 26, y, Ui.DIM);
		colour(g, c.target(), x + 26 + Ui.width(CLOSEST), y, x + w - 10, Ui.SOFT); // not in its own colour: a dark one could not be read
		Ui.text(g, Lines.distance(c, hex), x + 26, y + 11, Ui.MUTED);
	}

	/** The known colour of exactly this hex (other kinds): "Colour", then swatch, "#330066 - Fairy" (hex in its own colour, dash grey, name white). */
	private static void named(GuiGraphicsExtractor g, Target t, int x, int y, int w) {
		Ui.text(g, Ui.t("Colour", Ui.SMALL), x + 10, y, Ui.DIM);
		int ry = y + 12;
		Ui.swatch(g, x + 10, ry, 12, 9, t.hex());
		colour(g, t, x + 26, ry, x + w - 10, 0xFF000000 | Integer.parseInt(t.hex(), 16));
	}

	/** "#330066 - Fairy" from x: the hex in argb, the dash grey, the name white, cut at right. */
	private static void colour(GuiGraphicsExtractor g, Target t, int x, int y, int right, int argb) {
		Component hx = Ui.t("#" + t.hex(), Ui.BODY);
		Ui.text(g, hx, x, y, argb);
		Ui.text(g, DASH, x + Ui.width(hx), y, Ui.MUTED);
		int nx = x + Ui.width(hx) + Ui.width(DASH);
		Ui.text(g, Ui.fit(Lines.name(t), Ui.BODY, right - nx), nx, y, Ui.TEXT);
	}

	/** What {@link #colour} takes, measured in the same pieces: each width is rounded up, so the whole string alone comes out narrower. */
	private static int colourWidth(Target t) {
		return Ui.width(Ui.t("#" + t.hex(), Ui.BODY)) + Ui.width(DASH) + Ui.width(Ui.t(Lines.name(t), Ui.BODY));
	}

	/** Defects joined with " · " on as few lines as fit maxW. */
	private static List<String> wrap(List<String> parts, int maxW) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String p : parts) {
			String next = line.isEmpty() ? p : line + "  ·  " + p;
			if (!line.isEmpty() && Ui.width(Ui.t(next, Ui.SMALL)) > maxW) {
				out.add(line);
				line = p;
			} else line = next;
		}
		if (!line.isEmpty()) out.add(line);
		return out;
	}
}
