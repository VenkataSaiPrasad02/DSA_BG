
package com.dsabg.matchmakingservice.service;

import com.dsabg.matchmakingservice.client.BattleServiceClient;
import com.dsabg.matchmakingservice.client.ProfileServiceClient;
import com.dsabg.matchmakingservice.dto.request.MatchmakingRequest;
import com.dsabg.matchmakingservice.dto.request.ParticipantRequest;
import com.dsabg.matchmakingservice.dto.request.CreateBattleRequest;
import com.dsabg.matchmakingservice.dto.response.FriendListProfileResponse;
import com.dsabg.matchmakingservice.dto.response.BattleResponse;
import com.dsabg.matchmakingservice.dto.response.MatchmakingResponse;
import com.dsabg.matchmakingservice.model.MatchmakingPlayer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MatchmakingService {

    private static final String QUEUE_KEY = "matchmaking:queue";
    private static final String LEVELS_KEY = "matchmaking:levels";
    private static final String MATCHMAKING_LOCK_KEY = "matchmaking:lock";
    private static final String RESULT_KEY_PREFIX = "matchmaking:result:";
    private static final DefaultRedisScript<Long> ADD_PLAYER_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('ZSCORE', KEYS[1], ARGV[1]) then
                        return 0
                    end
    
                    redis.call('ZADD', KEYS[1], ARGV[2], ARGV[1])
                    redis.call('HSET', KEYS[2], ARGV[1], ARGV[3])
    
                    return 1
                    """,
                    Long.class
            );

    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('GET', KEYS[1]) == ARGV[1] then
                        return redis.call('DEL', KEYS[1])
                    else
                        return 0
                    end
                    """,
                    Long.class
            );

    private static final Duration LOCK_TTL = Duration.ofSeconds(30);
    private static final Duration RESULT_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final ProfileServiceClient profileServiceClient;
    private final BattleServiceClient battleServiceClient;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Set<SseEmitter>> matchSubscribers =
            new ConcurrentHashMap<>();

    public MatchmakingService(
            StringRedisTemplate redisTemplate,
            ProfileServiceClient profileServiceClient,
            BattleServiceClient battleServiceClient,
            ObjectMapper objectMapper
    ) {
        this.redisTemplate = redisTemplate;
        this.profileServiceClient = profileServiceClient;
        this.battleServiceClient = battleServiceClient;
        this.objectMapper = objectMapper;
    }

    public void addPlayer(MatchmakingPlayer player) {

        redisTemplate.opsForZSet().add(
                QUEUE_KEY,
                player.userId(),
                player.queuedAt().toEpochMilli()
        );

        redisTemplate.opsForHash().put(
                LEVELS_KEY,
                player.userId(),
                String.valueOf(player.level())
        );
    }

    public void removePlayer(String userId) {

        redisTemplate.opsForZSet().remove(
                QUEUE_KEY,
                userId
        );

        redisTemplate.opsForHash().delete(
                LEVELS_KEY,
                userId
        );
    }

    public List<MatchmakingPlayer> getQueuedPlayers() {

        List<MatchmakingPlayer> players = new ArrayList<>();

        Set<ZSetOperations.TypedTuple<String>> queuedPlayers =
                redisTemplate.opsForZSet().rangeWithScores(
                        QUEUE_KEY,
                        0,
                        -1
                );

        if (queuedPlayers == null || queuedPlayers.isEmpty()) {
            return players;
        }

        for (ZSetOperations.TypedTuple<String> queuedPlayer : queuedPlayers) {

            String userId = queuedPlayer.getValue();
            Double timestamp = queuedPlayer.getScore();

            if (userId == null || timestamp == null) {
                continue;
            }

            Object levelValue = redisTemplate.opsForHash()
                    .get(LEVELS_KEY, userId);

            if (levelValue == null) {
                continue;
            }

            int level;
            try {
                level = Integer.parseInt(levelValue.toString());
            } catch (NumberFormatException ignored) {
                continue;
            }

            Instant queuedAt = Instant.ofEpochMilli(
                    timestamp.longValue()
            );

            MatchmakingPlayer player = new MatchmakingPlayer(
                    userId,
                    level,
                    queuedAt
            );

            players.add(player);
        }

        return players;
    }

    public List<MatchmakingPlayer> findClosestPair() {

        List<MatchmakingPlayer> players = getQueuedPlayers();

        if (players.size() < 2) {
            return List.of();
        }

        players.sort(
                Comparator.comparingInt(MatchmakingPlayer::level)
                        .thenComparing(MatchmakingPlayer::queuedAt)
        );

        MatchmakingPlayer playerA = null;
        MatchmakingPlayer playerB = null;

        long minimumDifference = Long.MAX_VALUE;

        for (int i = 0; i < players.size() - 1; i++) {

            MatchmakingPlayer current = players.get(i);
            MatchmakingPlayer next = players.get(i + 1);

            long difference = Math.abs(
                    (long) current.level() - next.level()
            );

            if (difference < minimumDifference) {

                minimumDifference = difference;

                playerA = current;
                playerB = next;
            }
        }

        return List.of(playerA, playerB);
    }

    private List<ParticipantRequest> buildParticipants(
            List<MatchmakingPlayer> pair
    ) {

        if (pair == null || pair.size() != 2) {
            throw new IllegalArgumentException(
                    "A match must contain exactly two players"
            );
        }

        MatchmakingPlayer playerA = pair.get(0);
        MatchmakingPlayer playerB = pair.get(1);

        FriendListProfileResponse profileA =
                profileServiceClient.getProfileByUserId(
                        playerA.userId()
                );

        FriendListProfileResponse profileB =
                profileServiceClient.getProfileByUserId(
                        playerB.userId()
                );

        ParticipantRequest participantA = new ParticipantRequest(
                playerA.userId(),
                resolveDisplayName(profileA, playerA.userId()),
                "A"
        );

        ParticipantRequest participantB = new ParticipantRequest(
                playerB.userId(),
                resolveDisplayName(profileB, playerB.userId()),
                "B"
        );

        return List.of(
                participantA,
                participantB
        );
    }

    private String resolveDisplayName(
            FriendListProfileResponse profile,
            String fallbackUserId
    ) {
        if (profile != null
                && profile.displayName() != null
                && !profile.displayName().isBlank()) {
            return profile.displayName();
        }
        return fallbackUserId;
    }

    public void removeMatchedPlayers(
            List<MatchmakingPlayer> pair
    ) {

        if (pair == null || pair.size() != 2) {
            throw new IllegalArgumentException(
                    "A match must contain exactly two players"
            );
        }

        MatchmakingPlayer playerA = pair.get(0);
        MatchmakingPlayer playerB = pair.get(1);

        removePlayer(playerA.userId());
        removePlayer(playerB.userId());
    }

    public BattleResponse createBattleForClosestPair() {
        MatchCreationResult result = createBattleForClosestPairInternal();
        return result != null ? result.battle() : null;
    }

    private MatchCreationResult createBattleForClosestPairInternal() {

        String lockToken = UUID.randomUUID().toString();

        Boolean lockAcquired = redisTemplate.opsForValue()
                .setIfAbsent(
                        MATCHMAKING_LOCK_KEY,
                        lockToken,
                        LOCK_TTL
                );

        if (!Boolean.TRUE.equals(lockAcquired)) {
            return null;
        }

        try {

            // 1. Find the closest-level players
            List<MatchmakingPlayer> pair = findClosestPair();

            if (pair.isEmpty()) {
                return null;
            }

            MatchmakingPlayer playerA = pair.get(0);
            MatchmakingPlayer playerB = pair.get(1);

            // 2. Determine the lower-level player's level
            int lowerLevel = Math.min(
                    playerA.level(),
                    playerB.level()
            );

            // 3. Select categories based on the lower-level player
            List<Long> categoryIds;

            if (lowerLevel >= 1 && lowerLevel <= 5) {

                categoryIds = List.of(1L);

            } else if (lowerLevel >= 6 && lowerLevel <= 10) {

                categoryIds = List.of(1L, 2L);

            } else {

                throw new IllegalArgumentException(
                        "Category rules are not configured for level: "
                                + lowerLevel
                );
            }

            // 4. Randomly select one difficulty
            String[] difficulties = {
                    "EASY",
                    "MEDIUM",
                    "HARD"
            };

            int randomIndex = ThreadLocalRandom.current()
                    .nextInt(difficulties.length);

            String difficulty = difficulties[randomIndex];

            // 5. Fetch profiles and build participants
            List<ParticipantRequest> participants =
                    buildParticipants(pair);

            // 6. Create the battle request
            CreateBattleRequest request = new CreateBattleRequest(
                    null,
                    categoryIds,
                    difficulty,
                    3,
                    participants
            );

            // 7. Create battle through Battle Service
            BattleResponse battleResponse =
                    battleServiceClient.createBattle(request);

            if (battleResponse == null) {
                throw new IllegalStateException(
                        "Battle service returned an empty battle response"
                );
            }

            // 8. Store the battle result for both players
            storeMatchResult(pair, battleResponse);

            // 9. Remove players only after successful creation and result storage
            removeMatchedPlayers(pair);

            // 10. Notify active SSE subscribers best-effort
            notifyMatchedPlayers(pair, battleResponse);

            return new MatchCreationResult(pair, battleResponse);

        } finally {

            releaseMatchmakingLock(lockToken);
        }
    }

    private record MatchCreationResult(
            List<MatchmakingPlayer> pair,
            BattleResponse battle
    ) {
    }

    private void storeMatchResult(
            List<MatchmakingPlayer> players,
            BattleResponse battle
    ) {

        try {

            String battleJson = objectMapper.writeValueAsString(battle);

            for (MatchmakingPlayer player : players) {

                String key = RESULT_KEY_PREFIX + player.userId();

                redisTemplate.opsForValue().set(
                        key,
                        battleJson,
                        RESULT_TTL
                );
            }

        } catch (JsonProcessingException exception) {

            throw new IllegalStateException(
                    "Failed to serialize matchmaking result",
                    exception
            );
        }
    }

    private void releaseMatchmakingLock(String lockToken) {

        redisTemplate.execute(
                RELEASE_LOCK_SCRIPT,
                List.of(MATCHMAKING_LOCK_KEY),
                lockToken
        );
    }

    public MatchmakingResponse joinQueue(MatchmakingRequest request) {

        if (request == null || request.userId() == null || request.userId().isBlank()) {
            throw new IllegalArgumentException("User ID must not be blank");
        }
        if (request.level() == null || request.level() < 1) {
            throw new IllegalArgumentException("Player level must be at least 1");
        }

        String userId = request.userId();

        // Return the existing battle if this player was already matched
        BattleResponse existingBattle = getStoredMatchResult(userId);

        if (existingBattle != null) {
            return new MatchmakingResponse(
                    "MATCHED",
                    "Player already has a matched battle",
                    existingBattle
            );
        }

        Instant queuedAt = Instant.now();

        Long added = redisTemplate.execute(
                ADD_PLAYER_SCRIPT,
                List.of(QUEUE_KEY, LEVELS_KEY),
                userId,
                String.valueOf(queuedAt.toEpochMilli()),
                String.valueOf(request.level())
        );

        if (added == null || added == 0) {
            throw new IllegalStateException(
                    "Player is already in the matchmaking queue"
            );
        }

        MatchCreationResult matchResult;
        try {
            matchResult = createBattleForClosestPairInternal();
        } catch (RuntimeException exception) {
            if (getStoredMatchResult(userId) == null) {
                removePlayer(userId);
            }
            throw exception;
        }

        if (matchResult != null
                && matchResult.pair().stream().anyMatch(player -> userId.equals(player.userId()))) {
            return new MatchmakingResponse(
                    "MATCHED",
                    "Match found successfully",
                    matchResult.battle()
            );
        }

        BattleResponse matchedBattle = getStoredMatchResult(userId);
        if (matchedBattle != null) {
            return new MatchmakingResponse(
                    "MATCHED",
                    "Match found successfully",
                    matchedBattle
            );
        }

        return new MatchmakingResponse(
                "QUEUED",
                "Waiting for another player",
                null
        );
    }

    public SseEmitter subscribeToMatchResult(String userId) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID must not be blank");
        }

        SseEmitter emitter = new SseEmitter(0L);

        Runnable removeSubscriber = () -> removeSubscriber(userId, emitter);
        emitter.onCompletion(removeSubscriber);
        emitter.onTimeout(() -> {
            removeSubscriber.run();
            emitter.complete();
        });
        emitter.onError(error -> removeSubscriber.run());

        matchSubscribers.compute(userId, (key, existing) -> {
            Set<SseEmitter> subscribers = existing != null
                    ? existing
                    : new CopyOnWriteArraySet<>();
            subscribers.add(emitter);
            return subscribers;
        });

        BattleResponse existingBattle = getStoredMatchResult(userId);
        if (existingBattle != null) {
            sendMatchResult(userId, emitter, existingBattle);
        }

        return emitter;
    }

    private void notifyMatchedPlayers(
            List<MatchmakingPlayer> players,
            BattleResponse battle
    ) {
        for (MatchmakingPlayer player : players) {
            Set<SseEmitter> subscribers = matchSubscribers.get(player.userId());
            if (subscribers == null) {
                continue;
            }
            subscribers.forEach(emitter -> sendMatchResult(player.userId(), emitter, battle));
        }
    }

    private void sendMatchResult(
            String userId,
            SseEmitter emitter,
            BattleResponse battle
    ) {
        try {
            emitter.send(SseEmitter.event()
                    .name("match-found")
                    .data(new MatchmakingResponse(
                            "MATCHED",
                            "Match found successfully",
                            battle
                    )));
            removeSubscriber(userId, emitter);
            emitter.complete();
        } catch (IOException | IllegalStateException exception) {
            removeSubscriber(userId, emitter);
            try {
                emitter.completeWithError(exception);
            } catch (IllegalStateException ignored) {
                // Emitter was already completed concurrently
            }
        }
    }

    private void removeSubscriber(String userId, SseEmitter emitter) {
        matchSubscribers.computeIfPresent(userId, (key, subscribers) -> {
            subscribers.remove(emitter);
            return subscribers.isEmpty() ? null : subscribers;
        });
    }

    public void leaveQueue(String userId) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID must not be blank");
        }

        BattleResponse existingBattle =
                getStoredMatchResult(userId);

        if (existingBattle != null) {
            throw new IllegalStateException(
                    "Cannot leave queue because a match has already been found"
            );
        }

        removePlayer(userId);
    }

    public boolean isPlayerQueued(String userId) {

        return redisTemplate.opsForZSet()
                .score(QUEUE_KEY, userId) != null;
    }

    public BattleResponse getStoredMatchResult(String userId) {

        String key = RESULT_KEY_PREFIX + userId;

        String battleJson = redisTemplate.opsForValue()
                .get(key);

        if (battleJson == null) {
            return null;
        }

        try {

            return objectMapper.readValue(
                    battleJson,
                    BattleResponse.class
            );

        } catch (JsonProcessingException exception) {

            throw new IllegalStateException(
                    "Failed to deserialize matchmaking result",
                    exception
            );
        }
    }
}
