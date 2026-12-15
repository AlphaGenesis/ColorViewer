package dev.colorviewer.core;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.Stream;

/**
 * A list's order: its own (col -1: newest first, or as given), or by a column whose name was clicked: once by it (helmet to
 * boots, 0x0x0x to FxFxFx, A to Z, rarest or fewest first), twice reversed, a third time its own again.
 */
public final class Sort {
	public int col = -1;
	public boolean desc;

	public void click(int c) {
		if (col != c) {
			col = c;
			desc = false;
		} else if (!desc) desc = true;
		else col = -1;
	}

	/** The rows in this order: by column (by(col)), else by own. */
	public <T> List<T> sort(Stream<T> rows, Comparator<T> own, IntFunction<Comparator<T>> by) {
		Comparator<T> c = col < 0 ? own : desc ? by.apply(col).reversed() : by.apply(col);
		return rows.sorted(c).toList();
	}
}
