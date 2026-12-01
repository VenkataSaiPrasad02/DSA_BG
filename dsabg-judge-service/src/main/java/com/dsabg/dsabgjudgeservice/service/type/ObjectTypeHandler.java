package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles Object type by dynamically dispatching based on JSON shape.
 */
@Component
public class ObjectTypeHandler implements TypeHandler {

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public boolean handles(String type) {
        return type.equals("Object") || type.equals("java.lang.Object");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }
        if (value.isArray()) {
            List<String> elements = new ArrayList<>();
            for (int i = 0; i < value.size(); i++) {
                elements.add(toJavaExpression(value.get(i), "Object"));
            }
            return "new ArrayList<>(Arrays.asList(" + String.join(", ", elements) + "))";
        }
        if (value.isObject()) {
            List<String> entries = new ArrayList<>();
            value.fields().forEachRemaining(entry -> {
                entries.add(quoteJavaString(entry.getKey()));
                entries.add(toJavaExpression(entry.getValue(), "Object"));
            });
            return "map(" + String.join(", ", entries) + ")";
        }
        if (value.isTextual()) {
            return quoteJavaString(value.asText());
        }
        if (value.isBoolean() || value.isNumber()) {
            return value.asText();
        }
        throw new IllegalArgumentException("Unsupported JSON value for Object type");
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "format(" + variableName + ")";
    }

    private String quoteJavaString(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }
}
