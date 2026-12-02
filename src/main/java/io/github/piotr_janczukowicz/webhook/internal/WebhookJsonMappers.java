package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.json.jackson.JsonMappers;
import io.github.piotr_janczukowicz.json.jackson.module.datetime.DateTimeFormsModule;
import java.io.Serial;
import java.time.format.DateTimeFormatter;
import java.util.List;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.introspect.AnnotatedMember;
import tools.jackson.databind.introspect.AnnotatedParameter;
import tools.jackson.databind.introspect.JacksonAnnotationIntrospector;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

/** The mapper that reads a vendor's webhook payloads. */
public final class WebhookJsonMappers {

    private WebhookJsonMappers() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * A mapper with the settings of {@link JsonMappers#snakeCase()} and the rules of a webhook payload: a decimal or a
     * text is never read into an integer property, a primitive record component that the body leaves out fails instead
     * of becoming {@code 0} or {@code false}, and an {@code OffsetDateTime} keeps its offset.
     *
     * @param dateTimeForms the text forms of a time the vendor sends besides ISO 8601; the text of a form without an
     *     offset is read in the zone of its formatter
     * @return the mapper, thread-safe and not to be reconfigured
     * @throws NullPointerException if {@code dateTimeForms} or one of them is {@code null}
     */
    public static JsonMapper create(final List<DateTimeFormatter> dateTimeForms) {
        requireNonNull(dateTimeForms, "dateTimeForms");
        return JsonMappers.snakeCase()
                .annotationIntrospector(new RequiredPrimitivesIntrospector())
                .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .withCoercionConfig(LogicalType.Integer, cfg -> {
                    cfg.setCoercion(CoercionInputShape.String, CoercionAction.Fail);
                    cfg.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
                })
                .addModule(new DateTimeFormsModule(dateTimeForms))
                .build();
    }

    /** A generated record uses a primitive for a property the specification requires and that cannot be null. */
    private static final class RequiredPrimitivesIntrospector extends JacksonAnnotationIntrospector {

        @Serial
        private static final long serialVersionUID = 1L;

        @Override
        public Boolean hasRequiredMarker(final MapperConfig<?> config, final AnnotatedMember member) {
            return (member instanceof AnnotatedParameter && member.getRawType().isPrimitive())
                    ? Boolean.TRUE
                    : super.hasRequiredMarker(config, member);
        }
    }
}
