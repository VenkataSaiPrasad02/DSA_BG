package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ListNodeTypeHandlerTest {

    private ListNodeTypeHandler handler;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        handler = new ListNodeTypeHandler();
        objectMapper = new ObjectMapper();
    }

    @Test
    void handles_ListNodeType() {
        assertTrue(handler.handles("ListNode"));
        assertFalse(handler.handles("TreeNode"));
        assertFalse(handler.handles("int"));
    }

    @Test
    void toJavaExpression_emptyList() throws Exception {
        JsonNode value = objectMapper.readTree("[]");
        String expr = handler.toJavaExpression(value, "ListNode");
        assertEquals("null", expr);
    }

    @Test
    void toJavaExpression_nullInput() throws Exception {
        JsonNode value = objectMapper.readTree("null");
        String expr = handler.toJavaExpression(value, "ListNode");
        assertEquals("null", expr);
    }

    @Test
    void toJavaExpression_singleNode() throws Exception {
        JsonNode value = objectMapper.readTree("[5]");
        String expr = handler.toJavaExpression(value, "ListNode");
        assertEquals("buildListNode(new int[]{5})", expr);
    }

    @Test
    void toJavaExpression_threeNodes() throws Exception {
        JsonNode value = objectMapper.readTree("[1, 2, 3]");
        String expr = handler.toJavaExpression(value, "ListNode");
        assertEquals("buildListNode(new int[]{1, 2, 3})", expr);
    }

    @Test
    void toJavaExpression_nonArray_throws() throws Exception {
        JsonNode value = objectMapper.readTree("\"not an array\"");
        assertThrows(IllegalArgumentException.class, () ->
                handler.toJavaExpression(value, "ListNode"));
    }

    @Test
    void toOutputFormatter() {
        String formatter = handler.toOutputFormatter("head", "ListNode");
        assertEquals("formatListNode(head)", formatter);
    }

    @Test
    void priority() {
        assertEquals(70, handler.priority());
    }
}
