package de.ulb.digital.derivans.model.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 
 * Inspect contextual shaping behavior
 * for arabic script.
 *
 * @author hartwig
 */
class TestArabicShaper {

	/**
	 * 
	 * "دیبا" (diploma): dal isolated, farsi yeh initial,
	 * beh medial, alef final.
	 * 
	 */
	@Test
	void testShapingPersianWordDiba() {
		String shaped = ArabicShaper.shape("دیبا");
		assertEquals("\uFEA9\uFBFE\uFE92\uFE8E", shaped);
	}

	/**
	 * 
	 * "کرده": keheh initial, reh final, dal isolated
	 * (reh is right-joining and does not connect onwards),
	 * heh isolated.
	 * 
	 */
	@Test
	void testShapingPersianWordKardeh() {
		String shaped = ArabicShaper.shape("کرده");
		assertEquals("\uFB90\uFEAE\uFEA9\uFEE9", shaped);
	}

	/**
	 * 
	 * "مثلاً": meem initial, teh marbuta... rather theh medial,
	 * mandatory lam-alef ligature in final form, tanween passes through.
	 * 
	 */
	@Test
	void testShapingWithLamAlefLigatureAndMark() {
		String shaped = ArabicShaper.shape("مثلاً");
		assertEquals("\uFEE3\uFE9C\uFEFC\u064B", shaped);
	}

	/**
	 * 
	 * Mandatory lam-alef ligature: isolated when the lam
	 * itself is unconnected, final when the lam joins
	 * to a preceding letter.
	 * 
	 */
	@Test
	void testShapingLamAlefForms() {
		assertEquals("\uFEFB", ArabicShaper.shape("لا"));
		assertEquals("\uFE91\uFEFC", ArabicShaper.shape("بلا"));
	}

	/**
	 * 
	 * Non-arabic characters pass through unchanged,
	 * embedding position irrelevant.
	 * 
	 */
	@Test
	void testShapingPassThroughNonArabic() {
		assertEquals("Der Brief 1492!", ArabicShaper.shape("Der Brief 1492!"));
		assertEquals("Der \uFEA9\uFBFE\uFE92\uFE8E", ArabicShaper.shape("Der دیبا"));
	}

	/**
	 * 
	 * Corner cases: null, empty and tatweel sequences.
	 * 
	 */
	@Test
	void testShapingCornerCases() {
		assertEquals(null, ArabicShaper.shape(null));
		assertEquals("", ArabicShaper.shape(""));
		// tatweel (kashida) connects neighbours and passes through:
		// beh initial, tatweel, teh final
		assertEquals("\uFE91\u0640\uFE96", ArabicShaper.shape("\u0628\u0640\u062A"));
	}

	/**
	 * 
	 * Key property: shaped text normalizes (NFKC) back
	 * to the logical base characters, hence remains
	 * comparable for search after normalization.
	 * 
	 * @param logical
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"دیبا",
		"کرده اند مثلاً",
		"سلام",
		"باندوختۀ اند",
		"Der Brief کرده اند",
		"الله audi توقف"
	})
	void testShapingRoundTripNfkc(String logical) {
		String shaped = ArabicShaper.shape(logical);
		String normalized = Normalizer.normalize(shaped, Normalizer.Form.NFKC);
		assertEquals(logical, normalized);
	}
}
