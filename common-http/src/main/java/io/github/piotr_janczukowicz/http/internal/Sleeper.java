package io.github.piotr_janczukowicz.http.internal;

import java.time.Duration;

/** Pauses the calling thread between attempts; replaceable so that waits can be skipped. */
@FunctionalInterface
public interface Sleeper {

    /**
     * Pauses for {@code duration}.
     *
     * @param duration time to wait
     * @throws InterruptedException if the wait is interrupted
     */
    void sleep(Duration duration) throws InterruptedException;
}
