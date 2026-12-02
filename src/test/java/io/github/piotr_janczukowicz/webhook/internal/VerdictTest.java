package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@UnitTest
class VerdictTest {

    private static final Logger LOG = LoggerFactory.getLogger(VerdictTest.class);

    @Test
    void isAccepted_shouldBeTrueAndLogNothing_whenValid() {
        try (LogCaptor logs = LogCaptor.forClass(VerdictTest.class)) {
            logs.setLogLevelToDebug();

            final boolean accepted = Verdict.VALID.isAccepted(LOG);

            assertThat(accepted).isTrue();
            assertThat(logs.getLogs()).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "VALID")
    void isAccepted_shouldBeFalseAndLogTheVerdict_whenRefused(final Verdict verdict) {
        try (LogCaptor logs = LogCaptor.forClass(VerdictTest.class)) {
            logs.setLogLevelToDebug();

            final boolean accepted = verdict.isAccepted(LOG);

            assertThat(accepted).isFalse();
            assertThat(logs.getDebugLogs()).containsExactly("Webhook delivery rejected: " + verdict);
        }
    }
}
