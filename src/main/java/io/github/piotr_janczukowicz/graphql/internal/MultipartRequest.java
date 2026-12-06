package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Upload;
import io.github.piotr_janczukowicz.http.MultipartFormData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The GraphQL multipart request of a document that carries uploads: an {@code operations} part (the query, with
 * {@code null} in the place of each upload), a {@code map} part (which file part fills which variable) and one file
 * part per upload, named {@code 0}, {@code 1} and so on in the order of the variables.
 */
final class MultipartRequest {

    private static final String VARIABLES = "variables";

    private final Map<String, List<String>> map = new LinkedHashMap<>();
    private final List<Upload> uploads = new ArrayList<>();

    private MultipartRequest() {}

    /**
     * Tells whether a document carries an upload in its variables, and so must be sent as a multipart request.
     *
     * @param document the document to send
     * @return whether some variable holds an {@link Upload}, directly or inside an input object or list
     */
    static boolean hasUploads(final QueryDocument document) {
        final MultipartRequest request = new MultipartRequest();
        request.replace(document.variables(), VARIABLES);
        return !request.uploads.isEmpty();
    }

    /**
     * Builds the multipart request of a document.
     *
     * @param document the document to send
     * @param toJson writes a value as JSON text, for the {@code operations} and {@code map} parts
     * @return the form, whose body and content type belong on one POST request
     * @throws IllegalStateException if the document carries no upload
     */
    static MultipartFormData toForm(final QueryDocument document, final Function<Object, String> toJson) {
        final MultipartRequest request = new MultipartRequest();
        final Object variables = request.replace(document.variables(), VARIABLES);
        if (request.uploads.isEmpty()) {
            throw new IllegalStateException("the document carries no upload: send it as JSON");
        }
        final Map<String, @Nullable Object> operations = new LinkedHashMap<>();
        operations.put("query", document.text());
        operations.put(VARIABLES, variables);
        final MultipartFormData.Builder form = MultipartFormData.builder()
                .text("operations", toJson.apply(operations))
                .text("map", toJson.apply(request.map));
        for (int index = 0; index < request.uploads.size(); index++) {
            final Upload upload = request.uploads.get(index);
            form.file(String.valueOf(index), upload.filename(), upload.mediaType(), upload.content());
        }
        return form.build();
    }

    private @Nullable Object replace(final @Nullable Object value, final String path) {
        if (value instanceof Upload upload) {
            map.put(String.valueOf(uploads.size()), List.of(path));
            uploads.add(upload);
            return null;
        }
        if (value instanceof Map<?, ?> entries) {
            final Map<Object, @Nullable Object> replaced = new LinkedHashMap<>();
            entries.forEach((key, item) -> replaced.put(key, replace(item, path + "." + key)));
            return replaced;
        }
        if (value instanceof List<?> items) {
            final List<@Nullable Object> replaced = new ArrayList<>(items.size());
            for (int index = 0; index < items.size(); index++) {
                replaced.add(replace(items.get(index), path + "." + index));
            }
            return replaced;
        }
        return value;
    }
}
