package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handles array types like int[], String[], int[][], etc.
 * Supports multidimensional arrays via recursive delegation.
 */
@Component
public class ArrayTypeHandler implements TypeHandler {

    private final ObjectProvider<TypeHandler> handlerProvider;
    private volatile List<TypeHandler> handlers;

    @Autowired
    public ArrayTypeHandler(ObjectProvider<TypeHandler> handlerProvider) {
        this.handlerProvider = handlerProvider;
    }

    // Public constructor for testing without Spring context
    public ArrayTypeHandler(List<TypeHandler> handlerList) {
        this.handlerProvider = null;
        List<TypeHandler> list = new ArrayList<>(handlerList);
        list.sort(Comparator.comparingInt(TypeHandler::priority).reversed());
        this.handlers = list;
    }

    private List<TypeHandler> getHandlers() {
        if (handlers == null && handlerProvider != null) {
            synchronized (this) {
                if (handlers == null) {
                    List<TypeHandler> list = new ArrayList<>(handlerProvider.orderedStream().toList());
                    list.sort(Comparator.comparingInt(TypeHandler::priority).reversed());
                    handlers = list;
                }
            }
        }
        return handlers;
    }

    @Override
    public int priority() {
        return 90;
    }

    @Override
    public boolean handles(String type) {
        return type.endsWith("[]");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }
        if (!value.isArray()) {
            throw new IllegalArgumentException("Expected array for type: " + type);
        }

        String componentType = type.substring(0, type.length() - 2);
        StringBuilder sb = new StringBuilder("new " + componentType + "[]{");

        for (int i = 0; i < value.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(toNestedExpression(value.get(i), componentType));
        }
        return sb.append("}").toString();
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "format(" + variableName + ")";
    }

    private String toNestedExpression(JsonNode value, String type) {
        if (type.endsWith("[]")) {
            // Recursively handle nested arrays
            return toJavaExpression(value, type);
        } else {
            // Delegate to the appropriate handler for the component type
            return findHandler(type).toJavaExpression(value, type);
        }
    }

    private TypeHandler findHandler(String type) {
        for (TypeHandler handler : getHandlers()) {
            if (handler.handles(type)) {
                return handler;
            }
        }
        throw new IllegalArgumentException("Unsupported Java parameter type: " + type);
    }
}
