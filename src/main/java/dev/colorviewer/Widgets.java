package dev.colorviewer;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Widgets: text buttons in several looks and toggle tiles. */
final class Widgets {
	private Widgets() {}

	/**
	 * GHOST: a dark pill with an edge; PRIMARY: the orange gradient; TAB: the orange gradient when selected, a dark pill
	 * otherwise; TOGGLE: a dark pill, green when selected; ROUND: a dark disc with an edge (back, close).
	 */
	enum Look {GHOST, PRIMARY, TAB, TOGGLE, ROUND}

	static final class TextButton extends AbstractButton {
		private final Look look;
		private final BooleanSupplier selected;
		private final Runnable action;
		private final Supplier<String> label;
		private final Ui.Ease hover = new Ui.Ease(), sel = new Ui.Ease(), press = new Ui.Ease();
		/** Held down by the mouse; when it was last pressed (a quick click still shows it sink). */
		private boolean held;
		private long pressedAt;
		/** A 7 × 7 icon left of the label (Ui.glyph), and its colour (0: the label's). */
		private String glyph;
		private java.util.function.IntSupplier glyphArgb;

		/** Puts an icon (Ui.glyph's name) left of the label. */
		TextButton icon(String name, int argb) {
			return icon(name, () -> argb);
		}

		/** The same, its colour as it is at each frame. */
		TextButton icon(String name, java.util.function.IntSupplier argb) {
			glyph = name;
			glyphArgb = argb;
			return this;
		}

		TextButton(int x, int y, int w, int h, String label, Look look, BooleanSupplier selected, Runnable action) {
			this(x, y, w, h, () -> label, look, selected, action);
		}

		TextButton(int x, int y, int w, int h, Supplier<String> label, Look look, BooleanSupplier selected, Runnable action) {
			super(x, y, w, h, Component.literal(label.get()));
			this.label = label;
			this.look = look;
			this.selected = selected;
			this.action = action;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			held = true;
			pressedAt = System.nanoTime();
			action.run();
			setMessage(Component.literal(label.get()));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
			float h = hover.to(isHoveredOrFocused() && active ? 1 : 0, 0.05f);
			boolean on = selected != null && selected.getAsBoolean();
			float s = sel.to(on ? 1 : 0, 0.06f);
			int iconW = glyph == null ? 0 : label.get().isEmpty() ? 9 : 13;
			Component c = Ui.fit(label.get(), Ui.BODY, look == Look.ROUND ? width - 2 : width - 10 - iconW); // never past its edges
			// Raised over its rim: it sinks under the mouse, all the way while pressed; a chosen tab or a toggle on stays sunk.
			if (!isHovered()) held = false;
			boolean down = active && (held || System.nanoTime() - pressedAt < 150_000_000L);
			float p = Math.max(press.to(down ? 1 : 0, 0.03f), look == Look.TOGGLE || look == Look.TAB ? s : 0), x = getX(), y = getY();
			boolean chosen = look == Look.PRIMARY || look == Look.TAB && s > 0.5f;
			int fill = chosen ? Ui.ORANGE : look == Look.TOGGLE && on ? Ui.GOOD_BG : Ui.RAISED;
			int edge = chosen ? Ui.ORANGE_EDGE : look == Look.TOGGLE && on ? Ui.GOOD_EDGE : isFocused() ? Ui.ACCENT_EDGE : Ui.RAISED_EDGE;
			int color = !active ? Ui.HINT : chosen ? 0xFFFFFFFF : look == Look.TOGGLE && on ? Ui.GOOD_TEXT : Ui.mix(Ui.SOFT, 0xFFFFFFFF, h);
			float dy;
			if (look == Look.ROUND) dy = Ui.roundButton(g, x + width / 2f, y + height / 2f, Math.min(width, height) / 2f, Ui.RAISED, h > 0.5f ? Ui.ACCENT_EDGE : Ui.RAISED_EDGE, active && isHovered());
			else if (!active) {
				Ui.panel(g, x, y + Ui.RIM, width, height - Ui.RIM, 8, 0xFF1F1E27, Ui.RAISED_EDGE); // off: flat, sunk
				dy = Ui.RIM / 2f;
			} else dy = Ui.button(g, x, y, width, height, 8, fill, edge, h, p);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(0, dy);
			float cx = x + width / 2f, cy = y + height / 2f;
			if (glyph != null) {
				// The icon, then the label, the two centred together.
				float total = iconW == 9 ? 9 : 13 + Ui.width(c) - 1, x0 = cx - total / 2f;
				int argb = glyphArgb.getAsInt();
				Icons.draw(g, glyph, x0, cy - 4.5f, 9, argb != 0 ? argb : color);
				if (iconW == 13) Ui.textMiddle(g, c, x0 + 13 + (Ui.width(c) - 1) / 2f, cy, color);
			} else if (!Ui.icon(g, label.get(), cx, cy, color)) Ui.textMiddle(g, c, cx, cy, color);
			pose.popMatrix();
		}

		@Override
		public void onRelease(net.minecraft.client.input.MouseButtonEvent e) {
			held = false;
			super.onRelease(e);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	/** A check box, a coloured dot, a title and one line of explanation; the whole tile toggles. */
	static final class Tile extends AbstractButton {
		private final String title, text;
		private final int dot;
		private final BooleanSupplier on;
		private final Runnable flip;
		private final Ui.Ease hover = new Ui.Ease();

		Tile(int x, int y, int w, int h, String title, String text, int dot, BooleanSupplier on, Runnable flip) {
			super(x, y, w, h, Component.literal(title));
			this.title = title;
			this.text = text;
			this.dot = dot;
			this.on = on;
			this.flip = flip;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			flip.run();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
			float h = hover.to(isHoveredOrFocused() ? 1 : 0, 0.05f);
			Ui.panel(g, getX(), getY(), width, height, 8, Ui.mix(Ui.CARD, Ui.ROW_HOVER, h), Ui.mix(Ui.CARD_EDGE, Ui.ACCENT_EDGE, Math.max(h * 0.6f, isFocused() ? 1 : 0)));
			float mid = getY() + height / 2f;
			Dropdown.box(g, getX() + 8, mid - 5, on.getAsBoolean() ? 1 : 0); // as the menus' and the lists' boxes
			Ui.circle(g, getX() + 27, mid, 2.5f, dot);
			boolean twoLines = !text.isEmpty() && height >= 24;
			Ui.text(g, Ui.fit(title, Ui.BODY, width - 44), getX() + 36, twoLines ? getY() + 7 : Math.round(mid - 4), Ui.TEXT);
			if (twoLines) Ui.text(g, Ui.fit(text, Ui.SMALL, width - 44), getX() + 36, getY() + 18, Ui.DIM);
			else if (!text.isEmpty()) {
				// One line: what it does after its name, dimmer.
				int tx = getX() + 36 + Math.min(Ui.width(Ui.t(title, Ui.BODY)), width - 44) + 6;
				Ui.text(g, Ui.fit(text, Ui.SMALL, getX() + width - 8 - tx), tx, Math.round(mid - 4), Ui.DIM);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	/** A settings row that is on or off: its name, what it does under it, its box at the right; the whole row toggles. */
	static final class Option extends AbstractButton {
		private final String title, text;
		private final BooleanSupplier on;
		private final Runnable flip;
		private final Ui.Ease hover = new Ui.Ease();

		Option(int x, int y, int w, int h, String title, String text, BooleanSupplier on, Runnable flip) {
			super(x, y, w, h, Component.literal(title));
			this.title = title;
			this.text = text;
			this.on = on;
			this.flip = flip;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			flip.run();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
			float h = hover.to(isHoveredOrFocused() ? 1 : 0, 0.05f);
			if (h > 0) Ui.round(g, getX() + 4, getY() + 2, width - 8, height - 4, 7, Ui.alpha(Ui.ROW_HOVER, h));
			SettingsRow.text(g, getX(), getY(), width - 24, title, text);
			Dropdown.box(g, getX() + width - 22, getY() + height / 2f - 5, on.getAsBoolean() ? 1 : 0);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	/** How a settings row writes its name and, under it, what it does (w wide: never cut, the sentences are short). */
	static final class SettingsRow {
		private SettingsRow() {}

		static void text(GuiGraphicsExtractor g, int x, int y, int w, String title, String text) {
			Ui.text(g, Ui.fit(title, Ui.BODY, w - 14), x + 12, y + 8, Ui.TEXT);
			Ui.text(g, Ui.fit(text, Ui.SMALL, w - 14), x + 12, y + 20, Ui.DIM);
		}
	}
}
