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
 * Design problem execution strategy: handles test cases with the ops/vals format.
 *
 * <p>Operations are invoked reflectively. This is important because a design problem
 * exposes several methods with different signatures (some void, some returning values)
 * while the Problem Service only stores one method signature. Reflection keeps the
 * generated wrapper compilable and lets constructors accept arguments.</p>
 */
@Component
public class DesignProblemExecutionStrategy implements ExecutionStrategy {

    private final ObjectMapper objectMapper;
    private final TypeHandlerRegistry typeHandlerRegistry;

    public DesignProblemExecutionStrategy(ObjectMapper objectMapper, TypeHandlerRegistry typeHandlerRegistry) {
        this.objectMapper = objectMapper;
        this.typeHandlerRegistry = typeHandlerRegistry;
    }

    @Override
    public boolean canHandle(TestCaseResponse testCase) {
        try {
            JsonNode input = objectMapper.readTree(testCase.getInputData());
            return input.has("ops") && input.has("vals");
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String generateWrapper(String sourceCode, ProblemLanguageConfigResponse config, TestCaseResponse testCase) throws Exception {
        JsonNode input = objectMapper.readTree(testCase.getInputData());
        JsonNode ops = input.get("ops");
        JsonNode vals = input.get("vals");

        if (ops == null || vals == null || !ops.isArray() || !vals.isArray()) {
            throw new IllegalArgumentException("ops and vals must be arrays");
        }
        if (ops.size() != vals.size()) {
            throw new IllegalArgumentException("ops and vals must have the same length");
        }

        String className = config.getClassName();
        StringBuilder execution = new StringBuilder();
        execution.append("java.util.List<Object> results = new java.util.ArrayList<>();\n");

        if (ops.size() > 0) {
            execution.append(className).append(" obj = null;\n");

            int opIndex = 0;
            if (ops.get(0).asText().equals(className)) {
                String constructorArgs = buildReflectionArgs(vals.get(0), config);
                execution.append("Object[] ctorArgs = new Object[]{")
                        .append(constructorArgs).append("};\n");
                execution.append("obj = (").append(className).append(") findConstructor(")
                        .append(className).append(".class, ctorArgs.length).newInstance(ctorArgs);\n");
                execution.append("results.add(null);\n");
                opIndex = 1;
            } else {
                execution.append("obj = (").append(className).append(") findConstructor(")
                        .append(className).append(".class, 0).newInstance();\n");
            }

            for (int i = opIndex; i < ops.size(); i++) {
                String op = ops.get(i).asText();
                String argsCode = buildReflectionArgs(vals.get(i), config);
                execution.append("Object[] args").append(i).append(" = new Object[]{")
                        .append(argsCode).append("};\n");
                execution.append("results.add(invokeMethod(obj, ")
                        .append(quoteJavaString(op)).append(", args").append(i)
                        .append("));\n");
            }
        }

        execution.append("System.out.println(format(results));\n");

        StringBuilder helpers = new StringBuilder();
        if (needsType(config, "ListNode")) {
            helpers.append(WrapperTemplate.buildListNode());
            helpers.append(WrapperTemplate.formatListNode());
        }
        if (needsType(config, "TreeNode")) {
            helpers.append(WrapperTemplate.buildTreeNode());
            helpers.append(WrapperTemplate.formatTreeNode());
        }
        helpers.append(WrapperTemplate.designHelpers());

        return WrapperTemplate.buildMinimal(sourceCode, execution.toString(), helpers.toString());
    }

    private boolean needsType(ProblemLanguageConfigResponse config, String typeName) {
        if (config.getReturnType() != null && config.getReturnType().contains(typeName)) {
            return true;
        }
        if (config.getParameterTypes() != null && config.getParameterTypes().contains(typeName)) {
            return true;
        }
        return false;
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

    private List<String> readTypes(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String quoteJavaString(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }
}
