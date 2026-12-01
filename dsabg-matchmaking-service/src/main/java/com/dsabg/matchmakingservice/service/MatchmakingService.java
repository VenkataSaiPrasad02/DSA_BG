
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

            int level = Integer.parseInt(levelValue.toString());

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
                Comparator.comparingInt(
                        MatchmakingPlayer::level
                )
        );

        MatchmakingPlayer playerA = null;
        MatchmakingPlayer playerB = null;

        int minimumDifference = Integer.MAX_VALUE;

        for (int i = 0; i < players.size() - 1; i++) {

            MatchmakingPlayer current = players.get(i);
            MatchmakingPlayer next = players.get(i + 1);

            int difference = Math.abs(
                    current.level() - next.level()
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
                profileA.displayName(),
                "A"
        );

        ParticipantRequest participantB = new ParticipantRequest(
                playerB.userId(),
                profileB.displayName(),
                "B"
        );

        return List.of(
                participantA,
                participantB
        );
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

            // 8. Store the battle result for both players
            storeMatchResult(pair, battleResponse);
            notifyMatchedPlayers(pair, battleResponse);

            // 9. Remove players only after successful creation
            removeMatchedPlayers(pair);

            return battleResponse;

        } finally {

            releaseMatchmakingLock(lockToken);
        }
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

        String script = """
                if redis.call('GET', KEYS[1]) == ARGV[1] then
                    return redis.call('DEL', KEYS[1])
                else
                    return 0
                end
                """;

        DefaultRedisScript<Long> redisScript =
                new DefaultRedisScript<>(script, Long.class);

        redisTemplate.execute(
                redisScript,
                List.of(MATCHMAKING_LOCK_KEY),
                lockToken
        );
    }

    public MatchmakingResponse joinQueue(MatchmakingRequest request) {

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

        public SseEmitter subscribeToMatchResult(String userId) {
            SseEmitter emitter = new SseEmitter(0L);
            Set<SseEmitter> subscribers = matchSubscribers.computeIfAbsent(
                    userId,
                    ignored -> new CopyOnWriteArraySet<>()
            );
            subscribers.add(emitter);

            Runnable removeSubscriber = () -> {
                subscribers.remove(emitter);
                if (subscribers.isEmpty()) {
                    matchSubscribers.remove(userId, subscribers);
                }
            };
            emitter.onCompletion(removeSubscriber);
            emitter.onTimeout(() -> {
                removeSubscriber.run();
                emitter.complete();
            });
            emitter.onError(error -> removeSubscriber.run());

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
            } catch (IOException exception) {
                Set<SseEmitter> subscribers = matchSubscribers.get(userId);
                if (subscribers != null) {
                    subscribers.remove(emitter);
                    if (subscribers.isEmpty()) {
                        matchSubscribers.remove(userId, subscribers);
                    }
                }
                emitter.completeWithError(exception);
            }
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

        BattleResponse battle = createBattleForClosestPair();

        if (battle != null) {
            return new MatchmakingResponse(
                    "MATCHED",
                    "Match found successfully",
                    battle
            );
        }

        return new MatchmakingResponse(
                "QUEUED",
                "Waiting for another player",
                null
        );
    }

    public void leaveQueue(String userId) {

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
