package com.dsabg.matchmakingservice.controller;

import com.dsabg.matchmakingservice.dto.request.MatchmakingRequest;
import com.dsabg.matchmakingservice.dto.response.BattleResponse;
import com.dsabg.matchmakingservice.dto.response.MatchmakingResponse;
import com.dsabg.matchmakingservice.service.MatchmakingService;

import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/matchmaking")
public class MatchmakingController {

    private final MatchmakingService matchmakingService;

    public MatchmakingController(
            MatchmakingService matchmakingService
    ) {
        this.matchmakingService = matchmakingService;
    }

    @PostMapping("/queue")
    public ResponseEntity<MatchmakingResponse> joinQueue(
            @RequestBody MatchmakingRequest request
    ) {
        MatchmakingResponse response =
                matchmakingService.joinQueue(request);

        if ("MATCHED".equals(response.status())) {
            return ResponseEntity.ok(response);
        }

        return ResponseEntity.accepted().body(response);
    }

    @DeleteMapping("/queue/{userId}")
    public ResponseEntity<Void> leaveQueue(
            @PathVariable String userId
    ) {
        matchmakingService.leaveQueue(userId);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/queue/{userId}/status")
    public ResponseEntity<MatchmakingResponse> getQueueStatus(
            @PathVariable String userId
    ) {
        BattleResponse battle =
                matchmakingService.getStoredMatchResult(userId);

        if (battle != null) {
            return ResponseEntity.ok(
                    new MatchmakingResponse(
                            "MATCHED",
                            "Match found successfully",
                            battle
                    )
            );
        }

        boolean queued =
                matchmakingService.isPlayerQueued(userId);

        if (queued) {
            return ResponseEntity.ok(
                    new MatchmakingResponse(
                            "QUEUED",
                            "You are waiting for a match",
                            null
                    )
            );
        }

        return ResponseEntity.ok(
                new MatchmakingResponse(
                        "NOT_QUEUED",
                        "You are not in the matchmaking queue",
                        null
                )
        );
    }

    @GetMapping(value = "/queue/{userId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribeToMatchResult(@PathVariable String userId) {
        return matchmakingService.subscribeToMatchResult(userId);
    }
}