package io.github.piotr_janczukowicz.graphql;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNoControlCharacters;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNotBlank;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A file sent with a query, for an {@code Upload} argument or input field. The content is held in memory: a query that
 * carries an upload is sent as a GraphQL multipart request, with the content as one file part.
 */
public final class Upload {

    private final String filename;
    private final String mediaType;
    private final byte[] content;

    private Upload(final String filename, final String mediaType, final byte[] content) {
        this.filename = requireNotBlank(filename, "filename");
        this.mediaType = requireNotBlank(mediaType, "mediaType");
        requireNoControlCharacters(mediaType, "mediaType");
        this.content = requireNonNull(content, "content").clone();
    }

    /**
     * Creates an upload from bytes. The bytes are copied.
     *
     * @param filename the file name sent to the server
     * @param mediaType the media type of the content, such as {@code image/png}
     * @param content the content
     * @return the upload
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code filename} or {@code mediaType} is blank, or {@code mediaType} holds a
     *     control character
     */
    public static Upload of(final String filename, final String mediaType, final byte[] content) {
        return new Upload(filename, mediaType, content);
    }

    /**
     * Creates an upload from a stream, which is read to its end now; the caller keeps the stream and closes it.
     *
     * @param filename the file name sent to the server
     * @param mediaType the media type of the content, such as {@code image/png}
     * @param content the stream of the content
     * @return the upload
     * @throws IOException when the stream cannot be read
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code filename} or {@code mediaType} is blank, or {@code mediaType} holds a
     *     control character
     */
    public static Upload read(final String filename, final String mediaType, final InputStream content)
            throws IOException {
        return new Upload(
                filename, mediaType, requireNonNull(content, "content").readAllBytes());
    }

    /**
     * Creates an upload from a file, which is read now; the file name sent is the name of the file.
     *
     * @param file the file
     * @param mediaType the media type of the content, such as {@code image/png}
     * @return the upload
     * @throws IOException when the file cannot be read
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code mediaType} is blank, or the path has no file name
     */
    public static Upload read(final Path file, final String mediaType) throws IOException {
        requireNonNull(file, "file");
        final Path name = file.getFileName();
        if (name == null) {
            throw new IllegalArgumentException("file has no file name");
        }
        return new Upload(name.toString(), mediaType, Files.readAllBytes(file));
    }

    /**
     * Returns the file name sent to the server.
     *
     * @return the file name
     */
    public String filename() {
        return filename;
    }

    /**
     * Returns the media type of the content.
     *
     * @return the media type
     */
    public String mediaType() {
        return mediaType;
    }

    /**
     * Returns a copy of the content.
     *
     * @return the content
     */
    public byte[] content() {
        return content.clone();
    }

    @Override
    public boolean equals(final @Nullable Object other) {
        return other instanceof Upload upload
                && filename.equals(upload.filename)
                && mediaType.equals(upload.mediaType)
                && Arrays.equals(content, upload.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(filename, mediaType, Arrays.hashCode(content));
    }

    @Override
    public String toString() {
        return "Upload[filename=" + filename + ", mediaType=" + mediaType + ", size=" + content.length + "]";
    }
}
