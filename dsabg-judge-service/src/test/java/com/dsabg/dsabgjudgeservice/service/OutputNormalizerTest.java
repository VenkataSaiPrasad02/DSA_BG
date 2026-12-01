package com.dsabg.dsabgjudgeservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the output normalization and comparison logic in CodeExecutionService.
 * Uses reflection to access the private jsonNodesMatch method.
 */
class OutputNormalizerTest {

    private CodeExecutionService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws Exception {
        objectMapper = new ObjectMapper();
        // Create a minimal instance for testing output comparison
        service = new CodeExecutionService(
                null, null, null, null, objectMapper
        );
    }

    @Test
    void jsonNodesMatch_identicalArrays() throws Exception {
        JsonNode a = objectMapper.readTree("[1, 2, 3]");
        JsonNode b = objectMapper.readTree("[1, 2, 3]");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_arraysWithDifferentWhitespace() throws Exception {
        JsonNode a = objectMapper.readTree("[1,2,3]");
        JsonNode b = objectMapper.readTree("[1, 2, 3]");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_differentArrayLengths() throws Exception {
        JsonNode a = objectMapper.readTree("[1, 2]");
        JsonNode b = objectMapper.readTree("[1, 2, 3]");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_numericCoercion_intVsDouble() throws Exception {
        JsonNode a = objectMapper.readTree("1");
        JsonNode b = objectMapper.readTree("1.0");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_differentNumbers() throws Exception {
        JsonNode a = objectMapper.readTree("1");
        JsonNode b = objectMapper.readTree("2");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_identicalStrings() throws Exception {
        JsonNode a = objectMapper.readTree("\"hello\"");
        JsonNode b = objectMapper.readTree("\"hello\"");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_differentStrings() throws Exception {
        JsonNode a = objectMapper.readTree("\"hello\"");
        JsonNode b = objectMapper.readTree("\"world\"");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_identicalBooleans() throws Exception {
        JsonNode a = objectMapper.readTree("true");
        JsonNode b = objectMapper.readTree("true");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_differentBooleans() throws Exception {
        JsonNode a = objectMapper.readTree("true");
        JsonNode b = objectMapper.readTree("false");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_nullValues() throws Exception {
        JsonNode a = objectMapper.readTree("null");
        JsonNode b = objectMapper.readTree("null");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_nullVsValue() throws Exception {
        JsonNode a = objectMapper.readTree("null");
        JsonNode b = objectMapper.readTree("1");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_nestedArrays() throws Exception {
        JsonNode a = objectMapper.readTree("[[1, 2], [3, 4]]");
        JsonNode b = objectMapper.readTree("[[1,2],[3,4]]");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_identicalObjects() throws Exception {
        JsonNode a = objectMapper.readTree("{\"a\": 1, \"b\": 2}");
        JsonNode b = objectMapper.readTree("{\"a\": 1, \"b\": 2}");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_objectsWithDifferentKeys() throws Exception {
        JsonNode a = objectMapper.readTree("{\"a\": 1}");
        JsonNode b = objectMapper.readTree("{\"b\": 1}");
        assertFalse(jsonNodesMatch(a, b));
    }

    @Test
    void jsonNodesMatch_designProblemOutput() throws Exception {
        JsonNode a = objectMapper.readTree("[null, null, null, 1]");
        JsonNode b = objectMapper.readTree("[null,null,null,1]");
        assertTrue(jsonNodesMatch(a, b));
    }

    @Test
    void outputsMatch_identicalJson() throws Exception {
        assertTrue(outputsMatch("[1, 2, 3]", "[1,2,3]"));
    }

    @Test
    void outputsMatch_differentJson() throws Exception {
        assertFalse(outputsMatch("[1, 2, 3]", "[1, 2, 4]"));
    }

    @Test
    void outputsMatch_plainText() throws Exception {
        assertTrue(outputsMatch("hello", "hello"));
    }

    private boolean jsonNodesMatch(JsonNode expected, JsonNode actual) throws Exception {
        Method method = CodeExecutionService.class.getDeclaredMethod("jsonNodesMatch", JsonNode.class, JsonNode.class);
        method.setAccessible(true);
        return (boolean) method.invoke(service, expected, actual);
    }

    private boolean outputsMatch(String expected, String actual) throws Exception {
        Method method = CodeExecutionService.class.getDeclaredMethod("outputsMatch", String.class, String.class);
        method.setAccessible(true);
        return (boolean) method.invoke(service, expected, actual);
    }
}
