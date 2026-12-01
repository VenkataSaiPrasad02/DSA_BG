package com.dsabg.battleservice.events;



import com.dsabg.battleservice.dto.response.PlayerMvpResponse;
import com.dsabg.battleservice.enums.Team;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class BattleResultEvent {

    private Long battleId;
    private Team winningTeam;

    private Integer teamASolved;
    private Integer teamBSolved;

    private Object mvp;

    private LocalDateTime endedAt;
}
