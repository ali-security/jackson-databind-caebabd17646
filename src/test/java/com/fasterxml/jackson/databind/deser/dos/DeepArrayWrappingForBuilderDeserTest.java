package com.fasterxml.jackson.databind.deser.dos;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

/**
 * Same as {@link DeepArrayWrappingForDeser3582Test} but for Builder-based
 * deserialization, which has its own copy of the array-unwrapping logic
 * (see {@code BuilderBasedDeserializer._deserializeFromArray()}).
 */
public class DeepArrayWrappingForBuilderDeserTest extends BaseMapTest
{
    @JsonDeserialize(builder=ValueBuilder.class)
    static class Value
    {
        final int x;

        protected Value(int x) {
            this.x = x;
        }
    }

    static class ValueBuilder
    {
        private int x;

        public ValueBuilder withX(int x0) {
            x = x0;
            return this;
        }

        public Value build() {
            return new Value(x);
        }
    }

    private final static int TOO_DEEP_NESTING = 9999;
    private final static int NOT_TOO_DEEP_NESTING = 9;

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
            .build();

    public void testArrayWrapping() throws Exception
    {
        final String doc = _nestedDoc(TOO_DEEP_NESTING, "[ ", "] ", "{\"x\":3}");
        try {
            MAPPER.readValue(doc, Value.class);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize");
            verifyException(e, "nested Array");
        }
    }

    public void testArrayWrappingPass() throws Exception
    {
        final String doc = _nestedDoc(NOT_TOO_DEEP_NESTING, "[ ", "] ", "{\"x\":3}");
        Value v = MAPPER.readValue(doc, Value.class);
        assertNotNull(v);
        assertEquals(3, v.x);
    }

    private String _nestedDoc(int nesting, String open, String close, String content) {
        StringBuilder sb = new StringBuilder(nesting * (open.length() + close.length()));
        for (int i = 0; i < nesting; ++i) {
            sb.append(open);
            if ((i & 31) == 0) {
                sb.append("\n");
            }
        }
        sb.append("\n").append(content).append("\n");
        for (int i = 0; i < nesting; ++i) {
            sb.append(close);
            if ((i & 31) == 0) {
                sb.append("\n");
            }
        }
        return sb.toString();
    }
}
