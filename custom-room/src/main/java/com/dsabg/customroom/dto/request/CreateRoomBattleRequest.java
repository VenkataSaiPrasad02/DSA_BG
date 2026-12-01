package com.dsabg.customroom.dto.request;

import com.dsabg.customroom.entity.enums.Difficulty;

import java.util.List;

public record CreateRoomBattleRequest(
        Long roomId,
        List<String> categories,
        Difficulty difficulty,
        Integer numberOfProblems,
        List<BattleParticipantRequest> participants
) {
}
