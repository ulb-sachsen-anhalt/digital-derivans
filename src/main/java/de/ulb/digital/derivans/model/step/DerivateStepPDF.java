package de.ulb.digital.derivans.model.step;

import java.awt.Color;
import java.nio.file.Path;
import java.util.Optional;

import de.ulb.digital.derivans.config.DefaultConfiguration;
import de.ulb.digital.derivans.config.TypeConfiguration;
import de.ulb.digital.derivans.DigitalDerivansException;
import de.ulb.digital.derivans.DigitalDerivansRuntimeException;
import de.ulb.digital.derivans.IDerivans;
import de.ulb.digital.derivans.model.DigitalType;
import de.ulb.digital.derivans.model.pdf.DescriptiveMetadata;

/**
 * Specific PDF Derivate Generation Step
 *
 * @author u.hartwig
 *
 */
public class DerivateStepPDF extends DerivateStep {

	protected boolean enrichMetadata = true;
	private int imageDpi = DefaultConfiguration.DEFAULT_IMAGE_DPI;
	private Boolean debugRender = Boolean.FALSE;
	private Boolean shapeText = Boolean.FALSE;
	private TypeConfiguration renderLevel = DefaultConfiguration.DEFAULT_RENDER_LEVEL;
	private TypeConfiguration renderModus = DefaultConfiguration.DEFAULT_RENDER_VISIBILTY;
	private Optional<Color> renderOcrColor = Optional.empty();
	private float renderOcrOpacity = 0.38f;
	private String author = IDerivans.UNKNOWN;
	private String title = IDerivans.UNKNOWN;
	private String publicationYear = IDerivans.UNKNOWN;
	private Optional<String> optCreator = Optional.empty();
	private Optional<String> optLicense = Optional.empty();
	private Optional<String> optKeywords = Optional.empty();
	private Optional<String> optNamePDF = Optional.empty();
	private Optional<String> optIdentifierXPath = Optional.empty();
	private Optional<String> optConformance = Optional.empty();
	private Path pdfFilePath;

	public DerivateStepPDF(String inputDir, String outputDir) {
		super(inputDir, outputDir);
		this.setInputType(DigitalType.JPG);
		this.setOutputType(DigitalType.PDF);
	}

	public boolean isEnrichMetadata() {
		return enrichMetadata;
	}

	public void setEnrichMetadata(boolean enrichMetadata) {
		this.enrichMetadata = enrichMetadata;
	}

	public int getImageDpi() {
		return imageDpi;
	}

	public void setImageDpi(int imageDpi) {
		this.imageDpi = imageDpi;
	}

	public Boolean getDebugRender() {
		return debugRender;
	}

	public void setDebugRender(Boolean debugRender) {
		this.debugRender = debugRender;
	}

	public TypeConfiguration getRenderLevel() {
		return this.renderLevel;
	}

	public void setRenderLevel(TypeConfiguration level) {
		this.renderLevel = level;
	}

	public TypeConfiguration getRenderModus() {
		return this.renderModus;
	}

	public void setRenderModus(TypeConfiguration modus) {
		this.renderModus = modus;
	}

	public Optional<Color> getRenderOcrColor() {
		return renderOcrColor;
	}

	public void setRenderOcrColor(String color) throws DigitalDerivansException {
		if (color == null || !color.matches("[0-9a-fA-F]{6}")) {
			throw new DigitalDerivansException("Invalid render_ocr_color '" + color
					+ "': expected six hexadecimal RGB digits (RRGGBB)");
		}
		this.renderOcrColor = Optional.of(new Color(Integer.parseInt(color, 16)));
	}

	public float getRenderOcrOpacity() {
		return renderOcrOpacity;
	}

	public void setRenderOcrOpacity(String opacity) throws DigitalDerivansException {
		if (opacity == null) {
			throw new DigitalDerivansException("Invalid render_ocr_opacity 'null': expected a number between 0 and 1");
		}
		float value;
		try {
			value = Float.parseFloat(opacity);
		} catch (NumberFormatException e) {
			throw new DigitalDerivansException("Invalid render_ocr_opacity '" + opacity
					+ "': expected a number between 0 and 1", e);
		}
		if (!Float.isFinite(value) || value < 0f || value > 1f) {
			throw new DigitalDerivansException("Invalid render_ocr_opacity '" + opacity
					+ "': expected a number between 0 and 1");
		}
		this.renderOcrOpacity = value;
	}

	/**
	 * 
	 * Whether arabic script text shall be shaped into
	 * contextual presentation forms before rendering.
	 * 
	 * Please note: disabled by default since shaped text
	 * extracts as presentation forms and thus degrades
	 * fulltext search and copy/paste from the text layer.
	 * 
	 * @return true if shaping requested
	 */
	public Boolean getShapeText() {
		return shapeText;
	}

	public void setShapeText(Boolean shapeText) {
		this.shapeText = shapeText;
	}

	public Optional<String> getOptIdentifierXPath() {
		return optIdentifierXPath;
	}

	public void setModsIdentifierXPath(String modsIdentifierXPath) {
		this.optIdentifierXPath = Optional.of(modsIdentifierXPath);
	}

	public Optional<String> getOptConformance() {
		return optConformance;
	}

	public void setConformance(String conformance) {
		if (conformance != null) {
			this.optConformance = Optional.of(conformance);
		}
	}

	public String getAuthor() {
		return this.author;
	}

	public void setAuthor(String author) {
		this.author = author;
	}

	public String getTitle() {
		return this.title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public Optional<String> getCreator() {
		return this.optCreator;
	}

	public Optional<String> getKeywords() {
		return this.optKeywords;
	}

	public Optional<String> getLicense() {
		return this.optLicense;
	}

	public void setCreator(Optional<String> optCreator) {
		this.optCreator = optCreator;
	}

	public void setLicense(Optional<String> optLicence) {
		this.optLicense = optLicence;
	}

	public void setKeywords(Optional<String> optKeywords) {
		this.optKeywords = optKeywords;
	}

	public String getPublicationYear() {
		return publicationYear;
	}

	public void setPublicationYear(String publicationYear) {
		this.publicationYear = publicationYear;
	}

	public Optional<String> getNamePDF() {
		return this.optNamePDF;
	}

	public void setNamePDF(String optNamePDF) {
		this.optNamePDF = Optional.of(optNamePDF);
	}

	/**
	 * 
	 * Enrich information from {@link DescriptiveMetadata descriptive metadata
	 * (dmd)}.
	 * 
	 * _Attention_:
	 * Overrides license from configuration, if present.
	 * 
	 * @param dd
	 */
	public void mergeDescriptiveData(DescriptiveMetadata dd) {
		Optional<String> optMetaLicense = dd.getLicense();
		if (optMetaLicense.isPresent()) {
			this.setLicense(optMetaLicense);
		}
		this.setAuthor(dd.getPerson());
		this.setTitle(dd.getTitle());
		this.setPublicationYear(dd.getYearPublished());
	}

	public void setPathPDF(Path pdfFilePath) {
		this.pdfFilePath = pdfFilePath;
	}

	public Path getPathPDF() {
		if (this.pdfFilePath == null) {
			throw new DigitalDerivansRuntimeException("Invalid pdfFilePath: null");
		}
		return this.pdfFilePath.normalize();
	}

}
