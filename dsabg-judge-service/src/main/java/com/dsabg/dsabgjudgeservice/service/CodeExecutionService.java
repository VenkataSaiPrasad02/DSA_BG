package com.dsabg.dsabgjudgeservice.service;

import com.dsabg.dsabgjudgeservice.client.BattleServiceClient;
import com.dsabg.dsabgjudgeservice.client.ProblemServiceClient;
import com.dsabg.dsabgjudgeservice.dto.request.AcceptedSubmissionRequest;
import com.dsabg.dsabgjudgeservice.dto.request.ExecutionMode;
import com.dsabg.dsabgjudgeservice.dto.response.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CodeExecutionService {

    private final ProblemServiceClient problemServiceClient;
    private final BattleServiceClient battleServiceClient;
    private final JavaWrapperGenerator javaWrapperGenerator;
    private final Judge0Service judge0Service;
    private final ObjectMapper objectMapper;

    public CodeExecutionResponse execute(
            Long problemId,
            String language,
            String sourceCode,
            ExecutionMode executionMode
    ) {
        return execute(problemId, language, sourceCode, executionMode, null, null);
    }

    public CodeExecutionResponse execute(
            Long problemId,
            String language,
            String sourceCode,
            ExecutionMode executionMode,
            Long battleId,
            String userId
    ) {
        long totalStart = System.currentTimeMillis();
        // Default to SUBMIT if not specified
        if (executionMode == null) {
            executionMode = ExecutionMode.SUBMIT;
        }

        // 1. Fetch language config
        long t0 = System.currentTimeMillis();
        ProblemLanguageConfigResponse config = problemServiceClient.getLanguageConfig(problemId, language);
        long t1 = System.currentTimeMillis();
        log.info("[PERF] problemId={} fetchConfig={}ms", problemId, t1 - t0);

        long t2 = System.currentTimeMillis();
        String judgeLanguage = (language != null && !language.isBlank())
                ? language
                : config.getLanguage();
        int languageId = judge0Service.resolveLanguageId(judgeLanguage);
        long t3 = System.currentTimeMillis();
        log.info("[PERF] problemId={} resolveLanguageId={}ms", problemId, t3 - t2);

        // 2. Fetch test cases based on execution mode
        long t4 = System.currentTimeMillis();
        String modeParam = executionMode.name();
        List<TestCaseResponse> testCases = problemServiceClient.getTestCases(problemId, modeParam);
        long t5 = System.currentTimeMillis();
        log.info("[PERF] problemId={} fetchTestCases={}ms (count={})", problemId, t5 - t4,
                testCases != null ? testCases.size() : 0);

        if (testCases == null || testCases.isEmpty()) {
            throw new IllegalStateException("No test cases found for problem: " + problemId);
        }

        // 3. Execute all test cases using batched execution (single Judge0 submission)
        long t6 = System.currentTimeMillis();
        List<TestCaseResult> testCaseResults = executeAllTestCases(
                testCases, sourceCode, config, javaWrapperGenerator, judge0Service, languageId);
        long t7 = System.currentTimeMillis();
        log.info("[PERF] problemId={} executeAllTestCases={}ms", problemId, t7 - t6);

        // 4. Calculate aggregates
        int passedCount = 0;
        double totalExecutionTime = 0.0;
        int maxMemory = 0;
        boolean hasCompilationError = false;
        boolean hasRuntimeError = false;
        boolean hasTimeLimitExceeded = false;

        for (TestCaseResult result : testCaseResults) {
            if (result.isPassed()) {
                passedCount++;
            }
            totalExecutionTime += result.getExecutionTime();
            maxMemory = Math.max(maxMemory, result.getMemory());
            if ("Compilation Error".equals(result.getStatus())) {
                hasCompilationError = true;
            }
            if ("Runtime Error".equals(result.getStatus())) {
                hasRuntimeError = true;
            }
            if ("Time Limit Exceeded".equals(result.getStatus())) {
                hasTimeLimitExceeded = true;
            }
        }

        // 5. Determine overall verdict
        String verdict;
        if (hasCompilationError) {
            verdict = "Compilation Error";
        } else if (hasTimeLimitExceeded) {
            verdict = "Time Limit Exceeded";
        } else if (hasRuntimeError) {
            verdict = "Runtime Error";
        } else if (passedCount == testCases.size()) {
            verdict = "Accepted";
        } else {
            verdict = "Wrong Answer";
        }

        if (executionMode == ExecutionMode.SUBMIT
                && "Accepted".equals(verdict)
                && battleId != null) {
            if (userId == null || userId.isBlank()) {
                throw new IllegalArgumentException(
                        "Authenticated user identity is required for battle submissions"
                );
            }
            battleServiceClient.markProblemSolved(new AcceptedSubmissionRequest(
                    battleId,
                    problemId,
                    userId,
                    UUID.randomUUID().toString()
            ));
        }

        // 6. For SUBMIT mode, hide hidden test case details
        if (executionMode == ExecutionMode.SUBMIT) {
            for (TestCaseResult result : testCaseResults) {
                for (TestCaseResponse tc : testCases) {
                    if (tc.getTestCaseId().equals(result.getTestCaseId())) {
                        Boolean isHidden = tc.getIsHidden();
                        if (isHidden != null && isHidden) {
                            result.setInputData(null);
                            result.setExpectedOutput(null);
                            result.setActualOutput(null);
                        }
                        break;
                    }
                }
            }
        }

        long totalEnd = System.currentTimeMillis();
        log.info("[PERF] problemId={} totalExecution={}ms (verdict={}, passed={}/{})",
                problemId, totalEnd - totalStart, verdict, passedCount, testCases.size());

        // 7. Build and return response
        return CodeExecutionResponse.builder()
                .executionMode(executionMode)
                .verdict(verdict)
                .passedTestCases(passedCount)
                .totalTestCases(testCases.size())
                .executionTime(totalExecutionTime)
                .memory(maxMemory)
                .testCaseResults(testCaseResults)
                .build();
    }

    /**
     * Execute all test cases using a single batched Judge0 submission.
     * This eliminates redundant Java compilation for each test case.
     */
    private List<TestCaseResult> executeAllTestCases(
            List<TestCaseResponse> testCases,
            String sourceCode,
            ProblemLanguageConfigResponse config,
            JavaWrapperGenerator wrapperGenerator,
            Judge0Service judge0Service,
            int languageId
    ) {
        List<TestCaseResult> results = new ArrayList<>();

        // Try batched execution first
        try {
            long wrapStart = System.currentTimeMillis();
            String batchedWrapper = wrapperGenerator.generateForAllTestCases(
                    sourceCode, config, testCases);
            long wrapEnd = System.currentTimeMillis();
            log.info("[PERF] generateBatchedWrapper={}ms", wrapEnd - wrapStart);

            log.info("[PERF] judge0ExecutionStrategy=batched testCaseCount={} judge0Submissions=1",
                    testCases.size());
            long judge0Start = System.currentTimeMillis();
            Judge0SubmissionResponse batchedResult = judge0Service.execute(
                    batchedWrapper, languageId, "", config.getTimeLimit(), config.getMemoryLimit());
            long judge0End = System.currentTimeMillis();
            log.info("[PERF] judge0Execute={}ms", judge0End - judge0Start);

            // Check for compilation error
            if (isCompilationError(batchedResult)) {
                String compileMsg = batchedResult.getCompileOutput() != null
                        ? batchedResult.getCompileOutput()
                        : "Compilation failed";
                return buildCompilationResults(testCases, compileMsg);
            }

            // Check for runtime error in the batched execution
            if (isRuntimeError(batchedResult)) {
                // If the entire batch failed, fall back to individual execution
                log.warn("[PERF] Batched execution failed with runtime error, falling back to individual execution");
                return executeTestCasesIndividually(
                        testCases, sourceCode, config, wrapperGenerator, judge0Service, languageId);
            }

            // Parse batched output
            long parseStart = System.currentTimeMillis();
            String stdout = batchedResult.getStdout() != null ? batchedResult.getStdout().trim() : "";
            results = parseBatchedOutput(stdout, testCases, batchedResult);
            long parseEnd = System.currentTimeMillis();
            log.info("[PERF] parseBatchedOutput={}ms", parseEnd - parseStart);

            // If parsing succeeded, return results
            if (results.size() == testCases.size()) {
                return results;
            }
        } catch (Exception e) {
            log.warn("[PERF] Batched execution failed, falling back to individual execution: {}", e.getMessage());
        }

        // Fallback: execute test cases individually
        return executeTestCasesIndividually(
                testCases, sourceCode, config, wrapperGenerator, judge0Service, languageId);
    }

    /**
     * Fallback: execute test cases one by one (original behavior).
     */
    private List<TestCaseResult> executeTestCasesIndividually(
            List<TestCaseResponse> testCases,
            String sourceCode,
            ProblemLanguageConfigResponse config,
            JavaWrapperGenerator wrapperGenerator,
            Judge0Service judge0Service,
            int languageId
    ) {
        List<TestCaseResult> results = new ArrayList<>();
        log.warn("[PERF] judge0ExecutionStrategy=individual testCaseCount={} judge0Submissions={}",
                testCases.size(), testCases.size());
        for (TestCaseResponse testCase : testCases) {
            long tcStart = System.currentTimeMillis();
            TestCaseResult result = executeTestCase(
                    testCase, sourceCode, config, wrapperGenerator, judge0Service, languageId);
            long tcEnd = System.currentTimeMillis();
            log.info("[PERF] executeTestCase={}ms (id={})", tcEnd - tcStart, testCase.getTestCaseId());
            results.add(result);
        }
        return results;
    }

    private TestCaseResult executeTestCase(
            TestCaseResponse testCase,
            String sourceCode,
            ProblemLanguageConfigResponse config,
            JavaWrapperGenerator wrapperGenerator,
            Judge0Service judge0Service,
            int languageId
    ) {
        TestCaseResult.TestCaseResultBuilder resultBuilder = TestCaseResult.builder()
                .testCaseId(testCase.getTestCaseId())
                .inputData(testCase.getInputData())
                .passed(false)
                .executionTime(0.0)
                .memory(0);

        try {
            String wrapper = wrapperGenerator.generateForTestCase(
                    sourceCode, config, testCase);

            Judge0SubmissionResponse judge0Result = judge0Service.execute(
                    wrapper, languageId, "", config.getTimeLimit(), config.getMemoryLimit());

            double execTime = judge0Result.getTime() != null ? judge0Result.getTime() : 0.0;
            resultBuilder.executionTime(execTime);
            resultBuilder.memory(judge0Result.getMemory() != null ? judge0Result.getMemory() : 0);

            if (isCompilationError(judge0Result)) {
                String compileMsg = judge0Result.getCompileOutput() != null
                        ? judge0Result.getCompileOutput()
                        : "Compilation failed";
                resultBuilder.status("Compilation Error");
                resultBuilder.actualOutput(compileMsg);
                resultBuilder.expectedOutput(testCase.getExpectedOutput());
                return resultBuilder.build();
            }

            // Check for runtime errors
            if (isRuntimeError(judge0Result)) {
                String errorMsg = judge0Result.getStderr() != null
                        ? judge0Result.getStderr()
                        : "Runtime Error";
                resultBuilder.status("Runtime Error");
                resultBuilder.actualOutput(errorMsg);
                resultBuilder.expectedOutput(testCase.getExpectedOutput());
                return resultBuilder.build();
            }

            if (isTimeLimitExceeded(judge0Result)) {
                resultBuilder.status("Time Limit Exceeded");
                resultBuilder.actualOutput(null);
                resultBuilder.expectedOutput(testCase.getExpectedOutput());
                return resultBuilder.build();
            }

            // Get actual output
            String actualOutput = judge0Result.getStdout() == null
                    ? "" : judge0Result.getStdout().trim();
            String expectedOutput = testCase.getExpectedOutput() == null
                    ? "" : testCase.getExpectedOutput().trim();

            resultBuilder.actualOutput(actualOutput);
            resultBuilder.expectedOutput(expectedOutput);

            // Compare outputs
            boolean passed = outputsMatch(expectedOutput, actualOutput);
            resultBuilder.passed(passed);

            if (passed) {
                resultBuilder.status("Accepted");
            } else {
                resultBuilder.status("Wrong Answer");
            }

        } catch (Exception e) {
            log.error("Error executing test case {}: {}", testCase.getTestCaseId(), e.getMessage(), e);
            resultBuilder.status("Error");
            resultBuilder.actualOutput("Execution error: " + e.getMessage());
            resultBuilder.expectedOutput(testCase.getExpectedOutput());
        }

        return resultBuilder.build();
    }

    private boolean outputsMatch(String expected, String actual) {
        String normalizedExpected = expected == null ? "" : expected.trim();
        String normalizedActual = actual == null ? "" : actual.trim();

        if (normalizedExpected.equals(normalizedActual)) {
            return true;
        }

        JsonNode expectedJson = tryParseJson(normalizedExpected);
        JsonNode actualJson = tryParseJson(normalizedActual);

        // Both are JSON — compare structurally with numeric coercion.
        if (expectedJson != null && actualJson != null) {
            return jsonNodesMatch(expectedJson, actualJson);
        }

        // Actual is JSON but expected is plain text (e.g. expected "()" vs actual "\"()\"").
        if (actualJson != null && actualJson.isTextual()) {
            return normalizedExpected.equals(actualJson.asText());
        }

        // Expected is JSON but actual is plain text.
        if (expectedJson != null && expectedJson.isTextual()) {
            return normalizedActual.equals(expectedJson.asText());
        }

        return normalizedExpected.equals(normalizedActual);
    }

    private JsonNode tryParseJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(value);
            return node == null || node.isMissingNode() ? null : node;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private boolean jsonNodesMatch(JsonNode expected, JsonNode actual) {
        // Direct equality check
        if (expected.equals(actual)) {
            return true;
        }

        // Textual comparison
        if (expected.isTextual() && actual.isTextual()) {
            return expected.asText().trim().equals(actual.asText().trim());
        }

        // Numeric coercion: compare numbers even if types differ (int vs float)
        if (expected.isNumber() && actual.isNumber()) {
            try {
                double expVal = expected.decimalValue().doubleValue();
                double actVal = actual.decimalValue().doubleValue();
                return Double.compare(expVal, actVal) == 0;
            } catch (ArithmeticException e) {
                return expected.decimalValue().equals(actual.decimalValue());
            }
        }

        // Array comparison (order-sensitive)
        if (expected.isArray() && actual.isArray()) {
            if (expected.size() != actual.size()) {
                return false;
            }
            for (int i = 0; i < expected.size(); i++) {
                if (!jsonNodesMatch(expected.get(i), actual.get(i))) {
                    return false;
                }
            }
            return true;
        }

        // Object comparison
        if (expected.isObject() && actual.isObject()) {
            if (expected.size() != actual.size()) {
                return false;
            }
            var fieldNames = expected.fieldNames();
            while (fieldNames.hasNext()) {
                String fieldName = fieldNames.next();
                JsonNode expectedField = expected.get(fieldName);
                JsonNode actualField = actual.get(fieldName);
                if (actualField == null || !jsonNodesMatch(expectedField, actualField)) {
                    return false;
                }
            }
            return true;
        }

        // Boolean comparison
        if (expected.isBoolean() && actual.isBoolean()) {
            return expected.booleanValue() == actual.booleanValue();
        }

        // Null comparison (accept a legacy textual "null" as null)
        if (expected.isNull() && actual.isNull()) {
            return true;
        }
        if (expected.isNull() && actual.isTextual() && "null".equals(actual.asText())) {
            return true;
        }
        if (actual.isNull() && expected.isTextual() && "null".equals(expected.asText())) {
            return true;
        }

        return false;
    }

    private boolean isCompilationError(Judge0SubmissionResponse result) {
        if (result.getStatus() == null) return false;
        Integer id = result.getStatus().getId();
        String desc = result.getStatus().getDescription();
        return (id != null && id == 6) || "Compilation Error".equalsIgnoreCase(desc);
    }

    private boolean isRuntimeError(Judge0SubmissionResponse result) {
        if (result.getStatus() == null) return false;
        Integer id = result.getStatus().getId();
        String desc = result.getStatus().getDescription();
        return (id != null && id >= 7 && id <= 14)
                || "Runtime Error".equalsIgnoreCase(desc)
                || (desc != null && desc.toLowerCase().contains("runtime error"));
    }

    private boolean isTimeLimitExceeded(Judge0SubmissionResponse result) {
        if (result.getStatus() == null) return false;
        Integer id = result.getStatus().getId();
        String desc = result.getStatus().getDescription();
        return (id != null && id == 5)
                || "Time Limit Exceeded".equalsIgnoreCase(desc);
    }

    private List<TestCaseResult> buildCompilationResults(
            List<TestCaseResponse> testCases, String compileError) {
        List<TestCaseResult> results = new ArrayList<>();
        for (TestCaseResponse testCase : testCases) {
            results.add(TestCaseResult.builder()
                    .testCaseId(testCase.getTestCaseId())
                    .inputData(testCase.getInputData())
                    .expectedOutput(testCase.getExpectedOutput())
                    .passed(false)
                    .status("Compilation Error")
                    .actualOutput(compileError)
                    .build());
        }
        return results;
    }

    /**
     * Parse the batched output from Judge0.
     * Expected format: one JSON object per line, each containing:
     * {"output": "...", "error": "...", "time": 0.001, "memory": 12345}
     */
    private List<TestCaseResult> parseBatchedOutput(
            String stdout,
            List<TestCaseResponse> testCases,
            Judge0SubmissionResponse judge0Result
    ) {
        List<TestCaseResult> results = new ArrayList<>();
        if (stdout == null || stdout.isBlank()) {
            return results;
        }

        List<String> markedLines = new ArrayList<>();
        List<String> allLines = new ArrayList<>();
        for (String rawLine : stdout.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            allLines.add(line);
            if (line.startsWith(JavaWrapperGenerator.RESULT_MARKER)) {
                markedLines.add(line.substring(JavaWrapperGenerator.RESULT_MARKER.length()).trim());
            }
        }

        // Prefer marker-prefixed result lines so user debug output is ignored.
        List<String> lines = markedLines.isEmpty() ? allLines : markedLines;
        if (lines.size() < testCases.size()) {
            // Not enough output: signal the caller to fall back to individual execution.
            return results;
        }

        for (int i = 0; i < testCases.size(); i++) {
            TestCaseResponse tc = testCases.get(i);
            TestCaseResult.TestCaseResultBuilder builder = TestCaseResult.builder()
                    .testCaseId(tc.getTestCaseId())
                    .inputData(tc.getInputData())
                    .passed(false)
                    .executionTime(0.0)
                    .memory(0);

            String line = lines.get(i);
            JsonNode resultNode;
            try {
                resultNode = objectMapper.readTree(line);
            } catch (Exception e) {
                return new ArrayList<>();
            }

            if (resultNode == null || !resultNode.has("output")) {
                return new ArrayList<>();
            }

            JsonNode outputNode = resultNode.get("output");
            String output = outputNode == null || outputNode.isNull()
                    ? "null"
                    : outputNode.toString();

            JsonNode errorNode = resultNode.get("error");
            String error = errorNode == null || errorNode.isNull()
                    ? null
                    : errorNode.asText();

            if (error != null && !error.isEmpty()) {
                builder.status("Runtime Error")
                        .actualOutput(error)
                        .expectedOutput(tc.getExpectedOutput());
            } else {
                builder.actualOutput(output);
                builder.expectedOutput(tc.getExpectedOutput());
                boolean passed = outputsMatch(tc.getExpectedOutput(), output);
                builder.passed(passed);
                builder.status(passed ? "Accepted" : "Wrong Answer");
            }

            if (resultNode.has("time") && resultNode.get("time").isNumber()) {
                builder.executionTime(resultNode.get("time").asDouble());
            }
            if (resultNode.has("memory") && resultNode.get("memory").isNumber()) {
                builder.memory(resultNode.get("memory").asInt());
            }

            results.add(builder.build());
        }

        return results;
    }
}
