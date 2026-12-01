package com.dsabg.dsabgjudgeservice.service;

/**
 * Generates the common Java wrapper template code used by all execution strategies.
 * Uses StringBuilder to avoid text block escaping issues with backslashes and quotes.
 *
 * <p>The generated helper methods are deliberately simple and self-contained so that
 * the resulting source can be compiled by Judge0 without relying on any libraries.</p>
 */
public final class WrapperTemplate {

    private WrapperTemplate() {}

    /**
     * Strip package declarations and top-level {@code public} modifiers from user code.
     * The wrapper is emitted as {@code public class Main}; leaving a second public class
     * in the same file would make javac reject the submission.
     */
    public static String normalizeSourceCode(String sourceCode) {
        if (sourceCode == null) {
            return "";
        }
        String code = sourceCode.replaceAll(
                "(?m)^\\s*package\\s+[^;]+;\\s*\\r?\\n?", "");
        code = code.replaceAll(
                "(?m)^public\\s+(final\\s+|abstract\\s+)?(class|interface|enum|record)\\s+",
                "$1$2 ");
        return code;
    }

    /**
     * Build the complete wrapper source code for batched execution.
     *
     * @param sourceCode user's submitted code
     * @param execution the main method body (test case execution code)
     * @param extraHelpers additional helper methods (e.g., formatListNode, buildTreeNode)
     */
    public static String build(String sourceCode, String execution, String extraHelpers) {
        StringBuilder sb = new StringBuilder();

        // Imports
        sb.append("import java.util.*;\n");
        sb.append("import java.lang.reflect.Array;\n\n");

        // User's code
        sb.append(normalizeSourceCode(sourceCode)).append("\n\n");

        // Main class
        sb.append("public class Main {\n\n");

        // main method
        sb.append("    public static void main(String[] args) {\n");
        sb.append("        try {\n");
        sb.append(execution);
        sb.append("        } catch (Throwable e) {\n");
        sb.append("            System.err.println(errorMessage(e));\n");
        sb.append("            System.exit(1);\n");
        sb.append("        }\n");
        sb.append("    }\n\n");

        appendBuildResult(sb);
        appendFormat(sb);
        appendQuoteJson(sb);
        appendMap(sb);
        appendErrorMessage(sb);

        if (extraHelpers != null && !extraHelpers.isEmpty()) {
            sb.append(extraHelpers);
        }

        sb.append("}\n");
        return sb.toString();
    }

    /**
     * Build a minimal wrapper without buildResult (for single test case execution).
     */
    public static String buildMinimal(String sourceCode, String execution, String extraHelpers) {
        StringBuilder sb = new StringBuilder();

        sb.append("import java.util.*;\n");
        sb.append("import java.lang.reflect.Array;\n\n");
        sb.append(normalizeSourceCode(sourceCode)).append("\n\n");
        sb.append("public class Main {\n\n");
        sb.append("    public static void main(String[] args) {\n");
        sb.append("        try {\n");
        sb.append(execution);
        sb.append("        } catch (Throwable e) {\n");
        sb.append("            System.err.println(errorMessage(e));\n");
        sb.append("            System.exit(1);\n");
        sb.append("        }\n");
        sb.append("    }\n\n");

        appendFormat(sb);
        appendQuoteJson(sb);
        appendMap(sb);
        appendErrorMessage(sb);

        if (extraHelpers != null && !extraHelpers.isEmpty()) {
            sb.append(extraHelpers);
        }

        sb.append("}\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Helper method generators
    // ------------------------------------------------------------------

    private static void appendBuildResult(StringBuilder sb) {
        sb.append("    private static String buildResult(String output, String error, long startTime) {\n");
        sb.append("        long elapsed = System.nanoTime() - startTime;\n");
        sb.append("        double timeSec = elapsed / 1_000_000_000.0;\n");
        sb.append("        long memory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();\n");
        sb.append("        StringBuilder sb = new StringBuilder();\n");
        sb.append("        sb.append(\"{\\\"output\\\":\");\n");
        sb.append("        if (output != null) {\n");
        sb.append("            sb.append(output);\n");
        sb.append("        } else {\n");
        sb.append("            sb.append(\"null\");\n");
        sb.append("        }\n");
        sb.append("        sb.append(\",\\\"error\\\":\");\n");
        sb.append("        if (error != null) {\n");
        sb.append("            sb.append(quoteJson(error));\n");
        sb.append("        } else {\n");
        sb.append("            sb.append(\"null\");\n");
        sb.append("        }\n");
        sb.append("        sb.append(\",\\\"time\\\":\").append(timeSec);\n");
        sb.append("        sb.append(\",\\\"memory\\\":\").append(memory / 1024);\n");
        sb.append("        sb.append(\"}\");\n");
        sb.append("        return sb.toString();\n");
        sb.append("    }\n\n");
    }

    private static void appendFormat(StringBuilder sb) {
        sb.append("    private static String format(Object value) {\n");
        sb.append("        if (value == null) return \"null\";\n");
        sb.append("        if (value instanceof CharSequence || value instanceof Character) {\n");
        sb.append("            return quoteJson(String.valueOf(value));\n");
        sb.append("        }\n");
        sb.append("        if (value instanceof Double || value instanceof Float) {\n");
        sb.append("            double number = ((Number) value).doubleValue();\n");
        sb.append("            if (Double.isNaN(number) || Double.isInfinite(number)) {\n");
        sb.append("                return quoteJson(String.valueOf(value));\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        if (value instanceof Number || value instanceof Boolean) {\n");
        sb.append("            return String.valueOf(value);\n");
        sb.append("        }\n");
        sb.append("        if (value.getClass().isArray()) {\n");
        sb.append("            int length = Array.getLength(value);\n");
        sb.append("            StringBuilder result = new StringBuilder(\"[\");\n");
        sb.append("            for (int i = 0; i < length; i++) {\n");
        sb.append("                if (i > 0) result.append(\",\");\n");
        sb.append("                result.append(format(Array.get(value, i)));\n");
        sb.append("            }\n");
        sb.append("            return result.append(\"]\").toString();\n");
        sb.append("        }\n");
        sb.append("        if (value instanceof Map<?, ?>) {\n");
        sb.append("            StringBuilder result = new StringBuilder(\"{\");\n");
        sb.append("            boolean first = true;\n");
        sb.append("            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {\n");
        sb.append("                if (!first) result.append(\",\");\n");
        sb.append("                result.append(quoteJson(String.valueOf(entry.getKey())))\n");
        sb.append("                        .append(\":\").append(format(entry.getValue()));\n");
        sb.append("                first = false;\n");
        sb.append("            }\n");
        sb.append("            return result.append(\"}\").toString();\n");
        sb.append("        }\n");
        sb.append("        if (value instanceof Iterable<?>) {\n");
        sb.append("            StringBuilder result = new StringBuilder(\"[\");\n");
        sb.append("            boolean first = true;\n");
        sb.append("            for (Object item : (Iterable<?>) value) {\n");
        sb.append("                if (!first) result.append(\",\");\n");
        sb.append("                result.append(format(item));\n");
        sb.append("                first = false;\n");
        sb.append("            }\n");
        sb.append("            return result.append(\"]\").toString();\n");
        sb.append("        }\n");
        sb.append("        return quoteJson(String.valueOf(value));\n");
        sb.append("    }\n\n");
    }

    private static void appendQuoteJson(StringBuilder sb) {
        sb.append("    private static String quoteJson(String value) {\n");
        sb.append("        StringBuilder result = new StringBuilder(\"\\\"\");\n");
        sb.append("        for (int i = 0; i < value.length(); i++) {\n");
        sb.append("            char c = value.charAt(i);\n");
        sb.append("            switch (c) {\n");
        sb.append("                case '\\\\': result.append(\"\\\\\\\\\"); break;\n");
        sb.append("                case '\"': result.append(\"\\\\\\\"\"); break;\n");
        sb.append("                case '\\n': result.append(\"\\\\n\"); break;\n");
        sb.append("                case '\\r': result.append(\"\\\\r\"); break;\n");
        sb.append("                case '\\t': result.append(\"\\\\t\"); break;\n");
        sb.append("                case '\\b': result.append(\"\\\\b\"); break;\n");
        sb.append("                case '\\f': result.append(\"\\\\f\"); break;\n");
        sb.append("                default:\n");
        sb.append("                    if (c < 0x20) {\n");
        sb.append("                        String hex = Integer.toHexString(c);\n");
        sb.append("                        result.append(\"\\\\u\");\n");
        sb.append("                        for (int pad = hex.length(); pad < 4; pad++) {\n");
        sb.append("                            result.append('0');\n");
        sb.append("                        }\n");
        sb.append("                        result.append(hex);\n");
        sb.append("                    } else {\n");
        sb.append("                        result.append(c);\n");
        sb.append("                    }\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        return result.append('\"').toString();\n");
        sb.append("    }\n\n");
    }

    private static void appendMap(StringBuilder sb) {
        sb.append("    @SuppressWarnings(\"unchecked\")\n");
        sb.append("    private static <K, V> Map<K, V> map(Object... entries) {\n");
        sb.append("        Map<K, V> result = new java.util.LinkedHashMap<>();\n");
        sb.append("        for (int i = 0; i + 1 < entries.length; i += 2) {\n");
        sb.append("            result.put((K) entries[i], (V) entries[i + 1]);\n");
        sb.append("        }\n");
        sb.append("        return result;\n");
        sb.append("    }\n\n");
    }

    private static void appendErrorMessage(StringBuilder sb) {
        sb.append("    private static String errorMessage(Throwable error) {\n");
        sb.append("        Throwable cause = error;\n");
        sb.append("        while (cause instanceof java.lang.reflect.InvocationTargetException\n");
        sb.append("                && cause.getCause() != null) {\n");
        sb.append("            cause = cause.getCause();\n");
        sb.append("        }\n");
        sb.append("        String message = cause.getMessage();\n");
        sb.append("        return cause.getClass().getSimpleName()\n");
        sb.append("                + (message == null ? \"\" : \": \" + message);\n");
        sb.append("    }\n\n");
    }

    // ------------------------------------------------------------------
    // Data structure builders and formatters
    // ------------------------------------------------------------------

    public static String buildListNode() {
        StringBuilder sb = new StringBuilder();
        sb.append("    private static ListNode buildListNode(int[] values) {\n");
        sb.append("        if (values == null || values.length == 0) return null;\n");
        sb.append("        ListNode head = new ListNode(values[0]);\n");
        sb.append("        ListNode current = head;\n");
        sb.append("        for (int i = 1; i < values.length; i++) {\n");
        sb.append("            current.next = new ListNode(values[i]);\n");
        sb.append("            current = current.next;\n");
        sb.append("        }\n");
        sb.append("        return head;\n");
        sb.append("    }\n\n");
        return sb.toString();
    }

    public static String buildTreeNode() {
        StringBuilder sb = new StringBuilder();
        sb.append("    private static TreeNode buildTreeNode(Integer[] values) {\n");
        sb.append("        if (values == null || values.length == 0 || values[0] == null) return null;\n");
        sb.append("        TreeNode root = new TreeNode(values[0]);\n");
        sb.append("        java.util.Queue<TreeNode> queue = new java.util.ArrayDeque<>();\n");
        sb.append("        queue.add(root);\n");
        sb.append("        int i = 1;\n");
        sb.append("        while (i < values.length) {\n");
        sb.append("            TreeNode node = queue.poll();\n");
        sb.append("            if (node == null) break;\n");
        sb.append("            if (i < values.length && values[i] != null) {\n");
        sb.append("                node.left = new TreeNode(values[i]);\n");
        sb.append("                queue.add(node.left);\n");
        sb.append("            }\n");
        sb.append("            i++;\n");
        sb.append("            if (i < values.length && values[i] != null) {\n");
        sb.append("                node.right = new TreeNode(values[i]);\n");
        sb.append("                queue.add(node.right);\n");
        sb.append("            }\n");
        sb.append("            i++;\n");
        sb.append("        }\n");
        sb.append("        return root;\n");
        sb.append("    }\n\n");
        return sb.toString();
    }

    public static String formatListNode() {
        StringBuilder sb = new StringBuilder();
        sb.append("    private static String formatListNode(ListNode head) {\n");
        sb.append("        if (head == null) return \"[]\";\n");
        sb.append("        java.util.List<Integer> values = new java.util.ArrayList<>();\n");
        sb.append("        ListNode current = head;\n");
        sb.append("        int count = 0;\n");
        sb.append("        while (current != null && count < 10000) {\n");
        sb.append("            values.add(current.val);\n");
        sb.append("            current = current.next;\n");
        sb.append("            count++;\n");
        sb.append("        }\n");
        sb.append("        return format(values);\n");
        sb.append("    }\n\n");
        return sb.toString();
    }

    public static String formatTreeNode() {
        StringBuilder sb = new StringBuilder();
        sb.append("    private static String formatTreeNode(TreeNode root) {\n");
        sb.append("        if (root == null) return \"[]\";\n");
        sb.append("        java.util.List<String> values = new java.util.ArrayList<>();\n");
        sb.append("        java.util.Queue<TreeNode> queue = new java.util.ArrayDeque<>();\n");
        sb.append("        queue.add(root);\n");
        sb.append("        while (!queue.isEmpty()) {\n");
        sb.append("            TreeNode node = queue.poll();\n");
        sb.append("            if (node == null) {\n");
        sb.append("                values.add(\"null\");\n");
        sb.append("            } else {\n");
        sb.append("                values.add(String.valueOf(node.val));\n");
        sb.append("                queue.add(node.left);\n");
        sb.append("                queue.add(node.right);\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        while (!values.isEmpty() && \"null\".equals(values.get(values.size() - 1))) {\n");
        sb.append("            values.remove(values.size() - 1);\n");
        sb.append("        }\n");
        sb.append("        if (values.isEmpty()) return \"null\";\n");
        sb.append("        StringBuilder sb = new StringBuilder(\"[\");\n");
        sb.append("        for (int i = 0; i < values.size(); i++) {\n");
        sb.append("            if (i > 0) sb.append(\",\");\n");
        sb.append("            sb.append(values.get(i));\n");
        sb.append("        }\n");
        sb.append("        return sb.append(\"]\").toString();\n");
        sb.append("    }\n\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Reflection helpers for design problems
    // ------------------------------------------------------------------

    /**
     * Helpers used by design-problem wrappers. Reflection lets the generated code invoke
     * operations with different signatures (including void methods and constructors with
     * arguments) without having to know every signature at generation time.
     */
    public static String designHelpers() {
        StringBuilder sb = new StringBuilder();
        sb.append("    private static java.lang.reflect.Constructor<?> findConstructor(Class<?> type, int parameterCount) {\n");
        sb.append("        for (java.lang.reflect.Constructor<?> constructor : type.getDeclaredConstructors()) {\n");
        sb.append("            if (constructor.getParameterCount() == parameterCount) {\n");
        sb.append("                constructor.setAccessible(true);\n");
        sb.append("                return constructor;\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        throw new IllegalArgumentException(\"No constructor with \" + parameterCount\n");
        sb.append("                + \" parameter(s) for \" + type.getName());\n");
        sb.append("    }\n\n");

        sb.append("    private static java.lang.reflect.Method findMethod(Class<?> type, String name, int parameterCount) {\n");
        sb.append("        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {\n");
        sb.append("            if (method.getName().equals(name) && method.getParameterCount() == parameterCount) {\n");
        sb.append("                method.setAccessible(true);\n");
        sb.append("                return method;\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        for (java.lang.reflect.Method method : type.getMethods()) {\n");
        sb.append("            if (method.getName().equals(name) && method.getParameterCount() == parameterCount) {\n");
        sb.append("                method.setAccessible(true);\n");
        sb.append("                return method;\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        return null;\n");
        sb.append("    }\n\n");

        sb.append("    private static Object invokeMethod(Object target, String name, Object[] args) throws Exception {\n");
        sb.append("        java.lang.reflect.Method method = findMethod(target.getClass(), name, args.length);\n");
        sb.append("        if (method == null) {\n");
        sb.append("            // Design-problem test cases often carry placeholder values for operations\n");
        sb.append("            // that take no arguments (pop, top, getMin, ...). Fall back to the\n");
        sb.append("            // zero-argument overload instead of failing the whole submission.\n");
        sb.append("            method = findMethod(target.getClass(), name, 0);\n");
        sb.append("            if (method != null) {\n");
        sb.append("                return method.invoke(target);\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        if (method == null) {\n");
        sb.append("            throw new IllegalArgumentException(\"No method \" + name + \" with \" + args.length\n");
        sb.append("                    + \" parameter(s) for \" + target.getClass().getName());\n");
        sb.append("        }\n");
        sb.append("        return method.invoke(target, args);\n");
        sb.append("    }\n\n");
        return sb.toString();
    }
}
