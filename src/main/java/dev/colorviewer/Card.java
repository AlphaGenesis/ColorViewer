package dev.colorviewer;

import dev.colorviewer.core.Cleanliness.Badge;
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
 * Header: the item, its name and hex; on the right the chips stacked: tier, Fade, hex pattern (Seymour) or the kind
 * (others). Body: the closest colour with ΔE (in its tier's colour) and ABS, the next closest while Shift is held, then
 * family, date and cleanliness (other kinds). As narrow as its content allows; the thick border wears the tier's colour
 * (Seymour) or the kind's colour.
 */
final class Card {
	/** Width bounds; a text that would go past MAX_W is cut. */
	private static final int MIN_W = 120, MAX_W = 300; // 300: room for long names in the Minecraft font
	/** Border thickness. */
	private static final int B = 2;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

	private record Chip(String text, int argb) {}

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
		int chipW = chips(a).stream().mapToInt(c -> chipWidth(c.text())).max().orElse(0);
		int nameW = Ui.width(Ui.t(a.read().name(), Ui.BOLD)) + (Collection.has(a.read().uuid()) ? 14 : 0);
		int need = 30 + Math.max(nameW, hex == null ? 0 : 16 + Ui.width(Ui.t("#" + hex, Ui.BODY))) + 10 + chipW + 10;
		Target t = colour(a);
		if (t != null) {
			// Measured in the same pieces as drawn: each width is rounded up, so the whole string alone comes out narrower.
			int row = Ui.width(Ui.t("#" + t.hex(), Ui.BODY)) + Ui.width(Ui.t(" - ", Ui.BODY)) + Ui.width(Ui.t(Lines.name(t), Ui.BODY)) + 2;
			if (a.grade() != null) row += 8 + Ui.width(delta(a.grade())) + Ui.width(abs(a.grade()));
			need = Math.max(need, 36 + row);
		}
		if (shiftList(a)) for (Grade o : a.others()) need = Math.max(need, 44 + Ui.width(Ui.t(Lines.name(o.target()), Ui.SMALL)) + Ui.width(otherLabel(o)));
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
		List<Chip> chips = chips(a);
		int head = Math.max(36, 9 + 13 * chips.size()); // chips 13 apart from y + 7
		int h = head + 4;
		List<Runnable> body = new ArrayList<>();

		Target colour = colour(a);
		if (colour != null) {
			int cy = y + h + 2;
			body.add(() -> closest(g, colour, grade, x, cy, w));
			h += 26;
		}
		if (shiftList(a)) {
			h = sep(body, g, x, y, h, w);
			for (Grade o : a.others()) {
				int ry = y + h;
				body.add(() -> other(g, o, x, ry, w));
				h += 12;
			}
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
			int right = x + w - 10, firstW = 0;
			for (int i = 0; i < chips.size(); i++) {
				int cw = chipRight(g, chips.get(i).text(), right, y + 7 + 13 * i, chips.get(i).argb());
				if (i == 0) firstW = cw; // only the first chip shares a row with the name
			}
			boolean saved = Collection.has(a.read().uuid());
			Component n = Ui.fit(a.read().name(), Ui.BOLD, right - firstW - 8 - (x + 30) - (saved ? 14 : 0));
			Ui.text(g, n, x + 30, y + 8, perfect ? Ui.GOLD : Ui.TEXT);
			if (saved) Ui.check(g, x + 35 + Ui.width(n), y + 9.5f, 1, Ui.GOOD); // a scan recorded it
			if (hex != null) {
				Ui.swatch(g, x + 30, y + 20, 12, 9, hex);
				Ui.text(g, Ui.t("#" + hex, Ui.BODY), x + 46, y + 20, HexPattern.word(hex) != null ? Ui.GOOD : Ui.SOFT); // a word hex in green
			}
			body.forEach(Runnable::run);
		}
		return h;
	}

	/** Tier, Fade and hex pattern for Seymour; the kind for the others. */
	private static List<Chip> chips(Analysis a) {
		Grade grade = a.grade();
		Kind kind = a.kind();
		String hex = a.read().hex();
		List<Chip> chips = new ArrayList<>();
		if (grade != null) {
			chips.add(new Chip((a.fake() ? "Fake " : "") + (grade.tier() == Tier.PERFECT ? "PERFECT" : grade.tier().name()), tierRgb(grade)));
			if (grade.target().source() == Source.FADE) chips.add(new Chip("Fade", tierRgb(grade)));
		}
		String pattern = kind == Kind.SEYMOUR && hex != null && ColorViewer.config.patterns ? HexPattern.of(hex) : null;
		if (pattern != null) chips.add(new Chip(Character.toUpperCase(pattern.charAt(0)) + pattern.substring(1), HexPattern.word(hex) != null ? Ui.GOOD : Ui.ACCENT));
		if (kind != Kind.SEYMOUR) chips.add(new Chip(kind.label.toUpperCase(Locale.ROOT), 0xFF000000 | kind.rgb));
		return chips;
	}

	private static int chipWidth(String s) {
		return Ui.width(Ui.t(s, Ui.LABEL)) + 8;
	}

	/** Seymour: the closest colour; others: the known colour of exactly this hex, or null. */
	private static Target colour(Analysis a) {
		return a.grade() != null ? a.grade().target() : a.named();
	}

	private static boolean shiftList(Analysis a) {
		return Minecraft.getInstance().hasShiftDown() && !a.others().isEmpty();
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

	private static Component delta(Grade g) {
		return Ui.t(String.format(Locale.ROOT, "ΔE %.2f", g.dE()), Ui.BODY);
	}

	private static Component abs(Grade g) {
		return Ui.t(" | ABS " + g.abs(), Ui.BODY);
	}

	private static Component otherLabel(Grade o) {
		return Ui.t(String.format(Locale.ROOT, "%s%s  ΔE %.2f", o.tier().name(), o.target().source() == Source.FADE ? " Fade" : "", o.dE()), Ui.SMALL);
	}

	/** A thin line before the next part of the body, when something is above it; returns the new h. */
	private static int sep(List<Runnable> body, GuiGraphicsExtractor g, int x, int y, int h, int w) {
		if (body.isEmpty()) return h;
		int sy = y + h;
		body.add(() -> Ui.hline(g, x + 8, sy, w - 16, Ui.CARD_EDGE));
		return h + 6;
	}

	/** A chip in its colour whose right edge is at right; returns its width. */
	private static int chipRight(GuiGraphicsExtractor g, String s, int right, int y, int argb) {
		return Ui.chip(g, s, right - chipWidth(s), y, argb, Ui.soft(argb), Ui.edge(argb));
	}

	/**
	 * "Closest HEX" (Seymour) or "Colour", then swatch, "#330066 - Fairy" (hex in its own colour, dash grey, name white)
	 * and for Seymour "ΔE 7.24 | ABS 39" on the right, ΔE in its tier's colour.
	 */
	private static void closest(GuiGraphicsExtractor g, Target t, Grade grade, int x, int y, int w) {
		Ui.text(g, Ui.t(grade != null ? "Closest HEX" : "Colour", Ui.SMALL), x + 10, y, Ui.DIM);
		int ry = y + 12, right = x + w - 10;
		if (grade != null) {
			Component de = delta(grade), abs = abs(grade);
			Ui.textRight(g, abs, right, ry, Ui.MUTED);
			right -= Ui.width(abs) + Ui.width(de);
			Ui.text(g, de, right, ry, tierRgb(grade));
			right -= 8;
		}
		Ui.swatch(g, x + 10, ry, 12, 9, t.hex());
		Component hx = Ui.t("#" + t.hex(), Ui.BODY), dash = Ui.t(" - ", Ui.BODY);
		int tx = x + 26;
		Ui.text(g, hx, tx, ry, 0xFF000000 | Integer.parseInt(t.hex(), 16));
		tx += Ui.width(hx);
		Ui.text(g, dash, tx, ry, Ui.MUTED);
		tx += Ui.width(dash);
		Ui.text(g, Ui.fit(Lines.name(t), Ui.BODY, right - tx), tx, ry, Ui.TEXT);
	}

	/** One of the next closest colours (Shift): swatch, name, then tier ("T1 Fade" for a fade stage) and ΔE in its colour. */
	private static void other(GuiGraphicsExtractor g, Grade o, int x, int y, int w) {
		Component d = otherLabel(o);
		Ui.swatch(g, x + 10, y, 12, 9, o.target().hex());
		Ui.text(g, Ui.fit(Lines.name(o.target()), Ui.SMALL, w - 44 - Ui.width(d)), x + 26, y + 1, Ui.SOFT);
		Ui.textRight(g, d, x + w - 10, y + 1, tierRgb(o));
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
