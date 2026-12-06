package dev.colorviewer.core;

/**
 * A leather piece the player has seen, as kept in the collection.
 * @param slot  HELMET, CHESTPLATE, LEGGINGS or BOOTS
 * @param where the container it was last seen in
 * @param clean how untouched it is (not for Seymour pieces; null when unknown, scanned before it was kept)
 */
public record Piece(String uuid, String id, String name, String hex, String slot, Kind kind, String where, long seen, Cleanliness.Badge clean) {
	/** Cleanest first: hyperclean, clean, CER, anything more, unknown. */
	public int cleanRank() {
		return clean == null ? Cleanliness.Badge.values().length : clean.ordinal();
	}
}
