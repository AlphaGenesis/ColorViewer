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
		private final Ui.Ease hover = new Ui.Ease(), sel = new Ui.Ease();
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
			int color;
			switch (look) {
				case PRIMARY -> {
					if (active) Ui.accent(g, getX(), getY(), width, height, 0.5f + 0.5f * h);
					else Ui.round(g, getX(), getY(), width, height, 8, Ui.GHOST);
					color = active ? 0xFFFFFFFF : Ui.HINT;
				}
				case TOGGLE -> {
					Ui.panel(g, getX(), getY(), width, height, 8, on ? Ui.GOOD_BG : Ui.mix(Ui.GHOST, Ui.GHOST_HOVER, h), on ? Ui.GOOD_EDGE : Ui.FIELD_EDGE);
					color = on ? Ui.GOOD_TEXT : Ui.mix(Ui.SOFT, Ui.TEXT, h);
				}
				case GHOST -> {
					Ui.panel(g, getX(), getY(), width, height, 8, Ui.mix(Ui.GHOST, Ui.GHOST_HOVER, h), isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
					color = active ? Ui.mix(Ui.TEXT, 0xFFFFFFFF, h) : Ui.HINT;
				}
				case ROUND -> {
					float r = Math.min(width, height) / 2f;
					Ui.circle(g, getX() + width / 2f, getY() + height / 2f, r, Ui.mix(Ui.GHOST, Ui.GHOST_HOVER, h));
					Ui.ring(g, getX() + width / 2f, getY() + height / 2f, r, h > 0.5f ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
					color = 0xFFFFFFFF;
				}
				default -> {
					// Chosen: the orange gradient; else a dark pill with a thin edge, lighter under the mouse.
					if (s > 0.5f) Ui.accent(g, getX(), getY(), width, height, s);
					else Ui.panel(g, getX(), getY(), width, height, 8, Ui.mix(Ui.GHOST, Ui.GHOST_HOVER, h), Ui.FIELD_EDGE);
					color = s > 0.5f ? 0xFFFFFFFF : Ui.mix(Ui.SOFT, Ui.TEXT, h);
				}
			}
			float cx = getX() + width / 2f, cy = getY() + height / 2f;
			if (glyph != null) {
				// The icon, then the label, the two centred together.
				float total = iconW == 9 ? 9 : 13 + Ui.width(c) - 1, x0 = cx - total / 2f;
				int argb = glyphArgb.getAsInt();
				Icons.draw(g, glyph, x0, cy - 4.5f, 9, argb != 0 ? argb : color);
				if (iconW == 13) Ui.textMiddle(g, c, x0 + 13 + (Ui.width(c) - 1) / 2f, cy, color);
			} else if (!Ui.icon(g, label.get(), cx, cy, color)) Ui.textMiddle(g, c, cx, cy, color);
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
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}
}
