package de.ulb.digital.derivans.generate.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.ulb.digital.derivans.TestHelper;
import de.ulb.digital.derivans.TestResource;
import de.ulb.digital.derivans.config.TypeConfiguration;
import de.ulb.digital.derivans.IDerivans;
import de.ulb.digital.derivans.generate.GeneratorPDF;
import de.ulb.digital.derivans.model.DerivateFS;
import de.ulb.digital.derivans.model.pdf.PDFResult;
import de.ulb.digital.derivans.model.step.DerivateStepPDF;

/**
 * 
 * introspect rahbar farsi PDF result
 * 
 * @author hartwig
 *
 */
class TestPDFRahbarOCRWords {

	static PDFResult wordLvlResult;

	@TempDir
	static Path tempDir;

	static Path pdfPathWord;

	static String rahbar88120Page10 = "1981185920_88120_00000010";

	@BeforeAll
	static void setupBeforeClass() throws Exception {
		// arrange
		String word = "1981185920_88120_word";
		Path workDirWord = tempDir.resolve(word);
		pdfPathWord = workDirWord.resolve(word + ".pdf");
		Path pathImageMax = workDirWord.resolve("MAX");
		Files.createDirectories(pathImageMax);
		Path sourceOcr = TestResource.SHARE_IT_RAHBAR_88120.get();
		Path targetOcrDir = workDirWord.resolve("FULLTEXT");
		Files.createDirectories(targetOcrDir);
		Path targetOcr = targetOcrDir.resolve(sourceOcr.getFileName());
		Files.copy(sourceOcr, targetOcr);
		Path sourceImg = Path.of("src/test/resources/images/1981185920_88120_00000010.jpg");
		assertTrue(Files.exists(sourceImg));
		Files.copy(sourceImg, pathImageMax.resolve(sourceImg.getFileName()));
		DerivateStepPDF pdfStep = new DerivateStepPDF(IDerivans.IMAGE_DIR_MAX, ".");
		pdfStep.setImageDpi(300); // prevent re-scaling for testing
		pdfStep.setRenderTextLevel(TypeConfiguration.RENDER_LEVEL_WORD);
		pdfStep.setDebugTextLayer(true);
		pdfStep.setShapeText(true);
		pdfStep.setPathPDF(workDirWord.resolve("1981185920_88120_word.pdf"));
		DerivateFS derivate = new DerivateFS(workDirWord);
		derivate.init(TestHelper.ULB_MAX_PATH);
		GeneratorPDF pdfGenerator = new GeneratorPDF();
		pdfGenerator.setDerivate(derivate);
		pdfGenerator.setStep(pdfStep);
		pdfGenerator.create();
		wordLvlResult = pdfGenerator.getPDFResult();
	}

	@Test
	void testPDFWordLevelWritten() {
		assertTrue(Files.exists(pdfPathWord));
		assertTrue(Files.exists(wordLvlResult.getPath()));
	}

	/**
	 * 
	 * Original OCR
	 * line x:1017, y:342, w: 697, h:51
	 * word0001 x: 1061, y: 342, w: 60, h: 48, content: "دیبا"
	 * word0002 x: 1019, y: 350, w: 30, h: 40, content: "چه"
	 * image: 3173 x 2289 300 DPI =>
	 */
	@Test
	void testWordLevelPage01Line01ElementCoords() {
		var optLine01 = wordLvlResult.getPdfPages().get(0).getTextcontent();
		assertTrue(optLine01.isPresent());
		var line01 = optLine01.get().get(0);
		var baseline01 = line01.getBaseline();
		assertEquals(244.0, baseline01.getX1());
		assertEquals(410.0, baseline01.getX2());
		assertEquals(667.5, baseline01.getY1());
		assertEquals(678, line01.getBox().getMaxY());
		assertEquals(baseline01.getY1(), baseline01.getY2());
		assertEquals(166, baseline01.length());

		var word01 = line01.getChildren().get(0);
		var word02 = line01.getChildren().get(1);
		assertEquals(word01.getBox().getMaxY(), word02.getBox().getMaxY()); // same bottom line
	}

	/**
	 * 
	 * Ignore PDFBox's inferred whitespace and the position annotations
	 * added by TestHelper, both of which depend on font metrics.
	 * 
	 * @throws Exception
	 */
	@Test
	void testWordLevelPage01TextLength() throws Exception {
		var text = TestHelper.getTextAsSingleLine(pdfPathWord, 1).replaceAll("\\[x:[^\\]]+pt\\]", "");
		var normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC);
		assertEquals(1436, normalized.codePoints().filter(c -> !Character.isWhitespace(c)).count());
	}

	/**
	 *
	 * Regression: iText's showTextAligned anchors the paragraph's line
	 * box bottom (baseline minus font win-descender) at the given
	 * y-coordinate, which floated the rendered glyphs far above the
	 * OCR-derived baseline - most visible with Vazirmatn's large
	 * win-descender (.634 em vs. .236 em for DejaVu Sans).
	 * The rendered baseline (PDFBox, from page top) must coincide
	 * with the model baseline (from page bottom, asserted 667.5 above):
	 * page height 761.52pt => 94.02pt from top.
	 *
	 * @throws Exception
	 */
	@Test
	void testWordLevelPage01RenderedBaselineMatchesModel() throws Exception {
		var pageHeight = 3173 * 72.0 / 300;
		var expectedTopOrigin = pageHeight - 667.5;
		var firstLine = TestHelper.getText(pdfPathWord, 1).split("\\n")[0];
		var matcher = java.util.regex.Pattern.compile("y:([0-9,]+)").matcher(firstLine);
		assertTrue(matcher.find());
		var renderedBaseline = Double.parseDouble(matcher.group(1).replace(',', '.'));
		assertEquals(expectedTopOrigin, renderedBaseline, 0.5);
	}

}
