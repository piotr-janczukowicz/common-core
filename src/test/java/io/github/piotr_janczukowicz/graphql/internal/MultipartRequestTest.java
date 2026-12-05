package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Setting;
import io.github.piotr_janczukowicz.graphql.Upload;
import io.github.piotr_janczukowicz.http.MultipartFormData;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

@UnitTest
class MultipartRequestTest {

    private static final String QUERY = "mutation($input:UpInput!){up(input:$input){id}}";
    private static final JsonCodec CODEC = PlainJsonCodec.create();
    private static final Function<Object, String> ENCODER =
            value -> new String(CODEC.encode(value), StandardCharsets.UTF_8);

    private static String body(final MultipartFormData form) {
        return form.body().mapBytes(bytes -> new String(bytes, StandardCharsets.UTF_8), () -> "");
    }

    private static QueryDocument document() {
        final Map<String, Object> input = new LinkedHashMap<>();
        input.put("title", "x");
        input.put(
                "files",
                List.of(
                        Upload.of("a.txt", "text/plain", new byte[] {'A'}),
                        Upload.of("b.png", "image/png", new byte[] {'B'})));
        return new QueryDocument(QUERY, Map.of("input", input));
    }

    @Test
    void hasUploads_shouldBeTrue_whenAnInputHoldsAnUpload() {
        final boolean found = MultipartRequest.hasUploads(document());

        assertThat(found).isTrue();
    }

    @Test
    void hasUploads_shouldBeFalse_whenNoVariableHoldsAnUpload() {
        final boolean found =
                MultipartRequest.hasUploads(new QueryDocument(QUERY, Map.of("input", Map.of("title", "x"))));

        assertThat(found).isFalse();
    }

    @Test
    void toForm_shouldWriteTheJsonOfAValueUnion_whenAVariableHoldsOne() {
        final Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("settings", List.of(new Setting.Text("a"), new Setting.Texts(List.of("b"))));
        variables.put("file", Upload.of("a.txt", "text/plain", new byte[] {'A'}));

        final String body = body(MultipartRequest.toForm(new QueryDocument(QUERY, variables), ENCODER));

        assertThat(body).contains("\"variables\":{\"settings\":[\"a\",[\"b\"]],\"file\":null}");
    }

    @Test
    void toForm_shouldWriteTheOperationsTheMapAndOneFilePartPerUpload_whenTheDocumentCarriesUploads() {
        final MultipartFormData form = MultipartRequest.toForm(document(), ENCODER);

        final String body = body(form);

        assertSoftly(softly -> {
            softly.assertThat(form.contentType()).startsWith("multipart/form-data; boundary=");
            softly.assertThat(body)
                    .contains("name=\"operations\"\r\n\r\n{\"query\":\"" + QUERY
                            + "\",\"variables\":{\"input\":{\"title\":\"x\",\"files\":[null,null]}}}\r\n");
            softly.assertThat(body)
                    .contains(
                            "name=\"map\"\r\n\r\n{\"0\":[\"variables.input.files.0\"],\"1\":[\"variables.input.files.1\"]}\r\n");
            softly.assertThat(body).contains("name=\"0\"; filename=\"a.txt\"\r\nContent-Type: text/plain\r\n\r\nA\r\n");
            softly.assertThat(body).contains("name=\"1\"; filename=\"b.png\"\r\nContent-Type: image/png\r\n\r\nB\r\n");
        });
    }

    @Test
    void toForm_shouldWriteTheOperationsAndTheMapWithTheGivenEncoder_whenTheEncoderIsCustom() {
        final MultipartFormData form = MultipartRequest.toForm(document(), value -> "<json>");

        final String body = body(form);

        assertSoftly(softly -> {
            softly.assertThat(body).contains("name=\"operations\"\r\n\r\n<json>\r\n");
            softly.assertThat(body).contains("name=\"map\"\r\n\r\n<json>\r\n");
        });
    }

    @Test
    void toForm_shouldRefuse_whenTheDocumentCarriesNoUpload() {
        final QueryDocument document = new QueryDocument(QUERY, Map.of("input", Map.of("title", "x")));

        final Throwable thrown = catchThrowable(() -> MultipartRequest.toForm(document, ENCODER));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
    }
}
