package com.dsabg.dsabgjudgeservice.dto.response;

import com.dsabg.dsabgjudgeservice.dto.request.ExecutionMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeExecutionResponse {

    private ExecutionMode executionMode;
    private String verdict;
    private int passedTestCases;
    private int totalTestCases;
    private double executionTime;
    private int memory;
    private List<TestCaseResult> testCaseResults;
}
