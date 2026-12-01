package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

/**
 * Handles TreeNode type for binary trees.
 * Converts JSON level-order arrays to/from TreeNode structures.
 * Input: [1, 2, 3, null, 4] -> TreeNode with level-order structure
 * Output: TreeNode -> level-order JSON array.
 */
@Component
public class TreeNodeTypeHandler implements TypeHandler {

    @Override
    public int priority() {
        return 70;
    }

    @Override
    public boolean handles(String type) {
        return type.equals("TreeNode");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }
        if (!value.isArray()) {
            throw new IllegalArgumentException("Expected array for TreeNode type");
        }
        if (value.size() == 0) {
            return "null";
        }
        return buildTreeNodeExpression(value);
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "formatTreeNode(" + variableName + ")";
    }

    private String buildTreeNodeExpression(JsonNode array) {
        if (array.size() == 0) {
            return "null";
        }

        // A tree is built by a helper method so that this remains a single Java expression.
        StringBuilder sb = new StringBuilder("buildTreeNode(new Integer[]{");
        for (int i = 0; i < array.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            JsonNode node = array.get(i);
            sb.append(node.isNull() ? "null" : node.asText());
        }
        return sb.append("})").toString();
    }
}
