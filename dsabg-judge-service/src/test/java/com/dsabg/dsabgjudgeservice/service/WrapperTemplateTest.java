package com.dsabg.dsabgjudgeservice.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verify that WrapperTemplate generates valid Java source code.
 * The generated code must compile — this test checks structural correctness.
 */
class WrapperTemplateTest {

    @Test
    void buildMinimal_generatesValidJava() {
        String source = "class Solution { public int add(int a, int b) { return a + b; } }";
        String execution = "int result = new Solution().add(1, 2);\nSystem.out.println(result);\n";
        String wrapper = WrapperTemplate.buildMinimal(source, execution, "");

        // Check imports
        assertTrue(wrapper.startsWith("import java.util.*;"));
        assertTrue(wrapper.contains("import java.lang.reflect.Array;"));

        // Check user code is included
        assertTrue(wrapper.contains("class Solution"));
        assertTrue(wrapper.contains("public int add(int a, int b)"));

        // Check Main class
        assertTrue(wrapper.contains("public class Main {"));
        assertTrue(wrapper.contains("public static void main(String[] args)"));

        // Check execution code
        assertTrue(wrapper.contains("int result = new Solution().add(1, 2)"));
        assertTrue(wrapper.contains("System.out.println(result)"));

        // Check helper methods
        assertTrue(wrapper.contains("private static String format(Object value)"));
        assertTrue(wrapper.contains("private static String quoteJson(String value)"));
        assertTrue(wrapper.contains("private static <K, V> Map<K, V> map(Object... entries)"));

        // Check no unclosed braces
        long openBraces = wrapper.chars().filter(ch -> ch == '{').count();
        long closeBraces = wrapper.chars().filter(ch -> ch == '}').count();
        assertEquals(openBraces, closeBraces, "Braces should be balanced");

        // Check no text block artifacts
        assertFalse(wrapper.contains("\"\"\""), "Should not contain text block delimiters");
    }

    @Test
    void build_generatesValidJavaWithBuildResult() {
        String source = "class Solution {}";
        String execution = "java.util.List<String> results = new java.util.ArrayList<>();\nresults.add(buildResult(\"[0,1]\", null, System.nanoTime()));\nfor (String r : results) { System.out.println(r); }\n";
        String wrapper = WrapperTemplate.build(source, execution, "");

        assertTrue(wrapper.contains("private static String buildResult(String output, String error, long startTime)"));
        assertTrue(wrapper.contains("private static String format(Object value)"));
        assertTrue(wrapper.contains("private static String quoteJson(String value)"));

        // buildResult embeds the already-formatted JSON output and escapes only the error.
        assertTrue(wrapper.contains("sb.append(output)"));
        assertTrue(wrapper.contains("sb.append(quoteJson(error))"));

        long openBraces = wrapper.chars().filter(ch -> ch == '{').count();
        long closeBraces = wrapper.chars().filter(ch -> ch == '}').count();
        assertEquals(openBraces, closeBraces, "Braces should be balanced");
    }

    @Test
    void formatListNode_generatesValidJava() {
        String helper = WrapperTemplate.formatListNode();
        assertTrue(helper.contains("private static String formatListNode(ListNode head)"));
        assertTrue(helper.contains("if (head == null) return \"[]\""));
        assertTrue(helper.contains("count < 10000"));
        assertTrue(helper.contains("return format(values)"));
    }

    @Test
    void formatTreeNode_generatesValidJava() {
        String helper = WrapperTemplate.formatTreeNode();
        assertTrue(helper.contains("private static String formatTreeNode(TreeNode root)"));
        assertTrue(helper.contains("if (root == null) return \"[]\""));
        assertTrue(helper.contains("queue.add(node.left)"));
        assertTrue(helper.contains("queue.add(node.right)"));
    }

    @Test
    void buildWithListNodeHelper() {
        String source = "class Solution {}";
        String execution = "System.out.println(\"test\");\n";
        String wrapper = WrapperTemplate.build(source, execution, WrapperTemplate.formatListNode());

        assertTrue(wrapper.contains("private static String formatListNode(ListNode head)"));
        assertTrue(wrapper.contains("private static String buildResult(String output, String error, long startTime)"));
    }

    @Test
    void quoteJson_escapingIsCorrect() {
        String wrapper = WrapperTemplate.buildMinimal("class X {}", "System.out.println(\"ok\");\n", "");

        // The quoteJson method should have proper Java escaping
        // case '\\': result.append("\\\\"); break;
        assertTrue(wrapper.contains("case '\\\\': result.append(\"\\\\\\\\\"); break;"));
        // case '"': result.append("\\\""); break;
        assertTrue(wrapper.contains("case '\"': result.append(\"\\\\\\\"\"); break;"));
        // case '\n': result.append("\\n"); break;
        assertTrue(wrapper.contains("case '\\n': result.append(\"\\\\n\"); break;"));
    }
}
