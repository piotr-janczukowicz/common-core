package io.github.piotr_janczukowicz.testsupport.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the planner does through the generated selectors of any vendor schema: it writes the document of a query or a
 * mutation with its variables, adds the page fields of a connection, sends enum, filter and input arguments by their
 * wire form, refuses {@code null} and unrecognized arguments, writes one fragment per branch of an abstract type, and
 * maps a response to the shape the selection returns. A subclass plans through the vendor's planner and gives, for each
 * case, the selection that the vendor's schema allows, with the document or response that goes with it.
 *
 * @param <Q> the query root selector
 * @param <M> the mutation root selector
 */
@UnitTest
public abstract class AbstractSelectorsTest<Q, M> {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String FIRST_TIMESTAMP = "2026-12-02T16:41:26+11:00";
    private static final String SECOND_TIMESTAMP = "2026-12-02T05:41:26Z";
    private static final String OFFSET_TIMESTAMP = "2024-05-01T12:15:30+02:00";

    /**
     * What the planner made of a selection: the document that is sent and the mapping of a response to the result.
     *
     * @param text the text of the document
     * @param variables the variables of the document
     * @param map maps the {@code data} of a response to what the selection returns
     */
    public record Plan(String text, Map<String, Object> variables, Function<JsonNode, @Nullable Object> map) {}

    /**
     * Plans a query through the planner of the vendor's schema.
     *
     * @param selection the selection over the query root
     * @return the plan
     */
    protected abstract Plan planQuery(Function<Q, ?> selection);

    /**
     * Plans a mutation through the planner of the vendor's schema.
     *
     * @param selection the selection over the mutation root
     * @return the plan
     */
    protected abstract Plan planMutation(Function<M, ?> selection);

    /**
     * Returns a query of a root field with required arguments, which selects scalar fields only.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> rootQuery();

    /**
     * Returns the document text of {@link #rootQuery()}.
     *
     * @return the exact text
     */
    protected abstract String rootQueryText();

    /**
     * Returns the variables of {@link #rootQuery()}.
     *
     * @return all variables, by name
     */
    protected abstract Map<String, Object> rootQueryVariables();

    /**
     * Returns a query of a root field whose first required argument is {@code null}.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> queryWithNullRequiredArgument();

    /**
     * Returns the name of the argument that {@link #queryWithNullRequiredArgument()} leaves {@code null}.
     *
     * @return the argument name
     */
    protected abstract String nullRequiredArgumentName();

    /**
     * Returns a query that selects the {@code title} of a connection with the given paging.
     *
     * @param paging the paging, possibly {@code null}
     * @return the selection
     */
    protected abstract Function<Q, Connection<String>> pagedQuery(@Nullable Paging paging);

    /**
     * Returns the name of the connection field that {@link #pagedQuery(Paging)} selects.
     *
     * @return the field name
     */
    protected abstract String pagedField();

    /**
     * Returns the document text of {@link #pagedQuery(Paging)} for {@code Paging.first(10)}.
     *
     * @return the exact text
     */
    protected abstract String pagedQueryText();

    /**
     * Returns a query of a connection whose filter has enum values.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> enumFilterQuery();

    /**
     * Returns the fragments that the document of {@link #enumFilterQuery()} contains.
     *
     * @return the text fragments
     */
    protected abstract List<String> enumFilterTextFragments();

    /**
     * Returns variables of {@link #enumFilterQuery()}, with the enums as their wire values.
     *
     * @return some of the variables, by name
     */
    protected abstract Map<String, Object> enumFilterVariables();

    /**
     * Returns a call that builds a filter whose list argument has a {@code null} element.
     *
     * @return the call, which fails
     */
    protected abstract ThrowingCallable buildFilterWithNullListElement();

    /**
     * Returns a query of a connection whose filter has a list that holds the unrecognized constant of an enum.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> queryWithUnrecognizedEnum();

    /**
     * Returns a query of a connection whose filter has input objects.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> objectFilterQuery();

    /**
     * Returns the fragments that the document of {@link #objectFilterQuery()} contains.
     *
     * @return the text fragments
     */
    protected abstract List<String> objectFilterTextFragments();

    /**
     * Returns variables of {@link #objectFilterQuery()}, with the objects as maps.
     *
     * @return some of the variables, by name
     */
    protected abstract Map<String, Object> objectFilterVariables();

    /**
     * Returns a query that switches over an enum read from a connection item, and throws on its unrecognized constant.
     *
     * @return the selection, which returns the {@code title} of the item
     */
    protected abstract Function<Q, Connection<String>> unrecognizedStateQuery();

    /**
     * Returns the {@code data} of a response to {@link #unrecognizedStateQuery()}: one item with a recognized state and
     * the title {@code t}, and no next page.
     *
     * @return the JSON text
     */
    protected abstract String unrecognizedStateResponse();

    /**
     * Returns a query of a connection whose filter is {@code null}.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> queryWithNullFilter();

    /**
     * Returns a mutation with an input that has no cleared field.
     *
     * @return the selection
     */
    protected abstract Function<M, ?> inputMutation();

    /**
     * Returns the document text of {@link #inputMutation()}.
     *
     * @return the exact text
     */
    protected abstract String inputMutationText();

    /**
     * Returns the {@code input} variable of {@link #inputMutation()}.
     *
     * @return the input as a map
     */
    protected abstract Map<String, Object> inputMutationInput();

    /**
     * Returns a query that reads two branches of an abstract type through {@code on}.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> branchQuery();

    /**
     * Returns the part of the document of {@link #branchQuery()} that holds the type name and one fragment per branch.
     *
     * @return the text fragment
     */
    protected abstract String branchFragmentText();

    /**
     * Returns a query that reads a class that is no possible type of an abstract type through {@code on}.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> impossibleTypeQuery();

    /**
     * Returns the message of the refusal of {@link #impossibleTypeQuery()}.
     *
     * @return a part of the message
     */
    protected abstract String impossibleTypeMessage();

    /**
     * Returns a query that reads a value union, a scalar that is text or a list of text.
     *
     * @return the selection
     */
    protected abstract Function<Q, ?> valueUnionQuery();

    /**
     * Returns the {@code data} of a response to {@link #valueUnionQuery()}.
     *
     * @param value the JSON text of the union value
     * @return the JSON text
     */
    protected abstract String valueUnionResponse(String value);

    /**
     * Returns the union value of a text.
     *
     * @param text the text
     * @return the value
     */
    protected abstract Object valueUnionOf(String text);

    /**
     * Returns the union value of a list of texts.
     *
     * @param texts the texts
     * @return the value
     */
    protected abstract Object valueUnionOf(List<String> texts);

    /**
     * Returns a query that selects two times that keep the offset they were sent with.
     *
     * @return the selection, which returns the times in the order of the response
     */
    protected abstract Function<Q, List<OffsetDateTime>> offsetQuery();

    /**
     * Returns the {@code data} of a response to {@link #offsetQuery()}.
     *
     * @param first the first time, as ISO text
     * @param second the second time, as ISO text
     * @return the JSON text
     */
    protected abstract String offsetResponse(String first, String second);

    /**
     * Returns a query that selects a time that is read as an {@link Instant}.
     *
     * @return the selection
     */
    protected abstract Function<Q, Instant> instantQuery();

    /**
     * Returns the {@code data} of a response to {@link #instantQuery()}.
     *
     * @param timestamp the time, as ISO text
     * @return the JSON text
     */
    protected abstract String instantResponse(String timestamp);

    /**
     * Returns a mutation whose input clears one field and sets another.
     *
     * @return the selection
     */
    protected abstract Function<M, ?> clearMutation();

    /**
     * Returns the {@code input} variable of {@link #clearMutation()}, with {@code null} for the cleared field.
     *
     * @return the input as a map
     */
    protected abstract Map<String, @Nullable Object> clearMutationInput();

    private static JsonNode json(final String text) {
        return JSON.readTree(text);
    }

    @Test
    void planQuery_shouldSendTheRootArgumentsAsVariables_whenTheRootFieldHasRequiredArguments() {
        final Plan plan = planQuery(rootQuery());

        assertSoftly(softly -> {
            softly.assertThat(plan.text()).isEqualTo(rootQueryText());
            softly.assertThat(plan.variables()).isEqualTo(rootQueryVariables());
        });
    }

    @Test
    void planQuery_shouldFail_whenARequiredArgumentIsNull() {
        final Function<Q, ?> query = queryWithNullRequiredArgument();

        final Throwable thrown = catchThrowable(() -> planQuery(query));

        assertThat(thrown)
                .isInstanceOf(NullPointerException.class)
                .hasMessage(nullRequiredArgumentName() + " must not be null");
    }

    @Test
    void planQuery_shouldAddThePageInfoFields_whenAPageIsSelected() {
        final Function<Q, Connection<String>> query = pagedQuery(Paging.first(10));

        final Plan plan = planQuery(query);

        assertSoftly(softly -> {
            softly.assertThat(plan.text()).isEqualTo(pagedQueryText());
            softly.assertThat(plan.variables()).containsEntry("first", 10);
        });
    }

    @Test
    void planQuery_shouldSendTheCursor_whenThePagingHasOne() {
        final Function<Q, Connection<String>> query =
                pagedQuery(Paging.first(10).after("c1"));

        final Plan plan = planQuery(query);

        assertSoftly(softly -> {
            softly.assertThat(plan.text())
                    .contains(pagedField() + "(first:$first,after:$after)")
                    .contains("$after:String");
            softly.assertThat(plan.variables()).containsEntry("after", "c1");
        });
    }

    @Test
    void planQuery_shouldFail_whenThePagingIsNull() {
        final Function<Q, Connection<String>> query = pagedQuery(null);

        final Throwable thrown = catchThrowable(() -> planQuery(query));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("paging must not be null");
    }

    @Test
    void planQuery_shouldSendEnumArgumentsByTheirWireValue_whenTheFilterHasEnumValues() {
        final Function<Q, ?> query = enumFilterQuery();

        final Plan plan = planQuery(query);

        assertSoftly(softly -> {
            softly.assertThat(plan.text()).contains(enumFilterTextFragments());
            softly.assertThat(plan.variables()).containsAllEntriesOf(enumFilterVariables());
        });
    }

    @Test
    void build_shouldFail_whenAListArgumentHasANullElement() {
        final ThrowingCallable build = buildFilterWithNullListElement();

        final Throwable thrown = catchThrowable(build);

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void planQuery_shouldFail_whenAListArgumentContainsAnUnrecognizedEnum() {
        final Function<Q, ?> query = queryWithUnrecognizedEnum();

        final Throwable thrown = catchThrowable(() -> planQuery(query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("UNRECOGNIZED cannot be sent");
    }

    @Test
    void planQuery_shouldSendTheFilterObjectsAsVariables_whenTheArgumentsHaveThem() {
        final Function<Q, ?> query = objectFilterQuery();

        final Plan plan = planQuery(query);

        assertSoftly(softly -> {
            softly.assertThat(plan.text()).contains(objectFilterTextFragments());
            softly.assertThat(plan.variables()).containsAllEntriesOf(objectFilterVariables());
        });
    }

    @Test
    void planQuery_shouldNotFail_whenTheLambdaRejectsAnUnrecognizedState() {
        final Plan plan = planQuery(unrecognizedStateQuery());
        final JsonNode data = json(unrecognizedStateResponse());

        final Object page = plan.map().apply(data);

        assertThat(page)
                .isInstanceOfSatisfying(
                        Connection.class,
                        connection -> assertThat(connection.items()).containsExactly("t"));
    }

    @Test
    void planQuery_shouldFail_whenThePageArgumentsAreNull() {
        final Function<Q, ?> query = queryWithNullFilter();

        final Throwable thrown = catchThrowable(() -> planQuery(query));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("filter must not be null");
    }

    @Test
    void planMutation_shouldSendTheInputAsAVariable_whenTheInputIsGiven() {
        final Plan plan = planMutation(inputMutation());

        assertSoftly(softly -> {
            softly.assertThat(plan.text()).isEqualTo(inputMutationText());
            softly.assertThat(plan.variables()).containsEntry("input", inputMutationInput());
        });
    }

    @Test
    void planQuery_shouldWriteOneFragmentPerBranch_whenAnAbstractTypeIsReadThroughOn() {
        final Plan plan = planQuery(branchQuery());

        assertThat(plan.text()).contains(branchFragmentText());
    }

    @Test
    void planQuery_shouldFail_whenTheClassIsNoPossibleTypeOfTheAbstractType() {
        final Function<Q, ?> query = impossibleTypeQuery();

        final Throwable thrown = catchThrowable(() -> planQuery(query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(impossibleTypeMessage());
    }

    @Test
    void map_shouldKeepTheShapeSent_whenAValueUnionIsATextOrAList() {
        final Plan plan = planQuery(valueUnionQuery());

        final Object text = plan.map().apply(json(valueUnionResponse("\"core\"")));
        final Object options = plan.map().apply(json(valueUnionResponse("[\"a\",\"b\"]")));

        assertSoftly(softly -> {
            softly.assertThat(text).isEqualTo(valueUnionOf("core"));
            softly.assertThat(options).isEqualTo(valueUnionOf(List.of("a", "b")));
        });
    }

    @Test
    void map_shouldKeepTheOffset_whenTheTimeIsAGitTimestamp() {
        final Plan plan = planQuery(offsetQuery());
        final JsonNode data = json(offsetResponse(FIRST_TIMESTAMP, SECOND_TIMESTAMP));

        final Object dates = plan.map().apply(data);

        assertThat(dates)
                .asInstanceOf(InstanceOfAssertFactories.list(OffsetDateTime.class))
                .extracting(OffsetDateTime::toString)
                .containsExactly(FIRST_TIMESTAMP, SECOND_TIMESTAMP);
    }

    @Test
    void map_shouldReadTheTimeAsAnInstant_whenTheResponseHasADateTime() {
        final Plan plan = planQuery(instantQuery());
        final JsonNode data = json(instantResponse(OFFSET_TIMESTAMP));

        final Object time = plan.map().apply(data);

        assertThat(time).isEqualTo(Instant.parse("2024-05-01T10:15:30Z"));
    }

    @Test
    void planMutation_shouldSendNull_whenTheInputClearsAField() {
        final Plan plan = planMutation(clearMutation());

        final Object input = plan.variables().get("input");

        assertThat(input).isEqualTo(clearMutationInput());
    }
}
