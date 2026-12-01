package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Handles primitive types and their wrapper classes:
 * int, long, double, float, short, byte, boolean, char
 * and Integer, Long, Double, Float, Short, Byte, Boolean, Character.
 */
@Component
public class PrimitiveTypeHandler implements TypeHandler {

    private static final Set<String> INT_TYPES = Set.of("int", "Integer", "java.lang.Integer");
    private static final Set<String> LONG_TYPES = Set.of("long", "Long", "java.lang.Long");
    private static final Set<String> DOUBLE_TYPES = Set.of("double", "Double", "java.lang.Double");
    private static final Set<String> FLOAT_TYPES = Set.of("float", "Float", "java.lang.Float");
    private static final Set<String> SHORT_TYPES = Set.of("short", "Short");
    private static final Set<String> BYTE_TYPES = Set.of("byte", "Byte");
    private static final Set<String> BOOLEAN_TYPES = Set.of("boolean", "Boolean", "java.lang.Boolean");
    private static final Set<String> CHAR_TYPES = Set.of("char", "Character");

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public boolean handles(String type) {
        return INT_TYPES.contains(type) || LONG_TYPES.contains(type) ||
                DOUBLE_TYPES.contains(type) || FLOAT_TYPES.contains(type) ||
                SHORT_TYPES.contains(type) || BYTE_TYPES.contains(type) ||
                BOOLEAN_TYPES.contains(type) || CHAR_TYPES.contains(type);
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            if (INT_TYPES.contains(type) || LONG_TYPES.contains(type) ||
                    DOUBLE_TYPES.contains(type) || FLOAT_TYPES.contains(type) ||
                    SHORT_TYPES.contains(type) || BYTE_TYPES.contains(type) ||
                    BOOLEAN_TYPES.contains(type) || CHAR_TYPES.contains(type)) {
                throw new IllegalArgumentException("Null is not valid for primitive type: " + type);
            }
            return "null";
        }

        if (INT_TYPES.contains(type)) {
            return requireNumber(value, "int");
        }
        if (LONG_TYPES.contains(type)) {
            return requireNumber(value, "long") + "L";
        }
        if (DOUBLE_TYPES.contains(type)) {
            return requireNumber(value, "double") + "d";
        }
        if (FLOAT_TYPES.contains(type)) {
            return requireNumber(value, "float") + "f";
        }
        if (SHORT_TYPES.contains(type)) {
            return "(short)" + requireNumber(value, "short");
        }
        if (BYTE_TYPES.contains(type)) {
            return "(byte)" + requireNumber(value, "byte");
        }
        if (BOOLEAN_TYPES.contains(type)) {
            if (!value.isBoolean()) {
                throw new IllegalArgumentException("Expected boolean for type: " + type);
            }
            return value.asText();
        }
        if (CHAR_TYPES.contains(type)) {
            if (!value.isTextual() || value.asText().length() != 1) {
                throw new IllegalArgumentException("Expected single character for type: " + type);
            }
            return "'" + escapeJava(value.asText()) + "'";
        }
        throw new IllegalArgumentException("Unsupported primitive type: " + type);
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "String.valueOf(" + variableName + ")";
    }

    private String requireNumber(JsonNode value, String type) {
        if (!value.isNumber()) {
            throw new IllegalArgumentException("Expected number for " + type);
        }
        return value.asText();
    }

    private String escapeJava(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
