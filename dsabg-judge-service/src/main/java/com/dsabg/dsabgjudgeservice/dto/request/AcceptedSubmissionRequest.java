package com.dsabg.dsabgjudgeservice.dto.request;

public record AcceptedSubmissionRequest(
        Long battleId,
        Long problemId,
        String userId,
        String submissionId
) {
}
