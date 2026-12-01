package com.dsabg.matchmakingservice.dto.response;

public record FriendListProfileResponse(
        String userId,
        String displayName,
        String avatarUrl
) {
}
