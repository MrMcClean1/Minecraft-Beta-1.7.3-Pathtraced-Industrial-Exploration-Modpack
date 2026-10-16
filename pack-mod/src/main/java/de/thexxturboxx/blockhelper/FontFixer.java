package de.thexxturboxx.blockhelper;

/**
 * Not the FontFixer jar-mod: a marker carried by the Beta PT Modpack's EE Balance. Block Helper 2.0.0 looks for this
 * class at every world join and, without it, prints three chat lines asking for FontFixer, a classic jar-mod that
 * can't be installed in this pack (Block Helper's own "fixernotify" setting doesn't turn them off). Nothing else in
 * Block Helper uses it; the pack's text draws fine without the jar-mod.
 */
public final class FontFixer {
    public static final String FIXER_VERSION = "2";

    private FontFixer() {}
}
