package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class TypeHandlerRegistryTest {

    private TypeHandlerRegistry registry;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        PrimitiveTypeHandler primitiveHandler = new PrimitiveTypeHandler();
        StringTypeHandler stringHandler = new StringTypeHandler();
        registry = new TypeHandlerRegistry(Arrays.asList(primitiveHandler, stringHandler));
    }

    @Test
    void findHandler_intType() {
        TypeHandler handler = registry.findHandler("int");
        assertNotNull(handler);
        assertInstanceOf(PrimitiveTypeHandler.class, handler);
    }

    @Test
    void findHandler_stringType() {
        TypeHandler handler = registry.findHandler("String");
        assertNotNull(handler);
        assertInstanceOf(StringTypeHandler.class, handler);
    }

    @Test
    void findHandler_unknownType() {
        TypeHandler handler = registry.findHandler("UnknownType");
        assertNull(handler);
    }

    @Test
    void toJavaExpression_int() throws Exception {
        JsonNode value = objectMapper.readTree("42");
        String expr = registry.toJavaExpression(value, "int");
        assertEquals("42", expr);
    }

    @Test
    void toJavaExpression_string() throws Exception {
        JsonNode value = objectMapper.readTree("\"hello\"");
        String expr = registry.toJavaExpression(value, "String");
        assertEquals("\"hello\"", expr);
    }

    @Test
    void toJavaExpression_unknownType_throws() {
        JsonNode value = objectMapper.valueToTree(42);
        assertThrows(IllegalArgumentException.class, () ->
                registry.toJavaExpression(value, "UnknownType"));
    }

    @Test
    void toOutputFormatter_int() {
        String formatter = registry.toOutputFormatter("result", "int");
        assertEquals("String.valueOf(result)", formatter);
    }

    @Test
    void toOutputFormatter_string() {
        String formatter = registry.toOutputFormatter("result", "String");
        assertEquals("quoteJson(result)", formatter);
    }

    @Test
    void toOutputFormatter_unknownType_fallback() {
        String formatter = registry.toOutputFormatter("result", "UnknownType");
        assertEquals("format(result)", formatter);
    }

    @Test
    void handlesWhitespaceInType() {
        TypeHandler handler = registry.findHandler("int ");
        assertNotNull(handler);
    }
}
