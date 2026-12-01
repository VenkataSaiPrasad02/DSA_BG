package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Registry that holds all TypeHandler implementations and provides
 * lookup by type string. Handlers are sorted by priority (highest first).
 */
@Component
public class TypeHandlerRegistry {

    private final List<TypeHandler> handlers;

    public TypeHandlerRegistry(List<TypeHandler> handlerList) {
        this.handlers = new ArrayList<>(handlerList);
        this.handlers.sort(Comparator.comparingInt(TypeHandler::priority).reversed());
    }

    /**
     * Find the first handler that can process the given type.
     */
    public TypeHandler findHandler(String type) {
        String cleaned = type.replace(" ", "");
        for (TypeHandler handler : handlers) {
            if (handler.handles(cleaned)) {
                return handler;
            }
        }
        return null;
    }

    /**
     * Convert a JSON value to a Java expression using the appropriate handler.
     */
    public String toJavaExpression(JsonNode value, String type) {
        TypeHandler handler = findHandler(type);
        if (handler == null) {
            throw new IllegalArgumentException("Unsupported Java parameter type: " + type);
        }
        return handler.toJavaExpression(value, type.replace(" ", ""));
    }

    /**
     * Generate an output formatter expression using the appropriate handler.
     */
    public String toOutputFormatter(String variableName, String type) {
        TypeHandler handler = findHandler(type);
        if (handler == null) {
            // Fall back to generic format() for unknown types
            return "format(" + variableName + ")";
        }
        return handler.toOutputFormatter(variableName, type.replace(" ", ""));
    }
}
