package dev.colorviewer.core;

/**
 * A colour a piece can be measured against.
 * @param itemId the armor piece this colour belongs to (ARMOR and PHASE), else null
 */
public record Target(String name, String hex, Source source, String itemId) {
	/** SEYMOUR: a colour only SeymourAnalyzer's list has. */
	public enum Source {ARMOR, PHASE, DYE, FADE, MINECRAFT, PURE, FAIRY, CRYSTAL, SPOOK, SEYMOUR}

	public Target(String name, String hex, Source source) {
		this(name, hex, source, null);
	}
}
