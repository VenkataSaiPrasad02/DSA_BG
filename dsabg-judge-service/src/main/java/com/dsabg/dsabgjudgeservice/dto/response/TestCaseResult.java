package com.dsabg.dsabgjudgeservice.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestCaseResult {

    private Long testCaseId;
    private boolean passed;
    private String inputData;
    private String expectedOutput;
    private String actualOutput;
    private String status;
    private double executionTime;
    private int memory;
}
