package com.dsabg.matchmakingservice.dto.response;

public record MatchmakingResponse(
        String status,
        String message,
        BattleResponse battle
) {
}
