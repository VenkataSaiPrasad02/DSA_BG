package com.dsabg.dsabgjudgeservice.service;

import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.service.strategy.DesignProblemExecutionStrategy;
import com.dsabg.dsabgjudgeservice.service.strategy.StandardMethodExecutionStrategy;
import com.dsabg.dsabgjudgeservice.service.type.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end verification of the generated wrapper: it is compiled with javac and
 * executed in a separate JVM. This catches the class of bugs that string assertions
 * cannot (scope errors, malformed JSON, tree/list construction, design methods).
 */
class GeneratedWrapperExecutionTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void twoSum_batchedWrapperCompilesAndRuns() throws Exception {
        String source = """
                class Solution {
                    public int[] twoSum(int[] nums, int target) {
                        java.util.Map<Integer, Integer> seen = new java.util.HashMap<>();
                        for (int i = 0; i < nums.length; i++) {
                            int complement = target - nums[i];
                            if (seen.containsKey(complement)) {
                                return new int[]{seen.get(complement), i};
                            }
                            seen.put(nums[i], i);
                        }
                        return new int[]{};
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "twoSum", "int[]",
                "[\"int[]\", \"int\"]", "[\"nums\", \"target\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"nums\":[2,7,11,15],\"target\":9}", "[0,1]"),
                testCase("{\"nums\":[3,2,4],\"target\":6}", "[1,2]"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "[0,1]", "[1,2]");
    }

    @Test
    void validParentheses_booleanOutputCompilesAndRuns() throws Exception {
        String source = """
                class Solution {
                    public boolean isValid(String s) {
                        java.util.Deque<Character> stack = new java.util.ArrayDeque<>();
                        for (char c : s.toCharArray()) {
                            if (c == '(' || c == '[' || c == '{') {
                                stack.push(c);
                            } else {
                                if (stack.isEmpty()) return false;
                                char open = stack.pop();
                                if ((c == ')' && open != '(') ||
                                    (c == ']' && open != '[') ||
                                    (c == '}' && open != '{')) return false;
                            }
                        }
                        return stack.isEmpty();
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "isValid", "boolean",
                "[\"String\"]", "[\"s\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"s\":\"()[]{}\"}", "true"),
                testCase("{\"s\":\"(]\"}", "false"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "true", "false");
    }

    @Test
    void reverseList_listNodeCompilesAndRuns() throws Exception {
        String source = """
                class ListNode {
                    int val;
                    ListNode next;
                    ListNode(int x) { val = x; }
                    ListNode(int x, ListNode next) { val = x; this.next = next; }
                }
                class Solution {
                    public ListNode reverseList(ListNode head) {
                        ListNode previous = null;
                        while (head != null) {
                            ListNode next = head.next;
                            head.next = previous;
                            previous = head;
                            head = next;
                        }
                        return previous;
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "reverseList", "ListNode",
                "[\"ListNode\"]", "[\"head\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"head\":[1,2,3]}", "[3,2,1]"),
                testCase("{\"head\":[]}", "[]"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "[3,2,1]", "[]");
    }

    @Test
    void levelOrder_treeNodeCompilesAndRuns() throws Exception {
        String source = """
                class TreeNode {
                    int val;
                    TreeNode left;
                    TreeNode right;
                    TreeNode(int x) { val = x; }
                }
                class Solution {
                    public java.util.List<java.util.List<Integer>> levelOrder(TreeNode root) {
                        java.util.List<java.util.List<Integer>> result = new java.util.ArrayList<>();
                        if (root == null) return result;
                        java.util.Queue<TreeNode> queue = new java.util.ArrayDeque<>();
                        queue.add(root);
                        while (!queue.isEmpty()) {
                            int size = queue.size();
                            java.util.List<Integer> level = new java.util.ArrayList<>();
                            for (int i = 0; i < size; i++) {
                                TreeNode node = queue.poll();
                                level.add(node.val);
                                if (node.left != null) queue.add(node.left);
                                if (node.right != null) queue.add(node.right);
                            }
                            result.add(level);
                        }
                        return result;
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "levelOrder", "List<List<Integer>>",
                "[\"TreeNode\"]", "[\"root\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"root\":[1,2,3,null,4]}", "[[1],[2,3],[4]]"),
                testCase("{\"root\":[]}", "[]"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "[[1],[2,3],[4]]", "[]");
    }

    @Test
    void minStack_designProblemCompilesAndRuns() throws Exception {
        String source = """
                class MinStack {
                    private final java.util.Deque<Integer> stack = new java.util.ArrayDeque<>();
                    private final java.util.Deque<Integer> minimum = new java.util.ArrayDeque<>();
                    public MinStack() {}
                    public void push(int val) {
                        stack.push(val);
                        if (minimum.isEmpty() || val <= minimum.peek()) minimum.push(val);
                    }
                    public void pop() {
                        int value = stack.pop();
                        if (!minimum.isEmpty() && minimum.peek() == value) minimum.pop();
                    }
                    public int top() { return stack.peek(); }
                    public int getMin() { return minimum.peek(); }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "MinStack", "push", "void",
                "[\"int\"]", "[\"val\"]");

        TestCaseResponse testCase = testCase(
                "{\"ops\":[\"MinStack\",\"push\",\"push\",\"push\",\"getMin\",\"pop\",\"top\",\"getMin\"],"
                        + "\"vals\":[[],[-2],[0],[-3],[],[],[],[]]}",
                "[null,null,null,null,-3,null,0,-2]");

        String wrapper = generator().generateForAllTestCases(source, config, List.of(testCase));
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "[null,null,null,null,-3,null,0,-2]");
    }

    @Test
    void voidMethodWithMutableParameterCompilesAndRuns() throws Exception {
        String source = """
                class Solution {
                    public void sortColors(int[] nums) {
                        java.util.Arrays.sort(nums);
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "sortColors", "void",
                "[\"int[]\"]", "[\"nums\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"nums\":[2,0,2,1,1,0]}", "[0,0,1,1,2,2]"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "[0,0,1,1,2,2]");
    }

    @Test
    void publicClassAndDebugOutputAreHandled() throws Exception {
        String source = """
                public class Solution {
                    public int add(int a, int b) {
                        System.out.println("debug line that must be ignored");
                        return a + b;
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "add", "int",
                "[\"int\", \"int\"]", "[\"a\", \"b\"]");

        List<TestCaseResponse> cases = List.of(
                testCase("{\"a\":1,\"b\":2}", "3"),
                testCase("{\"a\":5,\"b\":7}", "12"));

        String wrapper = generator().generateForAllTestCases(source, config, cases);
        String output = compileAndRun(wrapper);

        assertResultOutputs(output, "3", "12");
    }

    @Test
    void singleTestCaseWrapperCompilesAndRuns() throws Exception {
        String source = """
                class Solution {
                    public String greet(String name) {
                        return "Hello, " + name;
                    }
                }
                """;

        ProblemLanguageConfigResponse config = config(
                "Solution", "greet", "String",
                "[\"String\"]", "[\"name\"]");

        TestCaseResponse testCase = testCase("{\"name\":\"World\"}", "\"Hello, World\"");

        String wrapper = generator().generateForTestCase(source, config, testCase);
        String output = compileAndRun(wrapper);

        assertEquals("\"Hello, World\"", output.trim());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private JavaWrapperGenerator generator() {
        PrimitiveTypeHandler primitive = new PrimitiveTypeHandler();
        StringTypeHandler string = new StringTypeHandler();
        ListNodeTypeHandler listNode = new ListNodeTypeHandler();
        TreeNodeTypeHandler treeNode = new TreeNodeTypeHandler();

        List<TypeHandler> baseHandlers = List.of(primitive, string, listNode, treeNode);
        ArrayTypeHandler array = new ArrayTypeHandler(baseHandlers);
        CollectionTypeHandler collection = new CollectionTypeHandler(baseHandlers);
        ObjectTypeHandler object = new ObjectTypeHandler();

        TypeHandlerRegistry registry = new TypeHandlerRegistry(List.of(
                primitive, string, array, collection, object, listNode, treeNode));

        StandardMethodExecutionStrategy standard =
                new StandardMethodExecutionStrategy(objectMapper, registry);
        DesignProblemExecutionStrategy design =
                new DesignProblemExecutionStrategy(objectMapper, registry);

        return new JavaWrapperGenerator(List.of(design, standard), registry, objectMapper);
    }

    private ProblemLanguageConfigResponse config(
            String className, String methodName, String returnType,
            String parameterTypes, String parameterNames) {
        ProblemLanguageConfigResponse config = new ProblemLanguageConfigResponse();
        config.setClassName(className);
        config.setMethodName(methodName);
        config.setReturnType(returnType);
        config.setParameterTypes(parameterTypes);
        config.setParameterNames(parameterNames);
        return config;
    }

    private TestCaseResponse testCase(String input, String expectedOutput) {
        TestCaseResponse testCase = new TestCaseResponse();
        testCase.setTestCaseId(1L);
        testCase.setInputData(input);
        testCase.setExpectedOutput(expectedOutput);
        testCase.setIsHidden(false);
        return testCase;
    }

    private String compileAndRun(String wrapper) throws Exception {
        Path classes = Files.createDirectories(tempDir.resolve("classes"));
        Path sourceFile = tempDir.resolve("Main.java");
        Files.writeString(sourceFile, wrapper, StandardCharsets.UTF_8);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "A JDK (not a JRE) is required to run this test");

        ByteArrayOutputStream compilerErrors = new ByteArrayOutputStream();
        int compileExit = compiler.run(null, null, compilerErrors,
                "-d", classes.toString(), sourceFile.toString());
        if (compileExit != 0) {
            fail("Generated wrapper failed to compile:\n"
                    + compilerErrors.toString(StandardCharsets.UTF_8)
                    + "\n--- generated source ---\n" + wrapper);
        }

        String javaExecutable = Path.of(
                System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win")
                        ? "java.exe" : "java").toString();

        Process process = new ProcessBuilder(
                javaExecutable, "-cp", classes.toString(), "Main")
                .redirectErrorStream(true)
                .start();

        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        boolean finished = process.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            fail("Generated program timed out. Output so far:\n" + output);
        }
        assertEquals(0, process.exitValue(), "Generated program failed:\n" + output);
        return output;
    }

    private void assertResultOutputs(String output, String... expected) throws Exception {
        List<String> resultLines = output.lines()
                .map(String::trim)
                .filter(line -> line.startsWith(JavaWrapperGenerator.RESULT_MARKER))
                .toList();

        assertEquals(expected.length, resultLines.size(),
                "Unexpected number of result lines. Program output:\n" + output);

        for (int i = 0; i < expected.length; i++) {
            String json = resultLines.get(i)
                    .substring(JavaWrapperGenerator.RESULT_MARKER.length());
            JsonNode result = objectMapper.readTree(json);
            assertTrue(result.has("output"), "Missing output field in " + json);
            assertTrue(result.get("error").isNull(),
                    "Unexpected error in result " + i + ": " + result.get("error"));
            assertEquals(objectMapper.readTree(expected[i]), result.get("output"),
                    "Wrong output for test case " + i + " (raw result: " + json + ")");
        }
    }
}
