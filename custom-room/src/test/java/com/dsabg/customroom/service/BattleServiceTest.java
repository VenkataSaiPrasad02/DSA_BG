package com.dsabg.customroom.service;

import com.dsabg.customroom.dto.response.RoomEvent;
import com.dsabg.customroom.client.BattleClient;
import com.dsabg.customroom.dto.response.BattleResponse;
import com.dsabg.customroom.entity.Room;
import com.dsabg.customroom.entity.RoomMember;
import com.dsabg.customroom.entity.RoomSettings;
import com.dsabg.customroom.entity.enums.RoomStatus;
import com.dsabg.customroom.entity.enums.Team;
import feign.FeignException;
import com.dsabg.customroom.repository.RoomMemberRepository;
import com.dsabg.customroom.repository.RoomRepository;
import com.dsabg.customroom.repository.RoomSettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class BattleServiceTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomMemberRepository roomMemberRepository;

    @Mock
    private RoomSettingsRepository roomSettingsRepository;

    @Mock
    private BattleClient battleClient;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Test
    void transitioningToBattleNotifiesRoomParticipantsToResynchronize() {
        Room room = new Room();
        room.setRoomCode(12345L);
        room.setHostUserId("room-host");
        room.setStatus(RoomStatus.COUNTDOWN);
        RoomMember member = new RoomMember();
        member.setUserId("player-1");
        member.setDisplayName("Player One");
        member.setTeam(Team.A);

        when(roomRepository.findByRoomCodeForUpdate(12345L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoom_RoomCode(12345L))
                .thenReturn(List.of(member));
        when(roomSettingsRepository.findById(12345L))
                .thenReturn(Optional.of(new RoomSettings(room)));
        when(battleClient.createRoomBattle(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new BattleResponse(1L, 12345L, 1, 1, "IN_BATTLE", null));

        new BattleService(
                roomRepository,
                roomMemberRepository,
                roomSettingsRepository,
                battleClient,
                applicationEventPublisher
        ).transitionToBattle(12345L);

        assertEquals(RoomStatus.IN_BATTLE, room.getStatus());
        org.mockito.ArgumentCaptor<com.dsabg.customroom.dto.request.CreateRoomBattleRequest>
                battleCaptor = org.mockito.ArgumentCaptor.forClass(
                        com.dsabg.customroom.dto.request.CreateRoomBattleRequest.class
                );
        verify(battleClient).createRoomBattle(battleCaptor.capture());
        assertEquals(1, battleCaptor.getValue().numberOfProblems());
        assertEquals(List.of("ARRAYS"), battleCaptor.getValue().categories());
        ArgumentCaptor<RoomEvent> eventCaptor = ArgumentCaptor.forClass(RoomEvent.class);
        verify(applicationEventPublisher, org.mockito.Mockito.times(2))
                .publishEvent(eventCaptor.capture());
        assertEquals(
                Set.of("room-host", "player-1"),
                eventCaptor.getAllValues().stream()
                        .map(RoomEvent::userId)
                        .collect(java.util.stream.Collectors.toSet())
        );
        eventCaptor.getAllValues().forEach(event -> {
            assertEquals("BATTLE_STARTED", event.eventType());
            assertEquals("1", event.battleId());
        });
    }

    @Test
    void battleServiceUnavailableReturnsRoomToWaitingAndNotifiesParticipants() {
        Room room = new Room();
        room.setRoomCode(12345L);
        room.setHostUserId("room-host");
        room.setStatus(RoomStatus.COUNTDOWN);
        RoomMember member = new RoomMember();
        member.setUserId("player-1");
        member.setDisplayName("Player One");
        member.setTeam(Team.A);

        when(roomRepository.findByRoomCodeForUpdate(12345L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoom_RoomCode(12345L))
                .thenReturn(List.of(member));
        when(roomSettingsRepository.findById(12345L))
                .thenReturn(Optional.of(new RoomSettings(room)));
        FeignException serviceUnavailable = org.mockito.Mockito.mock(FeignException.class);
        when(serviceUnavailable.status()).thenReturn(503);
        doThrow(serviceUnavailable).when(battleClient)
                .createRoomBattle(org.mockito.ArgumentMatchers.any());

        new BattleService(
                roomRepository,
                roomMemberRepository,
                roomSettingsRepository,
                battleClient,
                applicationEventPublisher
        ).transitionToBattle(12345L);

        assertEquals(RoomStatus.WAITING, room.getStatus());
        ArgumentCaptor<RoomEvent> eventCaptor = ArgumentCaptor.forClass(RoomEvent.class);
        verify(applicationEventPublisher, org.mockito.Mockito.times(2))
                .publishEvent(eventCaptor.capture());
        eventCaptor.getAllValues().forEach(event -> {
            assertEquals("BATTLE_START_FAILED", event.eventType());
            org.junit.jupiter.api.Assertions.assertTrue(
                    event.message().contains("Battle and Problem services are available")
            );
        });
    }
}
