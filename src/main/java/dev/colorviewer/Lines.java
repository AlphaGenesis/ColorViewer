package dev.colorviewer;

import dev.colorviewer.core.Cleanliness.Badge;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Family;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.ListMatch;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.Target;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The text shown for a piece, shared by the tooltip, the reveal card and the chat. */
final class Lines {
	static final int PERFECT = 0xFFD700, GRAY = 0x9CA3AF, DIM = 0x6B7280, WHITE = 0xF3F4F6, WARN = 0xF87171, GOOD = 0x4ADE80;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

	private Lines() {}

	/** SeymourAnalyzer's tier colours (red, pink, orange; blue, light blue, yellow for a fade stage), Perfect in gold. */
	static int tierColor(Tier t, boolean fade) {
		return switch (t) {
			case PERFECT -> PERFECT;
			case T0 -> fade ? 0x5555FF : 0xFF5555;
			case T1 -> fade ? 0x87CEFA : 0xFF69B4;
			case T2 -> fade ? 0xFFFF00 : 0xFFA500;
			case T3 -> 0x93A1B3;
		};
	}

	static int tierColor(Grade g) {
		return tierColor(g.tier(), g.target().source() == Target.Source.FADE);
	}

	static String tierLabel(Tier t) {
		return t == Tier.PERFECT ? "♛ PERFECT" : t.name();
	}

	/**
	 * A valuable piece that is not Seymour's: a line of its kind just above the hex line another mod shows ("BLEACHED", and for
	 * an exotic its colour: "EXOTIC - Almost Black"), in the kind's colour. Once only: run when the tooltip is built and again
	 * when it is about to show ({@code last}: whatever order the mods added their lines in; with no hex line, under the name).
	 * A new list when it adds the line.
	 */
	static List<Component> kind(Analysis a, List<Component> lines, boolean last) {
		if (a == null || a.kind() == null || a.kind() == Kind.SEYMOUR || lines.isEmpty()) return lines;
		MutableComponent tag = text(a.kind().label.toUpperCase(Locale.ROOT), a.kind().rgb);
		if (a.kind() == Kind.EXOTIC && a.read().hex() != null) tag.append(text(" - ", GRAY)).append(text(Db.EXOTIC.colourName(a.read().hex()), WHITE));
		String mine = tag.getString();
		if (lines.stream().anyMatch(l -> l.getString().equals(mine))) return lines;
		String hex = a.read().hex() != null ? a.read().hex() : a.kind() == Kind.BLEACHED ? dev.colorviewer.core.Classifier.BLEACHED_HEX : null;
		int at = -1;
		if (hex != null) {
			Pattern p = Pattern.compile("(?i)(?<![0-9a-f])" + hex + "(?![0-9a-f])");
			for (int i = 1; i < lines.size() && at < 0; i++) if (p.matcher(lines.get(i).getString()).find()) at = i;
		}
		if (at < 0) {
			if (!last) return lines; // the hex line may come later
			at = 1;
		}
		List<Component> out = new ArrayList<>(lines);
		out.add(at, tag);
		return out;
	}

	static MutableComponent text(String s, int rgb) {
		return Component.literal(s).withStyle(st -> st.withColor(rgb).withItalic(false));
	}

	static List<Component> of(Analysis a) {
		List<Component> out = new ArrayList<>();
		Kind k = a.kind();
		String hex = a.read().hex();
		out.add(text("◆ " + k.label, k.rgb).append(text(hex == null ? "" : "  #" + hex, GRAY)));
		if (a.named() != null) out.add(text("Colour: " + a.named().name(), WHITE));
		Grade g = a.grade();
		if (g != null) {
			int c = tierColor(g);
			MutableComponent line = text((a.fake() ? "Fake " : "") + tierLabel(g.tier()), c).withStyle(st -> st.withBold(g.tier() == Tier.PERFECT));
			line.append(text("  " + name(g.target()), g.tier() == Tier.PERFECT ? PERFECT : WHITE));
			out.add(line);
			if (g.tier() != Tier.PERFECT) out.add(text(String.format(Locale.ROOT, "ΔE %.2f · ABS %d · #%s", g.dE(), g.abs(), g.target().hex()), GRAY));
		}
		if (a.clean() != null) {
			if (hex != null) {
				Family f = Family.of(hex);
				out.add(text("Family: " + f.name() + " (rank " + f.rank() + "/4)", GRAY));
			}
			Badge b = a.clean().badge();
			switch (b) {
				case HYPERCLEAN -> out.add(text("HYPERCLEAN", GOOD).withStyle(st -> st.withBold(true)));
				case CLEAN -> out.add(text("CLEAN", GOOD).withStyle(st -> st.withBold(true)).append(text("  remove the enchant → Hyperclean", DIM)));
				case CER -> out.add(text("CER", 0xFBBF24).withStyle(st -> st.withBold(true)).append(text("  clean except reforge", DIM)));
				case NONE -> {}
			}
			if (b != Badge.HYPERCLEAN && !a.clean().defects().isEmpty()) out.add(text("⚠ " + String.join(" · ", a.clean().defects()), b == Badge.NONE ? WARN : DIM));
			if (a.read().created() > 0) out.add(text("Created " + DATE.format(Instant.ofEpochMilli(a.read().created())), DIM));
		}
		return out;
	}

	/** A target's name without the hex it repeats: "Fairy (330066)" → "Fairy". */
	static String name(Target t) {
		return t.name().replace(" (" + t.hex() + ")", "");
	}

	/**
	 * How far a colour is from a piece's hex: "ΔE 0.52 | ABS 4", or by both formulas (Settings) "ΔE(76) 1.21 | ΔE(2000) 0.52 |
	 * ABS 4"; each ΔE in the colour of its tier.
	 */
	static MutableComponent distance(Grade g, String hex) {
		return distance(hex, g.target().hex(), g.target().source() == Target.Source.FADE);
	}

	private static MutableComponent distance(String a, String b, boolean fade) {
		MutableComponent out = text("", GRAY);
		double[] p = ColorMath.lab(a), q = ColorMath.lab(b);
		if (ColorViewer.config.bothDe) out.append(delta("ΔE(76)", ColorMath.de76(p, q), fade)).append(text(" | ", GRAY)).append(delta("ΔE(2000)", ColorMath.de2000(p, q), fade));
		else out.append(delta("ΔE", ColorMath.deltaE(p, q), fade));
		return out.append(text(" | ABS " + ColorMath.abs(a, b), GRAY));
	}

	private static MutableComponent delta(String label, double d, boolean fade) {
		return text(String.format(Locale.ROOT, "%s %.2f", label, d), tierColor(Grade.tier(d, Grade.LIMITS), fade));
	}

	/**
	 * Seymour pieces, three lines: "Hex : #BC7C67" in its own colour, in place of the one another mod shows, else under the name;
	 * "Closest : 330066 - Fairy" (the hex in its own colour, the name in white); {@link #distance}. With Tab held, the
	 * collection's closest pieces under them.
	 */
	static void tooltip(Analysis a, List<Component> lines) {
		if (a == null || a.grade() == null || lines.isEmpty()) return;
		Grade g = a.grade();
		String hex = a.read().hex();
		Pattern shown = Pattern.compile("(?i)(?<![0-9a-f])" + hex + "(?![0-9a-f])");
		int at = 1;
		for (int i = 1; i < lines.size(); i++) {
			String line = lines.get(i).getString();
			if (!shown.matcher(line).find()) continue;
			if (line.matches("(?i)[\\p{L} ]*:? *#?" + hex + " *")) lines.remove(at = i); // the hex alone: ours replaces it
			else at = i + 1;
			break;
		}
		List<Component> out = new ArrayList<>();
		out.add(text("Hex : ", GRAY).append(colour("#" + hex, hex)));
		out.add(text("Closest : ", GRAY).append(colour(g.target().hex(), g.target().hex())).append(text(" - ", GRAY)).append(text(name(g.target()), 0xFFFFFF)));
		out.add(distance(g, hex).append(a.fake() ? text(" | Fake " + g.tier().name(), tierColor(g)) : Component.empty()));
		if (InfoPanel.compare) out.addAll(compared(a));
		lines.addAll(at, out);
	}

	/** Your 5 Seymour pieces closest to this one, itself left out: "#C47B60 | ΔE 5.87 | ABS 16 | Leggings". */
	private static List<Component> compared(Analysis a) {
		String hex = a.read().hex();
		List<Piece> yours = Collection.all().stream().filter(p -> p.kind() == Kind.SEYMOUR && !p.uuid().equals(a.read().uuid())).toList();
		List<Component> out = new ArrayList<>(List.of(text("——— Collection ———", GRAY)));
		if (yours.isEmpty()) out.add(text("No other Seymour piece scanned", DIM));
		for (ListMatch.Hit h : ListMatch.hits(new ListMatch.Want(hex, null), yours, Double.MAX_VALUE, false).stream().limit(5).toList()) {
			String slot = h.piece().slot(), label = slot.equals("HELMET") ? "Hat" : slot.charAt(0) + slot.substring(1).toLowerCase(Locale.ROOT);
			out.add(colour("#" + h.piece().hex(), h.piece().hex()).append(text(" | ", GRAY)).append(distance(hex, h.piece().hex(), false)).append(text(" | ", GRAY)).append(text(label, WHITE)));
		}
		return out;
	}

	private static MutableComponent colour(String s, String hex) {
		return text(s, Integer.parseInt(hex, 16));
	}
}
