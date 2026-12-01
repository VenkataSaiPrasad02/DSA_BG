package com.dsabg.dsabgjudgeservice.service.strategy;

import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.service.type.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StandardMethodExecutionStrategyTest {

    private StandardMethodExecutionStrategy strategy;
    private ObjectMapper objectMapper;
    private TypeHandlerRegistry registry;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        PrimitiveTypeHandler primitiveHandler = new PrimitiveTypeHandler();
        StringTypeHandler stringHandler = new StringTypeHandler();
        ListNodeTypeHandler listNodeHandler = new ListNodeTypeHandler();
        TreeNodeTypeHandler treeNodeHandler = new TreeNodeTypeHandler();

        List<TypeHandler> allHandlers = Arrays.asList(
                primitiveHandler,
                stringHandler,
                listNodeHandler,
                treeNodeHandler
        );
        ArrayTypeHandler arrayHandler = new ArrayTypeHandler(allHandlers);
        CollectionTypeHandler collectionHandler = new CollectionTypeHandler(allHandlers);
        ObjectTypeHandler objectHandler = new ObjectTypeHandler();

        registry = new TypeHandlerRegistry(Arrays.asList(
                primitiveHandler,
                stringHandler,
                arrayHandler,
                collectionHandler,
                objectHandler,
                listNodeHandler,
                treeNodeHandler
        ));
        strategy = new StandardMethodExecutionStrategy(objectMapper, registry);
    }

    @Test
    void canHandle_standardInput() throws Exception {
        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"nums\": [2, 7, 11, 15], \"target\": 9}");
        assertTrue(strategy.canHandle(tc));
    }

    @Test
    void canHandle_designProblemInput() throws Exception {
        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\"], \"vals\": [[], [1]]}");
        assertFalse(strategy.canHandle(tc));
    }

    @Test
    void generateWrapper_twoSum() throws Exception {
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

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("new Solution()"));
        assertTrue(wrapper.contains("twoSum("));
        assertTrue(wrapper.contains("new int[]{2,7,11,15}"));
        assertTrue(wrapper.contains("format("));
    }

    @Test
    void generateWrapper_stringReturn() throws Exception {
        String sourceCode = "class Solution { public boolean isPalindrome(String s) { return true; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("isPalindrome");
        config.setReturnType("boolean");
        config.setParameterTypes("[\"String\"]");
        config.setParameterNames("[\"s\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"s\": \"racecar\"}");
        tc.setExpectedOutput("true");

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("isPalindrome("));
        assertTrue(wrapper.contains("\"racecar\""));
    }

    @Test
    void generateWrapper_listNode() throws Exception {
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

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("buildListNode(new int[]{1, 2, 3})"));
        assertTrue(wrapper.contains("formatListNode((ListNode) result)"));
        assertTrue(wrapper.contains("private static String formatListNode"));
    }

    @Test
    void generateWrapper_voidMethod() throws Exception {
        String sourceCode = "class Solution { public void sort(int[] nums) { } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("sort");
        config.setReturnType("void");
        config.setParameterTypes("[\"int[]\"]");
        config.setParameterNames("[\"nums\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"nums\": [3, 1, 2]}");
        tc.setExpectedOutput("[1, 2, 3]");

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("sort("));
        assertTrue(wrapper.contains("format("));
    }

    @Test
    void generateWrapper_missingParameter_throws() throws Exception {
        String sourceCode = "class Solution { public int add(int a, int b) { return a + b; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Solution");
        config.setMethodName("add");
        config.setReturnType("int");
        config.setParameterTypes("[\"int\", \"int\"]");
        config.setParameterNames("[\"a\", \"b\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"a\": 1}");
        tc.setExpectedOutput("3");

        assertThrows(IllegalArgumentException.class, () ->
                strategy.generateWrapper(sourceCode, config, tc));
    }
}
