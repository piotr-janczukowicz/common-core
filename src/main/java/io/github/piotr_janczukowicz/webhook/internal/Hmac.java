package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * An HMAC under one key: the key is prepared once and each call only runs the HMAC. It is thread-safe and keeps no
 * per-thread state.
 *
 * <p>It keeps one keyed {@link Mac} as a prototype that is never used to compute anything. After {@code init} it is not
 * mutated, and each call only {@code clone()}s it, which reads it, and runs the HMAC on the private copy. A provider
 * whose {@code Mac} cannot be cloned is detected once, when the HMAC is built; every call then gets a fresh, freshly
 * keyed {@code Mac} instead.
 */
public final class Hmac {

    /** The algorithm of every webhook signature this package checks. */
    public static final String SHA_256 = "HmacSHA256";

    private final SecretKeySpec key;
    private final String algorithm;
    // Keyed once and never used for update/doFinal, so it is never mutated after init and clone() only reads it.
    // Null when the provider's Mac cannot be cloned.
    private final @Nullable Mac prototype;

    private Hmac(final SecretKeySpec key, final String algorithm, final @Nullable Mac prototype) {
        this.key = key;
        this.algorithm = algorithm;
        this.prototype = prototype;
    }

    /**
     * An HMAC under {@code key}. The array is copied.
     *
     * @param key the key
     * @param algorithm the JCA name of the HMAC, such as {@link #SHA_256}
     * @return the HMAC, safe to share between threads
     * @throws NullPointerException if {@code key} or {@code algorithm} is {@code null}
     * @throws IllegalArgumentException if {@code key} is empty
     * @throws IllegalStateException if this JVM cannot compute {@code algorithm}
     */
    public static Hmac of(final byte[] key, final String algorithm) {
        requireNonNull(key, "key");
        requireNonNull(algorithm, "algorithm");
        if (key.length == 0) {
            throw new IllegalArgumentException("key must not be empty");
        }
        final SecretKeySpec spec = new SecretKeySpec(key, algorithm);
        // Fails here, not on the first delivery, when the algorithm is missing.
        final Mac mac = newMac(spec, algorithm);
        return new Hmac(spec, algorithm, isCloneable(mac) ? mac : null);
    }

    /**
     * The HMAC of the parts, read one after the other as one message.
     *
     * @param parts the message
     * @return the HMAC
     * @throws IllegalStateException if a {@code Mac} that was cloneable when the HMAC was built cannot be cloned
     */
    public byte[] compute(final byte[]... parts) {
        final Mac mac = fresh();
        for (final byte[] part : parts) {
            mac.update(part);
        }
        return mac.doFinal();
    }

    private Mac fresh() {
        if (prototype == null) {
            // A Mac is not thread-safe, so each call gets its own.
            return newMac(key, algorithm);
        }
        try {
            return (Mac) prototype.clone();
        } catch (final CloneNotSupportedException unexpected) {
            throw new IllegalStateException("the Mac for " + algorithm + " was cloneable when probed", unexpected);
        }
    }

    // Decided once: a clone of a keyed Mac is a ready, independent Mac, so a call skips provider lookup and init.
    @SuppressWarnings("ReturnValueIgnored") // The clone is discarded: only whether cloning throws matters.
    private static boolean isCloneable(final Mac mac) {
        try {
            mac.clone();
            return true;
        } catch (final CloneNotSupportedException notCloneable) {
            return false;
        }
    }

    private static Mac newMac(final SecretKeySpec key, final String algorithm) {
        try {
            final Mac mac = Mac.getInstance(algorithm);
            mac.init(key);
            return mac;
        } catch (final GeneralSecurityException failure) {
            throw new IllegalStateException("this JVM cannot compute " + algorithm, failure);
        }
    }
}
