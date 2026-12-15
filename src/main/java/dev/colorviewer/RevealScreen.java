package dev.colorviewer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.colorviewer.core.FadePlan;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Grade.Tier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.joml.Matrix3x2fStack;

/**
 * The Seymour reveal, in the style picked in Settings: the chest (its lid cracks open on other colours, then opens on the
 * piece), a roulette, a case of pieces scrolling by, or the piece shifting colour; each slows down to the piece's colour,
 * then its card shows. Click or Esc closes.
 */
final class RevealScreen extends Screen {
	/** How the piece is revealed. */
	enum Style {
		CHEST("Chest"), ROULETTE("Roulette"), CASE("Case"), COLOUR("Colour shift");

		final String label;

		Style(String label) {
			this.label = label;
		}
	}

	private static final float POP_END = 0.3f;
	/** Seen from the front-right, a bit from above; the lid opens to about 105°. */
	private static final double YAW = -0.62, PITCH = 0.5, LID_OPEN = 1.83;
	private static final Chest3D CHEST = new Chest3D();
	/** Colours that go by before the piece's (its own is at {@link #target}); the roulette's wedges are the first WEDGES. */
	private static final int COLOURS = 48, WEDGES = 36;
	/** The chest's lid cracks open once every PEEK seconds while it shakes. */
	private static final float PEEK = 0.55f;
	private static final Identifier WHEEL = Identifier.fromNamespaceAndPath("colorviewer", "roulette");

	private final ItemStack stack;
	private final Analysis analysis;
	private final Style style;
	private final long start = System.nanoTime();
	/** The colours going by, the piece in each (the piece itself at target), and where the spin stops inside the target (±0.4). */
	private final int[] colours = new int[COLOURS];
	/** Each colour's grade, as its card would show it (null: none, the catalog not loaded or not a Seymour piece). */
	final Grade[] grades = new Grade[COLOURS];
	private final ItemStack[] pieces = new ItemStack[COLOURS];
	final int target;
	private final float jitter;
	private boolean opened, done;
	/** Where a preview goes back to, a moment after the card is up (null: the game, on a click). */
	static net.minecraft.client.gui.screens.Screen back;
	/** How long a preview's card stays up before it goes back. */
	private static final float HOLD = 1.5f;
	/** The chest: when it stops shaking (the others: when they stop), opens, and the card rises. */
	private final float shakeEnd, openEnd, cardStart, cardEnd;
	/** The colour last under the marker (a tick each time it changes); the roulette texture's size in pixels (0: not made). */
	private int last = -1, wheelPx;

	RevealScreen(ItemStack stack, Analysis analysis) {
		super(Component.literal("ColorViewer"));
		this.stack = stack;
		this.analysis = analysis;
		style = ColorViewer.config.gamble == null ? Style.CHEST : ColorViewer.config.gamble;
		java.util.Random r = new java.util.Random();
		target = switch (style) {
			case ROULETTE -> r.nextInt(WEDGES);
			case CASE -> COLOURS - 5; // a few pieces still come after it
			default -> COLOURS - 1;
		};
		jitter = (r.nextFloat() - 0.5f) * 0.8f;
		// The others: colours of the catalog, each moved a little or a lot, so their tiers go from PERFECT (rare) to T3 (most).
		java.util.List<dev.colorviewer.core.Target> ts = ColorViewer.catalog.targets();
		for (int i = 0; i < COLOURS; i++) {
			if (ts.isEmpty()) colours[i] = FadePlan.rgb(r.nextDouble() * 360, 0.45 + 0.55 * r.nextDouble(), 0.2 + 0.6 * r.nextDouble());
			else {
				int base = Integer.parseInt(ts.get(r.nextInt(ts.size())).hex(), 16), a = (int) Math.round(Math.pow(r.nextDouble(), 1.5) * 40);
				for (int sh = 0; sh <= 16; sh += 8) colours[i] |= Math.clamp((base >> sh & 0xFF) + r.nextInt(2 * a + 1) - a, 0, 255) << sh;
				grades[i] = Grade.pick(Analysis.ranked(String.format("%06X", colours[i])));
			}
			pieces[i] = stack.copy();
			pieces[i].set(DataComponents.DYED_COLOR, new DyedItemColor(colours[i]));
		}
		String hex = analysis.read().hex();
		colours[target] = hex != null && hex.matches("[0-9A-Fa-f]{6}") ? Integer.parseInt(hex, 16) : 0x808080;
		pieces[target] = stack;
		grades[target] = analysis.grade();
		float wait = suspense(analysis);
		if (style == Style.CHEST) {
			shakeEnd = POP_END + wait + 1; // time for a few peeks
			openEnd = shakeEnd + 0.5f;
			cardStart = openEnd - 0.15f;
		} else {
			shakeEnd = POP_END + 3 + wait;
			openEnd = shakeEnd;
			cardStart = shakeEnd + 0.5f;
		}
		cardEnd = cardStart + 0.6f;
	}

	/** Seconds of suspense: Perfect 3, T0 2.2, T1 1.6, T2 1.2, T3 0.9; exotics by kind, the rarest as long as a T0. */
	static float suspense(Analysis a) {
		if (a.grade() != null) return switch (a.grade().tier()) {
			case PERFECT -> 3.0f;
			case T0 -> 2.2f;
			case T1 -> 1.6f;
			case T2 -> 1.2f;
			case T3 -> 0.9f;
		};
		return switch (a.kind()) {
			case EXOTIC, OG_FAIRY -> 2.2f;
			case GLITCHED -> 1.8f;
			case SPOOK -> 1.6f;
			case CRYSTAL, FAIRY -> 1.4f;
			default -> 0.9f;
		};
	}

	private float t() {
		return (System.nanoTime() - start) / 1e9f;
	}

	/** How far the spin has gone, 0 to 1: fast, then slower and slower. */
	private float spin(float t) {
		float x = clamp((t - POP_END) / (shakeEnd - POP_END));
		return 1 - (1 - x) * (1 - x) * (1 - x) * (1 - x);
	}

	/** The colour under the marker now (the case and the colour shift: by the spin; the roulette: by its turn). */
	int landed() {
		float p = spin(t());
		return switch (style) {
			case ROULETTE -> under(turn(target, jitter) * p);
			case CASE -> Math.round((target + jitter) * p);
			default -> Math.min(COLOURS - 1, (int) (target * p));
		};
	}

	/** The roulette's turn (radians, clockwise) that stops the middle of wedge i, plus jitter of a wedge, under the pointer at the top. */
	static double turn(int i, float jitter) {
		double a = (i + 0.5 + jitter) * 2 * Math.PI / WEDGES, base = ((1.5 * Math.PI - a) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
		return 6 * 2 * Math.PI + base;
	}

	/** The wedge under the pointer once the roulette has turned by phi. */
	static int under(double phi) {
		double a = ((1.5 * Math.PI - phi) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
		return Math.min(WEDGES - 1, (int) (a / (2 * Math.PI / WEDGES)));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		g.fill(0, 0, width, height, 0xFF09080C);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		g.fill(0, 0, width, height, 0xFF09080C); // opaque: the hotbar under it would show the new piece
		super.extractRenderState(g, mouseX, mouseY, dt);
		Ui.screenScale();
		float t = t();
		boolean perfect = analysis.grade() != null && analysis.grade().tier() == Tier.PERFECT;
		if (t >= shakeEnd && !opened) {
			opened = true;
			sound(style == Style.CHEST ? SimpleSoundInstance.forUI(SoundEvents.CHEST_OPEN, 1f) : SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2f, 0.6f));
		}
		if (t >= cardEnd && !done) {
			done = true;
			if (perfect) sound(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
		}
		float cx = width / 2f, mouth = switch (style) {
			case CHEST -> chest(g, t, cx);
			case ROULETTE -> roulette(g, t, cx);
			case CASE -> strip(g, t, cx);
			case COLOUR -> shift(g, t, cx);
		};
		// The card: out of the chest; over the others, dimmed behind it.
		float rise = ease(clamp((t - cardStart) / (cardEnd - cardStart)));
		if (rise > 0) {
			int h = Card.height(analysis), y;
			if (style == Style.CHEST) y = Math.max(4, Math.round(mouth - rise * (h + 18 * Math.min(5f, height / 72f)))); // ends above the open lid
			else {
				g.fill(0, 0, width, height, Math.round(rise * 0xB4) << 24);
				y = Math.round(height / 2f - h / 2f + (1 - rise) * 24);
			}
			Card.draw(g, analysis, stack, Math.round(cx) - Card.width(analysis) / 2, y);
		}
		if (t > cardEnd) Ui.textCenter(g, Ui.t("Click to close", Ui.SMALL), Math.round(cx), height - 16, Ui.HINT);
	}

	/** The colour under the marker changed: a tick, higher and softer as it slows. */
	private void tick(int i) {
		if (i == last) return;
		last = i;
		sound(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 1.6f));
	}

	private void sound(SimpleSoundInstance s) {
		minecraft.getSoundManager().play(s);
	}

	/** The chest pops in and shakes harder and harder, its lid cracking open on other colours, then swings open on the piece's. Its mouth's y. */
	private float chest(GuiGraphicsExtractor g, float t, float cx) {
		float cy = height * 0.68f, scale = Math.min(5f, height / 72f) * backOut(clamp(t / POP_END));
		double yaw = YAW + 0.06 * Math.sin(t * 0.9), lift = 0, peek = 0;
		int glow = analysis.grade() != null ? Lines.tierColor(analysis.grade()) : analysis.kind().rgb;
		if (t < shakeEnd) {
			float k = clamp((t - POP_END) / (shakeEnd - POP_END));
			yaw += Math.sin(t * 38) * 0.10 * k;
			lift = Math.abs(Math.sin(t * 19)) * 3 * k * k;
			if (t > POP_END) {
				int n = (int) ((t - POP_END) / PEEK);
				float s = (float) Math.sin(Math.PI * ((t - POP_END) / PEEK - n));
				peek = s * s * (0.12 + 0.2 * k);
				glow = colours[n % COLOURS];
				if (s > 0.2f && n != last) {
					last = n;
					sound(SimpleSoundInstance.forUI(SoundEvents.CHEST_OPEN, 1.5f, 0.3f));
				}
			}
		}
		float open = backOut(clamp((t - shakeEnd) / (openEnd - shakeEnd)));
		double lid = Math.max(peek, open * LID_OPEN);
		// Light out of the chest: brightest in the middle and at the chest, fading upward; a crack lets a little out.
		float light = open > 0 ? Math.min(1, open) : (float) Math.min(1, peek * 4.5);
		float[] m = Chest3D.mouth(cx, cy, scale, yaw, PITCH);
		if (light > 0) {
			int half = Math.round(scale * 9), bottom = Math.round(m[1]), top = bottom - Math.round(light * height * 0.55f);
			for (int dx = -half; dx < half; dx++) {
				float f = 1 - (dx * dx) / (float) (half * half);
				int a = Math.round(Math.min(1, light) * f * f * 170);
				g.fillGradient(Math.round(m[0]) + dx, top, Math.round(m[0]) + dx + 1, bottom, glow & 0xFFFFFF, a << 24 | glow & 0xFFFFFF);
			}
		}
		CHEST.draw(g, cx, (float) (cy - lift * scale), scale, yaw, PITCH, lid);
		return Chest3D.mouth(cx, cy, scale, yaw, PITCH)[1];
	}

	/** A wheel of colours spins under the pointer at its top, slower and slower; the piece under the pointer in its middle. */
	private float roulette(GuiGraphicsExtractor g, float t, float cx) {
		float cy = height * 0.45f, r = Math.min(height * 0.32f, 110) * backOut(clamp(t / POP_END));
		int size = Math.round(2 * Math.min(height * 0.32f, 110) * Ui.k);
		if (size != wheelPx) wheel(size);
		double phi = turn(target, jitter) * spin(t);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) phi);
		pose.scale(r * 2 / size, r * 2 / size);
		g.blit(RenderPipelines.GUI_TEXTURED, WHEEL, -size / 2, -size / 2, 0, 0, size, size, size, size);
		pose.popMatrix();
		int i = under(phi);
		tick(i);
		// The pointer: a triangle over the rim, pointing down.
		int px = Math.round(cx), top = Math.round(cy - r) - 6;
		for (int k = 0; k < 9; k++) g.fill(px - 9 + k, top + k, px + 9 - k, top + k + 1, Ui.ACCENT);
		Ui.circle(g, cx, cy, 22, Ui.alpha(tierRgb(i), 0.45f));
		Ui.item(g, pieces[i], cx - 16, cy - 16, 2);
		tierChip(g, i, cx, cy + Math.min(height * 0.32f, 110) + 8);
		return cy;
	}

	/** The roulette's disc: a wedge per colour, thin dark lines between them, a dark rim and hub; its edge smoothed over a pixel. */
	private void wheel(int size) {
		NativeImage img = new NativeImage(size, size, false);
		double r = size / 2.0, wedge = 2 * Math.PI / WEDGES;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double dx = x + 0.5 - r, dy = y + 0.5 - r, d = Math.hypot(dx, dy), alpha = Math.clamp(r - d, 0, 1);
				double a = (Math.atan2(dy, dx) + 2 * Math.PI) % (2 * Math.PI), edge = Math.min(a % wedge, wedge - a % wedge) * d;
				int w = (int) (a / wedge) % WEDGES, rgb = edge < 1 && d > r * 0.3 ? 0x111014 : d > r * 0.92 ? grades[w] == null ? 0x2A2219 : Lines.tierColor(grades[w]) : d < r * 0.3 ? 0x15141A : colours[w];
				img.setPixel(x, y, (int) Math.round(alpha * 255) << 24 | rgb);
			}
		}
		minecraft.getTextureManager().register(WHEEL, new DynamicTexture(() -> "colorviewer roulette", img));
		wheelPx = size;
	}

	/** A row of pieces scrolls by under a marker, as a case opening, slower and slower; each with its colour under it. */
	private float strip(GuiGraphicsExtractor g, float t, float cx) {
		int tw = 56, th = 62, w = Math.min(width - 40, tw * 9), x0 = Math.round(cx - w / 2f), y0 = Math.round(height * 0.4f - th / 2f);
		float pos = (target + jitter) * spin(t);
		g.fill(x0 - 3, y0 - 3, x0 + w + 3, y0 + th + 3, 0xFF1B1A22);
		g.enableScissor(x0, y0, x0 + w, y0 + th);
		for (int i = Math.max(0, (int) (pos - w / 2f / tw) - 1); i <= Math.min(COLOURS - 1, (int) (pos + w / 2f / tw) + 1); i++) {
			float x = cx + (i - pos) * tw - tw / 2f;
			Ui.panel(g, x + 2, y0 + 2, tw - 4, th - 4, 5, grades[i] == null ? Ui.GHOST : Ui.soft(tierRgb(i)), tierRgb(i));
			tierChip(g, i, x + tw / 2f, y0 + 5);
			Ui.item(g, pieces[i], x + tw / 2f - 14, y0 + 19, 1.75f);
			Ui.round(g, x + 6, y0 + th - 11, tw - 12, 4, 2, 0xFF000000 | colours[i]);
		}
		g.disableScissor();
		tick(Math.round(pos));
		g.fill(Math.round(cx) - 1, y0 - 8, Math.round(cx) + 1, y0 + th + 8, Ui.ACCENT); // the marker
		return y0;
	}

	/** The piece, big, changes colour slower and slower until it stops on its own; its hex under it. */
	private float shift(GuiGraphicsExtractor g, float t, float cx) {
		float cy = height * 0.42f, s = 5 * backOut(clamp(t / POP_END));
		int i = Math.min(COLOURS - 1, (int) (target * spin(t)));
		tick(i);
		Ui.circle(g, cx, cy, 58, Ui.alpha(tierRgb(i), 0.3f));
		Ui.circle(g, cx, cy, 44, Ui.alpha(0xFF000000 | colours[i], 0.22f));
		Ui.item(g, pieces[i], cx - 8 * s, cy - 8 * s, s);
		Ui.textCenter(g, Ui.t(String.format("#%06X", colours[i]), Ui.BOLD), cx, cy + 64, 0xFF000000 | colours[i]);
		tierChip(g, i, cx, cy + 78);
		return cy;
	}

	/** The i-th colour's tier colour (its outline); a dark edge when it has no grade. */
	private int tierRgb(int i) {
		return grades[i] == null ? Ui.FIELD_EDGE : 0xFF000000 | Lines.tierColor(grades[i]);
	}

	/** The i-th colour's tier, as on its card, in a chip centred on cx; none without a grade. */
	private void tierChip(GuiGraphicsExtractor g, int i, float cx, float y) {
		if (grades[i] == null) return;
		String s = grades[i].tier().name();
		int c = Lines.tierColor(grades[i]);
		Ui.chip(g, s, cx - (Ui.width(Ui.t(s, Ui.LABEL)) + 8) / 2f, y, 0xFF000000 | c, Ui.soft(c), Ui.edge(c));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (t() > 0.3f) onClose();
		return true;
	}

	@Override
	public void onClose() {
		var to = back;
		back = null;
		if (to != null) minecraft.gui.setScreen(to);
		else super.onClose();
	}

	@Override
	public void tick() {
		if (back != null && done && t() > cardEnd + HOLD) onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}

	private static float ease(float v) {
		return 1 - (1 - v) * (1 - v) * (1 - v);
	}

	/** Ease out with a small overshoot past 1 before settling. */
	private static float backOut(float v) {
		float c = 1.7f, x = v - 1;
		return 1 + (c + 1) * x * x * x + c * x * x;
	}
}
