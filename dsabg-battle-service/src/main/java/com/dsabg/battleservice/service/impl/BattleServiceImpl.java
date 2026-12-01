
package com.dsabg.battleservice.service.impl;

import com.dsabg.battleservice.client.ProblemServiceClient;
import com.dsabg.battleservice.dto.request.CreateBattleRequest;
import com.dsabg.battleservice.dto.request.CreateRoomBattleRequest;
import com.dsabg.battleservice.dto.request.ParticipantRequest;
import com.dsabg.battleservice.dto.response.*;
import com.dsabg.battleservice.entity.*;
import com.dsabg.battleservice.enums.*;
import com.dsabg.battleservice.events.BattleResultEvent;
import com.dsabg.battleservice.repository.*;
import com.dsabg.battleservice.service.BattleService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BattleServiceImpl implements BattleService {

    private final BattleRepository battleRepository;
    private final BattleProblemRepository battleProblemRepository;
    private final BattleProblemProgressRepository progressRepository;
    private final BattleParticipantRepository participantRepository;
    private final ProblemServiceClient problemServiceClient;
    private final SimpMessagingTemplate messagingTemplate;

    @Override
    @Transactional
    public BattleResponse createBattle(CreateBattleRequest request) {
        List<Long> eligibleProblemIds =
                problemServiceClient.getEligibleProblemIds(
                        request.categoryIds(),
                        request.difficulty().name()
                );

        return createBattle(
                request.roomId(),
                eligibleProblemIds,
                request.difficulty(),
                request.numberOfProblems(),
                request.participants()
        );
    }

    @Override
    @Transactional
    public BattleResponse createRoomBattle(CreateRoomBattleRequest request) {
        Optional<Battle> activeBattle = battleRepository
                .findFirstByRoomIdAndStatusOrderByBattleNumberDesc(
                        request.roomId(),
                        BattleStatus.IN_BATTLE
                );
        if (activeBattle.isPresent()) {
            return toBattleResponse(activeBattle.get());
        }

        List<Long> eligibleProblemIds =
                problemServiceClient.getEligibleProblemIdsByCategories(
                        request.categories(),
                        request.difficulty().name()
                );

        return createBattle(
                request.roomId(),
                eligibleProblemIds,
                request.difficulty(),
                request.numberOfProblems(),
                request.participants()
        );
    }

    private BattleResponse createBattle(
            Long roomId,
            List<Long> eligibleProblemIds,
            Difficulty difficulty,
            Integer numberOfProblems,
            List<ParticipantRequest> participants
    ) {
        if (eligibleProblemIds.size() < numberOfProblems) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Not enough eligible problems available"
            );
        }

        // 3. Randomly select problems
        List<Long> selectedProblemIds =
                new ArrayList<>(eligibleProblemIds);

        Collections.shuffle(selectedProblemIds);

        List<Long> allocatedProblemIds = new ArrayList<>(
                selectedProblemIds.subList(0, numberOfProblems)
        );

        long uniqueUsers = participants
                .stream()
                .map(ParticipantRequest::userId)
                .distinct()
                .count();

        if (uniqueUsers != participants.size()) {
            throw new IllegalArgumentException(
                    "Duplicate participants found"
            );
        }

        // 5. Generate battle number
        Integer battleNumber = 1;

        if (roomId != null) {
            battleNumber = battleRepository
                    .findFirstByRoomIdOrderByBattleNumberDesc(roomId)
                    .map(battle -> battle.getBattleNumber() + 1)
                    .orElse(1);
        }

        // 6. Create battle
        LocalDateTime now = LocalDateTime.now();

        Battle battle = Battle.builder()
                .roomId(roomId)
                .battleNumber(battleNumber)
                .status(BattleStatus.IN_BATTLE)
                .totalProblems(numberOfProblems)
                .createdAt(now)
                .startedAt(now)
                .build();

        battleRepository.save(battle);

        // 7. Save participants
        List<BattleParticipant> battleParticipants =
                participants.stream()
                        .map(participant -> BattleParticipant.builder()
                                .battle(battle)
                                .userId(participant.userId())
                                .displayName(participant.displayName())
                                .team(participant.team())
                                .joinedAt(now)
                                .build())
                        .toList();

        participantRepository.saveAll(battleParticipants);

        // 8. Save allocated problems
        List<BattleProblem> battleProblems = new ArrayList<>();

        for (int i = 0; i < allocatedProblemIds.size(); i++) {

            BattleProblem battleProblem = BattleProblem.builder()
                    .battle(battle)
                    .problemId(allocatedProblemIds.get(i))
                    .sequenceNumber(i + 1)
                    .build();

            battleProblems.add(battleProblem);
        }

        battleProblemRepository.saveAll(battleProblems);

        // 9. Create initial progress for both teams
        List<BattleProblemProgress> progressRecords = new ArrayList<>();

        for (BattleProblem battleProblem : battleProblems) {

            for (Team team : Team.values()) {

                progressRecords.add(
                        BattleProblemProgress.builder()
                                .battleProblem(battleProblem)
                                .team(team)
                                .status(ProblemProgressStatus.PENDING)
                                .build()
                );
            }
        }

        progressRepository.saveAll(progressRecords);

        // 10. Return response
        return toBattleResponse(battle);
    }

    private BattleResponse toBattleResponse(Battle battle) {
        return new BattleResponse(
                battle.getBattleId(),
                battle.getRoomId(),
                battle.getBattleNumber(),
                battle.getTotalProblems(),
                battle.getStatus().name(),
                battle.getStartedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public BattleWorkspaceResponse getCurrentBattle(Long roomId) {
        Battle battle = battleRepository.findFirstByRoomIdOrderByBattleNumberDesc(roomId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Battle not found for room"
                ));
        List<BattleProblemResponse> problems = battleProblemRepository
                .findByBattleBattleIdOrderBySequenceNumberAsc(battle.getBattleId())
                .stream()
                .map(problem -> new BattleProblemResponse(
                        problem.getProblemId(),
                        problem.getSequenceNumber()
                ))
                .toList();
        return new BattleWorkspaceResponse(
                battle.getBattleId(),
                battle.getTotalProblems(),
                problems
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleProblemResponse> getBattleProblems(Long battleId) {

        if (!battleRepository.existsById(battleId)) {
            throw new RuntimeException("Battle not found");
        }

        return battleProblemRepository
                .findByBattleBattleIdOrderBySequenceNumberAsc(battleId)
                .stream()
                .map(problem -> new BattleProblemResponse(
                        problem.getProblemId(),
                        problem.getSequenceNumber()
                ))
                .toList();
    }

    @Override
    @Transactional
    public void markProblemSolved(
            Long battleId,
            Long problemId,
            String userId
    ) {

        // 1. Lock battle row FIRST
        Battle battle = battleRepository.findByIdForUpdate(battleId)
                .orElseThrow(() -> new RuntimeException("Battle not found"));

        // 2. Check battle status
        if (battle.getStatus() != BattleStatus.IN_BATTLE) {
            return;
        }

        // 3. Verify participant
        BattleParticipant participant = participantRepository
                .findByBattleBattleIdAndUserId(battleId, userId)
                .orElseThrow(() -> new RuntimeException(
                        "Participant not found in this battle"
                ));

        // 4. Verify problem allocation
        BattleProblem battleProblem = battleProblemRepository
                .findByBattleBattleIdAndProblemId(battleId, problemId)
                .orElseThrow(() -> new RuntimeException(
                        "Problem not allocated to this battle"
                ));

        // 5. Get progress for participant's team
        BattleProblemProgress progress = progressRepository
                .findByBattleProblemIdAndTeam(
                        battleProblem.getId(),
                        participant.getTeam()
                )
                .orElseThrow(() -> new RuntimeException(
                        "Team progress not found"
                ));

        // 6. Prevent duplicate updates
        if (progress.getStatus() == ProblemProgressStatus.SOLVED) {
            return;
        }

        // 7. Mark problem as solved
        progress.setStatus(ProblemProgressStatus.SOLVED);
        progress.setSolvedBy(userId);
        progress.setSolvedAt(LocalDateTime.now());

        progressRepository.save(progress);

        // 8. Check whether this team completed all problems
        if (hasCompletedAllProblems(battleId, participant.getTeam(), battle.getTotalProblems())) {

            battle.setStatus(BattleStatus.COMPLETED);
            battle.setWinningTeam(participant.getTeam());
            battle.setEndedAt(LocalDateTime.now());

            battleRepository.save(battle);

            BattleResultEvent resultEvent = BattleResultEvent.builder()
                    .battleId(battle.getBattleId())
                    .winningTeam(battle.getWinningTeam())
                    .endedAt(battle.getEndedAt())
                    .build();

            messagingTemplate.convertAndSend(
                    "/topic/battles/" + battle.getBattleId() + "/result",
                    resultEvent
            );
        }
    }

    // Check whether all problems are solved by a team
    private boolean hasCompletedAllProblems(
            Long battleId,
            Team team,
            Integer totalProblems
    ) {

        List<BattleProblemProgress> progressRecords =
                progressRepository.findByBattleProblemBattleBattleIdAndTeam(
                        battleId, team
                );

        return progressRecords.size() == totalProblems
                && progressRecords.stream()
                .allMatch(progress ->
                        progress.getStatus() == ProblemProgressStatus.SOLVED
                );
    }
    @Override
    @Transactional(readOnly = true)
    public BattleResultResponse getBattleResults(Long battleId) {

        Battle battle = battleRepository.findById(battleId)
                .orElseThrow(() -> new RuntimeException("Battle not found"));

        LocalDateTime battleStartedAt = Optional.ofNullable(battle.getStartedAt())
                .orElse(battle.getCreatedAt());

        List<TeamResultResponse> teamResults = new ArrayList<>();

        for (Team team : Team.values()) {

            // Get team progress
            List<BattleProblemProgress> progressRecords =
                    progressRepository
                            .findByBattleProblemBattleBattleIdAndTeam(
                                    battleId, team
                            );

            long solvedCount = progressRecords.stream()
                    .filter(p -> p.getStatus() == ProblemProgressStatus.SOLVED)
                    .count();

            // Get team participants
            List<BattleParticipant> participants =
                    participantRepository.findByBattleBattleIdAndTeam(
                            battleId, team
                    );

            // Calculate MVP
            PlayerMvpResponse mvp = calculateMvp(participants, progressRecords, battleStartedAt);

            // Calculate team completion time
            Long completionTimeMillis = null;

            if (solvedCount == battle.getTotalProblems()) {

                LocalDateTime lastSolvedAt = progressRecords.stream()
                        .map(BattleProblemProgress::getSolvedAt)
                        .max(LocalDateTime::compareTo)
                        .orElse(null);

                if (lastSolvedAt != null && battleStartedAt != null) {
                    completionTimeMillis = Duration.between(
                            battleStartedAt,
                            lastSolvedAt
                    ).toMillis();
                }
            }

            teamResults.add(new TeamResultResponse(
                    team,
                    battle.getTotalProblems(),
                    (int) solvedCount,
                    progressRecords.stream()
                            .filter(progress -> progress.getStatus() == ProblemProgressStatus.SOLVED)
                            .map(progress -> progress.getBattleProblem().getProblemId())
                            .toList(),
                    completionTimeMillis,
                    mvp
            ));
        }

        return new BattleResultResponse(
                battle.getBattleId(),
                battle.getRoomId(),
                battle.getStatus(),
                battle.getWinningTeam(),
                battle.getStartedAt(),
                battle.getEndedAt(),
                teamResults
        );
    }

    private PlayerMvpResponse calculateMvp(
            List<BattleParticipant> participants,
            List<BattleProblemProgress> progressList,
            LocalDateTime battleStartedAt
    ) {

        Map<String, List<BattleProblemProgress>> playerProgress =
                progressList.stream()
                        .filter(progress -> progress.getSolvedBy() != null)
                        .collect(Collectors.groupingBy(
                                BattleProblemProgress::getSolvedBy
                        ));

        return participants.stream()
                .filter(participant ->
                        playerProgress.containsKey(participant.getUserId())
                )
                .map(participant -> {
                    List<BattleProblemProgress> solvedProblems =
                            playerProgress.get(participant.getUserId());

                    int solvedCount = solvedProblems.size();

                    long totalSolveTimeMillis = solvedProblems.stream()
                            .map(BattleProblemProgress::getSolvedAt)
                            .filter(Objects::nonNull)
                            .mapToLong(solvedAt ->
                                    battleStartedAt == null
                                            ? 0L
                                            : Duration.between(
                                                    battleStartedAt,
                                                    solvedAt
                                            ).toMillis()
                            )
                            .sum();

                    return new MvpCandidate(
                            participant.getUserId(),
                            participant.getDisplayName(),
                            solvedCount,
                            totalSolveTimeMillis
                    );
                })
                .max(
                        Comparator.comparingInt(MvpCandidate::problemsSolved)
                                .thenComparingLong(candidate ->
                                        -candidate.totalSolveTimeMillis()
                                )
                )
                .map(candidate -> new PlayerMvpResponse(
                        candidate.userId(),
                        candidate.displayName(),
                        candidate.problemsSolved()
                ))
                .orElse(null);
    }
    private record MvpCandidate(
            String userId,
            String displayName,
            int problemsSolved,
            long totalSolveTimeMillis
    ) {}
}
