package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;

/**
 * Decodes a response body into a generic type, and refuses a body that is no JSON array where the type is a list. A
 * codec may read a single value where an array is expected, so an endpoint that answers a list call with an object
 * would otherwise be read as a list of one defaulted item.
 */
public final class ListBodies {

    private static final byte ARRAY_START = '[';

    private ListBodies() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Decodes {@code body} as {@code type}.
     *
     * @param codec decodes the body
     * @param body response body
     * @param type target type
     * @param <T> result type
     * @return decoded value
     * @throws NullPointerException if an argument is {@code null}
     * @throws JsonDecodeException if {@code type} is a list and {@code body} is no JSON array, or the body is not valid
     *     JSON for {@code type}; the message does not quote the body
     */
    public static <T> T decode(final JsonCodec codec, final byte[] body, final JsonType<T> type) {
        requireNonNull(codec, "codec");
        requireNonNull(body, "body");
        requireNonNull(type, "type");
        if (isList(type.javaType()) && !isArray(body)) {
            throw new JsonDecodeException("the body of a list response must be a JSON array, but it is not");
        }
        return codec.decode(body, type);
    }

    private static boolean isList(final Type type) {
        return type instanceof final ParameterizedType parameterized
                && parameterized.getRawType() instanceof final Class<?> raw
                && Collection.class.isAssignableFrom(raw);
    }

    private static boolean isArray(final byte[] body) {
        int index = 0;
        while (index < body.length && isWhitespace(body[index])) {
            index++;
        }
        return index < body.length && body[index] == ARRAY_START;
    }

    private static boolean isWhitespace(final byte value) {
        return value == ' ' || value == '\t' || value == '\n' || value == '\r';
    }
}
