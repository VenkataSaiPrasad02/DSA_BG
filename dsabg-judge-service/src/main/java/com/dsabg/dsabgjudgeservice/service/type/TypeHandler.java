package com.dsabg.dsabgjudgeservice.service.type;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Strategy interface for converting between JSON values and Java expressions
 * for a specific type pattern. Each handler knows how to:
 * 1. Check if it handles a given type string
 * 2. Convert a JSON value to a Java expression (for input)
 * 3. Generate a formatter expression for serializing back to JSON (for output)
 */
public interface TypeHandler {

    /**
     * Returns the priority of this handler. Higher priority handlers are checked first.
     */
    int priority();

    /**
     * Check if this handler can process the given type string.
     */
    boolean handles(String type);

    /**
     * Convert a JSON value to a Java expression string.
     * This generated code will be compiled by Judge0.
     *
     * @param value the JSON node containing the input value
     * @param type the Java type string (e.g., "int[]", "ListNode", "List<Integer>")
     * @return a Java expression string
     */
    String toJavaExpression(JsonNode value, String type);

    /**
     * Generate a Java expression that formats a variable back to JSON string.
     * Used for output serialization in the generated wrapper.
     *
     * @param variableName the name of the variable to format
     * @param type the Java type string
     * @return a Java expression that produces a JSON string
     */
    String toOutputFormatter(String variableName, String type);
}
