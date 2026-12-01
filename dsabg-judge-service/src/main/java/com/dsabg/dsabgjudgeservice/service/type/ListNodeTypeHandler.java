package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

/**
 * Handles ListNode type for singly linked lists.
 * Converts JSON arrays to/from linked list node structures.
 * Input: [1, 2, 3] -> new ListNode(1, new ListNode(2, new ListNode(3)))
 * Output: ListNode -> JSON array via traversal with cycle detection.
 */
@Component
public class ListNodeTypeHandler implements TypeHandler {

    @Override
    public int priority() {
        return 70;
    }

    @Override
    public boolean handles(String type) {
        return type.equals("ListNode");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }
        if (!value.isArray()) {
            throw new IllegalArgumentException("Expected array for ListNode type");
        }
        if (value.size() == 0) {
            return "null";
        }
        return buildListNodeExpression(value);
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "formatListNode(" + variableName + ")";
    }

    private String buildListNodeExpression(JsonNode array) {
        if (array.size() == 0) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("buildListNode(new int[]{");
        for (int i = 0; i < array.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            JsonNode node = array.get(i);
            sb.append(node.isNull() ? 0 : node.asInt());
        }
        return sb.append("})").toString();
    }
}
