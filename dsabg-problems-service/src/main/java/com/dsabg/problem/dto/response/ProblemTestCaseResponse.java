
package com.dsabg.problem.dto.response;

public record ProblemTestCaseResponse(
        Long testCaseId,
        String inputData,
        String expectedOutput,
        Boolean isHidden,
        Boolean isPublic,
        Boolean isActive,
        Integer displayOrder
) {}
