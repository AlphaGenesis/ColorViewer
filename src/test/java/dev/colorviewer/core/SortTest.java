package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SortTest {
	private static List<Integer> sorted(Sort s) {
		return s.sort(Stream.of(2, 3, 1), Comparator.<Integer>reverseOrder(), c -> Comparator.naturalOrder());
	}

	@Test
	void aHeaderClickedThreeTimesGoesAscendingThenReversedThenBackToTheListsOwnOrder() {
		Sort s = new Sort();
		assertEquals(List.of(3, 2, 1), sorted(s));
		s.click(0);
		assertEquals(List.of(1, 2, 3), sorted(s));
		s.click(0);
		assertEquals(List.of(3, 2, 1), sorted(s));
		assertEquals(true, s.desc);
		s.click(0);
		assertEquals(-1, s.col);
	}

	@Test
	void anotherColumnStartsAscending() {
		Sort s = new Sort();
		s.click(0);
		s.click(0);
		s.click(1);
		assertEquals(1, s.col);
		assertEquals(false, s.desc);
	}
}
