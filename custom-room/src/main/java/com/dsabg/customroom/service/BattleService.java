package com.dsabg.customroom.service;

import com.dsabg.customroom.client.BattleClient;
import com.dsabg.customroom.dto.request.BattleParticipantRequest;
import com.dsabg.customroom.dto.request.CreateRoomBattleRequest;
import com.dsabg.customroom.dto.response.BattleResponse;
import com.dsabg.customroom.dto.response.RoomEvent;
import com.dsabg.customroom.entity.Room;
import com.dsabg.customroom.entity.RoomMember;
import com.dsabg.customroom.entity.RoomSettings;
import com.dsabg.customroom.entity.enums.RoomStatus;
import com.dsabg.customroom.repository.RoomMemberRepository;
import com.dsabg.customroom.repository.RoomRepository;
import com.dsabg.customroom.repository.RoomSettingsRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class BattleService {

    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoomSettingsRepository roomSettingsRepository;
    private final BattleClient battleClient;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public void transitionToBattle(Long roomCode) {
        Room room = roomRepository.findByRoomCodeForUpdate(roomCode)
                .orElse(null);

        if (room == null || room.getStatus() != RoomStatus.COUNTDOWN) {
            return;
        }

        RoomSettings settings = roomSettingsRepository.findById(roomCode)
                .orElseThrow(() -> new IllegalStateException(
                        "Room settings are unavailable for room " + roomCode
                ));
        var members = roomMemberRepository.findByRoom_RoomCode(roomCode);
        BattleResponse battleResponse;
        try {
            battleResponse = battleClient.createRoomBattle(new CreateRoomBattleRequest(
                    roomCode,
                    settings.getTopics().stream().map(Enum::name).toList(),
                    settings.getDifficulty(),
                    settings.getNumberOfProblems(),
                    members.stream()
                            .map(member -> new BattleParticipantRequest(
                                    member.getUserId(),
                                    member.getDisplayName(),
                                    member.getTeam().name()
                            ))
                            .toList()
            ));
        } catch (FeignException requestError) {
            String message = requestError.status() == 400
                    ? "There are not enough published problems for these room settings. Adjust the settings and try again."
                    : "The battle service could not create this battle. Check that the Battle and Problem services are available, then retry.";
            publishBattleStartFailure(room, members, roomCode, message);
            log.error(
                    "Battle creation failed for room {} with HTTP status {}",
                    roomCode,
                    requestError.status(),
                    requestError
            );
            return;
        }

        if (battleResponse == null
                || battleResponse.battleId() == null
                || !roomCode.equals(battleResponse.roomId())
                || !settings.getNumberOfProblems().equals(battleResponse.totalProblems())
                || !RoomStatus.IN_BATTLE.name().equals(battleResponse.status())) {
            String message = "The battle service returned an invalid battle confirmation. Please retry.";
            publishBattleStartFailure(room, members, roomCode, message);
            log.error("Battle service returned an invalid creation response for room {}", roomCode);
            return;
        }

        room.setStatus(RoomStatus.IN_BATTLE);

        Set<String> userIds = new HashSet<>();
        userIds.add(room.getHostUserId());
        members.forEach(member -> userIds.add(member.getUserId()));

        userIds.forEach(userId -> applicationEventPublisher.publishEvent(
                new RoomEvent(
                        roomCode,
                        "BATTLE_STARTED",
                        userId,
                        null,
                        battleResponse.battleId().toString()
                )
        ));
    }

    private void publishBattleStartFailure(
            Room room,
            List<RoomMember> members,
            Long roomCode,
            String message
    ) {
        room.setStatus(RoomStatus.WAITING);
        Set<String> affectedUserIds = new HashSet<>();
        affectedUserIds.add(room.getHostUserId());
        members.forEach(member -> affectedUserIds.add(member.getUserId()));
        affectedUserIds.forEach(userId -> applicationEventPublisher.publishEvent(
                new RoomEvent(roomCode, "BATTLE_START_FAILED", userId, message)
        ));
    }
}