package com.dsabg.dsabgjudgeservice.service;

import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.service.strategy.DesignProblemExecutionStrategy;
import com.dsabg.dsabgjudgeservice.service.strategy.StandardMethodExecutionStrategy;
import com.dsabg.dsabgjudgeservice.service.type.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JavaWrapperGeneratorTest {

    private JavaWrapperGenerator generator;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        PrimitiveTypeHandler primitiveHandler = new PrimitiveTypeHandler();
        StringTypeHandler stringHandler = new StringTypeHandler();
        ListNodeTypeHandler listNodeHandler = new ListNodeTypeHandler();
        TreeNodeTypeHandler treeNodeHandler = new TreeNodeTypeHandler();

        List<TypeHandler> allHandlers = Arrays.asList(
                primitiveHandler, stringHandler, listNodeHandler, treeNodeHandler
        );
        ArrayTypeHandler arrayHandler = new ArrayTypeHandler(allHandlers);
        CollectionTypeHandler collectionHandler = new CollectionTypeHandler(allHandlers);
        ObjectTypeHandler objectHandler = new ObjectTypeHandler();

        TypeHandlerRegistry registry = new TypeHandlerRegistry(Arrays.asList(
                primitiveHandler, stringHandler, arrayHandler, collectionHandler,
                objectHandler, listNodeHandler, treeNodeHandler
        ));
        StandardMethodExecutionStrategy standardStrategy = new StandardMethodExecutionStrategy(objectMapper, registry);
        DesignProblemExecutionStrategy designStrategy = new DesignProblemExecutionStrategy(objectMapper, registry);
        generator = new JavaWrapperGenerator(
                Arrays.asList(designStrategy, standardStrategy), registry, objectMapper);
    }

    @Test
    void generateForTestCase_twoSum() throws Exception {
        String sourceCode = "class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0, 1}; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("twoSum");
        config.setReturnType("int[]");
        config.setParameterTypes("[\"int[]\", \"int\"]");
        config.setParameterNames("[\"nums\", \"target\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"nums\": [2, 7, 11, 15], \"target\": 9}");
        tc.setExpectedOutput("[0, 1]");

        String wrapper = generator.generateForTestCase(sourceCode, config, tc);

        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("new Solution()"));
        assertTrue(wrapper.contains("twoSum("));
        assertTrue(wrapper.contains("new int[]{2,7,11,15}"));
    }

    @Test
    void generateForTestCase_designProblem() throws Exception {
        String sourceCode = "class MinStack { private java.util.Stack<Integer> stack = new java.util.Stack<>(); " +
                "public void push(int val) { stack.push(val); } public int getMin() { return stack.peek(); } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("MinStack");
        config.setMethodName("push");
        config.setReturnType("void");
        config.setParameterTypes("[\"int\"]");
        config.setParameterNames("[\"val\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\", \"getMin\"], \"vals\": [[], [1], []]}");
        tc.setExpectedOutput("[null, null, 1]");

        String wrapper = generator.generateForTestCase(sourceCode, config, tc);

        assertTrue(wrapper.contains("MinStack obj = null"));
        assertTrue(wrapper.contains("findConstructor(MinStack.class"));
        assertTrue(wrapper.contains("\"push\""));
        assertTrue(wrapper.contains("\"getMin\""));
        assertTrue(wrapper.contains("findMethod("));
    }

    @Test
    void generateForTestCase_listNode() throws Exception {
        String sourceCode = "class ListNode { int val; ListNode next; ListNode(int x) { val = x; } } " +
                "class Solution { public ListNode reverseList(ListNode head) { return head; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("reverseList");
        config.setReturnType("ListNode");
        config.setParameterTypes("[\"ListNode\"]");
        config.setParameterNames("[\"head\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"head\": [1, 2, 3]}");
        tc.setExpectedOutput("[3, 2, 1]");

        String wrapper = generator.generateForTestCase(sourceCode, config, tc);

        assertTrue(wrapper.contains("buildListNode(new int[]{1, 2, 3})"));
        assertTrue(wrapper.contains("formatListNode("));
    }

    @Test
    void generate_noTestCases_throws() throws Exception {
        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("twoSum");
        config.setReturnType("int[]");
        config.setParameterTypes("[\"int[]\", \"int\"]");
        config.setParameterNames("[\"nums\", \"target\"]");

        assertThrows(IllegalArgumentException.class, () ->
                generator.generate("class Solution {}", config, List.of()));
    }

    @Test
    void generate_wrapperContainsMainClass() throws Exception {
        String sourceCode = "class Solution { public int add(int a, int b) { return a + b; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("add");
        config.setReturnType("int");
        config.setParameterTypes("[\"int\", \"int\"]");
        config.setParameterNames("[\"a\", \"b\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"a\": 1, \"b\": 2}");
        tc.setExpectedOutput("3");

        String wrapper = generator.generateForTestCase(sourceCode, config, tc);

        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("public static void main"));
        assertTrue(wrapper.contains("format("));
        assertTrue(wrapper.contains("quoteJson("));
        assertTrue(wrapper.contains("map("));
    }

    @Test
    void generateForAllTestCases_batchedWrapper() throws Exception {
        String sourceCode = "class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0, 1}; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("twoSum");
        config.setReturnType("int[]");
        config.setParameterTypes("[\"int[]\", \"int\"]");
        config.setParameterNames("[\"nums\", \"target\"]");

        TestCaseResponse tc1 = new TestCaseResponse();
        tc1.setInputData("{\"nums\": [2, 7, 11, 15], \"target\": 9}");
        tc1.setExpectedOutput("[0, 1]");

        TestCaseResponse tc2 = new TestCaseResponse();
        tc2.setInputData("{\"nums\": [3, 4], \"target\": 7}");
        tc2.setExpectedOutput("[0, 1]");

        String wrapper = generator.generateForAllTestCases(sourceCode, config, List.of(tc1, tc2));

        // Should contain batched execution structure
        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("buildResult("));
        assertTrue(wrapper.contains("sol0"));
        assertTrue(wrapper.contains("sol1"));
        assertTrue(wrapper.contains("new Solution()"));
        assertTrue(wrapper.contains("twoSum("));
        // Should have two test case blocks
        assertTrue(wrapper.contains("arg00"));
        assertTrue(wrapper.contains("arg10"));
    }

    @Test
    void generateForAllTestCases_designProblem() throws Exception {
        String sourceCode = "class MinStack { private java.util.Stack<Integer> stack = new java.util.Stack<>(); " +
                "public void push(int val) { stack.push(val); } public int getMin() { return stack.peek(); } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("MinStack");
        config.setMethodName("push");
        config.setReturnType("void");
        config.setParameterTypes("[\"int\"]");
        config.setParameterNames("[\"val\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\", \"getMin\"], \"vals\": [[], [1], []]}");
        tc.setExpectedOutput("[null, null, 1]");

        String wrapper = generator.generateForAllTestCases(sourceCode, config, List.of(tc));

        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("buildResult("));
        assertTrue(wrapper.contains("MinStack obj0 = null"));
        assertTrue(wrapper.contains("findConstructor(MinStack.class"));
        assertTrue(wrapper.contains("\"push\""));
    }
}
