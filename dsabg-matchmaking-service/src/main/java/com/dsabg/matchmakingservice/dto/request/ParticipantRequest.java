package com.dsabg.matchmakingservice.dto.request;

public record ParticipantRequest(
        String userId,
        String displayName,
        String team
) {
}