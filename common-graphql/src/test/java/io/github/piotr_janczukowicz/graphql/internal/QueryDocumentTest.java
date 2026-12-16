package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class QueryDocumentTest {

    @Test
    void constructor_shouldCopyTheVariables_whenTheCallerChangesThemLater() {
        final Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("id", "1");
        final QueryDocument document = new QueryDocument("query($id:ID!){node(id:$id){id}}", variables);

        variables.put("other", "2");

        assertThat(document.variables()).containsExactlyEntriesOf(Map.of("id", "1"));
    }

    @Test
    void variables_shouldBeUnmodifiable_whenRead() {
        final QueryDocument document = new QueryDocument("query{viewer{login}}", Map.of());

        final Throwable thrown = catchThrowable(() -> document.variables().put("id", "1"));

        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void requestBody_shouldHoldTheQueryAndThenTheVariables_whenRead() {
        final Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("b", 2);
        variables.put("a", 1);
        final QueryDocument document = new QueryDocument("query($b:Int,$a:Int){f(b:$b,a:$a)}", variables);

        final Map<String, Object> body = document.requestBody();

        assertSoftly(softly -> {
            softly.assertThat(body.keySet()).containsExactly("query", "variables");
            softly.assertThat(body.get("query")).isEqualTo("query($b:Int,$a:Int){f(b:$b,a:$a)}");
            softly.assertThat(body.get("variables")).isEqualTo(Map.of("b", 2, "a", 1));
        });
    }
}
