package com.dsabg.dsabgjudgeservice.service.strategy;

import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.service.WrapperTemplate;
import com.dsabg.dsabgjudgeservice.service.type.TypeHandlerRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Standard method execution strategy: creates an instance of the configured class
 * and invokes the configured method with JSON inputs converted to Java expressions.
 */
@Component
public class StandardMethodExecutionStrategy implements ExecutionStrategy {

    private final ObjectMapper objectMapper;
    private final TypeHandlerRegistry typeHandlerRegistry;

    public StandardMethodExecutionStrategy(ObjectMapper objectMapper, TypeHandlerRegistry typeHandlerRegistry) {
        this.objectMapper = objectMapper;
        this.typeHandlerRegistry = typeHandlerRegistry;
    }

    @Override
    public boolean canHandle(TestCaseResponse testCase) {
        // Standard strategy handles any test case that is NOT a design problem
        try {
            JsonNode input = objectMapper.readTree(testCase.getInputData());
            // If input has "ops" and "vals" fields, it's a design problem
            if (input.has("ops") && input.has("vals")) {
                return false;
            }
            return true;
        } catch (Exception e) {
            return true; // Default to standard if parsing fails
        }
    }

    @Override
    public String generateWrapper(String sourceCode, ProblemLanguageConfigResponse config, TestCaseResponse testCase) throws Exception {
        MethodSignature signature = readSignature(config);
        String execution = generateExecution(signature, testCase, "arg");
        return wrapperSource(sourceCode, execution, signature);
    }

    private MethodSignature readSignature(ProblemLanguageConfigResponse config) throws Exception {
        List<String> parameterNames = objectMapper.readValue(
                config.getParameterNames(), new TypeReference<List<String>>() {});
        List<String> parameterTypes = objectMapper.readValue(
                config.getParameterTypes(), new TypeReference<List<String>>() {});
        if (parameterNames.size() != parameterTypes.size()) {
            throw new IllegalArgumentException("Parameter names and types do not match");
        }
        return new MethodSignature(config.getClassName(), config.getMethodName(),
                config.getReturnType(), parameterNames, parameterTypes);
    }

    private String generateExecution(MethodSignature signature, TestCaseResponse testCase, String variablePrefix) throws Exception {
        JsonNode input = objectMapper.readTree(testCase.getInputData());
        List<String> variables = new ArrayList<>();
        StringBuilder execution = new StringBuilder();

        for (int i = 0; i < signature.parameterNames.size(); i++) {
            String name = signature.parameterNames.get(i);
            String type = signature.parameterTypes.get(i);
            JsonNode value = input.get(name);
            if (value == null) {
                throw new IllegalArgumentException("Missing test input for parameter: " + name);
            }
            String variable = variablePrefix + i;
            variables.add(variable);
            String expr = typeHandlerRegistry.toJavaExpression(value, type);
            execution.append(type).append(' ').append(variable).append(" = ")
                    .append(expr).append(";\n");
        }

        String invocation = "new " + signature.className + "()."
                + signature.methodName + "(" + String.join(", ", variables) + ")";

        if ("void".equals(signature.returnType)) {
            execution.append(invocation).append(";\n");
            execution.append(generateVoidOutput(signature, testCase, variables));
        } else {
            execution.append("Object result = ").append(invocation).append(";\n");
            String formatter;
            if (signature.returnType.contains("ListNode")) {
                formatter = "formatListNode((ListNode) result)";
            } else if (signature.returnType.contains("TreeNode")) {
                formatter = "formatTreeNode((TreeNode) result)";
            } else {
                formatter = "format(result)";
            }
            execution.append("System.out.println(").append(formatter).append(");\n");
        }
        return execution.toString();
    }

    private String generateVoidOutput(MethodSignature signature, TestCaseResponse testCase, List<String> variables) throws Exception {
        JsonNode expected = objectMapper.readTree(testCase.getExpectedOutput());
        if (expected != null && expected.isObject()) {
            StringBuilder output = new StringBuilder("java.util.Map<String, Object> output = new java.util.LinkedHashMap<>();\n");
            var fields = expected.fields();
            while (fields.hasNext()) {
                String outputName = fields.next().getKey();
                int parameterIndex = findOutputParameter(outputName, signature);
                output.append("output.put(").append(quoteJavaString(outputName)).append(", ")
                        .append(variables.get(parameterIndex)).append(");\n");
            }
            return output.append("System.out.println(format(output));\n").toString();
        }
        if (expected != null && expected.isArray()) {
            int parameterIndex = findSingleMutableParameter(signature);
            return "System.out.println(format(" + variables.get(parameterIndex) + "));\n";
        }
        return "System.out.println(\"null\");\n";
    }

    private int findOutputParameter(String outputName, MethodSignature signature) {
        String normalizedOutput = normalizeName(outputName);
        for (int i = 0; i < signature.parameterNames.size(); i++) {
            if (normalizedOutput.equals(normalizeName(signature.parameterNames.get(i)))) {
                return i;
            }
        }
        String strippedOutput = normalizedOutput.replaceFirst("^(modified|updated|output|result|new)", "");
        for (int i = 0; i < signature.parameterNames.size(); i++) {
            if (strippedOutput.equals(normalizeName(signature.parameterNames.get(i)))) {
                return i;
            }
        }
        return findSingleMutableParameter(signature);
    }

    private int findSingleMutableParameter(MethodSignature signature) {
        int match = -1;
        for (int i = 0; i < signature.parameterTypes.size(); i++) {
            String type = signature.parameterTypes.get(i).replace(" ", "");
            if (type.endsWith("[]") || type.startsWith("List<")
                    || type.startsWith("Collection<") || type.startsWith("Map<")
                    || type.startsWith("Set<")) {
                if (match >= 0) {
                    throw new IllegalArgumentException("Cannot map void output to multiple mutable parameters");
                }
                match = i;
            }
        }
        if (match < 0) {
            throw new IllegalArgumentException("Cannot map void output to a mutable parameter");
        }
        return match;
    }

    private String normalizeName(String value) {
        return value.replaceAll("[^A-Za-z0-9]", "").toLowerCase();
    }

    private String quoteJavaString(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }

    private String wrapperSource(String sourceCode, String execution, MethodSignature signature) {
        // Determine if we need ListNode/TreeNode helpers
        boolean needsListNode = needsType(signature, "ListNode");
        boolean needsTreeNode = needsType(signature, "TreeNode");

        StringBuilder helpers = new StringBuilder();

        if (needsListNode) {
            helpers.append(WrapperTemplate.buildListNode());
            helpers.append(WrapperTemplate.formatListNode());
        }

        if (needsTreeNode) {
            helpers.append(WrapperTemplate.buildTreeNode());
            helpers.append(WrapperTemplate.formatTreeNode());
        }

        return WrapperTemplate.buildMinimal(sourceCode, execution, helpers.toString());
    }

    private boolean needsType(MethodSignature signature, String typeName) {
        if (signature.returnType.contains(typeName)) return true;
        for (String type : signature.parameterTypes) {
            if (type.contains(typeName)) return true;
        }
        return false;
    }

    private record MethodSignature(
            String className,
            String methodName,
            String returnType,
            List<String> parameterNames,
            List<String> parameterTypes
    ) {}
}
