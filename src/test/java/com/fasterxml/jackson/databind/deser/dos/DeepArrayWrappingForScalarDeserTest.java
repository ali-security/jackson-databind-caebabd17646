package com.fasterxml.jackson.databind.deser.dos;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.DeserializationProblemHandler;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

// [databind#3590]: deep wrapper Array nesting with UNWRAP_SINGLE_VALUE_ARRAYS
// must not lead to unbounded recursion (StackOverflowError) for scalar types
public class DeepArrayWrappingForScalarDeserTest extends BaseMapTest
{
    // Way past what unbounded recursion could handle before fix
    private final static int VERY_DEEP_NESTING = 10000;

    enum ABC { A, B, C }

    static class IntArrayWrapper {
        public int[] values;
    }

    // Problem handler that tries to "recover" from unexpected tokens
    static class LenientHandler extends DeserializationProblemHandler
    {
        @Override
        public Object handleUnexpectedToken(DeserializationContext ctxt,
                JavaType targetType, JsonToken t, JsonParser p, String failureMsg)
            throws IOException
        {
            Class<?> raw = targetType.getRawClass();
            if (raw == Integer.class || raw == Integer.TYPE) {
                return Integer.valueOf(42);
            }
            if (raw == String.class) {
                return "recovered";
            }
            return NOT_HANDLED;
        }
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
            .build();

    public void testVeryDeepWrappingForNumbers() throws Exception
    {
        _testVeryDeepWrapping("123", Integer.class);
        _testVeryDeepWrapping("123", Integer.TYPE);
        _testVeryDeepWrapping("123", Long.class);
        _testVeryDeepWrapping("123", Long.TYPE);
        _testVeryDeepWrapping("123", Short.TYPE);
        _testVeryDeepWrapping("123", Byte.TYPE);
        _testVeryDeepWrapping("1.25", Double.TYPE);
        _testVeryDeepWrapping("1.25", Float.TYPE);
        _testVeryDeepWrapping("123", BigInteger.class);
        _testVeryDeepWrapping("1.25", BigDecimal.class);
        _testVeryDeepWrapping("123", Number.class);
    }

    public void testVeryDeepWrappingForBooleans() throws Exception
    {
        _testVeryDeepWrapping("true", Boolean.class);
        _testVeryDeepWrapping("true", Boolean.TYPE);
        _testVeryDeepWrapping("true", AtomicBoolean.class);
    }

    public void testVeryDeepWrappingForStringLike() throws Exception
    {
        _testVeryDeepWrapping(quote("abc"), String.class);
        _testVeryDeepWrapping(quote("a"), Character.class);
        _testVeryDeepWrapping(quote("B"), ABC.class);
        _testVeryDeepWrapping(quote("76e6d183-5f68-4afa-b94a-922c1fdb83f8"), UUID.class);
    }

    public void testVeryDeepWrappingForDates() throws Exception
    {
        _testVeryDeepWrapping("123", java.util.Date.class);
        _testVeryDeepWrapping("123", Calendar.class);
        _testVeryDeepWrapping("123", java.sql.Timestamp.class);
    }

    public void testVeryDeepWrappingForPrimitiveArrayElement() throws Exception
    {
        String doc = "{\"values\":[" + _nestedDoc(VERY_DEEP_NESTING, "123") + "]}";
        try {
            MAPPER.readValue(doc, IntArrayWrapper.class);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize");
            verifyException(e, "nested Arrays not allowed");
        }
    }

    // Even if a problem handler "recovers" from the nested-array failure,
    // unwrapping must not keep recursing into the remaining nesting levels
    public void testVeryDeepWrappingWithLenientProblemHandler() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .addHandler(new LenientHandler())
                .build();
        final String doc = _nestedDoc(VERY_DEEP_NESTING, "123");
        for (Class<?> cls : new Class<?>[] { Integer.class, Integer.TYPE, String.class }) {
            try {
                mapper.readValue(doc, cls);
                fail("Should not pass for "+cls.getName());
            } catch (MismatchedInputException e) {
                verifyException(e, "Attempted to unwrap");
            }
        }
    }

    // And nesting within limits must still work as before
    public void testShallowWrappingStillWorks() throws Exception
    {
        assertEquals(Integer.valueOf(123), MAPPER.readValue(_nestedDoc(5, "123"), Integer.class));
        assertEquals(Integer.valueOf(123), MAPPER.readValue(_nestedDoc(5, "123"), Integer.TYPE));
        assertEquals(Boolean.TRUE, MAPPER.readValue(_nestedDoc(5, "true"), Boolean.TYPE));
        assertEquals("abc", MAPPER.readValue(_nestedDoc(5, quote("abc")), String.class));
        assertEquals(ABC.B, MAPPER.readValue(_nestedDoc(5, quote("B")), ABC.class));
        assertEquals(123L, MAPPER.readValue(_nestedDoc(5, "123"), java.util.Date.class).getTime());
        // and depth must not "leak" between sibling values
        IntArrayWrapper w = MAPPER.readValue("{\"values\":["
                + _nestedDoc(8, "1") + "," + _nestedDoc(8, "2") + "," + _nestedDoc(8, "3")
                + "]}", IntArrayWrapper.class);
        assertEquals(3, w.values.length);
        assertEquals(1, w.values[0]);
        assertEquals(2, w.values[1]);
        assertEquals(3, w.values[2]);
    }

    private void _testVeryDeepWrapping(String content, Class<?> cls) throws Exception
    {
        try {
            MAPPER.readValue(_nestedDoc(VERY_DEEP_NESTING, content), cls);
            fail("Should not pass for "+cls.getName());
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize");
            verifyException(e, "nested Arrays not allowed");
        }
    }

    private static String _nestedDoc(int nesting, String content) {
        StringBuilder sb = new StringBuilder(nesting * 2 + content.length());
        for (int i = 0; i < nesting; ++i) {
            sb.append('[');
        }
        sb.append(content);
        for (int i = 0; i < nesting; ++i) {
            sb.append(']');
        }
        return sb.toString();
    }
}
