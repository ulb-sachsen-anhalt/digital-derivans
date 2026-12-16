package de.ulb.digital.derivans.generate.pdf;

import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.font.PdfFontFactory.EmbeddingStrategy;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.geom.Point;
import com.itextpdf.kernel.pdf.PdfAConformance;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfDocumentInfo;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfOutline;
import com.itextpdf.kernel.pdf.PdfOutputIntent;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfVersion;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.WriterProperties;
import com.itextpdf.kernel.pdf.action.PdfAction;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.canvas.PdfCanvasConstants;
import com.itextpdf.kernel.pdf.navigation.PdfExplicitDestination;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.Style;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.BaseDirection;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.pdfa.PdfADocument;
import com.itextpdf.pdfa.exceptions.PdfAConformanceException;

import de.ulb.digital.derivans.DigitalDerivansException;
import de.ulb.digital.derivans.config.TypeConfiguration;
import de.ulb.digital.derivans.data.io.JarResource;
import de.ulb.digital.derivans.model.DerivateStruct;
import de.ulb.digital.derivans.model.DigitalPage;
import de.ulb.digital.derivans.model.IDerivate;
import de.ulb.digital.derivans.model.IPDFProcessor;
import de.ulb.digital.derivans.model.pdf.PDFPage;
import de.ulb.digital.derivans.model.pdf.PDFResult;
import de.ulb.digital.derivans.model.pdf.PDFTextElement;
import de.ulb.digital.derivans.model.step.DerivateStepPDF;
import de.ulb.digital.derivans.model.text.ArabicShaper;

/**
 * 
 * iText Implementation of {@link IPDFProcessor PDFProcessor}
 * 
 * @author hartwig
 */
public class ITextProcessor implements IPDFProcessor {

	private static final float DBG_LINEWIDTH_BASE = 2.0f;

	private static final float DBG_LINEWIDTH_WORD = 0.3f;

	private static final float DBG_LINEWIDTH_ROW = 0.6f;

	private static final String PDF_METADATA_LABEL_PUBLISHED = "Published";

	private static final String PDF_METADATA_LABEL_ACCESS_CONDITION = "Access condition";

	private static final Logger LOGGER = LogManager.getLogger(ITextProcessor.class);

	// output resolution for screens
	public static final float ITEXT_ASSUMES_DPI = 72.0f;

	private TypeConfiguration renderLevel;

	private TypeConfiguration renderModus;

	private float dpiScale = 1.0f;

	// high-level access
	private Document document;

	// low-level access
	private PdfDocument pdfDocument;

	private boolean debugRender;

	private boolean shapeText = false;

	private DerivateStepPDF pdfStep;

	private IDerivate derivate;

	private DerivateStruct structure;

	private PdfFont font;

	private PdfFont arabicFont;

	public static final float ITEXT_FONT_STEP = .5f;

	private final Style rtlStyle = new Style()
			.setTextAlignment(TextAlignment.RIGHT)
			.setBaseDirection(BaseDirection.RIGHT_TO_LEFT);

	private final Map<String, PDFPage> renderedPages = new HashMap<>();

	// colors in rendering debug modes
	private final Color dbgColorLine = new DeviceRgb(0.0f, 0.0f, 1.0f);
	private final Color dbgColorWord = new DeviceRgb(1.0f, 0.0f, 0.0f);
	private final Color dbgColorBase = new DeviceRgb(1.0f, 1.0f, 0.0f);
	private final Color dbgColorFont = new DeviceRgb(0.0f, 1.0f, 0.0f);
	private Color renderOcrColor;
	private float renderOcrOpacity;

	PDFResult reportDoc = new PDFResult();

	@Override
	public void init(DerivateStepPDF pdfStep, IDerivate derivate)
			throws DigitalDerivansException {
		this.pdfStep = pdfStep;
		this.renderLevel = pdfStep.getRenderLevel();
		this.renderModus = pdfStep.getRenderModus();
		this.debugRender = pdfStep.getDebugRender();
		this.renderOcrColor = pdfStep.getRenderOcrColor()
				.<Color>map(color -> new DeviceRgb(color.getRed(), color.getGreen(), color.getBlue()))
				.orElse(this.dbgColorFont);
		this.renderOcrOpacity = pdfStep.getRenderOcrOpacity();
		if (this.debugRender && this.renderOcrOpacity == 0f) {
			throw new DigitalDerivansException("Text layer debugging requires render_ocr_opacity greater than 0");
		}
		if (this.debugRender && pdfStep.getOptConformance().isPresent()
				&& determineLevel(pdfStep.getOptConformance().get()) == PdfAConformance.PDF_A_1B
				&& this.renderOcrOpacity < 1f) {
			throw new DigitalDerivansException("PDF/A-1 requires render_ocr_opacity to be 1");
		}
		this.shapeText = Boolean.TRUE.equals(pdfStep.getShapeText());
		this.setDpi(pdfStep.getImageDpi());
		this.derivate = derivate;
		this.font = this.loadFont("ttf/DejaVuSans.ttf");
		this.arabicFont = createFont("ttf/Vazirmatn-Regular.ttf");
	}

	public DerivateStruct getStructure() {
		return structure;
	}

	@Override
	public void setStructure(DerivateStruct structure) {
		this.structure = structure;
	}

	private void setDpi(int dpi) throws DigitalDerivansException {
		if (dpi < 72 || dpi > 600) {
			String msg = String.format("tried to set invalid dpi: '%s' (must be in range 72 - 600)", dpi);
			LOGGER.error(msg);
			throw new DigitalDerivansException(msg);
		} else {
			LOGGER.info("set dpi for image scaling {}", dpi);
			this.dpiScale = ITEXT_ASSUMES_DPI / dpi;
		}
	}

	/**
	 * 
	 * Called implicitely by #write
	 * metadata must be added before content
	 * 
	 */
	@Override
	public void addMetadata() {
		PdfDocumentInfo docInfo = this.pdfDocument.getDocumentInfo();
		String title = this.pdfStep.getTitle();
		String year = this.pdfStep.getPublicationYear();
		String combinedTitle = String.format("(%s) %s", year, title);
		docInfo.setMoreInfo(PdfName.Title.getValue(), combinedTitle);
		docInfo.setMoreInfo(PdfName.Author.getValue(), this.pdfStep.getAuthor());
		Optional<String> optCreator = this.pdfStep.getCreator();
		if (optCreator.isPresent()) {
			docInfo.setMoreInfo(PdfName.Creator.getValue(), optCreator.get());
		}
		Optional<String> optKeywords = this.pdfStep.getKeywords();
		if (optKeywords.isPresent()) {
			docInfo.setMoreInfo(PdfName.Keywords.getValue(), optKeywords.get());
		}
		Optional<String> optLicense = this.pdfStep.getLicense();
		if (optLicense.isPresent()) {
			docInfo.setMoreInfo(PDF_METADATA_LABEL_ACCESS_CONDITION, optLicense.get());
			docInfo.setMoreInfo(PDF_METADATA_LABEL_PUBLISHED, this.pdfStep.getPublicationYear());
		}
		docInfo.setMoreInfo("year", combinedTitle);
	}

	@Override
	public PDFResult write(File fileDescriptor) throws DigitalDerivansException {
		try (FileOutputStream fos = new FileOutputStream(fileDescriptor)) {
			PdfWriter writer = new PdfWriter(fos, new WriterProperties()
					.addXmpMetadata().setPdfVersion(PdfVersion.PDF_1_7));
			var optConformance = this.pdfStep.getOptConformance();
			if (optConformance.isPresent()) {
				String conformance = optConformance.get();
				LOGGER.info("set conformance {}", conformance);
				PdfAConformance conformanceLevel = ITextProcessor
						.determineLevel(conformance);
				String iccLabelRGB = "eciRGB_v2";
				String iccPathRGB = String.format("icc/%s.icc", iccLabelRGB);
				InputStream is = this.getClass().getClassLoader().getResourceAsStream(iccPathRGB);
				PdfOutputIntent outputIntentRGB = new PdfOutputIntent("Custom",
						"",
						"http://www.color.org",
						iccLabelRGB, is);
				this.pdfDocument = new PdfADocument(writer, conformanceLevel, outputIntentRGB);
				this.pdfDocument.addOutputIntent(outputIntentRGB);
				// if requested PDF/A conformance level A
				LOGGER.info("set document with pdf/a conformance {}", conformanceLevel);
				if (conformanceLevel == PdfAConformance.PDF_A_1A || conformanceLevel == PdfAConformance.PDF_A_2A) {
					this.pdfDocument.setTagged();
				}
			} else {
				this.pdfDocument = new PdfDocument(writer);
			}
			this.document = new Document(pdfDocument);
			this.addMetadata();
			List<DigitalPage> allPages = this.derivate.allPagesSorted();
			List<PDFPage> processedPdfPages = this.addPages(allPages);
			this.reportDoc.addPages(processedPdfPages);
			this.addOutline();
			this.document.close();
			this.pdfDocument.close();
			LOGGER.info("done creating pdf {}, checking readability", fileDescriptor);
			ITextProcessor.checkReadability(fileDescriptor);
		} catch (PdfAConformanceException confExc) {
			LOGGER.error("fail to create pdf/a conformant document {}: {}", fileDescriptor, confExc.getMessage());
			throw new DigitalDerivansException("Failed to create PDF/A conformant document " + fileDescriptor, confExc);
		} catch (IOException exc) {
			LOGGER.error(exc);
			throw new DigitalDerivansException(exc);
		}
		LOGGER.info("create report object with {} pages", this.reportDoc.getPdfPages().size());
		return this.reportDoc;
	}

	/**
	 * PDF archive conformance level according ISO-standard notation, i.e.
	 * for ISO 19005-2:2011 (PDF 1.7) like PDF/A-2b or PDF/A-3u
	 * 
	 * @param conformance
	 * @return
	 * @throws DigitalDerivansException
	 */
	private static PdfAConformance determineLevel(String conformance) throws DigitalDerivansException {
		int offset = conformance.lastIndexOf('-');
		if (offset > -1) {
			String suffix = conformance.substring(offset + 1);
			String part = String.valueOf(suffix.charAt(0));
			String lvl = String.valueOf(suffix.charAt(1));
			PdfAConformance pdfALevel = PdfAConformance.PDF_A_2B;
			if (part.equals("1") && lvl.equalsIgnoreCase("B")) {
				pdfALevel = PdfAConformance.PDF_A_1B;
			}
			if (part.equals("2") && lvl.equalsIgnoreCase("A")) {
				pdfALevel = PdfAConformance.PDF_A_2A;
			}
			if (part.equals("3")) {
				if (lvl.equalsIgnoreCase("A")) {
					pdfALevel = PdfAConformance.PDF_A_3A;
				} else if (lvl.equalsIgnoreCase("B")) {
					pdfALevel = PdfAConformance.PDF_A_3B;
				}
			}
			if (pdfALevel != null) {
				return pdfALevel;
			}
		}
		throw new DigitalDerivansException("Cant set PDF/A conformance level for " + conformance + "!");
	}

	@Override
	public void addOutline(/* int maxPages */) throws DigitalDerivansException {
		PdfOutline baseOutline = this.pdfDocument.getOutlines(true);
		String rootLabel = this.structure.getLabel();
		PdfOutline logRootOutline = baseOutline.addOutline(rootLabel);
		logRootOutline.setTitle(rootLabel);
		this.traverse(logRootOutline, structure);
	}

	private void traverse(PdfOutline currentOutline, DerivateStruct currStruct)
			throws DigitalDerivansException {
		if (currStruct.getChildren().isEmpty()) {
			int order = currStruct.getOrder();
			// corner case: take care if very first level struct is unset
			if (order < 1) {
				order = 1;
			}
			PdfPage firstStructPage = this.requestDestinationPage(order);
			currentOutline.addAction(PdfAction.createGoTo(PdfExplicitDestination.createFit(firstStructPage)));
		} else {
			for (DerivateStruct subStruct : currStruct.getChildren()) {
				String childLabel = subStruct.getLabel();
				PdfOutline childLine = currentOutline.addOutline(childLabel);
				int childOrder = subStruct.getOrder();
				// iText library will throw exception if requested page not in range 1 .. max
				try {
					PdfPage referencedPage = this.pdfDocument.getPage(childOrder);
					childLine.addAction(PdfAction.createGoTo(PdfExplicitDestination.createFit(referencedPage)));
				} catch (IndexOutOfBoundsException ioe) {
					var msg = String.format("while adding outline entry '%s' for order %d: %s",
							childLabel, childOrder, ioe.getMessage());
					throw new DigitalDerivansException(msg, ioe);
				}
				traverse(childLine, subStruct);
			}
		}
	}

	private PdfPage requestDestinationPage(int n) throws DigitalDerivansException {
		// pre-check
		int nPdfPages = this.pdfDocument.getNumberOfPages();
		if (nPdfPages < n) {
			String msg = String.format("request invalid page number %02d (total: %02d)", n, nPdfPages);
			throw new DigitalDerivansException(msg);
		}
		return this.pdfDocument.getPage(n);
	}

	/**
	 * Construct the proper input image path for a given digital page,
	 * taking into account the inputDir from the PDF step configuration.
	 * This ensures that in chained derivate scenarios, the correct
	 * intermediate image directory is used.
	 * 
	 * @param page the digital page
	 * @return the path to the input image file
	 */
	private Path getInputImagePath(DigitalPage page) {
		String dirName = this.pdfStep.getInputDir();
		DigitalPage.File currentFile = page.getFile();
		return currentFile.using(dirName);
	}

	/**
	 * @param pages
	 * @return
	 * @throws DigitalDerivansException
	 */
	public List<PDFPage> addPages(List<DigitalPage> pages) throws DigitalDerivansException {
		List<PDFPage> resultPages = new ArrayList<>();
		LOGGER.debug("render {}  pages at {}", pages.size(), this.renderLevel);
		try {
			for (int i = 0; i < pages.size(); i++) {
				DigitalPage pageIn = pages.get(i);
				String pageId = pageIn.getPageId();
				PDFPage pdfPage = null;
				if (this.renderedPages.containsKey(pageId)) {
					LOGGER.warn("skip already rendered page '{}'", pageId);
					pdfPage = this.renderedPages.get(pageId);
				} else {
					int orderN = pageIn.getOrderNr();
					String imagePath = this.getInputImagePath(pageIn).toString();
					LOGGER.debug("render page {} image {}", i + 1, imagePath);
					Image image = new Image(ImageDataFactory.create(imagePath));
					float imageWidth = image.getImageWidth();
					float imageHeight = image.getImageHeight();
					if (Math.abs(1.0 - this.dpiScale) > 0.01) {
						image.scaleAbsolute(imageWidth * this.dpiScale, imageHeight * this.dpiScale);
						imageWidth = image.getImageScaledWidth();
						imageHeight = image.getImageScaledHeight();
						LOGGER.trace("rescale image: {}x{}", imageWidth, imageHeight);
					}
					pdfPage = new PDFPage(new Dimension((int) imageWidth, (int) imageHeight), orderN);
					pdfPage.passOCRFrom(pageIn);
					this.append(image, pdfPage);
				}
				resultPages.add(pdfPage);
				this.renderedPages.put(pageId, pdfPage);
			}
		} catch (IOException e) {
			throw new DigitalDerivansException(e);
		}
		return resultPages;
	}

	/**
	 * 
	 * Append page and re-calculate actual dimension for
	 * each page because different pages sizes due different
	 * formats like inlay maps, illustrations, etc.
	 * 
	 * @param image
	 * @param page
	 * @return
	 * @throws DigitalDerivansException
	 * @throws IOException
	 */
	private PDFPage append(Image image, PDFPage page) {
		PageSize pageSize = new PageSize(image.getImageScaledWidth(), image.getImageScaledHeight());
		PdfPage itextPage = this.pdfDocument.addNewPage(pageSize);
		image.setFixedPosition(page.getNumber(), 0, 0);
		this.document.add(image);
		if (page.getTextcontent().isPresent()) {
			PdfCanvas pdfCanvas = new PdfCanvas(itextPage);
			if (!page.getTextcontent().isPresent()) {
				return page;
			}
			List<PDFTextElement> txtContents = page.getTextcontent().get();
			if (!txtContents.isEmpty() && (!this.debugRender)
					&& this.renderModus == TypeConfiguration.RENDER_MODUS_HIDE) {
				pdfCanvas.setTextRenderingMode(PdfCanvasConstants.TextRenderingMode.INVISIBLE);
			}
			for (var line : txtContents) {
				if (this.renderLevel == TypeConfiguration.RENDER_LEVEL_LINE) {
					render(pdfCanvas, line);
					if (this.debugRender) {
						this.drawBoundingBox(line.getBox(), this.dbgColorLine, DBG_LINEWIDTH_ROW);
					}
				} else if (this.renderLevel == TypeConfiguration.RENDER_LEVEL_WORD) {
					var tokens = line.getChildren();
					for (var word : tokens) {
						render(pdfCanvas, word);
						if (this.debugRender) {
							this.drawBoundingBox(word.getBox(), this.dbgColorWord, DBG_LINEWIDTH_WORD);
						}
					}
				}
			}
			pdfCanvas.release();
		} else {
			LOGGER.info("no ocr data present for '{}'", page.getImagePath());
		}
		return page;
	}

	/**
	 * 
	 * Render single textual token(s) if valid fontSize can be calculated.
	 * Depending on render level "token" means line or word.
	 * 
	 * @param font
	 * @param pageHeight
	 * @param cb
	 * @param line
	 * @throws DigitalDerivansException
	 */
	private PDFTextElement render(PdfCanvas pdfCanvas, PDFTextElement token) {
		float fontSize = token.getFontSize();
		var textContent = token.forPrint();
		if (fontSize < IPDFProcessor.MIN_CHAR_SIZE) {
			LOGGER.warn("font too small: '{}'(min:{}) resist to render text '{}'", fontSize,
					IPDFProcessor.MIN_CHAR_SIZE, textContent);
			return null;
		}
		PdfFont selectedFont = selectFont(textContent);
		PdfFont fallbackFont = selectedFont == this.font ? this.arabicFont : this.font;
		String text = harmonizeText(token, selectedFont);
		if (text == null) {
			text = harmonizeText(token, fallbackFont);
			if (text != null) {
				LOGGER.warn("Using fallback font for text '{}'", textContent);
				selectedFont = fallbackFont;
			}
		}
		if (text == null) {
			LOGGER.warn("Cannot render text '{}' with either font", textContent);
			return token;
		}
		if (this.shapeText && token.isRTL()) {
			String shaped = ArabicShaper.shape(text);
			if (!containsGlyphs(selectedFont, shaped)) {
				PdfFont otherFont = selectedFont == this.font ? this.arabicFont : this.font;
				String fallbackText = harmonizeText(token, otherFont);
				if (fallbackText != null && containsGlyphs(otherFont, ArabicShaper.shape(fallbackText))) {
					LOGGER.warn("Using fallback font for shaped text '{}'", textContent);
					selectedFont = otherFont;
					text = fallbackText;
				}
			}
			text = shapeRenderable(text, selectedFont);
		}
		Rectangle2D box = token.getBox();
		float leftMargin = (float) box.getMinX();
		float baselineY = token.getBaseline().getY1();
		float hScale = calculateHorizontalScaling(text, token, selectedFont);
		if (this.debugRender) {
			LOGGER.trace("put '{}' at baseline {}x{} size:{}, scale:{})",
					text, leftMargin, baselineY, fontSize, hScale);
			var rightMargin = (float) (leftMargin + box.getWidth());
			pdfCanvas.setStrokeColor(dbgColorBase).setLineWidth(DBG_LINEWIDTH_BASE)
					.moveTo(leftMargin, baselineY)
					.lineTo(rightMargin, baselineY).closePathStroke();
		}
		if (token.isRTL()) {
			// paint visual order: PDF viewers draw glyph sequences
			// strictly left-to-right, and iText (open source) performs
			// NO bidi reordering of the paint order - BaseDirection
			// affects alignment only (empirically verified, cf.
			// docs/RTL-Text-Rendering.md). Hence reverse the logical
			// text once, so the first logical character lands rightmost.
			// Extraction consumers (PDFBox, Acrobat) normalize visual
			// runs back to logical order.
			text = new StringBuilder(text).reverse().toString();
		}
		Text txt = new Text(text).setFont(selectedFont).setFontSize(fontSize)
			.setHorizontalScaling(hScale)
			.setFontColor(this.renderOcrColor, this.renderOcrOpacity);
		this.document.setFont(selectedFont);
		TextAlignment align = TextAlignment.LEFT;
		Paragraph p = new Paragraph(txt);
		if (token.isRTL()) { // for rtl text token ...
			leftMargin = (float) box.getMaxX(); // ... start render from right
			align = TextAlignment.RIGHT; // align text from right margin
			p.setBaseDirection(BaseDirection.RIGHT_TO_LEFT);
			p.setTextAlignment(align);
			txt.addStyle(rtlStyle);
		}
		this.document.showTextAligned(p, leftMargin, calculateRenderAnchorY(baselineY, fontSize, selectedFont), align);
		token.setPrinted(true);
		return token;
	}

	/**
	 *
	 * iText's showTextAligned wraps the paragraph in a Div which is anchored
	 * at the given y-coordinate with VerticalAlignment.BOTTOM, i.e. the y
	 * denotes the bottom of the line box = baseline minus the font's
	 * win-descender scaled by the font size. Without compensation, glyphs
	 * render exactly that descent ABOVE the intended baseline, which for
	 * arabic script fonts like Vazirmatn (win-descender .634 em, vs. .235 em
	 * for DejaVu Sans) floats the text far above the OCR-derived baseline
	 * (cf. {@link PDFTextElement#getBaseline()}).
	 *
	 * @param baselineY intended baseline in PDF coordinate space
	 * @param fontSize size the text is rendered with
	 * @param font the font the text is rendered with
	 * @return y-coordinate which makes iText place the baseline at baselineY
	 */
	static float calculateRenderAnchorY(float baselineY, float fontSize, PdfFont font) {
		// win-descender is negative, hence the anchor lies below the baseline
		float fontDescent = font.getFontProgram().getFontMetrics().getWinDescender() / 1000f * fontSize;
		return baselineY + fontDescent;
	}

	PdfFont selectFont(String text) {
		return text.codePoints()
				.filter(Character::isLetter)
				.filter(cp -> {
					Character.UnicodeScript script = Character.UnicodeScript.of(cp);
					return script != Character.UnicodeScript.COMMON
							&& script != Character.UnicodeScript.INHERITED
							&& script != Character.UnicodeScript.UNKNOWN;
				})
				.findFirst()
				.stream()
				.anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.ARABIC)
				? this.arabicFont : this.font;
	}

	private boolean containsGlyphs(PdfFont font, String text) {
		return text.codePoints().allMatch(font::containsGlyph);
	}

	/**
	 * 
	 * Critical for PDF/A conformant output since strange Errors
	 * concerning gStack accumulate when try to render chars
	 * which are *not* renderable with given font
	 * 
	 * Prepend UTF normalization for regular historical ger/fre/lat prints
	 *
	 * @param token
	 * @return harmonized String or null
	 */
	public String harmonizeText(PDFTextElement token) {
		return harmonizeText(token, this.font);
	}

	private String harmonizeText(PDFTextElement token, PdfFont font) {
		String originalText = token.forPrint();
		if (!token.isRTL() && !Normalizer.isNormalized(originalText, Normalizer.Form.NFKD)) {
			originalText = Normalizer.normalize(originalText, Normalizer.Form.NFKD);
		}
		String fontLabel = font.getFontProgram().getFontNames().toString();
		StringBuilder harmonized = new StringBuilder();
		for (int i = 0; i < originalText.length();) {
			int c = originalText.codePointAt(i);
			if (!font.containsGlyph(c)) {
				LOGGER.trace("char '{}' of '{}'' not contained in font {}", Character.toString(c), originalText, fontLabel);
				if (c == 11799) { // "⸗" Double Oblique Hyphen 0x2E17 (UTF-16)
					harmonized.append('-');
				} else if (c == 868) { // " ͤ" Combining Latin Small Letter E
					if (i == 0) { // believe me, I've seen tokens *starting* with diacriticals
						LOGGER.debug("can't render '{}': starts with '{}' not in font '{}'",
								originalText, Character.toString(c), fontLabel);
						return null;
					}
					String prev = originalText.substring(i - 1, i + 1); // replace preceeding base vocal
					if (prev.charAt(0) == 'a') {
						harmonized.setCharAt(harmonized.length() - 1, 'ä');
					} else if (prev.charAt(0) == 'o') {
						harmonized.setCharAt(harmonized.length() - 1, 'ö');
					} else if (prev.charAt(0) == 'u') {
						harmonized.setCharAt(harmonized.length() - 1, 'ü');
					}
				} else {
					LOGGER.debug("can't render '{}': char '{}' not in font '{}'", originalText, Character.toString(c),
							fontLabel);
					return null;
				}
			} else {
				harmonized.appendCodePoint(c);
			}
			i += Character.charCount(c);
		}
		return harmonized.toString();
	}

	/**
	 * 
	 * Apply contextual shaping for arabic script if the resultant
	 * presentation forms are all renderable with the embedded font,
	 * otherwise resist to the unshaped text.
	 * 
	 * @param harmonized text in logical order
	 * @return shaped text or unshaped fallback
	 */
	private String shapeRenderable(String harmonized, PdfFont font) {
		String shaped = ArabicShaper.shape(harmonized);
		if (shaped.equals(harmonized)) {
			return harmonized;
		}
		if (!containsGlyphs(font, shaped)) {
			LOGGER.warn("Shaped text '{}' not contained in font '{}', using unshaped text",
					shaped, font.getFontProgram().getFontNames().toString());
			return harmonized;
		}
		return shaped;
	}

	/**
	 * 
	 * Calculate font scaling to fit given text into the specified width.
	 * cf. https://kb.itextpdf.com/itext/how-to-choose-the-optimal-size-for-a-font
	 * Value range unclear; according to Specs it's percents (i.e. 0-100)
	 * https://opensource.adobe.com/dc-acrobat-sdk-docs/standards/pdfstandards/pdf/PDF32000_2008.pdf#page=253
	 * but with iText8: 100 => 1.0
	 * 
	 * @param text
	 * @param width
	 * @param height
	 * @return
	 * @throws IOException
	 */
	float calculateHorizontalScaling(PDFTextElement token) {
		return calculateHorizontalScaling(token.getText(), token);
	}

	float calculateHorizontalScaling(String text, PDFTextElement token) {
		return calculateHorizontalScaling(text, token, this.font);
	}

	private float calculateHorizontalScaling(String text, PDFTextElement token, PdfFont font) {
		
		// Guard against empty or null text
		if (text == null || text.isEmpty()) {
			var tokenPrint = token.forPrint();
			LOGGER.warn("Empty or null text for token '{}', skipping scaling", tokenPrint);
			return 1.0f;
		}
		float glyphWidth = font.getWidth(text) * .001f * token.getFontSize();
		
		
		// Guard against zero or near-zero glyph width to prevent division-by-zero
		// which would result in Float.POSITIVE_INFINITY, causing PdfAConformanceException
		// when document is closed and PDF/A conformance is validated
		if (glyphWidth < 1e-5f) {
			var tokenPrint = token.forPrint();
			LOGGER.warn("Calculated glyph width {} for token '{}', too small, use fallback", glyphWidth, tokenPrint);
			return 1.0f;
		}
		
		float tokenLenght = token.getBaseline().length();
		return tokenLenght / glyphWidth;
	}

	private void drawBoundingBox(Rectangle2D rectangle, Color c, float lineWidth) {
		List<Point> points = new ArrayList<>();
		float minX = (float) rectangle.getMinX();
		float minY = (float) rectangle.getMinY();
		float maxX = (float) rectangle.getMaxX();
		float maxY = (float) rectangle.getMaxY();
		points.add(new Point(minX, minY));
		points.add(new Point(maxX, minY));
		points.add(new Point(maxX, maxY));
		points.add(new Point(minX, maxY));
		this.drawPointsWith(points, lineWidth, c);
	}

	private void drawPointsWith(List<Point> points, float lineWidth, Color c) {
		var page = this.pdfDocument.getLastPage();
		var canvas = new PdfCanvas(page);
		canvas.setStrokeColor(c).setLineWidth(lineWidth);
		Point pLast = points.get(points.size() - 1);
		canvas.moveTo(pLast.getX(), pLast.getY());
		for (int i = 0; i < points.size(); i++) {
			Point p = points.get(i);
			canvas.lineTo(p.getX(), p.getY());
		}
		canvas.closePathStroke();
	}

	public PdfFont loadFont(String path) throws DigitalDerivansException {
		this.font = createFont(path);
		return this.font;
	}

	private PdfFont createFont(String path) throws DigitalDerivansException {
		try {
			JarResource tmpResHandler = new JarResource(path);
			String resPath = tmpResHandler.extract("derivans-tmp-font-", ".ttf");
			return PdfFontFactory.createFont(resPath, PdfEncodings.IDENTITY_H, EmbeddingStrategy.FORCE_EMBEDDED);
		} catch (IOException e) {
			throw new DigitalDerivansException(e);
		}
	}

	private static void checkReadability(File fileDescriptor) throws DigitalDerivansException {
		try (PdfDocument pdfOut = new PdfDocument(new PdfReader(fileDescriptor))) {
			int nPages = pdfOut.getNumberOfPages();
			LOGGER.info("pdf {} contains {} pages", fileDescriptor, nPages);
		} catch (Exception e) {
			LOGGER.error("fail read {}: {}", fileDescriptor, e.getMessage());
			throw new DigitalDerivansException(e);
		}
	}
}
