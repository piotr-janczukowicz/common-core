package io.github.piotr_janczukowicz.webhook.internal;

import org.slf4j.Logger;

/** Why a delivery was accepted or refused by a check of its sender. */
public enum Verdict {
    /** The delivery carries what the check expects. */
    VALID,
    /** A header the check reads is missing. */
    MISSING_HEADER,
    /** A header the check reads does not have the form the sender writes. */
    MALFORMED_HEADER,
    /** The delivery was signed too long before, or after, the time of the check. */
    STALE_TIMESTAMP,
    /** The signature or token is not the one expected: another secret, or the body was changed after it was signed. */
    NO_MATCH;

    /**
     * Whether the delivery is accepted. A refusal is logged at {@code DEBUG}.
     *
     * @param log the log of the verifier
     * @return {@code true} only for {@link #VALID}
     */
    public boolean isAccepted(final Logger log) {
        if (this != VALID) {
            log.atDebug()
                    .setMessage("Webhook delivery rejected: {}")
                    .addArgument(this)
                    .log();
        }
        return this == VALID;
    }
}
