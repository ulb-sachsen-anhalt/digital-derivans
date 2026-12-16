package de.ulb.digital.derivans.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kohsuke.args4j.CmdLineParser;

import de.ulb.digital.derivans.DigitalDerivansException;
import de.ulb.digital.derivans.TestHelper;
import de.ulb.digital.derivans.TestResource;
import de.ulb.digital.derivans.IDerivans;
import de.ulb.digital.derivans.model.DigitalType;
import de.ulb.digital.derivans.model.step.DerivateStep;
import de.ulb.digital.derivans.model.step.DerivateStepImage;
import de.ulb.digital.derivans.model.step.DerivateStepPDF;

/**
 * 
 * Test specification for different
 * Derivans Configurations
 * 
 * @author hartwig
 *
 */
public class TestDerivansConfiguration {

	private static final String ORIGINAL_SUB_DIR = "ORIGINAL";

	/**
	 * 
	 * Test minimal configuration to produce
	 * PDF with metadata file present
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testMinimalPDFConfigurationWithMETS(@TempDir Path tempDir) throws Exception {

		// arrange
		Path targetMetsDir = tempDir.resolve("226134857");
		Files.createDirectory(targetMetsDir);
		Path metsModsTarget = targetMetsDir.resolve("226134857.xml");
		Files.copy(TestResource.VLS_HD_Aa_226134857.get(), metsModsTarget);
		Path conf = Path.of("src/test/resources/config/derivans.ini");
		DerivansParameter dp = new DerivansParameter();
		dp.setPathConfig(conf);
		dp.setPathInput(metsModsTarget);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(dp);

		// assert
		assertEquals(80, dc.getQuality());
		assertEquals(4, dc.getDefaultPoolsize());

		List<DerivateStep> steps = dc.getDerivateSteps();
		assertEquals(2, steps.size());

		// min derivate
		assertTrue(steps.get(0) instanceof DerivateStepImage);
		DerivateStepImage stepMinImage = (DerivateStepImage) steps.get(0);
		assertEquals(80, stepMinImage.getQuality());
		assertEquals("DEFAULT", stepMinImage.getInputDir());
		assertEquals(IDerivans.IMAGE_Q80, stepMinImage.getOutputDir());
		assertEquals(DigitalType.JPG, stepMinImage.getOutputType());

		// pdf
		assertTrue(steps.get(1) instanceof DerivateStepPDF);
		DerivateStepPDF stepPdf = (DerivateStepPDF) steps.get(1);
		assertEquals(DigitalType.PDF, stepPdf.getOutputType());
		assertTrue(stepPdf.isEnrichMetadata());
	}

	/**
	 * 
	 * Common configuration with metadata present
	 * and PDF enrichment set to "false", i.e.
	 * no insertions into METS
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testConfigurationWithDisabledPDFEnrichment(@TempDir Path tempDir) throws Exception {

		// arrange
		Path targetMetsDir = tempDir.resolve("226134857");
		Files.createDirectory(targetMetsDir);
		Path metsModsTarget = targetMetsDir.resolve("226134857.xml");
		Files.copy(TestResource.VLS_HD_Aa_226134857.get(), metsModsTarget);
		DerivansParameter dp = new DerivansParameter();
		dp.setPathConfig(TestResource.CONFIG_ODEM_CUSTOM.get());
		dp.setPathInput(metsModsTarget);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(dp);

		// assert
		assertEquals(80, dc.getQuality());
		assertEquals(3, dc.getDefaultPoolsize());
		List<DerivateStep> steps = dc.getDerivateSteps();
		assertEquals(2, steps.size());
		assertTrue(steps.get(1) instanceof DerivateStepPDF);
		var stepPDF = (DerivateStepPDF) steps.get(1);
		assertEquals(DigitalType.PDF, stepPDF.getOutputType());
		assertFalse(stepPDF.isEnrichMetadata());
	}

	/**
	 * 
	 * Default/Fallback configuration without
	 * metadata but default image sub dir (DEFAULT)
	 * and PDF enriched into METS
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testDefaultLocalConfiguration(@TempDir Path tempDir) throws Exception {

		// arrange
		var imgDir = IDerivans.IMAGE_DIR_DEFAULT;
		Path pathInput = tempDir.resolve("default_local");
		Path pathImageDir = pathInput.resolve(imgDir);
		Files.createDirectories(pathImageDir);
		TestHelper.generateImages(pathImageDir, 620, 877, 6, "%04d.jpg");
		var params = new DerivansParameter();
		params.setPathInput(pathInput);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(params);

		// assert
		assertEquals(80, dc.getQuality());
		assertEquals(2, dc.getDefaultPoolsize());

		List<DerivateStep> steps = dc.getDerivateSteps();
		assertEquals(2, steps.size());

		// minimal derivate from images
		// assertEquals(80, steps.get(0).getQuality());
		assertEquals(IDerivans.IMAGE_DIR_DEFAULT, steps.get(0).getInputDir());
		assertEquals(IDerivans.IMAGE_Q80, steps.get(0).getOutputDir());
		assertEquals(DigitalType.JPG, steps.get(0).getOutputType());

		// pdf
		assertEquals(DigitalType.PDF, steps.get(1).getOutputType());
		assertTrue(((DerivateStepPDF) steps.get(1)).isEnrichMetadata());
	}

	/**
	 * 
	 * Test behavior if image sub directory
	 * was set as relative path
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testConfigurationRelativeImageDir(@TempDir Path tempDir) throws Exception {
		// arrange
		var customImageSubDir = ORIGINAL_SUB_DIR;
		Path pathInput = tempDir.resolve("default_local");
		Path pathImageMax = pathInput.resolve(customImageSubDir);
		Files.createDirectories(pathImageMax);
		TestHelper.generateImages(pathImageMax, 620, 877, 6, "%04d.jpg");
		var params = new DerivansParameter();
		params.setPathInput(pathInput);
		params.setImages(customImageSubDir);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(params);

		// assert
		List<DerivateStep> steps = dc.getDerivateSteps();
		assertEquals(2, steps.size());

		// minimal derivate from images
		// assertEquals(80, steps.get(0).getQuality());
		assertEquals(customImageSubDir, steps.get(0).getInputDir());
		assertEquals(IDerivans.IMAGE_Q80, steps.get(0).getOutputDir());
		assertEquals(DigitalType.JPG, steps.get(0).getOutputType());

		// pdf
		assertEquals(DigitalType.PDF, steps.get(1).getOutputType());
	}

	/**
	 * 
	 * Test behavior if image sub directory
	 * was set as absolute path which is *not*
	 * sub dir of pathInput
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testConfigurationAbsoluteImageDir(@TempDir Path tempDir) throws Exception {
		// arrange
		var customImageSubDir = "MY_WAY";
		Path pathInput = tempDir.resolve("custom_images_local");
		Files.createDirectory(pathInput);
		Path pathImageMax = tempDir.resolve(customImageSubDir);
		Files.createDirectories(pathImageMax);
		// TestHelper.generateImages(pathImageMax, 620, 877, 6, "%04d.jpg");
		var params = new DerivansParameter();
		params.setPathInput(pathInput);
		params.setImages(pathImageMax.toString());

		// act
		DerivansConfiguration dc = new DerivansConfiguration(params);

		// assert
		List<DerivateStep> steps = dc.getDerivateSteps();
		assertEquals(2, steps.size());

		// minimal derivate from images
		assertEquals(80, ((DerivateStepImage)steps.get(0)).getQuality());
		assertEquals(pathImageMax.toString(), steps.get(0).getInputDir());
		assertEquals(IDerivans.IMAGE_Q80, steps.get(0).getOutputDir());
		assertEquals(DigitalType.JPG, steps.get(0).getOutputType());

		// pdf
		assertEquals(DigitalType.PDF, steps.get(1).getOutputType());
	}

	/**
	 * 
	 * Behavior if ULB config, but images are in group
	 * 'ORIGINAL' (rather kitodo.presentation like)
	 * for VL ID 16359604
	 * 
	 * => Ensure, overwriting config via CLI works!
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testConfigULBOverwriteImageGroup(@TempDir Path tempDir) throws Exception {

		// arrange
		Path configTargetDir = tempDir.resolve("config");
		if (Files.exists(configTargetDir)) {
			Files.walk(configTargetDir).sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
			Files.delete(configTargetDir);
		}
		Files.createDirectories(configTargetDir);
		Path testConfig = TestResource.CONFIG_RES_DIR.get().resolve("derivans_ulb_odem.ini");
		Files.copy(testConfig, configTargetDir.resolve("derivans.ini"));
		DerivansParameter dp = new DerivansParameter();
		dp.setPathConfig(testConfig);
		// this is the mandatory point
		dp.setImages(ORIGINAL_SUB_DIR);
		Path pathTarget = tempDir.resolve("16359604");
		dp.setPathInput(pathTarget.resolve("16359604.mets.xml"));
		Path sourceImageDir = Path.of("src/test/resources/16359604");
		TestHelper.copyTree(sourceImageDir, pathTarget);
		// create artificial "ORIGINAL" testimages
		// Path imageDirOriginal = pathTarget.resolve(ORIGINAL_SUB_DIR);
		// List<String> ids = IntStream.range(5, 13)
		// 		.mapToObj(i -> String.format("163310%02d", i)).collect(Collectors.toList());
		// // these are the least dimensions a newspaper page
		// // shall shrink to which was originally 7000x10000
		// TestHelper.generateJpgsFromList(imageDirOriginal, 700, 1000, ids);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(dp);

		// assert
		var dSteps = dc.getDerivateSteps();
		assertEquals(2, dSteps.size());
		assertSame(DigitalType.PDF, dSteps.get(1).getOutputType());
		DerivateStepPDF pdfStep = (DerivateStepPDF) dSteps.get(1);
		assertEquals(ORIGINAL_SUB_DIR, dSteps.get(0).getInputDir());
		assertEquals(IDerivans.IMAGE_Q80, pdfStep.getInputDir());
	}

	/**
	 * Behavior if no explicite config => 2 fallback steps
	 * just to generate a PDF from an image input group
	 * 
	 * If now images are in different group
	 * 'ORIGINAL' instead of default 'MAX',
	 * ensure, overwriting fallback via CLI works too!
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testFallbackButOverwriteImageGroup(@TempDir Path tempDir) throws Exception {

		// arrange
		DerivansParameter dp = new DerivansParameter();
		// this is the mandatory point
		dp.setImages(ORIGINAL_SUB_DIR);
		Path pathTarget = tempDir.resolve("16359604");
		dp.setPathInput(pathTarget.resolve("16359604.mets.xml"));
		Path sourceImageDir = Path.of("src/test/resources/ocr/16359604");
		TestHelper.copyTree(sourceImageDir, pathTarget);
		// create artificial "ORIGINAL" testimages
		Path imageDirOriginal = pathTarget.resolve(ORIGINAL_SUB_DIR);
		List<String> ids = IntStream.range(5, 13)
				.mapToObj(i -> String.format("163310%02d", i)).collect(Collectors.toList());
		// these are the least dimensions a newspaper page
		// shall shrink to which was originally 7000x10000
		TestHelper.generateJpgsFromList(imageDirOriginal, 350, 500, ids);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(dp);

		// assert
		var dSteps = dc.getDerivateSteps();
		assertEquals(2, dSteps.size());
		assertEquals(ORIGINAL_SUB_DIR, dSteps.get(0).getInputDir());
		assertSame(DigitalType.PDF, dSteps.get(1).getOutputType());
		DerivateStepPDF pdfStep = (DerivateStepPDF) dSteps.get(1);
		assertEquals(IDerivans.IMAGE_Q80, pdfStep.getInputDir());
		assertEquals(ORIGINAL_SUB_DIR, dSteps.get(0).getInputDir());
	}

	/**
	 * 
	 * Optional contextual shaping for arabic script is
	 * disabled by default and enabled via
	 * 'render_text_shaping' in the pdf step section.
	 * 
	 * @param tempDir
	 * @throws Exception
	 */
	@Test
	void testShapingOptionConfiguration(@TempDir Path tempDir) throws Exception {

		// arrange: default - disabled
		DerivateStepPDF defaultStep = new DerivateStepPDF(".", ".");
		assertFalse(defaultStep.getShapeText());

		// arrange: enabled via configuration
		Path workDir = tempDir.resolve("shaping");
		Files.createDirectories(workDir);
		DerivansParameter dp = new DerivansParameter();
		dp.setPathConfig(Path.of("src/test/resources/config/derivans_rtl_shaping.ini"));
		dp.setPathInput(workDir);

		// act
		DerivansConfiguration dc = new DerivansConfiguration(dp);

		// assert
		var dSteps = dc.getDerivateSteps();
		assertEquals(2, dSteps.size());
		DerivateStepPDF pdfStep = (DerivateStepPDF) dSteps.get(1);
		assertTrue(pdfStep.getShapeText());
	}

	@Test
	void testOcrColorConfigurationAndCliOverride(@TempDir Path tempDir) throws Exception {
		Path config = tempDir.resolve("color.ini");
		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\n"
				+ "output_type = pdf\ndebug_text_layer = true\ndebug_text_layer_color = 00ff7F\n");
		DerivansParameter params = new DerivansParameter();
		new CmdLineParser(params, params.getProperties()).parseArgument(
				tempDir.toString(), "--config-path", config.toString());

		DerivateStepPDF fromFile = (DerivateStepPDF) new DerivansConfiguration(params).getDerivateSteps().get(0);
		assertEquals(new Color(0, 255, 127), fromFile.getDebugTextLayerFontColor().orElseThrow());

		DerivansParameter override = new DerivansParameter();
		new CmdLineParser(override, override.getProperties()).parseArgument(
				tempDir.toString(), "--config-path", config.toString(), "--render-ocr-color", "123456");
		DerivateStepPDF fromCli = (DerivateStepPDF) new DerivansConfiguration(override).getDerivateSteps().get(0);
		assertEquals(new Color(0x12, 0x34, 0x56), fromCli.getDebugTextLayerFontColor().orElseThrow());
	}

	@Test
	void testInvalidOcrColorRejected(@TempDir Path tempDir) throws Exception {
		Path config = tempDir.resolve("color.ini");
		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\n"
				+ "output_type = pdf\ndebug_text_layer = true\ndebug_text_layer_color = invalid\n");
		DerivansParameter params = new DerivansParameter();
		params.setPathConfig(config);
		assertThrows(DigitalDerivansException.class, () -> new DerivansConfiguration(params));

		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\noutput_type = pdf\n");
		params.setRenderOcrColor("12345");
		assertThrows(DigitalDerivansException.class, () -> new DerivansConfiguration(params));
	}

	@Test
	void testOcrOpacityConfigurationAndCliOverride(@TempDir Path tempDir) throws Exception {
		Path config = tempDir.resolve("opacity.ini");
		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\n"
				+ "output_type = pdf\ndebug_text_layer = true\ndebug_text_layer_opacity = 0.75\n");
		DerivansParameter params = new DerivansParameter();
		new CmdLineParser(params, params.getProperties()).parseArgument(
				tempDir.toString(), "--config-path", config.toString());
		DerivateStepPDF fromFile = (DerivateStepPDF) new DerivansConfiguration(params).getDerivateSteps().get(0);
		assertEquals(0.75f, fromFile.getDebugTextLayerOpacity());

		DerivansParameter override = new DerivansParameter();
		new CmdLineParser(override, override.getProperties()).parseArgument(
				tempDir.toString(), "--config-path", config.toString(), "--render-ocr-opacity", "0.25");
		DerivateStepPDF fromCli = (DerivateStepPDF) new DerivansConfiguration(override).getDerivateSteps().get(0);
		assertEquals(0.25f, fromCli.getDebugTextLayerOpacity());
	}

	@Test
	void testInvalidOcrOpacityRejected(@TempDir Path tempDir) throws Exception {
		Path config = tempDir.resolve("opacity.ini");
		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\n"
				+ "output_type = pdf\ndebug_text_layer = true\ndebug_text_layer_opacity = invalid\n");
		DerivansParameter params = new DerivansParameter();
		params.setPathConfig(config);
		assertThrows(DigitalDerivansException.class, () -> new DerivansConfiguration(params));

		Files.writeString(config, "[derivate_01]\ninput_dir = MAX\noutput_dir = .\noutput_type = pdf\n");
		for (String invalid : List.of("-0.01", "1.01", "NaN", "Infinity")) {
			params.setRenderOcrOpacity(invalid);
			assertThrows(DigitalDerivansException.class, () -> new DerivansConfiguration(params), invalid);
		}
	}
}
