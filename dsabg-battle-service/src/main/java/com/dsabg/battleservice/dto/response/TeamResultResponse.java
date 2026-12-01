package com.dsabg.battleservice.dto.response;

import com.dsabg.battleservice.enums.Team;

import java.util.List;

public record TeamResultResponse(
        Team team,
        Integer totalProblems,
        Integer solvedProblems,
        List<Long> solvedProblemIds,
        Long completionTimeMillis,
        PlayerMvpResponse mvp
) {}