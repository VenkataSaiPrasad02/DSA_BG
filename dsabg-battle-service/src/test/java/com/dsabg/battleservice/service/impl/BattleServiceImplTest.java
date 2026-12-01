package com.dsabg.battleservice.service.impl;

import com.dsabg.battleservice.client.ProblemServiceClient;
import com.dsabg.battleservice.dto.response.BattleResultResponse;
import com.dsabg.battleservice.entity.Battle;
import com.dsabg.battleservice.entity.BattleParticipant;
import com.dsabg.battleservice.entity.BattleProblem;
import com.dsabg.battleservice.entity.BattleProblemProgress;
import com.dsabg.battleservice.enums.BattleStatus;
import com.dsabg.battleservice.enums.ProblemProgressStatus;
import com.dsabg.battleservice.enums.Team;
import com.dsabg.battleservice.repository.BattleParticipantRepository;
import com.dsabg.battleservice.repository.BattleProblemProgressRepository;
import com.dsabg.battleservice.repository.BattleProblemRepository;
import com.dsabg.battleservice.repository.BattleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BattleServiceImplTest {

    @Mock
    private BattleRepository battleRepository;

    @Mock
    private BattleProblemRepository battleProblemRepository;

    @Mock
    private BattleProblemProgressRepository progressRepository;

    @Mock
    private BattleParticipantRepository participantRepository;

    @Mock
    private ProblemServiceClient problemServiceClient;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private BattleServiceImpl battleService;

    @BeforeEach
    void setUp() {
        battleService = new BattleServiceImpl(
                battleRepository,
                battleProblemRepository,
                progressRepository,
                participantRepository,
                problemServiceClient,
                messagingTemplate
        );
    }

    @Test
    void getBattleResultsHandlesMissingStartedAt() {
        Battle battle = new Battle();
        battle.setBattleId(3L);
        battle.setRoomId(7L);
        battle.setBattleNumber(1);
        battle.setStatus(BattleStatus.IN_BATTLE);
        battle.setTotalProblems(2);
        battle.setCreatedAt(LocalDateTime.of(2026, 11, 4, 15, 0));
        battle.setStartedAt(null);

        BattleProblem problem = new BattleProblem();
        problem.setId(10L);
        problem.setBattle(battle);
        problem.setProblemId(100L);
        problem.setSequenceNumber(1);

        BattleProblemProgress progress = new BattleProblemProgress();
        progress.setId(11L);
        progress.setBattleProblem(problem);
        progress.setTeam(Team.A);
        progress.setStatus(ProblemProgressStatus.SOLVED);
        progress.setSolvedBy("user-1");
        progress.setSolvedAt(LocalDateTime.of(2026, 11, 4, 15, 5));

        BattleParticipant participant = new BattleParticipant();
        participant.setId(12L);
        participant.setBattle(battle);
        participant.setUserId("user-1");
        participant.setDisplayName("Player One");
        participant.setTeam(Team.A);
        participant.setJoinedAt(LocalDateTime.of(2026, 11, 4, 14, 55));

        when(battleRepository.findById(3L)).thenReturn(Optional.of(battle));
        when(progressRepository.findByBattleProblemBattleBattleIdAndTeam(3L, Team.A))
                .thenReturn(List.of(progress));
        when(progressRepository.findByBattleProblemBattleBattleIdAndTeam(3L, Team.B))
                .thenReturn(List.of());
        when(participantRepository.findByBattleBattleIdAndTeam(3L, Team.A))
                .thenReturn(List.of(participant));
        when(participantRepository.findByBattleBattleIdAndTeam(3L, Team.B))
                .thenReturn(List.of());

        BattleResultResponse response = battleService.getBattleResults(3L);

        assertNotNull(response);
        assertEquals(1, response.teamResults().getFirst().solvedProblems());
        assertEquals(1, response.teamResults().getFirst().solvedProblemIds().size());
        assertEquals("Player One", response.teamResults().getFirst().mvp().displayName());
    }
}
