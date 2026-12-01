package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TreeNodeTypeHandlerTest {

    private TreeNodeTypeHandler handler;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        handler = new TreeNodeTypeHandler();
        objectMapper = new ObjectMapper();
    }

    @Test
    void handles_TreeNodeType() {
        assertTrue(handler.handles("TreeNode"));
        assertFalse(handler.handles("ListNode"));
        assertFalse(handler.handles("int"));
    }

    @Test
    void toJavaExpression_emptyTree() throws Exception {
        JsonNode value = objectMapper.readTree("[]");
        String expr = handler.toJavaExpression(value, "TreeNode");
        assertEquals("null", expr);
    }

    @Test
    void toJavaExpression_nullInput() throws Exception {
        JsonNode value = objectMapper.readTree("null");
        String expr = handler.toJavaExpression(value, "TreeNode");
        assertEquals("null", expr);
    }

    @Test
    void toJavaExpression_singleNode() throws Exception {
        JsonNode value = objectMapper.readTree("[1]");
        String expr = handler.toJavaExpression(value, "TreeNode");
        assertEquals("buildTreeNode(new Integer[]{1})", expr);
    }

    @Test
    void toJavaExpression_threeNodes() throws Exception {
        JsonNode value = objectMapper.readTree("[1, 2, 3]");
        String expr = handler.toJavaExpression(value, "TreeNode");
        assertEquals("buildTreeNode(new Integer[]{1, 2, 3})", expr);
    }

    @Test
    void toJavaExpression_withNulls() throws Exception {
        JsonNode value = objectMapper.readTree("[1, null, 3, null, 4]");
        String expr = handler.toJavaExpression(value, "TreeNode");
        assertEquals("buildTreeNode(new Integer[]{1, null, 3, null, 4})", expr);
    }

    @Test
    void toJavaExpression_nonArray_throws() throws Exception {
        JsonNode value = objectMapper.readTree("\"not an array\"");
        assertThrows(IllegalArgumentException.class, () ->
                handler.toJavaExpression(value, "TreeNode"));
    }

    @Test
    void toOutputFormatter() {
        String formatter = handler.toOutputFormatter("root", "TreeNode");
        assertEquals("formatTreeNode(root)", formatter);
    }

    @Test
    void priority() {
        assertEquals(70, handler.priority());
    }
}
