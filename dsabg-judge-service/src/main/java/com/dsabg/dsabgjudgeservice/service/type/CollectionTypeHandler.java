package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handles generic collection types: List, Set, Map, Collection, Iterable.
 * Supports nested generic types like List<List<Integer>>.
 */
@Component
public class CollectionTypeHandler implements TypeHandler {

    private final ObjectProvider<TypeHandler> handlerProvider;
    private volatile List<TypeHandler> handlers;

    @Autowired
    public CollectionTypeHandler(ObjectProvider<TypeHandler> handlerProvider) {
        this.handlerProvider = handlerProvider;
    }

    // Public constructor for testing without Spring context
    public CollectionTypeHandler(List<TypeHandler> handlerList) {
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
        return 80;
    }

    @Override
    public boolean handles(String type) {
        int genericStart = type.indexOf('<');
        if (genericStart <= 0 || !type.endsWith(">")) return false;
        String rawType = type.substring(0, genericStart);
        return rawType.endsWith("List") || rawType.endsWith("Collection") ||
                rawType.endsWith("Iterable") || rawType.endsWith("ArrayList") ||
                rawType.endsWith("LinkedList") || rawType.endsWith("Set") ||
                rawType.endsWith("HashSet") || rawType.endsWith("LinkedHashSet") ||
                rawType.endsWith("Map") || rawType.endsWith("HashMap") ||
                rawType.endsWith("LinkedHashMap");
    }

    @Override
    public String toJavaExpression(JsonNode value, String type) {
        if (value.isNull()) {
            return "null";
        }

        int genericStart = type.indexOf('<');
        String rawType = type.substring(0, genericStart);
        List<String> typeArgs = splitTypeArguments(type.substring(genericStart + 1, type.length() - 1));

        // List/Collection/Iterable
        if (rawType.endsWith("List") || rawType.endsWith("Collection") ||
                rawType.endsWith("Iterable") || rawType.endsWith("ArrayList") ||
                rawType.endsWith("LinkedList")) {
            if (!value.isArray()) {
                throw new IllegalArgumentException("Expected array for type: " + type);
            }
            String elements = buildElementList(value, typeArgs.get(0));
            return "new ArrayList<>(Arrays.asList(" + elements + "))";
        }

        // Set
        if (rawType.endsWith("Set") || rawType.endsWith("HashSet") || rawType.endsWith("LinkedHashSet")) {
            if (!value.isArray()) {
                throw new IllegalArgumentException("Expected array for type: " + type);
            }
            String elements = buildElementList(value, typeArgs.get(0));
            return "new LinkedHashSet<>(Arrays.asList(" + elements + "))";
        }

        // Map
        if (rawType.endsWith("Map") || rawType.endsWith("HashMap") || rawType.endsWith("LinkedHashMap")) {
            if (!value.isObject() || typeArgs.size() < 2) {
                throw new IllegalArgumentException("Expected object for type: " + type);
            }
            List<String> entries = new ArrayList<>();
            value.fields().forEachRemaining(entry -> {
                entries.add(quoteJavaString(entry.getKey()));
                entries.add(toJavaExpressionByType(entry.getValue(), typeArgs.get(1)));
            });
            return "map(" + String.join(", ", entries) + ")";
        }

        throw new IllegalArgumentException("Unsupported collection type: " + type);
    }

    @Override
    public String toOutputFormatter(String variableName, String type) {
        return "format(" + variableName + ")";
    }

    private String buildElementList(JsonNode array, String elementType) {
        List<String> elements = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            elements.add(toJavaExpressionByType(array.get(i), elementType));
        }
        return String.join(", ", elements);
    }

    private String toJavaExpressionByType(JsonNode value, String type) {
        TypeHandler handler = findHandler(type);
        if (handler == null) {
            throw new IllegalArgumentException("Unsupported Java parameter type: " + type);
        }
        return handler.toJavaExpression(value, type);
    }

    private TypeHandler findHandler(String type) {
        for (TypeHandler handler : getHandlers()) {
            if (handler.handles(type)) {
                return handler;
            }
        }
        return null;
    }

    private List<String> splitTypeArguments(String typeArgs) {
        List<String> result = new ArrayList<>();
        int nesting = 0;
        int start = 0;
        for (int i = 0; i < typeArgs.length(); i++) {
            char c = typeArgs.charAt(i);
            if (c == '<') nesting++;
            else if (c == '>') nesting--;
            else if (c == ',' && nesting == 0) {
                result.add(typeArgs.substring(start, i).trim());
                start = i + 1;
            }
        }
        result.add(typeArgs.substring(start).trim());
        return result;
    }

    private String quoteJavaString(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }
}
