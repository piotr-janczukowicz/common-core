package io.github.piotr_janczukowicz.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@UnitTest
class UploadTest {

    private static final String TEXT = "text/plain";

    @TempDir
    private Path folder;

    @Test
    void of_shouldCopyTheBytes_whenTheSourceArrayChangesLater() {
        final byte[] content = {1, 2};

        final Upload upload = Upload.of("a.txt", TEXT, content);
        content[0] = 9;

        assertSoftly(softly -> {
            softly.assertThat(upload.filename()).isEqualTo("a.txt");
            softly.assertThat(upload.mediaType()).isEqualTo(TEXT);
            softly.assertThat(upload.content()).containsExactly(1, 2);
        });
    }

    @Test
    void content_shouldReturnACopy_whenTheCallerChangesIt() {
        final Upload upload = Upload.of("a.txt", TEXT, new byte[] {1});
        final byte[] first = upload.content();

        first[0] = 9;

        assertThat(upload.content()).containsExactly(1);
    }

    @Test
    void read_shouldReadTheStream_whenTheContentIsAStream() throws IOException {
        final InputStream stream = new ByteArrayInputStream(new byte[] {3});

        final Upload upload = Upload.read("a.bin", "application/octet-stream", stream);

        assertThat(upload.content()).containsExactly(3);
    }

    @Test
    void read_shouldReadTheFileAndUseItsName_whenTheContentIsAFile() throws IOException {
        final Path file = Files.write(folder.resolve("notes.txt"), new byte[] {4});

        final Upload upload = Upload.read(file, TEXT);

        assertSoftly(softly -> {
            softly.assertThat(upload.filename()).isEqualTo("notes.txt");
            softly.assertThat(upload.content()).containsExactly(4);
        });
    }

    @Test
    void read_shouldRefuse_whenThePathHasNoFileName() {
        final Path root = folder.getRoot();

        final Throwable thrown = catchThrowable(() -> Upload.read(root, TEXT));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("file name");
    }

    @Test
    void of_shouldRefuse_whenTheFilenameIsBlank() {
        final byte[] content = {1};

        final Throwable thrown = catchThrowable(() -> Upload.of(" ", TEXT, content));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("filename");
    }

    @Test
    void of_shouldRefuse_whenTheMediaTypeHoldsAControlCharacter() {
        final byte[] content = {1};

        final Throwable thrown = catchThrowable(() -> Upload.of("a.txt", "text/plain\r\nX: y", content));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("control character");
    }

    @Test
    void equals_shouldCompareTheContent_whenTwoUploadsHoldEqualBytes() {
        final Upload upload = Upload.of("a.txt", TEXT, new byte[] {1});
        final Upload same = Upload.of("a.txt", TEXT, new byte[] {1});
        final Upload other = Upload.of("a.txt", TEXT, new byte[] {2});

        assertSoftly(softly -> {
            softly.assertThat(upload).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(other);
            softly.assertThat(upload).isNotEqualTo(Upload.of("b.txt", TEXT, new byte[] {1}));
            softly.assertThat(upload).isNotEqualTo(Upload.of("a.txt", "image/png", new byte[] {1}));
            softly.assertThat(upload).isNotEqualTo("a.txt");
        });
    }

    @Test
    void toString_shouldNameTheSizeAndNotTheContent_whenTheContentIsSet() {
        final Upload upload = Upload.of("a.txt", TEXT, new byte[] {65, 66});

        final String text = upload.toString();

        assertThat(text).isEqualTo("Upload[filename=a.txt, mediaType=text/plain, size=2]");
    }
}
