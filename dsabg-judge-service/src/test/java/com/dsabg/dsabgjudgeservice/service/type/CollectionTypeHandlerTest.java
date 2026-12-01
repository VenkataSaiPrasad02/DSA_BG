package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CollectionTypeHandlerTest {

    private CollectionTypeHandler handler;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        java.util.List<TypeHandler> allHandlers = java.util.List.of(
                new PrimitiveTypeHandler(),
                new StringTypeHandler(),
                new ListNodeTypeHandler(),
                new TreeNodeTypeHandler()
        );
        handler = new CollectionTypeHandler(allHandlers);
        objectMapper = new ObjectMapper();
    }

    @Test
    void handles_ListType() {
        assertTrue(handler.handles("List<Integer>"));
        assertTrue(handler.handles("List<String>"));
        assertTrue(handler.handles("Collection<Integer>"));
        assertFalse(handler.handles("int"));
    }

    @Test
    void handles_SetType() {
        assertTrue(handler.handles("Set<Integer>"));
        assertTrue(handler.handles("HashSet<String>"));
        assertFalse(handler.handles("int"));
    }

    @Test
    void handles_MapType() {
        assertTrue(handler.handles("Map<String, Integer>"));
        assertTrue(handler.handles("HashMap<String, String>"));
        assertFalse(handler.handles("int"));
    }

    @Test
    void toJavaExpression_listOfInts() throws Exception {
        JsonNode value = objectMapper.readTree("[1, 2, 3]");
        String expr = handler.toJavaExpression(value, "List<Integer>");
        assertEquals("new ArrayList<>(Arrays.asList(1, 2, 3))", expr);
    }

    @Test
    void toJavaExpression_emptyList() throws Exception {
        JsonNode value = objectMapper.readTree("[]");
        String expr = handler.toJavaExpression(value, "List<Integer>");
        assertEquals("new ArrayList<>(Arrays.asList())", expr);
    }

    @Test
    void toJavaExpression_nullList() throws Exception {
        JsonNode value = objectMapper.readTree("null");
        String expr = handler.toJavaExpression(value, "List<Integer>");
        assertEquals("null", expr);
    }

    @Test
    void toJavaExpression_setOfInts() throws Exception {
        JsonNode value = objectMapper.readTree("[1, 2, 3]");
        String expr = handler.toJavaExpression(value, "Set<Integer>");
        assertEquals("new LinkedHashSet<>(Arrays.asList(1, 2, 3))", expr);
    }

    @Test
    void toJavaExpression_mapOfStringToInt() throws Exception {
        JsonNode value = objectMapper.readTree("{\"a\": 1, \"b\": 2}");
        String expr = handler.toJavaExpression(value, "Map<String, Integer>");
        assertTrue(expr.contains("map("));
        assertTrue(expr.contains("\"a\""));
        assertTrue(expr.contains("\"b\""));
        assertTrue(expr.contains("1"));
        assertTrue(expr.contains("2"));
    }

    @Test
    void toJavaExpression_listNonArray_throws() throws Exception {
        JsonNode value = objectMapper.readTree("{\"not\": \"array\"}");
        assertThrows(IllegalArgumentException.class, () ->
                handler.toJavaExpression(value, "List<Integer>"));
    }

    @Test
    void toJavaExpression_mapNonObject_throws() throws Exception {
        JsonNode value = objectMapper.readTree("[1, 2, 3]");
        assertThrows(IllegalArgumentException.class, () ->
                handler.toJavaExpression(value, "Map<String, Integer>"));
    }

    @Test
    void toOutputFormatter() {
        String formatter = handler.toOutputFormatter("result", "List<Integer>");
        assertEquals("format(result)", formatter);
    }

    @Test
    void priority() {
        assertEquals(80, handler.priority());
    }
}
