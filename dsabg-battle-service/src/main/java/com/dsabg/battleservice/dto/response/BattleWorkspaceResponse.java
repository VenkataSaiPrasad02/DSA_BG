package com.dsabg.battleservice.dto.response;

import java.util.List;

public record BattleWorkspaceResponse(
        Long battleId,
        Integer totalProblems,
        List<BattleProblemResponse> problems
) {
}
