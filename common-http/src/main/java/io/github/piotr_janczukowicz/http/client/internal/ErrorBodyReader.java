package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpErrorBodies;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.json.JsonCodec;
import java.nio.charset.Charset;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the body of an unsuccessful response as the error object of a service. Exported only to the modules that build
 * service clients; it is not part of the API.
 */
public final class ErrorBodyReader {

    /** The largest body that is parsed; a larger one is a proxy page or similar, not an error object. */
    public static final int MAX_JSON_BYTES = 1_048_576;

    private static final Logger LOG = LoggerFactory.getLogger(ErrorBodyReader.class);

    private ErrorBodyReader() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Reads the error body of {@code response}. An absent body gives no raw text. An empty body or one over
     * {@link #MAX_JSON_BYTES} is not parsed. A body that does not decode as {@code type} is logged at debug level and
     * gives no parsed body. The raw text is capped by {@link HttpErrorBodies} and otherwise kept as it came.
     *
     * @param response the unsuccessful response
     * @param codec decodes the body, always as UTF-8
     * @param type the error object of the service
     * @param vendor name of the service, for the fallback message and the log
     * @param <B> the error object
     * @return what was read
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <B> ErrorBody<B> read(
            final HttpResponse response, final JsonCodec codec, final Class<B> type, final String vendor) {
        requireNonNull(response, "response");
        requireNonNull(codec, "codec");
        requireNonNull(type, "type");
        requireNonNull(vendor, "vendor");
        final String fallback = vendor + " API request failed with HTTP " + response.statusCode();
        return response.mapBody(
                bytes -> parse(bytes, response.statusCode(), response.charset(), codec, type, vendor, fallback),
                () -> new ErrorBody<>(null, null, fallback));
    }

    private static <B> ErrorBody<B> parse(
            final byte[] bytes,
            final int status,
            final Charset charset,
            final JsonCodec codec,
            final Class<B> type,
            final String vendor,
            final String fallback) {
        final String rawBody = HttpErrorBodies.decodeBounded(bytes, charset);
        if (bytes.length == 0 || bytes.length > MAX_JSON_BYTES) {
            LOG.atDebug()
                    .setMessage("HTTP {} error body of {} bytes is not parsed as a {} error object")
                    .addArgument(status)
                    .addArgument(bytes.length)
                    .addArgument(vendor)
                    .log();
            return new ErrorBody<>(null, rawBody, fallback);
        }
        try {
            return new ErrorBody<>(codec.decode(bytes, type), rawBody, fallback);
        } catch (final RuntimeException failure) {
            LOG.atDebug()
                    .setMessage("HTTP {} error body of {} bytes is not a {} error object ({}); using the status")
                    .addArgument(status)
                    .addArgument(bytes.length)
                    .addArgument(vendor)
                    .addArgument(failure.getClass().getName())
                    .log();
            return new ErrorBody<>(null, rawBody, fallback);
        }
    }

    /**
     * What was read from an error response.
     *
     * @param body the parsed error object, or {@code null} if there is none to read
     * @param rawBody the text of the body, capped by {@code HttpErrorBodies} and otherwise as it came, or {@code null}
     *     if the response has no body
     * @param fallbackMessage the message to use when the body gives none
     * @param <B> the error object
     */
    public record ErrorBody<B>(@Nullable B body, @Nullable String rawBody, String fallbackMessage) {}
}
