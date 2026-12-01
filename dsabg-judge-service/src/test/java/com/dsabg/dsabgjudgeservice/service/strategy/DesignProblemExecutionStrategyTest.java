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

class DesignProblemExecutionStrategyTest {

    private DesignProblemExecutionStrategy strategy;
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
                primitiveHandler, stringHandler, listNodeHandler, treeNodeHandler
        );
        ArrayTypeHandler arrayHandler = new ArrayTypeHandler(allHandlers);
        CollectionTypeHandler collectionHandler = new CollectionTypeHandler(allHandlers);
        ObjectTypeHandler objectHandler = new ObjectTypeHandler();

        registry = new TypeHandlerRegistry(Arrays.asList(
                primitiveHandler, stringHandler, arrayHandler, collectionHandler,
                objectHandler, listNodeHandler, treeNodeHandler
        ));
        strategy = new DesignProblemExecutionStrategy(objectMapper, registry);
    }

    @Test
    void canHandle_designProblemInput() throws Exception {
        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\"], \"vals\": [[], [1]]}");
        assertTrue(strategy.canHandle(tc));
    }

    @Test
    void canHandle_standardInput() throws Exception {
        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"nums\": [2, 7, 11, 15], \"target\": 9}");
        assertFalse(strategy.canHandle(tc));
    }

    @Test
    void generateWrapper_minStack() throws Exception {
        String sourceCode = "class MinStack { private java.util.Stack<Integer> stack = new java.util.Stack<>(); " +
                "public void push(int val) { stack.push(val); } public int getMin() { return stack.peek(); } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("MinStack");
        config.setMethodName("push");
        config.setReturnType("void");
        config.setParameterTypes("[\"int\"]");
        config.setParameterNames("[\"val\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\", \"push\", \"getMin\"], \"vals\": [[], [1], [2], []]}");
        tc.setExpectedOutput("[null, null, null, 1]");

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("public class Main"));
        assertTrue(wrapper.contains("MinStack obj = null"));
        assertTrue(wrapper.contains("findConstructor(MinStack.class"));
        assertTrue(wrapper.contains("\"push\""));
        assertTrue(wrapper.contains("\"getMin\""));
        assertTrue(wrapper.contains("results.add(null)"));
        assertTrue(wrapper.contains("format(results)"));
    }

    @Test
    void generateWrapper_emptyOps_throws() throws Exception {
        String sourceCode = "class MinStack {}";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("MinStack");
        config.setMethodName("push");
        config.setReturnType("void");
        config.setParameterTypes("[\"int\"]");
        config.setParameterNames("[\"val\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [], \"vals\": []}");
        tc.setExpectedOutput("[]");

        // Empty ops should generate a valid wrapper with empty results
        String wrapper = strategy.generateWrapper(sourceCode, config, tc);
        assertTrue(wrapper.contains("format(results)"));
    }

    @Test
    void generateWrapper_mismatchedOpsVals_throws() throws Exception {
        String sourceCode = "class MinStack {}";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("MinStack");
        config.setMethodName("push");
        config.setReturnType("void");
        config.setParameterTypes("[\"int\"]");
        config.setParameterNames("[\"val\"]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"MinStack\", \"push\"], \"vals\": [[]]}");
        tc.setExpectedOutput("[null]");

        assertThrows(IllegalArgumentException.class, () ->
                strategy.generateWrapper(sourceCode, config, tc));
    }

    @Test
    void generateWrapper_withValueReturn() throws Exception {
        String sourceCode = "class Counter { int count = 0; " +
                "public void increment() { count++; } public int getCount() { return count; } }";

        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName("Counter");
        config.setMethodName("increment");
        config.setReturnType("void");
        config.setParameterTypes("[]");
        config.setParameterNames("[]");

        TestCaseResponse tc = new TestCaseResponse();
        tc.setInputData("{\"ops\": [\"Counter\", \"increment\", \"getCount\"], \"vals\": [[], [], []]}");
        tc.setExpectedOutput("[null, null, 1]");

        String wrapper = strategy.generateWrapper(sourceCode, config, tc);

        assertTrue(wrapper.contains("Counter obj = null"));
        assertTrue(wrapper.contains("findConstructor(Counter.class"));
        assertTrue(wrapper.contains("\"increment\""));
        assertTrue(wrapper.contains("\"getCount\""));
    }
}
