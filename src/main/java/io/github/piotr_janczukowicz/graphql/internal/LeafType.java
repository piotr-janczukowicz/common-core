package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.json.ValueUnion;
import io.github.piotr_janczukowicz.json.jackson.module.immutable.ImmutableCollectionsModule;
import io.github.piotr_janczukowicz.json.jackson.module.valueunion.ValueUnionModule;
import io.github.piotr_janczukowicz.util.StringUtils;
import java.math.BigInteger;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Function;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A GraphQL leaf type the generated selectors read: the placeholder the recording pass returns and how the mapping pass
 * reads a value from the response. The constants here are the readers every schema can use.
 *
 * @param <T> Java type of the leaf
 */
public final class LeafType<T> {

    /** The leaf type of a string. */
    public static final LeafType<String> STRING = new LeafType<>("String", "", JsonNode::asString);

    /** The leaf type of an integer. */
    public static final LeafType<Integer> INT = new LeafType<>("Integer", 0, LeafType::readInt);

    /** The leaf type of a boolean. */
    public static final LeafType<Boolean> BOOLEAN = new LeafType<>("Boolean", false, LeafType::readBoolean);

    /** The leaf type of a floating-point number. */
    public static final LeafType<Double> FLOAT = new LeafType<>("Double", 0.0, LeafType::readDouble);

    /** The leaf type of an instant, as ISO-8601 text. */
    public static final LeafType<Instant> INSTANT =
            new LeafType<>("Instant", Instant.EPOCH, node -> Instant.parse(node.asString()));

    /** The leaf type of a date, as ISO-8601 text. */
    public static final LeafType<LocalDate> LOCAL_DATE =
            new LeafType<>("LocalDate", LocalDate.EPOCH, node -> LocalDate.parse(node.asString()));

    /** The leaf type of an arbitrary-size integer, as text. */
    public static final LeafType<BigInteger> BIG_INTEGER =
            new LeafType<>("BigInteger", BigInteger.ZERO, LeafType::readBigInteger);

    /** The leaf type of a date and time with an offset, as ISO-8601 text. */
    public static final LeafType<OffsetDateTime> OFFSET_DATE_TIME = new LeafType<>(
            "OffsetDateTime", Instant.EPOCH.atOffset(ZoneOffset.UTC), node -> OffsetDateTime.parse(node.asString()));

    // The longest number text read, the same bound Jackson puts on a JSON number; parsing a longer one costs time that
    // grows with the square of its length.
    private static final int MAX_NUMBER_CHARS = 1000;

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .addModules(new ImmutableCollectionsModule(), new ValueUnionModule())
            .build();

    private final String label;
    private final T placeholder;
    private final Function<JsonNode, T> reader;

    private LeafType(final String label, final T placeholder, final Function<JsonNode, T> reader) {
        this.label = label;
        this.placeholder = placeholder;
        this.reader = reader;
    }

    /**
     * Creates the reader of an enum, which reads a value by its wire name.
     *
     * @param of gives the constant of a wire name; throws {@link IllegalArgumentException} for a name it refuses
     * @param placeholder the value the recording pass returns; its class names the type in the message of a value that
     *     cannot be read
     * @param <E> the enum type
     * @return the enum type
     */
    public static <E extends Enum<E>> LeafType<E> ofEnum(final Function<String, E> of, final E placeholder) {
        return new LeafType<>(
                placeholder.getDeclaringClass().getSimpleName(), placeholder, node -> of.apply(node.asString()));
    }

    /**
     * Creates the reader of a value union (a type annotated with {@link ValueUnion}), which reads a value by its JSON
     * kind.
     *
     * @param type the value union; its simple name names the type in the message of a value that cannot be read
     * @param placeholder the value the recording pass returns
     * @param <T> the value union
     * @return the scalar type
     */
    public static <T> LeafType<T> ofValueUnion(final Class<T> type, final T placeholder) {
        requireNonNull(type, "type");
        return new LeafType<>(
                type.getSimpleName(),
                requireNonNull(placeholder, "placeholder"),
                node -> MAPPER.treeToValue(node, type));
    }

    /**
     * The reader of a list of values, each read by {@code item}: the item type of a list of lists. Elements that are
     * {@code null} in the response are skipped.
     *
     * @param item reads one element
     * @param <T> Java type of an element
     * @return the scalar type of the list, whose placeholder is the empty list
     */
    public static <T> LeafType<List<T>> listOf(final LeafType<T> item) {
        return new LeafType<>("List<" + item.label + ">", List.of(), node -> readList(node, item));
    }

    /**
     * Returns the value the recording pass gives back for a field of this type.
     *
     * @return the placeholder
     */
    public T placeholder() {
        return placeholder;
    }

    /**
     * Reads a value from its JSON in the response.
     *
     * @param node the JSON value, not JSON {@code null}
     * @return the value
     * @throws IllegalArgumentException when the value cannot be read as this type
     */
    public T read(final JsonNode node) {
        try {
            return reader.apply(node);
        } catch (final DateTimeException | IllegalArgumentException | JacksonException failure) {
            final String text = node.isValueNode() ? node.asString() : node.toString();
            throw new IllegalArgumentException(
                    "invalid " + label + " value: " + StringUtils.printable(text, MAX_NUMBER_CHARS), failure);
        }
    }

    private static int readInt(final JsonNode node) {
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw new IllegalArgumentException("not an Int");
        }
        return node.asInt();
    }

    private static boolean readBoolean(final JsonNode node) {
        if (!node.isBoolean()) {
            throw new IllegalArgumentException("not a Boolean");
        }
        return node.asBoolean();
    }

    private static BigInteger readBigInteger(final JsonNode node) {
        final String text = node.asString();
        if (text.length() > MAX_NUMBER_CHARS) {
            throw new IllegalArgumentException("longer than " + MAX_NUMBER_CHARS + " characters");
        }
        return new BigInteger(text);
    }

    private static double readDouble(final JsonNode node) {
        if (!node.isNumber()) {
            throw new IllegalArgumentException("not a Float");
        }
        return node.asDouble();
    }

    private static <T> List<T> readList(final JsonNode node, final LeafType<T> item) {
        if (!node.isArray()) {
            throw new IllegalArgumentException("not a list");
        }
        return node.valueStream()
                .filter(element -> !element.isNull())
                .map(item::read)
                .toList();
    }
}
