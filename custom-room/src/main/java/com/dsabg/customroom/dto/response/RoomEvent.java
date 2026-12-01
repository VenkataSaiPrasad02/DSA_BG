package com.dsabg.customroom.dto.response;

public record RoomEvent(
        Long roomCode,
        String eventType,
        String userId,
        String message,
        String battleId
) {
    public RoomEvent(
            Long roomCode,
            String eventType,
            String userId,
            String message
    ) {
        this(roomCode, eventType, userId, message, null);
    }
}
