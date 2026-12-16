package io.github.piotr_janczukowicz.testsupport;

import org.junit.jupiter.api.extension.Extension;
import org.slf4j.LoggerFactory;

/**
 * Initializes SLF4J before the first test class runs. The extension is registered for the whole test run, which creates
 * it on one thread before any test class starts. Without it, test classes that run in parallel can ask for a logger
 * while another thread is still initializing SLF4J and get a substitute logger that a log capture refuses.
 */
public final class Slf4jInitialization implements Extension {

    /** Initializes SLF4J. */
    public Slf4jInitialization() {
        LoggerFactory.getILoggerFactory();
    }
}
