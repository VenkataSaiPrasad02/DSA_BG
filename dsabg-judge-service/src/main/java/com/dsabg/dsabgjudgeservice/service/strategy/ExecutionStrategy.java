package com.dsabg.dsabgjudgeservice.service.strategy;

import com.dsabg.dsabgjudgeservice.dto.response.ProblemLanguageConfigResponse;
import com.dsabg.dsabgjudgeservice.dto.response.TestCaseResponse;

/**
 * Strategy interface for generating Java wrapper code for different execution modes.
 */
public interface ExecutionStrategy {

    /**
     * Check if this strategy can handle the given test case input.
     */
    boolean canHandle(TestCaseResponse testCase);

    /**
     * Generate the Java wrapper code for executing a test case.
     *
     * @param sourceCode the user's submitted source code
     * @param config the problem language configuration
     * @param testCase the test case to execute
     * @return the complete wrapper source code ready for Judge0
     */
    String generateWrapper(String sourceCode, ProblemLanguageConfigResponse config, TestCaseResponse testCase) throws Exception;
}
