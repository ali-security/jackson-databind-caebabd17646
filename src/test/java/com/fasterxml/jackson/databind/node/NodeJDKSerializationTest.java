package com.fasterxml.jackson.databind.node;

import java.io.*;

import com.fasterxml.jackson.core.JsonGenerator;

import com.fasterxml.jackson.databind.BaseMapTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class NodeJDKSerializationTest extends BaseMapTest
{
    private final ObjectMapper MAPPER = newJsonMapper();

    /*
    /**********************************************************
    /* Then something bit different; serialize `JsonNode`(s)
    /**********************************************************
     */

    // [databind#18]: Allow JDK serialization of `ObjectNode`
    public void testObjectNodeSerialization() throws Exception
    {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("answer", 42);
        ArrayNode arr = root.withArray("matrix");
        arr.add(1).add(12345678901L).add(true).add("...");
        ObjectNode misc = root.with("misc");
        misc.put("value", 0.25);

        testNodeRoundtrip(root);
    }

    // [databind#18]: Allow JDK serialization of `ArrayNode`
    public void testArrayNodeSerialization() throws Exception
    {
        ArrayNode root = MAPPER.createArrayNode();
        root.add(false);
        ObjectNode props = root.addObject();
        props.put("answer", 42);
        root.add(137);

        testNodeRoundtrip(root);
    }

    // [databind#3328]
    public void testBigArrayNodeSerialization() throws Exception
    {
        // Try couple of variations just to tease out possible edge cases
        _testBigArrayNodeSerialization(NodeSerialization.LONGEST_EAGER_ALLOC - 39);
        _testBigArrayNodeSerialization(NodeSerialization.LONGEST_EAGER_ALLOC + 1);
        _testBigArrayNodeSerialization(3 * NodeSerialization.LONGEST_EAGER_ALLOC - 1);
        _testBigArrayNodeSerialization(9 * NodeSerialization.LONGEST_EAGER_ALLOC);
    }

    private void _testBigArrayNodeSerialization(int expSize) throws Exception
    {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int ix = 0;
        try (JsonGenerator g = MAPPER.createGenerator(out)) {
            g.writeStartArray();

            do {
                g.writeStartObject();
                g.writeNumberField("index", ix++);
                g.writeStringField("extra", "none#"+ix);
                g.writeEndObject();
            } while (out.size() < expSize);
            
            g.writeEndArray();
        }

        JsonNode root = MAPPER.readTree(out.toByteArray());

        testNodeRoundtrip(root);
    }

    // [databind#3328]: maliciously crafted JDK-serialized `JsonNode` that declares
    // a huge content length but only contains a few bytes must not cause eager
    // allocation of the declared size (which would be ~2 GB)
    public void testMaliciousLengthInSerializedNode() throws Exception
    {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("answer", 42);
        byte[] ser = jdkSerialize(root);
        byte[] json = MAPPER.writeValueAsBytes(root);

        int ix = _indexOf(ser, json);
        assertTrue("Could not locate JSON content in serialized form", ix >= 4);
        // verify that the 4 bytes preceding content are indeed the declared length
        assertEquals(json.length, _readInt(ser, ix - 4));
        // and then replace it with something huge
        _writeInt(ser, ix - 4, Integer.MAX_VALUE);

        try {
            jdkDeserialize(ser);
            fail("Should not pass with truncated content");
        } catch (EOFException e) {
            // expected: content shorter than declared, but no eager huge allocation
        }
    }

    // [databind#3328]: same as above but exercising `NodeSerialization` directly
    public void testMaliciousLengthDirectReadExternal() throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectOutputStream obOut = new ObjectOutputStream(bytes);
        obOut.writeInt(Integer.MAX_VALUE);
        obOut.write("{\"a\":1}".getBytes("UTF-8"));
        obOut.close();

        ObjectInputStream objIn = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        try {
            new NodeSerialization().readExternal(objIn);
            fail("Should not pass with truncated content");
        } catch (EOFException e) {
            // expected
        } finally {
            objIn.close();
        }
    }

    // and then also some scalar types
    public void testScalarSerialization() throws Exception
    {
        testNodeRoundtrip(MAPPER.getNodeFactory().nullNode());

        testNodeRoundtrip(MAPPER.getNodeFactory().textNode("Foobar"));

        testNodeRoundtrip(MAPPER.getNodeFactory().booleanNode(true));
        testNodeRoundtrip(MAPPER.getNodeFactory().booleanNode(false));

        testNodeRoundtrip(MAPPER.getNodeFactory().numberNode(123));
        testNodeRoundtrip(MAPPER.getNodeFactory().numberNode(-12345678901234L));
    }

    /*
    /**********************************************************
    /* Helper methods
    /**********************************************************
     */

    protected void testNodeRoundtrip(JsonNode input) throws Exception
    {
        byte[] ser = jdkSerialize(input);
        JsonNode result = jdkDeserialize(ser);
        assertEquals(input, result);
    }

    protected byte[] jdkSerialize(Object o) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1000);
        ObjectOutputStream obOut = new ObjectOutputStream(bytes);
        obOut.writeObject(o);
        obOut.close();
        return bytes.toByteArray();
    }

    @SuppressWarnings("unchecked")
    protected <T> T jdkDeserialize(byte[] raw) throws IOException
    {
        ObjectInputStream objIn = new ObjectInputStream(new ByteArrayInputStream(raw));
        try {
            return (T) objIn.readObject();
        } catch (ClassNotFoundException e) {
            fail("Missing class: "+e.getMessage());
            return null;
        } finally {
            objIn.close();
        }
    }

    private static int _indexOf(byte[] haystack, byte[] needle)
    {
        main_loop:
        for (int i = 0, end = haystack.length - needle.length; i <= end; ++i) {
            for (int j = 0; j < needle.length; ++j) {
                if (haystack[i+j] != needle[j]) {
                    continue main_loop;
                }
            }
            return i;
        }
        return -1;
    }

    private static int _readInt(byte[] b, int offset)
    {
        return ((b[offset] & 0xFF) << 24)
                | ((b[offset+1] & 0xFF) << 16)
                | ((b[offset+2] & 0xFF) << 8)
                | (b[offset+3] & 0xFF);
    }

    private static void _writeInt(byte[] b, int offset, int value)
    {
        b[offset] = (byte) (value >> 24);
        b[offset+1] = (byte) (value >> 16);
        b[offset+2] = (byte) (value >> 8);
        b[offset+3] = (byte) value;
    }
}
