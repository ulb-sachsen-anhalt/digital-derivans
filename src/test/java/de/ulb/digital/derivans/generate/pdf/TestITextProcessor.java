package de.ulb.digital.derivans.generate.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Rectangle2D;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.layout.Document;

import de.ulb.digital.derivans.DigitalDerivansException;
import de.ulb.digital.derivans.model.DerivateMD;
import de.ulb.digital.derivans.model.pdf.PDFTextElement;
import de.ulb.digital.derivans.model.step.DerivateStepPDF;

/**
 * Inspect harmonizing behavior
 * especially for corner cases
 *
 * @author u.hartwig
 */
class TestITextProcessor {

	@ParameterizedTest
	@CsvSource({ "foo bar, foo bar",
			"Kaͤhſerlichen Majeſtaͤ, Kähserlichen Majestä",
			"eines beſtaͤndigen Frie⸗, eines beständigen Frie-",
			"beſtaͤ⸗, bestä-"
	})
	void testITextHarmonize01(String textIn, String homarnizedText) throws DigitalDerivansException {
		var token = new PDFTextElement(textIn);

		var iTextProc = new ITextProcessor();
		iTextProc.loadFont("ttf/DejaVuSans.ttf");

		String result = iTextProc.harmonizeText(token);
		assertEquals(homarnizedText, result);

	}

	/**
	 * Test that valid DPI values are accepted (72-600 range)
	 */
	@ParameterizedTest
	@ValueSource(ints = { 72, 150, 300, 400, 600 })
	void testValidDpiValues(int dpi) throws Exception {
		var step = new DerivateStepPDF(".", ".");
		step.setImageDpi(dpi);
		
		var processor = new ITextProcessor();
		var derivate = new DerivateMD(java.nio.file.Path.of("src/test/resources/mets/kitodo2/319696111.xml"));
		
		// Should not throw exception for valid DPI values
		assertDoesNotThrow(() -> processor.init(step, derivate));
	}

	/**
	 * Test that invalid DPI values are rejected (outside 72-600 range)
	 * This test exposes the bug where the condition was: dpi <= 300 && dpi >= 600
	 * which could never be true.
	 */
	@ParameterizedTest
	@ValueSource(ints = { 50, 71, 601, 700, 1000 })
	void testInvalidDpiValues(int dpi) throws Exception {
		var step = new DerivateStepPDF(".", ".");
		step.setImageDpi(dpi);
		
		var processor = new ITextProcessor();
		var derivate = new DerivateMD(java.nio.file.Path.of("src/test/resources/mets/kitodo2/319696111.xml"));
		
		// Should throw DigitalDerivansException for invalid DPI values
		assertThrows(DigitalDerivansException.class, () -> processor.init(step, derivate));
	}

	/**
	 * Test boundary values at the edges of the valid range
	 */
	@Test
	void testDpiBoundaryValues() throws Exception {
		var step72 = new DerivateStepPDF(".", ".");
		step72.setImageDpi(72);
		var processor72 = new ITextProcessor();
		var derivate = new DerivateMD(java.nio.file.Path.of("src/test/resources/mets/kitodo2/319696111.xml"));
		
		// 72 should be valid (minimum)
		assertDoesNotThrow(() -> processor72.init(step72, derivate));
		
		// 71 should be invalid (below minimum)
		var step71 = new DerivateStepPDF(".", ".");
		step71.setImageDpi(71);
		var processor71 = new ITextProcessor();
		assertThrows(DigitalDerivansException.class, () -> processor71.init(step71, derivate));
		
		// 600 should be valid (maximum)
		var step600 = new DerivateStepPDF(".", ".");
		step600.setImageDpi(600);
		var processor600 = new ITextProcessor();
		assertDoesNotThrow(() -> processor600.init(step600, derivate));
		
		// 601 should be invalid (above maximum)
		var step601 = new DerivateStepPDF(".", ".");
		step601.setImageDpi(601);
		var processor601 = new ITextProcessor();
		assertThrows(DigitalDerivansException.class, () -> processor601.init(step601, derivate));
	}

	/**
	 * Test that calculateHorizontalScaling handles zero-width glyphs gracefully.
	 * This test verifies the fix for the PdfAConformanceException("Integer number is out of range")
	 * that occurred when Unicode normalization produced characters with zero width in the font.
	 * Without the guard, this would return Float.POSITIVE_INFINITY.
	 */
	@Test
	void testCalculateHorizontalScalingWithZeroWidthChar() throws DigitalDerivansException {
		// Arrange: Create PDFTextElement with zero-width character and dimensions
		Rectangle2D box = new Rectangle2D.Float(0, 0, 100, 20);
		PDFTextElement token = new PDFTextElement("\u200b", box);  // zero-width space
		
		ITextProcessor processor = new ITextProcessor();
		processor.loadFont("ttf/DejaVuSans.ttf");
		
		// Act
		float result = processor.calculateHorizontalScaling(token);
		
		// Assert: After fix, should return a safe finite value, not Infinity
		assertFalse(Float.isInfinite(result), "Scaling should not be infinite");
		assertFalse(Float.isNaN(result), "Scaling should not be NaN");
		assertTrue(result > 0);
		assertEquals(1.0f, result);
	}

	/**
	 * Test that calculateHorizontalScaling handles empty text gracefully.
	 * Empty text should not cause division-by-zero.
	 */
	@Test
	void testCalculateHorizontalScalingWithEmptyText() throws DigitalDerivansException {
		// Arrange: Create PDFTextElement with empty text
		Rectangle2D box = new Rectangle2D.Float(0, 0, 100, 20);
		PDFTextElement token = new PDFTextElement("", box);  // empty text
		
		ITextProcessor processor = new ITextProcessor();
		processor.loadFont("ttf/DejaVuSans.ttf");
		
		// Act
		float result = processor.calculateHorizontalScaling(token);
		
		// Assert: Should handle gracefully without throwing or returning Infinity
		assertFalse(Float.isInfinite(result), "Scaling for empty text should not be infinite");
		assertTrue(result > 0);
	}

	/**
	 * 
	 * Regression guard for RTL paint order: iText (open source)
	 * performs NO bidi reordering of the glyph paint order
	 * (BaseDirection affects alignment only), hence the processor
	 * must reverse logical RTL text itself. The content stream
	 * then paints visual order - first logical character rightmost -
	 * and iText's PdfTextExtractor passes the painted sequence
	 * through, so extraction yields the visually painted order.
	 * 
	 * @throws Exception
	 */
	@Test
	void testRenderPersianLineVisualOrder(@TempDir Path tempDir) throws Exception {
		// arrange: line "کرده اند مثلاً" with word boxes
		// at visual positions, rightmost word first (like ALTO OCR)
		PDFTextElement line = buildTextLine(
			new String[] { "کرده", "اند", "مثلاً" },
			new float[] { 300.0f, 250.0f, 150.0f },
			80.0f);
		Path pdfPath = tempDir.resolve("rtl-persian-line.pdf");

		// act
		String extracted = renderTextLine(pdfPath, line);

		// assert: painted in visual order
		String visual = new StringBuilder("کرده اند مثلاً").reverse().toString();
		assertEquals(visual, extracted);
	}

	/**
	 * 
	 * Mixed content line starting with latin word and
	 * embedded persian text: the line is detected as LTR
	 * (first-strong heuristic) and painted as-is. Extraction
	 * passes the logical sequence through; the embedded RTL
	 * run remains un-reordered until run segmentation is
	 * implemented (cf. docs/RTL-Text-Rendering.md, Known
	 * Limitations).
	 * 
	 * @throws Exception
	 */
	@Test
	void testRenderMixedContentLineLogicalOrder(@TempDir Path tempDir) throws Exception {
		// arrange: line "Der Brief کرده اند"
		PDFTextElement line = buildTextLine(
			new String[] { "Der", "Brief", "کرده", "اند" },
			new float[] { 60.0f, 110.0f, 250.0f, 200.0f },
			80.0f);
		Path pdfPath = tempDir.resolve("rtl-mixed-line.pdf");

		// act
		String extracted = renderTextLine(pdfPath, line);

		// assert
		assertEquals("Der Brief کرده اند", extracted);
	}

	/**
	 * 
	 * Single persian word rendered at word-level: the
	 * glyph sequence within the word must be painted in
	 * visual order (first logical character rightmost).
	 * 
	 * @throws Exception
	 */
	@Test
	void testRenderPersianWordVisualOrder(@TempDir Path tempDir) throws Exception {
		// arrange
		PDFTextElement word = new PDFTextElement("دیبا",
				new Rectangle2D.Float(300.0f, 80.0f, 60.0f, 20.0f));
		Path pdfPath = tempDir.resolve("rtl-persian-word.pdf");

		// act
		String extracted = renderTextLine(pdfPath, word);

		// assert
		String visual = new StringBuilder("دیبا").reverse().toString();
		assertEquals(visual, extracted);
	}

	/**
	 * 
	 * Optional contextual shaping: with render_text_shaping
	 * enabled, the processor shapes the logical text into
	 * arabic presentation forms and paints the result in
	 * visual order. iText's extractor passes the painted
	 * sequence through; it normalizes (NFKC) back to the
	 * logical base characters in reverse order.
	 * 
	 * @throws Exception
	 */
	@Test
	void testRenderPersianWordShaped(@TempDir Path tempDir) throws Exception {
		// arrange
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		step.setImageDpi(300);
		step.setShapeText(true);
		ITextProcessor processor = new ITextProcessor();
		processor.init(step, new DerivateMD(java.nio.file.Path.of(
				"src/test/resources/mets/kitodo2/319696111.xml")));
		PDFTextElement word = new PDFTextElement("دیبا",
				new Rectangle2D.Float(300.0f, 80.0f, 60.0f, 20.0f));
		Path pdfPath = tempDir.resolve("rtl-persian-word-shaped.pdf");

		// act
		String extracted = renderTextLine(pdfPath, word, processor);

		// assert: visual paint order of presentation forms,
		// NFKC yields the reversed base word
		String normalized = java.text.Normalizer.normalize(extracted, java.text.Normalizer.Form.NFKC);
		assertEquals(new StringBuilder("دیبا").reverse().toString(), normalized);
		assertEquals("\uFE8E\uFE92\uFBFE\uFEA9", extracted);
	}

	/**
	 * 
	 * Construct line-level token from words in logical order,
	 * with each word box at it's visual position on the page,
	 * cf. {@link de.ulb.digital.derivans.model.pdf.PDFPage#passOCRFrom}
	 * 
	 * @param words word texts in logical order
	 * @param xPositions visual horizontal offsets, descending for RTL script
	 * @param baselineY vertical offset within PDF coordinate space
	 * @return line with attached word tokens
	 */
	private PDFTextElement buildTextLine(String[] words, float[] xPositions, float baselineY) {
		var line = new PDFTextElement("", new Rectangle2D.Float(50.0f, baselineY, 400.0f, 20.0f));
		for (int i = 0; i < words.length; i++) {
			var word = new PDFTextElement(words[i],
					new Rectangle2D.Float(xPositions[i], baselineY, 60.0f, 20.0f));
			line.add(word);
			word.setParent(line);
		}
		return line;
	}

	/**
	 * 
	 * Render single textual token into a one-page PDF and
	 * extract the resultant text.
	 * 
	 * Please note: extraction with iText's PdfTextExtractor
	 * instead of PDFBox, since PDFBox3 provides unreliable
	 * results for RTL text.
	 * 
	 * @param pdfPath target path of the PDF
	 * @param line token to render
	 * @return extracted text from the rendered page
	 * @throws Exception
	 */
	private String renderTextLine(Path pdfPath, PDFTextElement line) throws Exception {
		return renderTextLine(pdfPath, line, new ITextProcessor());
	}

	private String renderTextLine(Path pdfPath, PDFTextElement line, ITextProcessor processor) throws Exception {
		processor.loadFont("ttf/DejaVuSans.ttf");
		PdfDocument pdfDocument = new PdfDocument(new PdfWriter(pdfPath.toString()));
		pdfDocument.addNewPage(new PageSize(600, 200));
		Document document = new Document(pdfDocument);
		setAccessibleField(processor, "document", document);
		setAccessibleField(processor, "pdfDocument", pdfDocument);
		Method render = ITextProcessor.class
				.getDeclaredMethod("render", PdfCanvas.class, PDFTextElement.class);
		render.setAccessible(true);
		PDFTextElement rendered = (PDFTextElement) render.invoke(
				processor, new PdfCanvas(pdfDocument.getLastPage()), line);
		assertNotNull(rendered, "token was not rendered at all");
		document.close();
		pdfDocument.close();

		try (PdfDocument reader = new PdfDocument(new PdfReader(pdfPath.toString()))) {
			return PdfTextExtractor.getTextFromPage(reader.getPage(1)).trim();
		}
	}

	private static void setAccessibleField(Object target, String name, Object value) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}
}
