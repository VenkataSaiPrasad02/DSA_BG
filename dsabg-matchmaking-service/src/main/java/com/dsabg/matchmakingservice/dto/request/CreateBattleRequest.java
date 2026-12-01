package com.dsabg.matchmakingservice.dto.request;

import java.util.List;

public record CreateBattleRequest(
        Long roomId,
        List<Long> categoryIds,
        String difficulty,
        Integer numberOfProblems,
        List<ParticipantRequest> participants
) {
}