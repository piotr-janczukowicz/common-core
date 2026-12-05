package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class BranchesTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final Branches BRANCHES = Branches.of(
            Map.of(Cat.class, new Branch("Cat", Cat::new), Dog.class, new Branch("Dog", Dog::new)),
            Map.of(Pet.class, Set.of(Cat.class, Dog.class, Fish.class)));

    interface Pet {}

    record Cat(Cursor cursor) {

        String meow() {
            return cursor.requiredScalar("meow", LeafType.STRING);
        }
    }

    record Dog(Cursor cursor) {}

    record Fish(Cursor cursor) {}

    private static Planned<@Nullable String> planMeow() {
        return CursorPlanner.PLANNER.planQuery(
                cursor -> cursor.object("pet", pet -> BRANCHES.on(pet, Pet.class, Cat.class, Cat::meow)));
    }

    @Test
    void on_shouldSelectTheFragment_whenPlanned() {
        final Planned<@Nullable String> planned = planMeow();

        assertThat(planned.document().text()).isEqualTo("query{pet{__typename ... on Cat{meow}}}");
    }

    @Test
    void on_shouldReadTheFragment_whenTheResponseIsThatType() {
        final Planned<@Nullable String> planned = planMeow();

        final String meow = planned.map(MAPPER.readTree("{\"pet\":{\"__typename\":\"Cat\",\"meow\":\"purr\"}}"));

        assertThat(meow).isEqualTo("purr");
    }

    @Test
    void on_shouldReturnNull_whenTheResponseIsAnotherType() {
        final Planned<@Nullable String> planned = planMeow();

        final String meow = planned.map(MAPPER.readTree("{\"pet\":{\"__typename\":\"Dog\"}}"));

        assertThat(meow).isNull();
    }

    @Test
    void on_shouldFail_whenTheTypeIsNotAPossibleType() {
        final Throwable thrown = catchThrowable(() ->
                CursorPlanner.PLANNER.planQuery(cursor -> BRANCHES.on(cursor, Object.class, Cat.class, Cat::meow)));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Cat is not a possible type of Object");
    }

    @Test
    void on_shouldFail_whenTheTypeHasNoBranch() {
        final Throwable thrown = catchThrowable(() ->
                CursorPlanner.PLANNER.planQuery(cursor -> BRANCHES.on(cursor, Pet.class, Fish.class, fish -> "x")));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Fish is not a possible type of Pet");
    }

    @Test
    void of_shouldCopyTheTables_whenTheCallerChangesThemLater() {
        final Map<Class<?>, Branch> branches = new HashMap<>(Map.of(Cat.class, new Branch("Cat", Cat::new)));
        final Branches table = Branches.of(branches, Map.of(Pet.class, Set.of(Cat.class)));
        branches.clear();

        final Planned<@Nullable String> planned =
                CursorPlanner.PLANNER.planQuery(cursor -> table.on(cursor, Pet.class, Cat.class, Cat::meow));

        assertThat(planned.document().text()).isEqualTo("query{__typename ... on Cat{meow}}");
    }

    @Test
    void on_shouldWriteOneFragmentPerType_whenTwoTypesAreRead() {
        final Planned<@Nullable String> planned =
                CursorPlanner.PLANNER.planQuery(cursor -> cursor.object("pet", pet -> {
                    BRANCHES.on(pet, Pet.class, Cat.class, Cat::meow);
                    return BRANCHES.on(
                            pet, Pet.class, Dog.class, dog -> dog.cursor().requiredScalar("bark", LeafType.STRING));
                }));

        assertThat(planned.document().text()).isEqualTo("query{pet{__typename ... on Cat{meow} ... on Dog{bark}}}");
    }

    @Test
    void on_shouldReadTheSharedFieldAndTheFragment_whenTheInterfaceHasBoth() {
        final Planned<@Nullable String> planned = CursorPlanner.PLANNER.planQuery(cursor -> cursor.object(
                "pet",
                pet -> pet.requiredScalar("name", LeafType.STRING) + ":"
                        + BRANCHES.on(pet, Pet.class, Cat.class, Cat::meow)));

        final String text =
                planned.map(MAPPER.readTree("{\"pet\":{\"name\":\"Tom\",\"__typename\":\"Cat\",\"meow\":\"purr\"}}"));

        assertSoftly(softly -> {
            softly.assertThat(planned.document().text()).isEqualTo("query{pet{name __typename ... on Cat{meow}}}");
            softly.assertThat(text).isEqualTo("Tom:purr");
        });
    }
}
