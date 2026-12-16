package io.github.piotr_janczukowicz.http.transport;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNegative;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpMethod;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * A step of the retry layer that is caused by a rate limit: a wait, or the decision not to wait. Unlike the final
 * response a caller sees, these events also cover rejections that were retried and waits that never reached the server.
 *
 * @param type what happened
 * @param method method of the request
 * @param target scheme, host and path of the request, without query string
 * @param statusCode status of the rejecting response, or {@code 0} for an event of the coordination gate, which has no
 *     response
 * @param delay for {@link Type#WAIT} and {@link Type#GATE_WAIT} the pause that follows; for the others the wait that
 *     was required and not taken
 * @param attempt rate-limit attempts of this call that have finished, counting the first try
 * @param bucket the quota that is limited, or {@code null} when the limit applies to every request of the credential
 */
public record RateLimitEvent(
        Type type,
        HttpMethod method,
        String target,
        int statusCode,
        Duration delay,
        int attempt,
        @Nullable String bucket) {

    public RateLimitEvent {
        requireNonNull(type, "type");
        requireNonNull(method, "method");
        requireNonNull(target, "target");
        requireAtLeast(statusCode, 0, "statusCode");
        requireNonNegative(delay, "delay");
        requireAtLeast(attempt, 0, "attempt");
    }

    /** What the client did about a rate-limited response: waited, waited behind the gate, gave up, or failed fast. */
    public enum Type {
        WAIT,
        GATE_WAIT,
        GIVE_UP_WAIT_TOO_LONG,
        GIVE_UP_ATTEMPTS_EXHAUSTED,
        GIVE_UP_DEADLINE,
        GATE_FAIL_FAST
    }
}
