package de.ulb.digital.derivans.generate.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.kohsuke.args4j.CmdLineParser;
import org.verapdf.gf.foundry.VeraGreenfieldFoundryProvider;
import org.verapdf.pdfa.Foundries;
import org.verapdf.pdfa.flavours.PDFAFlavour;

import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfAConformance;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfOutputIntent;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.canvas.PdfCanvasConstants;
import com.itextpdf.kernel.pdf.canvas.parser.EventType;
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData;
import com.itextpdf.kernel.pdf.canvas.parser.data.PathRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener;
import com.itextpdf.layout.Document;
import com.itextpdf.pdfa.PdfADocument;

import de.ulb.digital.derivans.DigitalDerivansException;
import de.ulb.digital.derivans.TestHelper;
import de.ulb.digital.derivans.config.DerivansConfiguration;
import de.ulb.digital.derivans.config.DerivansParameter;
import de.ulb.digital.derivans.model.DerivateMD;
import de.ulb.digital.derivans.model.DerivateFS;
import de.ulb.digital.derivans.model.DerivateStruct;
import de.ulb.digital.derivans.model.DigitalPage;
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

	@ParameterizedTest
	@CsvSource({
		"'العربية', Vazirmatn",
		"'فارسی', Vazirmatn",
		"'«فارسی»', Vazirmatn",
		"'ʼفارسی', Vazirmatn",
		"'123 العربية', Vazirmatn",
		"'123 hello', DejaVuSans",
		"'123', DejaVuSans",
		"'hello فارسی', DejaVuSans",
		"'فارسی hello', Vazirmatn"
	})
	void testSelectFont(String text, String expectedFont) throws Exception {
		ITextProcessor processor = initializedProcessor();
		String fontName = processor.selectFont(text).getFontProgram().getFontNames().getFontName();
		assertTrue(fontName.contains(expectedFont), fontName);
	}

	@Test
	void testRenderedFontsAndFallback(@TempDir Path tempDir) throws Exception {
		Path pdfPath = tempDir.resolve("fonts.pdf");
		ITextProcessor processor = initializedProcessor();
		try (PdfDocument pdf = new PdfDocument(new PdfWriter(pdfPath.toString()));
				Document document = new Document(pdf)) {
			pdf.addNewPage(new PageSize(600, 200));
			setAccessibleField(processor, "document", document);
			setAccessibleField(processor, "pdfDocument", pdf);
			renderToken(processor, pdf, "hello", 20);
			renderToken(processor, pdf, "العربية", 80);
			renderToken(processor, pdf, "فارسی", 140);
			renderToken(processor, pdf, "«فارسی»", 200);
			// Hebrew is missing in Vazirmatn; both scripts are covered by DejaVu.
			renderToken(processor, pdf, "فارسیא", 260);
			// Arabic U+0610 is missing in DejaVu but covered by Vazirmatn.
			renderToken(processor, pdf, "helloؐ", 320);
			// Supplementary code points must be checked as glyphs, not UTF-16 halves.
			renderToken(processor, pdf, "فارسی😀", 380);
			PDFTextElement missing = renderToken(processor, pdf, "漢", 440);
			assertFalse(missing.isPrinted());
		}

		List<String> fonts = renderedFonts(pdfPath);
		assertEquals(7, fonts.size());
		assertTrue(fonts.get(0).contains("DejaVuSans"), fonts.toString());
		for (int i = 1; i <= 3; i++) {
			assertTrue(fonts.get(i).contains("Vazirmatn"), fonts.toString());
		}
		assertTrue(fonts.get(4).contains("DejaVuSans"), fonts.toString());
		assertTrue(fonts.get(5).contains("Vazirmatn"), fonts.toString());
		assertTrue(fonts.get(6).contains("DejaVuSans"), fonts.toString());
	}

	@ParameterizedTest
	@CsvSource({ "default, 0, 1, 0", "123456, 0.070588, 0.203922, 0.337255" })
	void testRenderedOcrColor(String color, float red, float green, float blue, @TempDir Path tempDir)
			throws Exception {
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		if (!"default".equals(color)) {
			Path config = tempDir.resolve("color.ini");
			Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\noutput_type = pdf\n");
			DerivansParameter params = new DerivansParameter();
			new CmdLineParser(params, params.getProperties()).parseArgument(tempDir.toString(),
					"--config-path", config.toString(), "--render-ocr-color", color);
			step = (DerivateStepPDF) new DerivansConfiguration(params).getDerivateSteps().get(0);
		}
		ITextProcessor processor = new ITextProcessor();
		processor.init(step, new DerivateMD(Path.of("src/test/resources/mets/kitodo2/319696111.xml")));
		Path pdfPath = tempDir.resolve("color.pdf");
		try (PdfDocument pdf = new PdfDocument(new PdfWriter(pdfPath.toString()));
				Document document = new Document(pdf)) {
			pdf.addNewPage(new PageSize(600, 200));
			setAccessibleField(processor, "document", document);
			setAccessibleField(processor, "pdfDocument", pdf);
			renderToken(processor, pdf, "hello", 20);
		}

		List<float[]> colors = new ArrayList<>();
		try (PdfDocument pdf = new PdfDocument(new PdfReader(pdfPath.toString()))) {
			new PdfCanvasProcessor(new IEventListener() {
				@Override
				public void eventOccurred(IEventData data, EventType type) {
					colors.add(((TextRenderInfo) data).getFillColor().getColorValue());
				}

				@Override
				public Set<EventType> getSupportedEvents() {
					return Set.of(EventType.RENDER_TEXT);
				}
			}).processPageContent(pdf.getPage(1));
		}
		assertEquals(1, colors.size());
		assertArrayEquals(new float[] { red, green, blue }, colors.get(0), 0.001f);
	}

	@ParameterizedTest
	@CsvSource({ "default, 0.38", "0, 0", "0.73, 0.73", "1, 1" })
	void testRenderedOcrOpacity(String opacity, float expected, @TempDir Path tempDir) throws Exception {
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		if (!"default".equals(opacity)) {
			Path config = tempDir.resolve("opacity.ini");
			Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\n"
					+ "output_type = pdf\nrender_ocr_opacity = 0.5\n");
			DerivansParameter params = new DerivansParameter();
			new CmdLineParser(params, params.getProperties()).parseArgument(tempDir.toString(),
					"--config-path", config.toString(), "--render-ocr-opacity", opacity);
			step = (DerivateStepPDF) new DerivansConfiguration(params).getDerivateSteps().get(0);
		}
		ITextProcessor processor = new ITextProcessor();
		processor.init(step, new DerivateMD(Path.of("src/test/resources/mets/kitodo2/319696111.xml")));
		Path pdfPath = tempDir.resolve("opacity.pdf");
		try (PdfDocument pdf = new PdfDocument(new PdfWriter(pdfPath.toString()));
				Document document = new Document(pdf)) {
			pdf.addNewPage(new PageSize(600, 200));
			setAccessibleField(processor, "document", document);
			setAccessibleField(processor, "pdfDocument", pdf);
			renderToken(processor, pdf, "hello", 20);
		}

		List<Float> opacities = new ArrayList<>();
		try (PdfDocument pdf = new PdfDocument(new PdfReader(pdfPath.toString()))) {
			new PdfCanvasProcessor(new IEventListener() {
				@Override
				public void eventOccurred(IEventData data, EventType type) {
					opacities.add(((TextRenderInfo) data).getGraphicsState().getFillOpacity());
				}

				@Override
				public Set<EventType> getSupportedEvents() {
					return Set.of(EventType.RENDER_TEXT);
				}
			}).processPageContent(pdf.getPage(1));
		}
		assertEquals(1, opacities.size());
		assertEquals(expected, opacities.get(0), 0.001f);
	}

	@ParameterizedTest
	@CsvSource({ "false, line, PDF/A-2B, 0.6", "true, line, PDF/A-2B, 0.6",
			"true, word, PDF/A-2B, 0.6", "true, line, PDF/A-1B, 1" })
	void testDebugTextLayerPdf(boolean debug, String level, String conformance, float opacity, @TempDir Path tempDir)
			throws Exception {
		Path config = tempDir.resolve("debug.ini");
		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\noutput_type = pdf\n"
				+ "pdf_conformance = " + conformance + "\nrender_text_level = " + level
				+ "\nrender_ocr_color = CC0080\nrender_ocr_opacity = " + opacity + "\n");
		DerivansParameter params = new DerivansParameter();
		CmdLineParser parser = new CmdLineParser(params, params.getProperties());
		if (debug) {
			parser.parseArgument(tempDir.toString(), "--config-path", config.toString(), "--debug-text-layer");
		} else {
			parser.parseArgument(tempDir.toString(), "--config-path", config.toString());
		}
		DerivateStepPDF step = (DerivateStepPDF) new DerivansConfiguration(params).getDerivateSteps().get(0);
		assertEquals(debug, step.getDebugRender());

		Path images = Files.createDirectory(tempDir.resolve("MAX"));
		Path image = images.resolve("page.jpg");
		TestHelper.writeImage(image, 575, 800, BufferedImage.TYPE_3BYTE_BGR, "JPG");
		DigitalPage page = new DigitalPage("page", 1, image);
		page.setOcrData(TestHelper.italianOCR());
		DerivateStruct structure = new DerivateStruct(1, "page");
		structure.getPages().add(page);
		DerivateFS derivate = new DerivateFS(tempDir);
		derivate.setStructure(structure);
		ITextProcessor processor = new ITextProcessor();
		processor.setStructure(structure);
		processor.init(step, derivate);
		Path pdfPath = tempDir.resolve("debug.pdf");
		processor.write(pdfPath.toFile());

		List<Integer> textModes = new ArrayList<>();
		List<Integer> strokeOperations = new ArrayList<>();
		try (PdfDocument pdf = new PdfDocument(new PdfReader(pdfPath.toString()))) {
			new PdfCanvasProcessor(new IEventListener() {
				@Override
				public void eventOccurred(IEventData data, EventType type) {
					if (type == EventType.RENDER_TEXT) {
						TextRenderInfo info = (TextRenderInfo) data;
						textModes.add(info.getTextRenderMode());
						assertArrayEquals(new float[] { 0.8f, 0f, 128f / 255 }, info.getFillColor().getColorValue(), 0.001f);
						assertEquals(opacity, info.getGraphicsState().getFillOpacity(), 0.001f);
					} else if ((((PathRenderInfo) data).getOperation() & PathRenderInfo.STROKE) != 0) {
						strokeOperations.add(1);
					}
				}

				@Override
				public Set<EventType> getSupportedEvents() {
					return Set.of(EventType.RENDER_TEXT, EventType.RENDER_PATH);
				}
			}).processPageContent(pdf.getPage(1));
		}
		assertFalse(textModes.isEmpty());
		int expectedMode = debug ? PdfCanvasConstants.TextRenderingMode.FILL
				: PdfCanvasConstants.TextRenderingMode.INVISIBLE;
		assertTrue(textModes.stream().allMatch(mode -> mode == expectedMode));
		assertTrue(debug ? strokeOperations.size() >= textModes.size() * 2 : strokeOperations.isEmpty());

		VeraGreenfieldFoundryProvider.initialise();
		PDFAFlavour flavour = PDFAFlavour.fromString(conformance.endsWith("1B") ? "1b" : "2b");
		try (InputStream input = Files.newInputStream(pdfPath);
				var pdfParser = Foundries.defaultInstance().createParser(input, flavour)) {
			assertTrue(Foundries.defaultInstance().createValidator(flavour, false).validate(pdfParser).isCompliant());
		}
	}

	@Test
	void testDebugTextLayerRejectsIncompatibleOpacity() throws Exception {
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		step.setDebugRender(true);
		step.setRenderOcrOpacity("0");
		ITextProcessor processor = new ITextProcessor();
		DerivateMD derivate = new DerivateMD(Path.of("src/test/resources/mets/kitodo2/319696111.xml"));
		assertThrows(DigitalDerivansException.class, () -> processor.init(step, derivate));
		step.setRenderOcrOpacity("0.5");
		step.setConformance("PDF/A-1B");
		assertThrows(DigitalDerivansException.class, () -> processor.init(step, derivate));
		step.setRenderOcrOpacity("1");
		assertDoesNotThrow(() -> processor.init(step, derivate));
	}

	@Test
	void testArabicAndDefaultFontsEmbeddedInPdfA(@TempDir Path tempDir) throws Exception {
		Path pdfPath = tempDir.resolve("fonts-pdfa.pdf");
		ITextProcessor processor = initializedProcessor();
		try (InputStream icc = getClass().getClassLoader().getResourceAsStream("icc/eciRGB_v2.icc")) {
			assertNotNull(icc);
			PdfOutputIntent intent = new PdfOutputIntent("Custom", "", "http://www.color.org", "eciRGB_v2", icc);
			try (PdfDocument pdf = new PdfADocument(new PdfWriter(pdfPath.toString()),
					PdfAConformance.PDF_A_2B, intent);
					Document document = new Document(pdf)) {
				pdf.addNewPage(new PageSize(600, 200));
				setAccessibleField(processor, "document", document);
				setAccessibleField(processor, "pdfDocument", pdf);
				renderToken(processor, pdf, "hello", 20);
				renderToken(processor, pdf, "فارسی", 200);
			}
		}
		List<String> fonts = renderedFonts(pdfPath);
		assertEquals(2, fonts.size());
		assertTrue(fonts.get(0).contains("DejaVuSans"), fonts.toString());
		assertTrue(fonts.get(1).contains("Vazirmatn"), fonts.toString());

		VeraGreenfieldFoundryProvider.initialise();
		PDFAFlavour flavour = PDFAFlavour.fromString("2b");
		try (InputStream input = java.nio.file.Files.newInputStream(pdfPath);
				var parser = Foundries.defaultInstance().createParser(input, flavour)) {
			var result = Foundries.defaultInstance().createValidator(flavour, false).validate(parser);
			assertTrue(result.isCompliant(), "PDF/A validation failed");
		}
	}

	private PDFTextElement renderToken(ITextProcessor processor, PdfDocument pdf, String text, float x)
			throws Exception {
		PDFTextElement token = new PDFTextElement(text, new Rectangle2D.Float(x, 80, 55, 20));
		Method render = ITextProcessor.class.getDeclaredMethod("render", PdfCanvas.class, PDFTextElement.class);
		render.setAccessible(true);
		return (PDFTextElement) render.invoke(processor, new PdfCanvas(pdf.getLastPage()), token);
	}

	private List<String> renderedFonts(Path pdfPath) throws Exception {
		List<String> fonts = new ArrayList<>();
		try (PdfDocument pdf = new PdfDocument(new PdfReader(pdfPath.toString()))) {
			new PdfCanvasProcessor(new IEventListener() {
				@Override
				public void eventOccurred(IEventData data, EventType type) {
					TextRenderInfo info = (TextRenderInfo) data;
					assertTrue(info.getFont().isEmbedded(), "Font should be embedded");
					assertEquals(55.0f, info.getBaseline().getLength(), 0.1f,
							"Text width should fit the OCR box with the selected font");
					fonts.add(info.getFont().getFontProgram().getFontNames().getFontName());
				}

				@Override
				public Set<EventType> getSupportedEvents() {
					return Set.of(EventType.RENDER_TEXT);
				}
			}).processPageContent(pdf.getPage(1));
		}
		return fonts;
	}

	private ITextProcessor initializedProcessor() throws Exception {
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		step.setImageDpi(300);
		ITextProcessor processor = new ITextProcessor();
		processor.init(step, new DerivateMD(Path.of("src/test/resources/mets/kitodo2/319696111.xml")));
		return processor;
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

	@Test
	void testRenderUnshapedWhenNeitherFontHasPresentationForm(@TempDir Path tempDir) throws Exception {
		DerivateStepPDF step = new DerivateStepPDF(".", ".");
		step.setImageDpi(300);
		step.setShapeText(true);
		ITextProcessor processor = new ITextProcessor();
		processor.init(step, new DerivateMD(Path.of("src/test/resources/mets/kitodo2/319696111.xml")));
		PDFTextElement word = new PDFTextElement("\u06C0", new Rectangle2D.Float(300, 80, 60, 20));

		assertEquals("\u06C0", renderTextLine(tempDir.resolve("unshaped-fallback.pdf"), word, processor));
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
		return renderTextLine(pdfPath, line, initializedProcessor());
	}

	private String renderTextLine(Path pdfPath, PDFTextElement line, ITextProcessor processor) throws Exception {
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
