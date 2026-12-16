package de.ulb.digital.derivans.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kohsuke.args4j.CmdLineException;
import org.kohsuke.args4j.CmdLineParser;


/**
 * 
 * @author hartwig
 *
 */
class TestParameterCLI {

	@Test
	void testConfigurationDefaults() throws CmdLineException {

		// arrange
		DerivansParameter dp = new DerivansParameter();
		CmdLineParser parser = new CmdLineParser(dp, dp.getProperties());
		String[] args = { "/path/to/metsmods.xml" };

		// act
		parser.parseArgument(args);

		assertEquals("/path/to/metsmods.xml", dp.getPathInput().toString());
		assertNull(dp.getPathConfig());
	}

	@Test
	void testConfigurationInvalid() {

		// arrange
		DerivansParameter dp = new DerivansParameter();
		CmdLineParser parser = new CmdLineParser(dp, dp.getProperties());
		String[] args = {};

		// act
		assertThrows(CmdLineException.class, () -> parser.parseArgument(args));

	}

	@Test
	void testDebugTextLayerFlag() throws CmdLineException {
		DerivansParameter params = new DerivansParameter();
		assertFalse(params.isDebugTextLayer());
		new CmdLineParser(params, params.getProperties()).parseArgument("/input", "--debug-text-layer");
		assertTrue(params.isDebugTextLayer());
		params.setDebugTextLayer(false);
		assertFalse(params.isDebugTextLayer());
	}

	@Test
	void testOldDebugFlagRejected() {
		DerivansParameter params = new DerivansParameter();
		CmdLineParser parser = new CmdLineParser(params, params.getProperties());
		assertThrows(CmdLineException.class, () -> parser.parseArgument("/input", "--debug-pdf-render"));
		DerivansParameter shortFlagParams = new DerivansParameter();
		CmdLineParser shortFlagParser = new CmdLineParser(shortFlagParams, shortFlagParams.getProperties());
		assertThrows(CmdLineException.class, () -> shortFlagParser.parseArgument("/input", "-d"));
	}
}
