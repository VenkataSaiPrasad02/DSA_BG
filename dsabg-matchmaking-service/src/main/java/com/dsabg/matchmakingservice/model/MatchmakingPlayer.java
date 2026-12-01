package com.dsabg.matchmakingservice.model;

import java.time.Instant;

public record MatchmakingPlayer(
        String userId,
        int level,
        Instant queuedAt
) {
}