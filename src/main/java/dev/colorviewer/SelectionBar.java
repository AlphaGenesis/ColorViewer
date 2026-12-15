package dev.colorviewer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Floats at the bottom of a list while rows are selected, as on a web page: how many, what to do with them, Clear. */
final class SelectionBar {
	private static final int H = 26, BTN_H = 18;
	private final IntSupplier count;
	private final List<String> labels = new ArrayList<>(), icons = new ArrayList<>();
	private final List<Runnable> runs = new ArrayList<>();
	/** This frame's buttons (the actions, then Clear): their x and width; the bar's left, width and top. */
	int[] bx = new int[0], bw = new int[0];
	int left, width, top;

	SelectionBar(IntSupplier count, Runnable clear) {
		this.count = count;
		action("Clear", null, clear);
	}

	/** An action, its icon (Icons' name, or null); added left of Clear. */
	SelectionBar action(String label, String icon, Runnable run) {
		int at = Math.max(0, labels.size() - 1);
		labels.add(at, label);
		icons.add(at, icon);
		runs.add(at, run);
		return this;
	}

	boolean shown() {
		return count.getAsInt() > 0;
	}

	/** The top of the bar while it shows (lists keep their last row above it), for a screen ph high. */
	static int top(int ph) {
		return ph - 10 - H;
	}

	private Component head() {
		return Ui.t(count.getAsInt() + " selected", Ui.BODY);
	}

	private void layout(int pw, int ph) {
		int n = labels.size();
		bx = new int[n];
		bw = new int[n];
		int x = 12 + Ui.width(head()) + 10;
		for (int i = 0; i < n; i++) {
			bw[i] = Ui.width(Ui.t(labels.get(i), Ui.BODY)) + (i == n - 1 ? 12 : 16) + (icons.get(i) != null ? 12 : 0);
			bx[i] = x;
			x += bw[i] + 4;
		}
		width = x + 2;
		left = (pw - width) / 2;
		top = top(ph);
	}

	void draw(GuiGraphicsExtractor g, int mx, int my, int pw, int ph) {
		if (!shown()) return;
		layout(pw, ph);
		Ui.round(g, left - 3, top + 2, width + 6, H + 5, 14, 0x60000000); // a soft shadow
		Ui.panel(g, left, top, width, H, 12, Ui.SOLID, Ui.ACCENT_EDGE);
		String n = String.valueOf(count.getAsInt());
		Component num = Ui.t(n, Ui.BOLD);
		Ui.text(g, num, left + 12, top + 9, Ui.ACCENT);
		Ui.text(g, Ui.t(" selected", Ui.BODY), left + 12 + Ui.width(num) - 1, top + 9, Ui.TEXT);
		int last = labels.size() - 1;
		for (int i = 0; i <= last; i++) {
			int x = left + bx[i], y = top + (H - BTN_H) / 2;
			boolean over = mx >= x && mx < x + bw[i] && my >= y && my < y + BTN_H;
			float dy = i < last ? Ui.button(g, x, y, bw[i], BTN_H, 8, Ui.RAISED, Ui.RAISED_EDGE, over) : 0;
			int c = i == last ? over ? Ui.TEXT : Ui.MUTED : over ? 0xFFFFFFFF : Ui.TEXT, tx = x + (i == last ? 6 : 8);
			g.pose().pushMatrix();
			g.pose().translate(0, dy);
			if (icons.get(i) != null) {
				Icons.draw(g, icons.get(i), tx, y + 4.5f, 9, c);
				tx += 12;
			}
			Ui.text(g, Ui.t(labels.get(i), Ui.BODY), tx, y + 5, c);
			g.pose().popMatrix();
		}
	}

	/** A click on one of its buttons: done; anywhere on the bar: taken (the rows under it stay as they were). */
	boolean clicked(double mx, double my) {
		if (!shown() || mx < left || mx >= left + width || my < top || my >= top + H) return false;
		for (int i = 0; i < labels.size(); i++) if (mx >= left + bx[i] && mx < left + bx[i] + bw[i]) runs.get(i).run();
		return true;
	}
}
