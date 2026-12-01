package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

/**
 * Handles String and Character types.
 */
@Component
public class StringTypeHandler implements TypeHandler {

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public boolean handles(String type) {
        return type.equals("String") || type.equals("java.lang.String");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException("Expected String for type: " + type);
        }
        return quoteJavaString(value.asText());
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "quoteJson(" + variableName + ")";
    }

    private String quoteJavaString(String value) {
        return "\"" + escapeJava(value) + "\"";
    }

    private String escapeJava(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
