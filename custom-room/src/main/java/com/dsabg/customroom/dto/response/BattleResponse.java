package com.dsabg.customroom.dto.response;

public record BattleResponse(
        Long battleId,
        Long roomId,
        Integer battleNumber,
        Integer totalProblems,
        String status,
        String startedAt
) {
}
