package com.dsabg.dsabgjudgeservice.controller;

import com.dsabg.dsabgjudgeservice.client.ProblemServiceClient;
import com.dsabg.dsabgjudgeservice.dto.request.CodeSubmissionRequest;
import com.dsabg.dsabgjudgeservice.dto.request.ExecutionMode;
import com.dsabg.dsabgjudgeservice.dto.response.CodeExecutionResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;
import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.service.CodeExecutionService;
import com.dsabg.dsabgjudgeservice.service.JavaWrapperGenerator;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/judge")
@RequiredArgsConstructor
public class JudgeTestController {

    private final ProblemServiceClient problemServiceClient;
    private final JavaWrapperGenerator javaWrapperGenerator;
    private final CodeExecutionService codeExecutionService;

    /**
     * RUN mode: Execute only public test cases.
     */
    @PostMapping("/run")
    public ResponseEntity<CodeExecutionResponse> runCode(
            @Valid @RequestBody CodeSubmissionRequest request) {

        CodeExecutionResponse response = codeExecutionService.execute(
                request.getProblemId(),
                request.getLanguage(),
                request.getSourceCode(),
                ExecutionMode.RUN
        );
        return ResponseEntity.ok(response);
    }

    /**
     * SUBMIT mode: Execute all active test cases including hidden ones.
     */
    @PostMapping("/submit")
    public ResponseEntity<CodeExecutionResponse> submitCode(
            @Valid @RequestBody CodeSubmissionRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {

        if (request.getBattleId() != null
                && (userId == null || userId.isBlank())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user identity is required for battle submissions"
            );
        }

        CodeExecutionResponse response = codeExecutionService.execute(
                request.getProblemId(),
                request.getLanguage(),
                request.getSourceCode(),
                ExecutionMode.SUBMIT,
                request.getBattleId(),
                userId
        );
        return ResponseEntity.ok(response);
    }

    /**
     * Legacy endpoint for wrapper generation (kept for backward compatibility).
     */
    @PostMapping("/test/{problemId}/generate/{language}")
    public String generate(
            @PathVariable Long problemId,
            @PathVariable String language,
            @RequestBody String sourceCode) throws Exception {

        ProblemLanguageConfigResponse config =
                problemServiceClient.getLanguageConfig(problemId, language);

        List<TestCaseResponse> testCases =
                problemServiceClient.getTestCases(problemId, "RUN");

        if (testCases.isEmpty()) {
            throw new IllegalStateException("No test cases found");
        }

        return javaWrapperGenerator.generate(
                sourceCode,
                config,
                testCases
        );
    }

    /**
     * Get test cases for a problem.
     */
    @GetMapping("/test/{problemId}/test-cases")
    public List<TestCaseResponse> getTestCases(
            @PathVariable Long problemId,
            @RequestParam(defaultValue = "SUBMIT") String executionMode) {

        List<TestCaseResponse> testCases =
                problemServiceClient.getTestCases(problemId, executionMode);
        for (TestCaseResponse testCase : testCases) {
            if (Boolean.TRUE.equals(testCase.getIsHidden())) {
                testCase.setInputData(null);
                testCase.setExpectedOutput(null);
            }
        }
        return testCases;
    }
}