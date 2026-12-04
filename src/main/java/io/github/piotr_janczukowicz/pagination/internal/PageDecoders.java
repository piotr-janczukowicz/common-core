package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.internal.ListBodies;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonType;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.util.ListUtils;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** The page decoders that cover the common shapes of a list body. */
public final class PageDecoders {

    private static final String TYPE = "type";

    private PageDecoders() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * A body that is a JSON array of items.
     *
     * @param type the type of the array
     * @return the decoder; it reports no total
     * @param <T> type of an item
     * @throws NullPointerException if {@code type} is {@code null}
     */
    public static <T> PageDecoder<T, Void> array(final JsonType<List<T>> type) {
        requireNonNull(type, TYPE);
        return (response, codec) -> arrayBody(response, codec, type, null);
    }

    /**
     * A body that is a JSON array of items, with the total in a response header.
     *
     * @param type the type of the array
     * @param totalHeader the name of the header that holds the total number of items
     * @return the decoder; the total is the whole number in the header, or {@code null} if the header is missing or
     *     does not hold a whole number of at least zero. An empty page reports the total of its headers as well
     * @param <T> type of an item
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> PageDecoder<T, Void> array(final JsonType<List<T>> type, final String totalHeader) {
        requireNonNull(type, TYPE);
        requireNonNull(totalHeader, "totalHeader");
        return new PageDecoder<>() {
            @Override
            public PageBody<T, Void> decode(final HttpResponse response, final JsonCodec codec) {
                return arrayBody(response, codec, type, total(response, totalHeader));
            }

            @Override
            public PageBody<T, Void> noContent(final HttpResponse response) {
                return new PageBody<>(List.of(), total(response, totalHeader), null);
            }
        };
    }

    /**
     * A body that is a JSON object holding the array of items.
     *
     * @param type the type of the object
     * @param items takes the items out of the object; {@code null} becomes an empty list
     * @param totalCount takes the total out of the object, or {@code null} if the object has none; it may return
     *     {@code null} when the body leaves the total out
     * @return the decoder
     * @param <T> type of an item
     * @param <W> type of the object
     * @throws NullPointerException if {@code type} or {@code items} is {@code null}
     */
    // The body may leave the total out, so the extractor returns null; ToIntFunction cannot express that.
    @SuppressWarnings("java:S4276")
    public static <T, W> PageDecoder<T, Void> wrapped(
            final JsonType<W> type,
            final Function<W, @Nullable List<T>> items,
            final @Nullable Function<W, @Nullable Integer> totalCount) {
        requireNonNull(type, TYPE);
        requireNonNull(items, "items");
        return (response, codec) -> {
            final W wrapper = codec.decode(response.requireBodyBytes(), type);
            final Integer total = totalCount == null ? null : totalCount.apply(wrapper);
            return new PageBody<>(ListUtils.orEmpty(items.apply(wrapper)), total, null);
        };
    }

    /**
     * A body that is a JSON object holding the array of items.
     *
     * @param type the class of the object
     * @param items takes the items out of the object; {@code null} becomes an empty list
     * @param totalCount takes the total out of the object, or {@code null} if the object has none; it may return
     *     {@code null} when the body leaves the total out
     * @return the decoder
     * @param <T> type of an item
     * @param <W> type of the object
     * @throws NullPointerException if {@code type} or {@code items} is {@code null}
     */
    // The body may leave the total out, so the extractor returns null; ToIntFunction cannot express that.
    @SuppressWarnings("java:S4276")
    public static <T, W> PageDecoder<T, Void> wrapped(
            final Class<W> type,
            final Function<W, @Nullable List<T>> items,
            final @Nullable Function<W, @Nullable Integer> totalCount) {
        return wrapped(JsonTypes.of(requireNonNull(type, TYPE)), items, totalCount);
    }

    private static <T> PageBody<T, Void> arrayBody(
            final HttpResponse response,
            final JsonCodec codec,
            final JsonType<List<T>> type,
            final @Nullable Integer total) {
        return new PageBody<>(ListBodies.decode(codec, response.requireBodyBytes(), type), total, null);
    }

    private static @Nullable Integer total(final HttpResponse response, final String header) {
        final OptionalInt total = response.headers().getInt(header);
        return total.isPresent() && total.getAsInt() >= 0 ? total.getAsInt() : null;
    }
}
