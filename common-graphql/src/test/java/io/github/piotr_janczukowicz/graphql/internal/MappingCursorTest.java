package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.DateTimeException;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class MappingCursorTest {

    private static final JsonMapper MAPPER = JsonMapper.shared();
    private static final Function<Cursor, String> ID = child -> child.requiredScalar("id", LeafType.STRING);
    private static final Function<Cursor, @Nullable String> NAME = child -> child.scalar("name", LeafType.STRING);

    private static FieldSelection recordedList() {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).requiredList("items", ID);
        return root;
    }

    private static Stream<Arguments> unusableLists() {
        return Stream.of(
                Arguments.of("{\"items\":null}", "query.items"),
                Arguments.of("{}", "query.items"),
                Arguments.of("{\"items\":\"a\"}", "query.items is not a list"));
    }

    @ParameterizedTest
    @MethodSource("unusableLists")
    void requiredList_shouldFail_whenTheValueIsNotAPresentList(final String json, final String message) {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree(json), recordedList());

        final Throwable thrown = catchThrowable(() -> cursor.requiredList("items", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining(message);
    }

    @Test
    void requiredList_shouldReturnTheItems_whenTheListIsPresent() {
        final JsonNode data = MAPPER.readTree("{\"items\":[{\"id\":\"a\"},{\"id\":\"b\"}]}");
        final MappingCursor cursor = new MappingCursor(data, recordedList());

        final List<String> items = cursor.requiredList("items", ID);

        assertThat(items).containsExactly("a", "b");
    }

    private static MappingCursor namesPage(final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).requiredScalarPage("names", LeafType.STRING);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    @Test
    void scalarPage_shouldReturnTheItemsAndCursor_whenThePageInfoIsComplete() {
        final MappingCursor cursor = namesPage("""
                {"names":{"nodes":["a",null,"b"],"pageInfo":{"hasNextPage":true,"endCursor":"c1"}}}
                """);

        final Connection<String> page = cursor.scalarPage("names", LeafType.STRING);

        assertThat(page).isEqualTo(new Connection<>(List.of("a", "b"), true, "c1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"names\":null}"})
    void scalarPage_shouldReturnAnEmptyPage_whenTheConnectionIsNull(final String json) {
        final MappingCursor cursor = namesPage(json);

        final Connection<String> page = cursor.scalarPage("names", LeafType.STRING);

        assertThat(page).isEqualTo(new Connection<>(List.of(), false, null));
    }

    @Test
    void requiredScalarPage_shouldReturnTheItems_whenTheConnectionIsPresent() {
        final MappingCursor cursor = namesPage("""
                {"names":{"nodes":["a"],"pageInfo":{"hasNextPage":false,"endCursor":null}}}
                """);

        final Connection<String> page = cursor.requiredScalarPage("names", LeafType.STRING);

        assertThat(page).isEqualTo(new Connection<>(List.of("a"), false, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"names\":null}"})
    void requiredScalarPage_shouldFail_whenTheConnectionIsNull(final String json) {
        final MappingCursor cursor = namesPage(json);

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalarPage("names", LeafType.STRING));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.names");
    }

    @Test
    void scalarPage_shouldFail_whenThePageInfoIsMissing() {
        final MappingCursor cursor = namesPage("{\"names\":{\"nodes\":[]}}");

        final Throwable thrown = catchThrowable(() -> cursor.scalarPage("names", LeafType.STRING));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.names.pageInfo");
    }

    @Test
    void list_shouldReturnAnEmptyList_whenTheFieldIsMissingInTheResponse() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{}"), recordedList());

        final List<String> items = cursor.list("items", ID);

        assertThat(items).isEmpty();
    }

    private static FieldSelection recordedNestedList() {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).requiredNestedList("rows", ID);
        return root;
    }

    @Test
    void nestedList_shouldReturnTheItemsByInnerList_whenTheListsArePresent() {
        final JsonNode data = MAPPER.readTree("{\"rows\":[[{\"id\":\"a\"},null,{\"id\":\"b\"}],null,[]]}");
        final MappingCursor cursor = new MappingCursor(data, recordedNestedList());

        final List<List<String>> rows = cursor.nestedList("rows", ID);

        assertThat(rows).containsExactly(List.of("a", "b"), List.of());
    }

    @Test
    void nestedList_shouldReturnAnEmptyList_whenTheFieldIsNullInTheResponse() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{\"rows\":null}"), recordedNestedList());

        final List<List<String>> rows = cursor.nestedList("rows", ID);

        assertThat(rows).isEmpty();
    }

    @Test
    void nestedList_shouldFail_whenAnInnerValueIsNotAList() {
        final MappingCursor cursor =
                new MappingCursor(MAPPER.readTree("{\"rows\":[{\"id\":\"a\"}]}"), recordedNestedList());

        final Throwable thrown = catchThrowable(() -> cursor.nestedList("rows", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.rows is not a list");
    }

    @Test
    void nestedList_shouldFail_whenTheValueIsNotAList() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{\"rows\":\"x\"}"), recordedNestedList());

        final Throwable thrown = catchThrowable(() -> cursor.nestedList("rows", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.rows is not a list");
    }

    @Test
    void requiredNestedList_shouldFail_whenTheListIsNullInTheResponse() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{\"rows\":null}"), recordedNestedList());

        final Throwable thrown = catchThrowable(() -> cursor.requiredNestedList("rows", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.rows");
    }

    @Test
    void requiredNestedList_shouldReturnTheItems_whenTheListIsPresent() {
        final MappingCursor cursor =
                new MappingCursor(MAPPER.readTree("{\"rows\":[[{\"id\":\"a\"}]]}"), recordedNestedList());

        final List<List<String>> rows = cursor.requiredNestedList("rows", ID);

        assertThat(rows).containsExactly(List.of("a"));
    }

    private static MappingCursor pageCursor(final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).requiredPage("items", ID);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    private static Stream<Arguments> incompletePages() {
        return Stream.of(
                Arguments.of("{\"items\":{\"nodes\":[{\"id\":\"a\"}]}}", "query.items.pageInfo"),
                Arguments.of("{\"items\":{\"nodes\":[],\"pageInfo\":null}}", "query.items.pageInfo"),
                Arguments.of(
                        "{\"items\":{\"nodes\":[],\"pageInfo\":{\"hasNextPage\":null,\"endCursor\":null}}}",
                        "query.items.pageInfo.hasNextPage"),
                Arguments.of(
                        "{\"items\":{\"nodes\":[],\"pageInfo\":{\"endCursor\":null}}}",
                        "query.items.pageInfo.hasNextPage"),
                Arguments.of("{}", "query.items"),
                Arguments.of("{\"items\":null}", "query.items"));
    }

    @ParameterizedTest
    @MethodSource("incompletePages")
    void requiredPage_shouldFail_whenThePageIsIncomplete(final String json, final String path) {
        final MappingCursor cursor = pageCursor(json);

        final Throwable thrown = catchThrowable(() -> cursor.requiredPage("items", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining(path);
    }

    @Test
    void page_shouldReturnAnEmptyPage_whenTheConnectionIsMissing() {
        final MappingCursor cursor = pageCursor("{}");

        final Connection<String> page = cursor.page("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of(), false, null));
    }

    @Test
    void page_shouldReturnAnEmptyPage_whenTheConnectionIsNull() {
        final MappingCursor cursor = pageCursor("{\"items\":null}");

        final Connection<String> page = cursor.page("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of(), false, null));
    }

    @Test
    void page_shouldReturnTheItemsAndCursor_whenThePageInfoIsComplete() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"}],"pageInfo":{"hasNextPage":true,"endCursor":"c1"}}}
                """);

        final Connection<String> page = cursor.page("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of("a"), true, "c1"));
    }

    @Test
    void page_shouldHaveNoCursor_whenTheEndCursorIsMissing() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"}],"pageInfo":{"hasNextPage":false}}}
                """);

        final Connection<String> page = cursor.page("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of("a"), false, null));
    }

    @Test
    void page_shouldHaveNoCursor_whenTheEndCursorIsNull() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"}],"pageInfo":{"hasNextPage":false,"endCursor":null}}}
                """);

        final Connection<String> page = cursor.page("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of("a"), false, null));
    }

    @Test
    void page_shouldFail_whenTheEndCursorIsANumber() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"}],"pageInfo":{"hasNextPage":true,"endCursor":42}}}
                """);

        final Throwable thrown = catchThrowable(() -> cursor.page("items", ID));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("items.pageInfo.endCursor")
                .hasMessageContaining("not a string");
    }

    @Test
    void page_shouldFail_whenTheItemSelectionReadsNoField() {
        final RecordingCursor cursor = new RecordingCursor(FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.page("items", child -> "nothing"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("selection reads no field");
    }

    private static MappingCursor scalarCursor(final LeafType<?> type, final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).scalar("value", type);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    @Test
    void scalar_shouldFailWithThePath_whenADateTimeIsInvalid() {
        final MappingCursor cursor = scalarCursor(LeafType.INSTANT, "{\"value\":\"yesterday\"}");

        final Throwable thrown = catchThrowable(() -> cursor.scalar("value", LeafType.INSTANT));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("query.value")
                .hasMessageContaining("invalid Instant value: yesterday")
                .hasRootCauseInstanceOf(DateTimeException.class);
    }

    @Test
    void scalar_shouldFailWithThePath_whenAnIntFieldHoldsText() {
        final MappingCursor cursor = scalarCursor(LeafType.INT, "{\"value\":\"abc\"}");

        final Throwable thrown = catchThrowable(() -> cursor.scalar("value", LeafType.INT));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("query.value")
                .hasMessageContaining("invalid Integer value");
    }

    @Test
    void scalar_shouldFailWithThePath_whenAStringFieldHoldsAnObject() {
        final MappingCursor cursor = scalarCursor(LeafType.STRING, "{\"value\":{\"a\":1}}");

        final Throwable thrown = catchThrowable(() -> cursor.scalar("value", LeafType.STRING));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("query.value")
                .hasMessageContaining("invalid String value");
    }

    @Test
    void requiredScalar_shouldFailWithThePath_whenABigIntIsNotNumeric() {
        final MappingCursor cursor = scalarCursor(LeafType.BIG_INTEGER, "{\"value\":\"many\"}");

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalar("value", LeafType.BIG_INTEGER));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("query.value")
                .hasMessageContaining("invalid BigInteger value: many");
    }

    private static MappingCursor scalarListCursor(final LeafType<?> type, final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).scalarList("values", type);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    @Test
    void scalarList_shouldReturnTheValuesAndSkipNullElements_whenTheListHasNulls() {
        final MappingCursor cursor = scalarListCursor(LeafType.STRING, "{\"values\":[\"a\",null,\"b\"]}");

        final List<String> values = cursor.scalarList("values", LeafType.STRING);

        assertThat(values).containsExactly("a", "b");
    }

    @Test
    void scalarList_shouldReturnAnEmptyList_whenTheListIsNullOrMissing() {
        final MappingCursor nullList = scalarListCursor(LeafType.STRING, "{\"values\":null}");
        final MappingCursor missing = scalarListCursor(LeafType.STRING, "{}");

        assertSoftly(softly -> {
            softly.assertThat(nullList.scalarList("values", LeafType.STRING)).isEmpty();
            softly.assertThat(missing.scalarList("values", LeafType.STRING)).isEmpty();
        });
    }

    @Test
    void requiredScalarList_shouldFail_whenTheListIsNull() {
        final MappingCursor cursor = scalarListCursor(LeafType.STRING, "{\"values\":null}");

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalarList("values", LeafType.STRING));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.values");
    }

    @Test
    void requiredScalarList_shouldReturnTheValues_whenTheListIsPresent() {
        final MappingCursor cursor = scalarListCursor(LeafType.INT, "{\"values\":[1,2]}");

        final List<Integer> values = cursor.requiredScalarList("values", LeafType.INT);

        assertThat(values).containsExactly(1, 2);
    }

    @Test
    void scalarList_shouldFail_whenTheValueIsNotAnArray() {
        final MappingCursor cursor = scalarListCursor(LeafType.STRING, "{\"values\":\"a\"}");

        final Throwable thrown = catchThrowable(() -> cursor.scalarList("values", LeafType.STRING));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.values is not a list");
    }

    @Test
    void scalarList_shouldFailWithThePath_whenAnElementIsInvalid() {
        final MappingCursor cursor = scalarListCursor(LeafType.INSTANT, "{\"values\":[\"yesterday\"]}");

        final Throwable thrown = catchThrowable(() -> cursor.scalarList("values", LeafType.INSTANT));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessageContaining("query.values")
                .hasMessageContaining("invalid Instant value: yesterday");
    }

    @Test
    void list_shouldFail_whenTheValueIsAnObject() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{\"items\":{\"id\":\"a\"}}"), recordedList());

        final Throwable thrown = catchThrowable(() -> cursor.list("items", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.items is not a list");
    }

    @Test
    void list_shouldFail_whenTheElementSelectionReadsNoField() {
        final RecordingCursor cursor = new RecordingCursor(FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.list("items", child -> "nothing"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("selection reads no field");
    }

    private static FieldSelection recordedBranch() {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).branch("User", child -> child.requiredScalar("login", LeafType.STRING));
        return root;
    }

    @Test
    void branch_shouldReadTheFragment_whenTheTypenameMatches() {
        final JsonNode data = MAPPER.readTree("{\"__typename\":\"User\",\"login\":\"octo\"}");
        final MappingCursor cursor = new MappingCursor(data, recordedBranch());

        final String login = cursor.branch("User", child -> child.requiredScalar("login", LeafType.STRING));

        assertThat(login).isEqualTo("octo");
    }

    @Test
    void branch_shouldReturnNull_whenTheTypenameIsAnotherType() {
        final JsonNode data = MAPPER.readTree("{\"__typename\":\"Bot\"}");
        final MappingCursor cursor = new MappingCursor(data, recordedBranch());

        final String login = cursor.branch("User", child -> child.requiredScalar("login", LeafType.STRING));

        assertThat(login).isNull();
    }

    @Test
    void branch_shouldFail_whenTheBranchWasNotRecorded() {
        final JsonNode data = MAPPER.readTree("{\"__typename\":\"User\"}");
        final MappingCursor cursor = new MappingCursor(data, FieldSelection.root("query"));

        final Throwable thrown = catchThrowable(() -> cursor.branch("User", child -> "x"));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("... on User");
    }

    @Test
    void branch_shouldReturnNull_whenTheTypenameIsMissingInTheResponse() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{}"), recordedBranch());

        final String login = cursor.branch("User", child -> child.requiredScalar("login", LeafType.STRING));

        assertThat(login).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"value\":null}"})
    void scalar_shouldReturnNull_whenTheValueIsNullOrMissing(final String json) {
        final MappingCursor cursor = scalarCursor(LeafType.STRING, json);

        final String value = cursor.scalar("value", LeafType.STRING);

        assertThat(value).isNull();
    }

    @Test
    void requiredScalar_shouldFail_whenTheValueIsNull() {
        final MappingCursor cursor = scalarCursor(LeafType.STRING, "{\"value\":null}");

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalar("value", LeafType.STRING));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessage("non-null field query.value is null in the response");
    }

    @Test
    void requiredScalarList_shouldFail_whenTheListIsMissing() {
        final MappingCursor cursor = scalarListCursor("{}");

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalarList("values", LeafType.STRING));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.values");
    }

    private static MappingCursor scalarListCursor(final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).scalarList("values", LeafType.STRING);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    private static MappingCursor objectCursor(final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).object("item", ID);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"item\":null}"})
    void object_shouldReturnNull_whenTheObjectIsNullOrMissing(final String json) {
        final MappingCursor cursor = objectCursor(json);

        final String id = cursor.object("item", ID);

        assertThat(id).isNull();
    }

    @Test
    void object_shouldMapTheSelection_whenTheObjectIsPresent() {
        final MappingCursor cursor = objectCursor("{\"item\":{\"id\":\"a\"}}");

        final String id = cursor.object("item", ID);

        assertThat(id).isEqualTo("a");
    }

    private static MappingCursor requiredObjectCursor(final String json) {
        final FieldSelection root = FieldSelection.root("query");
        new RecordingCursor(root).requiredObject("item", NAME);
        return new MappingCursor(MAPPER.readTree(json), root);
    }

    @Test
    void requiredObject_shouldReturnNull_whenTheSelectionReturnsNull() {
        final MappingCursor cursor = requiredObjectCursor("{\"item\":{\"name\":null}}");

        final String name = cursor.requiredObject("item", NAME);

        assertThat(name).isNull();
    }

    @Test
    void requiredObject_shouldMapTheSelection_whenTheObjectIsPresent() {
        final MappingCursor cursor = requiredObjectCursor("{\"item\":{\"name\":\"a\"}}");

        final String name = cursor.requiredObject("item", NAME);

        assertThat(name).isEqualTo("a");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"item\":null}"})
    void requiredObject_shouldFail_whenTheObjectIsNullOrMissing(final String json) {
        final MappingCursor cursor = requiredObjectCursor(json);

        final Throwable thrown = catchThrowable(() -> cursor.requiredObject("item", NAME));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessage("non-null field query.item is null in the response");
    }

    @Test
    void list_shouldReturnAnEmptyList_whenTheListIsNull() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{\"items\":null}"), recordedList());

        final List<String> items = cursor.list("items", ID);

        assertThat(items).isEmpty();
    }

    @Test
    void list_shouldSkipNullElements_whenTheListHasNulls() {
        final JsonNode data = MAPPER.readTree("{\"items\":[{\"id\":\"a\"},null]}");
        final MappingCursor cursor = new MappingCursor(data, recordedList());

        final List<String> items = cursor.list("items", ID);

        assertThat(items).containsExactly("a");
    }

    @Test
    void nestedList_shouldReturnAnEmptyList_whenTheFieldIsMissing() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{}"), recordedNestedList());

        final List<List<String>> rows = cursor.nestedList("rows", ID);

        assertThat(rows).isEmpty();
    }

    @Test
    void requiredNestedList_shouldFail_whenTheListIsMissing() {
        final MappingCursor cursor = new MappingCursor(MAPPER.readTree("{}"), recordedNestedList());

        final Throwable thrown = catchThrowable(() -> cursor.requiredNestedList("rows", ID));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.rows");
    }

    @Test
    void requiredPage_shouldReturnTheItemsAndCursor_whenThePageInfoIsComplete() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"}],"pageInfo":{"hasNextPage":true,"endCursor":"c1"}}}
                """);

        final Connection<String> page = cursor.requiredPage("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of("a"), true, "c1"));
    }

    @Test
    void requiredScalar_shouldFail_whenTheValueIsMissing() {
        final MappingCursor cursor = scalarCursor(LeafType.STRING, "{}");

        final Throwable thrown = catchThrowable(() -> cursor.requiredScalar("value", LeafType.STRING));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessage("non-null field query.value is null in the response");
    }

    @Test
    void requiredPage_shouldSkipNullNodes_whenTheNodesHaveNulls() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[{"id":"a"},null,{"id":"b"}],"pageInfo":{"hasNextPage":true,"endCursor":"c2"}}}
                """);

        final Connection<String> page = cursor.requiredPage("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of("a", "b"), true, "c2"));
    }

    @Test
    void requiredPage_shouldReturnNoItems_whenNodesIsEmpty() {
        final MappingCursor cursor = pageCursor("""
                {"items":{"nodes":[],"pageInfo":{"hasNextPage":false,"endCursor":null}}}
                """);

        final Connection<String> page = cursor.requiredPage("items", ID);

        assertThat(page).isEqualTo(new Connection<>(List.of(), false, null));
    }
}
