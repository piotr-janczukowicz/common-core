package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.List;
import org.junit.jupiter.api.Test;

@UnitTest
class RecordingCursorTest {

    @Test
    void requiredScalarList_shouldRecordTheFieldAndReturnOnePlaceholder_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final List<String> values = cursor.requiredScalarList("values", LeafType.STRING);

        assertSoftly(softly -> {
            softly.assertThat(values).containsExactly("");
            softly.assertThat(root.child("values")).isNotNull();
        });
    }

    @Test
    void scalarList_shouldRecordTheFieldAndReturnOnePlaceholder_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final List<Integer> values = cursor.scalarList("values", LeafType.INT);

        assertSoftly(softly -> {
            softly.assertThat(values).containsExactly(0);
            softly.assertThat(root.child("values")).isNotNull();
        });
    }

    @Test
    void scalarPage_shouldSelectTheNodesAndThePageInfo_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final Connection<String> page = cursor.scalarPage("names", LeafType.STRING, Argument.of("first", "Int", 2));

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of(""), false, null));
            softly.assertThat(QueryWriter.write(root).text())
                    .isEqualTo("query($first:Int){names(first:$first){nodes pageInfo{hasNextPage endCursor}}}");
        });
    }

    @Test
    void requiredScalarPage_shouldSelectTheNodesAndThePageInfo_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final Connection<Integer> page = cursor.requiredScalarPage("counts", LeafType.INT);

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of(0), false, null));
            softly.assertThat(QueryWriter.write(root).text())
                    .isEqualTo("query{counts{nodes pageInfo{hasNextPage endCursor}}}");
        });
    }

    @Test
    void requiredNestedList_shouldRecordTheSelectionAndReturnOnePlaceholder_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final List<List<String>> rows =
                cursor.requiredNestedList("rows", child -> child.requiredScalar("id", LeafType.STRING));

        assertSoftly(softly -> {
            softly.assertThat(rows).containsExactly(List.of(""));
            softly.assertThat(QueryWriter.write(root).text()).isEqualTo("query{rows{id}}");
        });
    }

    @Test
    void nestedList_shouldFail_whenTheSelectionReadsNoField() {
        final RecordingCursor cursor = new RecordingCursor(FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.nestedList("rows", child -> "x"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("query.rows");
    }

    @Test
    void branch_shouldRecordTheTypenameAndTheFragment_whenTheBranchReadsAField() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final String login = cursor.branch("User", child -> child.requiredScalar("login", LeafType.STRING));

        assertSoftly(softly -> {
            softly.assertThat(login).isEmpty();
            softly.assertThat(root.child("__typename")).isNotNull();
            softly.assertThat(QueryWriter.write(root).text()).isEqualTo("query{__typename ... on User{login}}");
        });
    }

    @Test
    void branch_shouldMergeTheFragment_whenTheSameTypeIsReadTwice() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        cursor.branch("User", child -> child.requiredScalar("login", LeafType.STRING));
        cursor.branch("User", child -> child.requiredScalar("name", LeafType.STRING));

        assertThat(QueryWriter.write(root).text()).isEqualTo("query{__typename ... on User{login name}}");
    }

    @Test
    void branch_shouldFail_whenTheBranchReadsNoField() {
        final RecordingCursor cursor = new RecordingCursor(FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.branch("User", child -> "nothing"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("... on User");
    }

    @Test
    void object_shouldFail_whenTheSelectionReadsNoField() {
        final RecordingCursor cursor = new RecordingCursor(FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.object("item", child -> "nothing"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("selection reads no field: query.item");
    }

    @Test
    void page_shouldSelectTheNodesAndThePageInfo_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final Connection<String> page = cursor.page(
                "items", child -> child.requiredScalar("title", LeafType.STRING), Argument.of("first", "Int!", 10));

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of(""), false, null));
            softly.assertThat(QueryWriter.write(root).text())
                    .isEqualTo("query($first:Int!){items(first:$first){nodes{title} pageInfo{hasNextPage endCursor}}}");
        });
    }

    @Test
    void requiredPage_shouldSelectTheNodesAndThePageInfo_whenRecording() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        final Connection<String> page =
                cursor.requiredPage("items", child -> child.requiredScalar("title", LeafType.STRING));

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of(""), false, null));
            softly.assertThat(QueryWriter.write(root).text())
                    .isEqualTo("query{items{nodes{title} pageInfo{hasNextPage endCursor}}}");
        });
    }

    @Test
    void page_shouldMergeTheItemFields_whenTheSamePageIsReadTwiceWithEqualArguments() {
        final FieldSelection root = FieldSelection.root("query");
        final RecordingCursor cursor = new RecordingCursor(root);

        cursor.page(
                "items",
                child -> child.requiredScalar("title", LeafType.STRING),
                Argument.of("labels", "[String!]", List.of("bug")));
        cursor.page(
                "items",
                child -> child.requiredScalar("number", LeafType.INT),
                Argument.of("labels", "[String!]", List.of("bug")));

        assertThat(QueryWriter.write(root).text())
                .isEqualTo("query($labels:[String!]){items(labels:$labels){nodes{title number} "
                        + "pageInfo{hasNextPage endCursor}}}");
    }
}
