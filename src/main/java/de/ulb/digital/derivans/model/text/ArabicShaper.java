package de.ulb.digital.derivans.model.text;

import java.util.HashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;


/**
 * 
 * Contextual shaping for arabic script into Unicode
 * Arabic Presentation Forms (U+FB50..U+FEFF).
 * 
 * Engine-neutral, pure text transformation: the resultant
 * string remains in logical character order. Reordering for
 * right-to-left display stays responsibility of the rendering
 * adapter, which paints visual order (open-source iText and
 * PDFBox perform no bidi reordering themselves) - cf.
 * docs/RTL-Text-Rendering.md.
 * 
 * Implemented rules:
 * - joining types dual / right-joining / non-joining / causing (tatweel)
 * - combining marks are transparent and pass through unchanged
 * - mandatory lam-alef ligatures (with madda / hamza above / hamza below)
 * 
 * Please note:
 * Shaped text extracts as presentation forms, *not* as base characters.
 * PDFBox-based extraction reverses the visual run and normalizes (NFKC)
 * back to base characters; iText's own extractor passes the painted
 * presentation forms through. For text layers primarily used for fulltext
 * search and copy/paste keep shaping disabled (default) - cf.
 * docs/RTL-Text-Rendering.md.
 * 
 * @author hartwig
 */
public final class ArabicShaper {

	public static final Logger LOGGER = LogManager.getLogger(ArabicShaper.class);

	// indices within the per-base form table
	private static final int ISOLATED = 0;
	private static final int FINAL = 1;
	private static final int INITIAL = 2;
	private static final int MEDIAL = 3;

	// joining types
	private static final int TRANSPARENT = -2;
	private static final int NON_JOINING = 0;
	private static final int RIGHT_JOINING = 1;
	private static final int DUAL_JOINING = 2;
	private static final int CAUSING = 3;

	// tatweel (kashida) - connects both sides without own shape
	private static final char TATWEEL = 0x0640;

	// lam, first component of the mandatory ligatures
	private static final char LAM = 0x0644;

	/**
	 * Contextual forms per base character:
	 * isolated, final, initial, medial - whereby
	 * right-joining letters provide only isolated and final,
	 * non-joining letters only isolated forms.
	 * 
	 * Cf. UnicodeData.txt ArabicShaping.txt and the
	 * Arabic Presentation Forms blocks.
	 */
	private static final Map<Integer, int[]> FORMS = new HashMap<>();

	/**
	 * Mandatory lam-alef ligatures, keyed by alef variant:
	 * isolated and final form.
	 */
	private static final Map<Integer, int[]> LAM_ALEF = new HashMap<>();

	static {
		// base : isolated final initial medial
		String[] spec = {
			// hamza - non joining
			"0621 FE80",
			// right-joining
			"0622 FE81 FE82", "0623 FE83 FE84", "0624 FE85 FE86", "0625 FE87 FE88",
			"0627 FE8D FE8E", "0629 FE93 FE94", "062F FEA9 FEAA", "0630 FEAB FEAC",
			"0631 FEAD FEAE", "0632 FEAF FEB0", "0648 FEED FEEE", "0649 FEEF FEF0",
			"0671 FB50 FB51", "0698 FB8A FB8B", "06C0 FBA4 FBA5", "06D2 FBAE FBAF",
			// dual-joining
			"0626 FE89 FE8A FE8B FE8C", "0628 FE8F FE90 FE91 FE92", "062A FE95 FE96 FE97 FE98",
			"062B FE99 FE9A FE9B FE9C", "062C FE9D FE9E FE9F FEA0", "062D FEA1 FEA2 FEA3 FEA4",
			"062E FEA5 FEA6 FEA7 FEA8", "0633 FEB1 FEB2 FEB3 FEB4", "0634 FEB5 FEB6 FEB7 FEB8",
			"0635 FEB9 FEBA FEBB FEBC", "0636 FEBD FEBE FEBF FEC0", "0637 FEC1 FEC2 FEC3 FEC4",
			"0638 FEC5 FEC6 FEC7 FEC8", "0639 FEC9 FECA FECB FECC", "063A FECD FECE FECF FED0",
			"0641 FED1 FED2 FED3 FED4", "0642 FED5 FED6 FED7 FED8", "0643 FED9 FEDA FEDB FEDC",
			"0644 FEDD FEDE FEDF FEE0", "0645 FEE1 FEE2 FEE3 FEE4", "0646 FEE5 FEE6 FEE7 FEE8",
			"0647 FEE9 FEEA FEEB FEEC", "064A FEF1 FEF2 FEF3 FEF4", "067E FB56 FB57 FB58 FB59",
			"0686 FB7A FB7B FB7C FB7D", "06A9 FB8E FB8F FB90 FB91", "06AF FB92 FB93 FB94 FB95",
			"06CC FBFC FBFD FBFE FBFF"
		};
		for (String line : spec) {
			String[] tokens = line.split(" ");
			int base = Integer.parseInt(tokens[0], 16);
			int[] forms = new int[tokens.length - 1];
			for (int i = 1; i < tokens.length; i++) {
				forms[i - 1] = Integer.parseInt(tokens[i], 16);
			}
			FORMS.put(base, forms);
		}
		// lam + alef variant : isolated, final
		LAM_ALEF.put(0x0622, new int[] { 0xFEF5, 0xFEF6 });
		LAM_ALEF.put(0x0623, new int[] { 0xFEF7, 0xFEF8 });
		LAM_ALEF.put(0x0625, new int[] { 0xFEF9, 0xFEFA });
		LAM_ALEF.put(0x0627, new int[] { 0xFEFB, 0xFEFC });
	}

	private ArabicShaper() {
	}

	/**
	 * 
	 * Determine joining type of a character with respect
	 * to arabic script shaping:
	 * dual-joining, right-joining, non-joining, causing
	 * (tatweel) or transparent (combining marks).
	 * Non-arabic characters are non-joining.
	 * 
	 * @param c character to inspect
	 * @return joining type constant
	 */
	private static int joiningType(char c) {
		int type = Character.getType(c);
		if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
				|| type == Character.COMBINING_SPACING_MARK) {
			return TRANSPARENT;
		}
		if (c == TATWEEL) {
			return CAUSING;
		}
		int[] forms = FORMS.get((int) c);
		if (forms == null) {
			return NON_JOINING;
		}
		if (forms.length == 4) {
			return DUAL_JOINING;
		}
		if (forms.length == 2) {
			return RIGHT_JOINING;
		}
		return NON_JOINING;
	}

	/**
	 * 
 * Index of the closest previous character which connects
	 * to the character at given index, skipping transparent
	 * combining marks. Only dual-joining letters and tatweel
	 * connect to their successor.
	 * 
	 * @param src character sequence
	 * @param index position to inspect from
	 * @return index of connecting predecessor or -1
	 */
	private static int indexPrevJoiner(char[] src, int index) {
		for (int j = index - 1; j >= 0; j--) {
			int type = joiningType(src[j]);
			if (type == TRANSPARENT) {
				continue;
			}
			return (type == DUAL_JOINING || type == CAUSING) ? j : -1;
		}
		return -1;
	}

	/**
	 * 
	 * Whether the character at given index connects to its
	 * successor: only dual-joining letters and tatweel may,
	 * and only if the successor connects to its predecessor
	 * (dual-joining, right-joining or tatweel).
	 * 
	 * @param src character sequence
	 * @param index position to inspect from
	 * @return true if joined to next character
	 */
	private static boolean joinsNext(char[] src, int index) {
		int ownType = joiningType(src[index]);
		if (ownType != DUAL_JOINING && ownType != CAUSING) {
			return false;
		}
		for (int j = index + 1; j < src.length; j++) {
			int type = joiningType(src[j]);
			if (type == TRANSPARENT) {
				continue;
			}
			return type == DUAL_JOINING || type == RIGHT_JOINING || type == CAUSING;
		}
		return false;
	}

	private static boolean isAlefVariant(char c) {
		return c == 0x0622 || c == 0x0623 || c == 0x0625 || c == 0x0627;
	}

	/**
	 * 
	 * Shape logical-order arabic script text into contextual
	 * presentation forms. Non-arabic characters, combining
	 * marks and characters without contextual forms pass
	 * through unchanged, the character order remains logical.
	 * 
	 * @param logical text in logical order
	 * @return text with contextual presentation forms
	 */
	public static String shape(String logical) {
		if (logical == null || logical.isEmpty()) {
			return logical;
		}
		char[] src = logical.toCharArray();
		StringBuilder out = new StringBuilder(src.length);
		for (int i = 0; i < src.length; i++) {
			char c = src[i];
			int[] forms = FORMS.get((int) c);
			if (forms == null) {
				out.append(c);
				continue;
			}
			int prevJoiner = indexPrevJoiner(src, i);
			boolean joinsPrev = prevJoiner > -1;
			// mandatory lam-alef ligature: replace emitted lam form
			if (joinsPrev && isAlefVariant(c) && src[prevJoiner] == LAM) {
				int[] ligature = LAM_ALEF.get((int) c);
				if (ligature != null) {
					boolean lamJoinsPrev = indexPrevJoiner(src, prevJoiner) > -1;
					out.setCharAt(out.length() - 1, (char) (lamJoinsPrev ? ligature[1] : ligature[0]));
					continue;
				}
			}
			int form;
			if (forms.length == 4) {
				boolean nextJoin = joinsNext(src, i);
				if (joinsPrev && nextJoin) {
					form = MEDIAL;
				} else if (joinsPrev) {
					form = FINAL;
				} else if (nextJoin) {
					form = INITIAL;
				} else {
					form = ISOLATED;
				}
			} else {
				// right-joining or non-joining: no initial / medial forms
				form = joinsPrev ? FINAL : ISOLATED;
			}
			// prevent java.lang.ArrayIndexOutOfBoundsException: Index 1 out of bounds for length 1
			// while rendering p75 of rahbar-01-1981185920_88214
			if (form > forms.length - 1) {
				LOGGER.error("invalid idx {} - fail to shape {}", form, logical);
				return logical;
			}
			int shaped = forms[form];
			out.append(shaped == 0 ? c : (char) shaped);
		}
		return out.toString();
	}
}
