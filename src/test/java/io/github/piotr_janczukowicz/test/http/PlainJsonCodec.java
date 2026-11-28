package io.github.piotr_janczukowicz.test.http;

import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonEncodeException;
import io.github.piotr_janczukowicz.json.JsonType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

public final class PlainJsonCodec {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private PlainJsonCodec() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static JsonCodec create() {
        return new Codec();
    }

    private static final class Codec implements JsonCodec {

        @Override
        public <T> T decode(final byte[] json, final Class<T> type) {
            try {
                return requireValue(MAPPER.readValue(json, type), type.getName());
            } catch (final JacksonException e) {
                throw new JsonDecodeException("cannot decode " + type.getName(), e);
            }
        }

        @Override
        public <T> T decode(final byte[] json, final JsonType<T> type) {
            try {
                final String name = type.javaType().getTypeName();
                return requireValue(MAPPER.readValue(json, MAPPER.constructType(type.javaType())), name);
            } catch (final JacksonException e) {
                throw new JsonDecodeException("cannot decode " + type.javaType().getTypeName(), e);
            }
        }

        private static <T> T requireValue(final T value, final String name) {
            if (value == null) {
                throw new IllegalStateException("JSON null has no value to decode as " + name);
            }
            return value;
        }

        @Override
        public byte[] encode(final Object value) {
            try {
                return MAPPER.writeValueAsBytes(value);
            } catch (final JacksonException e) {
                throw new JsonEncodeException(
                        "cannot encode " + value.getClass().getName(), e);
            }
        }
    }
}
