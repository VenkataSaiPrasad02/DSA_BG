package com.dsabg.customroom.dto.request;

public record BattleParticipantRequest(
        String userId,
        String displayName,
        String team
) {
}
