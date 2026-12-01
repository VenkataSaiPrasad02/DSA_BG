package com.dsabg.dsabgjudgeservice.service;

import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.service.strategy.ExecutionStrategy;
import com.dsabg.dsabgjudgeservice.service.type.TypeHandlerRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class JavaWrapperGenerator {

    static final String RESULT_MARKER = "@@DSABG@@";

    private final List<ExecutionStrategy> executionStrategies;
    private final TypeHandlerRegistry typeHandlerRegistry;
    private final ObjectMapper objectMapper;

    /**
     * Generate a wrapper for a single test case (used for independent execution).
     */
    public String generateForTestCase(
            String sourceCode,
            ProblemLanguageConfigResponse config,
            TestCaseResponse testCase
    ) throws Exception {
        ExecutionStrategy strategy = selectStrategy(testCase);
        if (strategy == null) {
            throw new IllegalArgumentException("No execution strategy found for test case");
        }
        return strategy.generateWrapper(sourceCode, config, testCase);
    }

    /**
     * Generate a single wrapper that executes all test cases in one Judge0 submission.
     * Each test case result is output as one JSON object on its own line, prefixed with
     * {@link #RESULT_MARKER} so that user debug output cannot corrupt parsing.
     */
    public String generateForAllTestCases(
            String sourceCode,
            ProblemLanguageConfigResponse config,
            List<TestCaseResponse> testCases
    ) throws Exception {
        if (testCases == null || testCases.isEmpty()) {
            throw new IllegalArgumentException("No test cases found");
        }

        boolean isDesignProblem = isDesignProblem(testCases.get(0));
        if (isDesignProblem) {
            return generateBatchedDesignProblemWrapper(sourceCode, config, testCases);
        }
        return generateBatchedStandardMethodWrapper(sourceCode, config, testCases);
    }

    private boolean isDesignProblem(TestCaseResponse testCase) {
        try {
            JsonNode input = objectMapper.readTree(testCase.getInputData());
            return input.has("ops") && input.has("vals");
        } catch (Exception e) {
            return false;
        }
    }

    private String generateBatchedStandardMethodWrapper(
            String sourceCode,
            ProblemLanguageConfigResponse config,
            List<TestCaseResponse> testCases
    ) throws Exception {
        List<String> parameterNames = objectMapper.readValue(
                config.getParameterNames(), new TypeReference<List<String>>() {});
        List<String> parameterTypes = objectMapper.readValue(
                config.getParameterTypes(), new TypeReference<List<String>>() {});
        String className = config.getClassName();
        String methodName = config.getMethodName();
        String returnType = config.getReturnType();

        if (parameterNames.size() != parameterTypes.size()) {
            throw new IllegalArgumentException("Parameter names and types do not match");
        }

        boolean needsListNode = needsType(parameterTypes, returnType, "ListNode");
        boolean needsTreeNode = needsType(parameterTypes, returnType, "TreeNode");

        StringBuilder execution = new StringBuilder();
        execution.append("java.util.List<String> results = new java.util.ArrayList<>();\n");

        for (int tcIndex = 0; tcIndex < testCases.size(); tcIndex++) {
            TestCaseResponse tc = testCases.get(tcIndex);
            execution.append("long tcStart").append(tcIndex).append(" = System.nanoTime();\n");
            execution.append("try {\n");

            // A fresh instance per test case guarantees isolation.
            execution.append("    ").append(className).append(" sol").append(tcIndex)
                    .append(" = new ").append(className).append("();\n");

            JsonNode input = objectMapper.readTree(tc.getInputData());
            for (int i = 0; i < parameterNames.size(); i++) {
                String name = parameterNames.get(i);
                String type = parameterTypes.get(i);
                JsonNode value = input.get(name);
                if (value == null) {
                    throw new IllegalArgumentException(
                            "Missing test input for parameter: " + name);
                }
                String expr = typeHandlerRegistry.toJavaExpression(value, type);
                execution.append("    ").append(type).append(" arg").append(tcIndex).append(i)
                        .append(" = ").append(expr).append(";\n");
            }

            StringBuilder args = new StringBuilder();
            for (int i = 0; i < parameterNames.size(); i++) {
                if (i > 0) args.append(", ");
                args.append("arg").append(tcIndex).append(i);
            }

            if ("void".equals(returnType)) {
                execution.append("    sol").append(tcIndex).append(".").append(methodName)
                        .append("(").append(args).append(");\n");
                String output = buildVoidOutputExpression(
                        tcIndex, tc, parameterNames, parameterTypes);
                execution.append("    results.add(buildResult(").append(output)
                        .append(", null, tcStart").append(tcIndex).append("));\n");
            } else {
                execution.append("    Object result").append(tcIndex).append(" = sol")
                        .append(tcIndex).append(".").append(methodName).append("(")
                        .append(args).append(");\n");
                String formatter = formatExpression(
                        "result" + tcIndex, returnType, needsListNode, needsTreeNode);
                execution.append("    results.add(buildResult(").append(formatter)
                        .append(", null, tcStart").append(tcIndex).append("));\n");
            }

            execution.append("} catch (Throwable e) {\n");
            execution.append("    results.add(buildResult(null, errorMessage(e), tcStart")
                    .append(tcIndex).append("));\n");
            execution.append("}\n");
        }

        execution.append("for (String r : results) {\n");
        execution.append("    System.out.println(\"").append(RESULT_MARKER).append("\" + r);\n");
        execution.append("}\n");

        return WrapperTemplate.build(sourceCode, execution.toString(),
                buildHelpers(needsListNode, needsTreeNode));
    }

    private String generateBatchedDesignProblemWrapper(
            String sourceCode,
            ProblemLanguageConfigResponse config,
            List<TestCaseResponse> testCases
    ) throws Exception {
        String className = config.getClassName();
        boolean needsListNode = needsType(readTypes(config.getParameterTypes()),
                config.getReturnType(), "ListNode");
        boolean needsTreeNode = needsType(readTypes(config.getParameterTypes()),
                config.getReturnType(), "TreeNode");

        StringBuilder execution = new StringBuilder();
        execution.append("java.util.List<String> results = new java.util.ArrayList<>();\n");

        for (int tcIndex = 0; tcIndex < testCases.size(); tcIndex++) {
            TestCaseResponse tc = testCases.get(tcIndex);
            JsonNode input = objectMapper.readTree(tc.getInputData());
            JsonNode ops = input.get("ops");
            JsonNode vals = input.get("vals");

            if (ops == null || vals == null || !ops.isArray() || !vals.isArray()) {
                throw new IllegalArgumentException("ops and vals must be arrays");
            }
            if (ops.size() != vals.size()) {
                throw new IllegalArgumentException("ops and vals must have the same length");
            }

            execution.append("long tcStart").append(tcIndex).append(" = System.nanoTime();\n");
            execution.append("try {\n");
            execution.append("    ").append(className).append(" obj").append(tcIndex)
                    .append(" = null;\n");
            execution.append("    java.util.List<Object> res").append(tcIndex)
                    .append(" = new java.util.ArrayList<>();\n");

            int opIndex = 0;
            if (ops.size() > 0 && ops.get(0).asText().equals(className)) {
                String ctorArgs = buildReflectionArgs(vals.get(0), config);
                execution.append("    Object[] ctorArgs").append(tcIndex)
                        .append(" = new Object[]{").append(ctorArgs).append("};\n");
                execution.append("    obj").append(tcIndex).append(" = (").append(className)
                        .append(") findConstructor(").append(className).append(".class, ctorArgs")
                        .append(tcIndex).append(".length).newInstance(ctorArgs")
                        .append(tcIndex).append(");\n");
                execution.append("    res").append(tcIndex).append(".add(null);\n");
                opIndex = 1;
            } else {
                execution.append("    obj").append(tcIndex).append(" = (").append(className)
                        .append(") findConstructor(").append(className)
                        .append(".class, 0).newInstance();\n");
            }

            for (int i = opIndex; i < ops.size(); i++) {
                String op = ops.get(i).asText();
                String argsCode = buildReflectionArgs(vals.get(i), config);
                execution.append("    Object[] args").append(tcIndex).append("_").append(i)
                        .append(" = new Object[]{").append(argsCode).append("};\n");
                execution.append("    java.lang.reflect.Method method").append(tcIndex)
                        .append("_").append(i).append(" = findMethod(obj").append(tcIndex)
                        .append(".getClass(), ").append(quoteJavaString(op)).append(", args")
                        .append(tcIndex).append("_").append(i).append(".length);\n");
                execution.append("    res").append(tcIndex).append(".add(method")
                        .append(tcIndex).append("_").append(i).append(".invoke(obj")
                        .append(tcIndex).append(", args").append(tcIndex).append("_")
                        .append(i).append("));\n");
            }

            execution.append("    results.add(buildResult(format(res").append(tcIndex)
                    .append("), null, tcStart").append(tcIndex).append("));\n");
            execution.append("} catch (Throwable e) {\n");
            execution.append("    results.add(buildResult(null, errorMessage(e), tcStart")
                    .append(tcIndex).append("));\n");
            execution.append("}\n");
        }

        execution.append("for (String r : results) {\n");
        execution.append("    System.out.println(\"").append(RESULT_MARKER).append("\" + r);\n");
        execution.append("}\n");

        StringBuilder helpers = new StringBuilder(buildHelpers(needsListNode, needsTreeNode));
        helpers.append(WrapperTemplate.designHelpers());

        return WrapperTemplate.build(sourceCode, execution.toString(), helpers.toString());
    }

    private List<String> readTypes(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String buildReflectionArgs(JsonNode valArray, ProblemLanguageConfigResponse config) {
        if (valArray == null || valArray.size() == 0) {
            return "";
        }

        List<String> argTypes = readTypes(config.getParameterTypes());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < valArray.size(); i++) {
            if (i > 0) sb.append(", ");
            String type = i < argTypes.size() ? argTypes.get(i) : "Object";
            sb.append(typeHandlerRegistry.toJavaExpression(valArray.get(i), type));
        }
        return sb.toString();
    }

    private String buildHelpers(boolean needsListNode, boolean needsTreeNode) {
        StringBuilder helpers = new StringBuilder();
        if (needsListNode) {
            helpers.append(WrapperTemplate.buildListNode());
            helpers.append(WrapperTemplate.formatListNode());
        }
        if (needsTreeNode) {
            helpers.append(WrapperTemplate.buildTreeNode());
            helpers.append(WrapperTemplate.formatTreeNode());
        }
        return helpers.toString();
    }

    private boolean needsType(List<String> parameterTypes, String returnType, String typeName) {
        if (returnType != null && returnType.contains(typeName)) {
            return true;
        }
        for (String type : parameterTypes) {
            if (type != null && type.contains(typeName)) {
                return true;
            }
        }
        return false;
    }

    private String formatExpression(
            String varName, String returnType, boolean needsListNode, boolean needsTreeNode) {
        if (needsListNode && returnType != null && returnType.contains("ListNode")) {
            return "formatListNode((ListNode) " + varName + ")";
        }
        if (needsTreeNode && returnType != null && returnType.contains("TreeNode")) {
            return "formatTreeNode((TreeNode) " + varName + ")";
        }
        return "format(" + varName + ")";
    }

    /**
     * Void methods are judged by the state of a mutable parameter. The expected output
     * tells us which parameter (or object fields) to serialize.
     */
    private String buildVoidOutputExpression(
            int tcIndex,
            TestCaseResponse tc,
            List<String> parameterNames,
            List<String> parameterTypes
    ) {
        String expected = tc.getExpectedOutput();
        if (expected == null || expected.isBlank()) {
            return "null";
        }

        JsonNode expectedNode;
        try {
            expectedNode = objectMapper.readTree(expected);
        } catch (Exception e) {
            return "null";
        }

        if (expectedNode.isObject()) {
            StringBuilder expression = new StringBuilder("format(map(");
            boolean first = true;
            Iterator<Map.Entry<String, JsonNode>> fields = expectedNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                int parameterIndex = findOutputParameter(
                        field.getKey(), parameterNames, parameterTypes);
                if (parameterIndex < 0) {
                    continue;
                }
                if (!first) expression.append(", ");
                expression.append(quoteJavaString(field.getKey())).append(", arg")
                        .append(tcIndex).append(parameterIndex);
                first = false;
            }
            if (first) {
                return "null";
            }
            return expression.append("))").toString();
        }

        if (expectedNode.isArray()) {
            int parameterIndex = findSingleMutableParameter(parameterTypes);
            if (parameterIndex >= 0) {
                return "format(arg" + tcIndex + parameterIndex + ")";
            }
        }

        return "null";
    }

    private int findOutputParameter(
            String outputName, List<String> parameterNames, List<String> parameterTypes) {
        String normalizedOutput = normalizeName(outputName);
        for (int i = 0; i < parameterNames.size(); i++) {
            if (normalizedOutput.equals(normalizeName(parameterNames.get(i)))) {
                return i;
            }
        }

        String strippedOutput = normalizedOutput.replaceFirst(
                "^(modified|updated|output|result|new)", "");
        for (int i = 0; i < parameterNames.size(); i++) {
            if (strippedOutput.equals(normalizeName(parameterNames.get(i)))) {
                return i;
            }
        }
        return findSingleMutableParameter(parameterTypes);
    }

    private int findSingleMutableParameter(List<String> parameterTypes) {
        int match = -1;
        for (int i = 0; i < parameterTypes.size(); i++) {
            String type = parameterTypes.get(i).replace(" ", "");
            if (type.endsWith("[]") || type.startsWith("List<")
                    || type.startsWith("Collection<") || type.startsWith("Map<")
                    || type.startsWith("Set<")) {
                if (match >= 0) {
                    return -1;
                }
                match = i;
            }
        }
        return match;
    }

    private String normalizeName(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z0-9]", "").toLowerCase();
    }

    private String quoteJavaString(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }

    /**
     * Legacy entry point. It now returns the same correct batched wrapper instead of
     * nesting complete wrapper sources inside another wrapper.
     */
    public String generate(
            String sourceCode,
            ProblemLanguageConfigResponse config,
            List<TestCaseResponse> testCases
    ) throws Exception {
        return generateForAllTestCases(sourceCode, config, testCases);
    }

    private ExecutionStrategy selectStrategy(TestCaseResponse testCase) {
        for (ExecutionStrategy strategy : executionStrategies) {
            if (strategy.canHandle(testCase)) {
                return strategy;
            }
        }
        return null;
    }
}
