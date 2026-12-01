package com.dsabg.dsabgjudgeservice.service;

import com.dsabg.dsabgjudgeservice.dto.response.Judge0SubmissionResponse;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class Judge0Service {

    private static final Pattern VERSION_PATTERN =
            Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");

    private final RestTemplate restTemplate;

    public Judge0Service(RestTemplate judge0RestTemplate) {
        this.restTemplate = judge0RestTemplate;
    }

    @Value("${judge0.base-url}")
    private String judge0BaseUrl;


    @Value("${judge0.default-time-limit:8}")
    private double defaultTimeLimit;

    @Value("${judge0.default-memory-limit:128000}")
    private int defaultMemoryLimit;

    @Value("${judge0.polling.initial-interval-ms:500}")
    private long pollingInitialIntervalMs;

    @Value("${judge0.polling.max-interval-ms:1000}")
    private long pollingMaxIntervalMs;

    @Value("${judge0.polling.backoff-multiplier:1.5}")
    private double pollingBackoffMultiplier;

    @Value("${judge0.polling.timeout-ms:120000}")
    private long pollingTimeoutMs;

    private volatile List<Map<String, Object>> availableLanguages;

    @PostConstruct
    void validatePollingConfiguration() {
        if (pollingInitialIntervalMs <= 0
                || pollingMaxIntervalMs < pollingInitialIntervalMs
                || pollingTimeoutMs <= 0
                || !Double.isFinite(pollingBackoffMultiplier)
                || pollingBackoffMultiplier < 1.0) {
            throw new IllegalStateException("Invalid Judge0 polling configuration");
        }
    }
    @PostConstruct
    public void checkJudge0Url() {
        System.out.println("Judge0 URL = " + judge0BaseUrl);
    }

    public int resolveLanguageId(String language) {
        if (language == null || language.isBlank()) {
            throw new IllegalArgumentException("Problem language is required");
        }

        String requestedLanguage = language.trim().toLowerCase(Locale.ROOT);
        String requestedBase = baseLanguageName(requestedLanguage);

        Map<String, Object> bestMatch = null;
        String bestName = null;
        int bestScore = -1;

        for (Map<String, Object> entry : getAvailableLanguages()) {
            Object nameValue = entry.get("name");
            if (!(nameValue instanceof String name)
                    || !matchesLanguageName(name, requestedBase)) {
                continue;
            }

            int score = versionScore(name, requestedBase);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = entry;
                bestName = name;
            }
        }

        if (bestMatch == null) {
            throw new IllegalArgumentException(
                    "Language is not available in Judge0: " + language);
        }

        Object idValue = bestMatch.get("id");
        if (idValue instanceof Number id) {
            return id.intValue();
        }
        if (idValue instanceof String id) {
            try {
                return Integer.parseInt(id);
            } catch (NumberFormatException e) {
                throw new IllegalStateException(
                        "Judge0 returned an invalid language ID for " + bestName, e);
            }
        }
        throw new IllegalStateException("Judge0 returned no language ID for " + bestName);
    }

    private String baseLanguageName(String language) {
        return language.replaceAll("[\\s._-]*\\d+(?:\\.\\d+)*$", "").trim();
    }

    /**
     * Prefer the newest runtime when Judge0 exposes several versions of the same language
     * (for example "Java (OpenJDK 13.0.1)" and "Java (OpenJDK 21)").
     */
    private int versionScore(String judge0Name, String requestedBase) {
        if (judge0Name.equalsIgnoreCase(requestedBase)) {
            return Integer.MAX_VALUE;
        }
        Matcher matcher = VERSION_PATTERN.matcher(judge0Name);
        if (!matcher.find()) {
            return 0;
        }
        int major = Integer.parseInt(matcher.group(1));
        int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
        int patch = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
        return major * 1_000_000 + minor * 1_000 + patch;
    }

    private List<Map<String, Object>> getAvailableLanguages() {
        List<Map<String, Object>> cached = availableLanguages;
        if (cached != null) {
            return cached;
        }

        synchronized (this) {
            if (availableLanguages == null) {
                List<?> response = restTemplate.getForObject(
                        judge0BaseUrl + "/languages", List.class);
                if (response == null) {
                    throw new IllegalStateException("Judge0 returned no language list");
                }
                List<Map<String, Object>> languages = new java.util.ArrayList<>();
                for (Object entry : response) {
                    if (entry instanceof Map<?, ?> language) {
                        Map<String, Object> values = new HashMap<>();
                        language.forEach((key, value) -> {
                            if (key instanceof String name) {
                                values.put(name, value);
                            }
                        });
                        languages.add(Map.copyOf(values));
                    }
                }
                availableLanguages = List.copyOf(languages);
            }
            return availableLanguages;
        }
    }

    private boolean matchesLanguageName(String judge0Name, String requestedLanguage) {
        String candidate = judge0Name.toLowerCase(Locale.ROOT);
        if (!candidate.startsWith(requestedLanguage)) {
            return false;
        }
        return candidate.length() == requestedLanguage.length()
                || !Character.isLetterOrDigit(candidate.charAt(requestedLanguage.length()));
    }

    /**
     * Execute source code with default time and memory limits.
     */
    public Judge0SubmissionResponse execute(String sourceCode, int languageId, String stdin) {
        return execute(sourceCode, languageId, stdin, null, null);
    }

    /**
     * Execute source code with optional time and memory limits.
     *
     * @param sourceCode  the source code to execute
     * @param languageId  the Judge0 language ID
     * @param stdin       optional standard input
     * @param timeLimit   execution time limit in seconds (null for default)
     * @param memoryLimit memory limit in KB (null for default)
     */
    public Judge0SubmissionResponse execute(String sourceCode, int languageId, String stdin,
                                            Double timeLimit, Integer memoryLimit) {
        try {
            String base64Code = Base64.getEncoder().encodeToString(
                    sourceCode.getBytes(StandardCharsets.UTF_8));
            String base64Stdin = stdin != null && !stdin.isBlank()
                    ? Base64.getEncoder().encodeToString(stdin.getBytes(StandardCharsets.UTF_8))
                    : "";

            // Step 1: Submit asynchronously (wait=false)
            Map<String, Object> body = new HashMap<>();
            body.put("source_code", base64Code);
            body.put("language_id", languageId);
            if (stdin != null && !stdin.isBlank()) {
                body.put("stdin", base64Stdin);
            }

            // Apply time and memory limits (use config values if provided, otherwise defaults)
            double effectiveTimeLimit = (timeLimit != null && timeLimit > 0) ? timeLimit : defaultTimeLimit;
            int effectiveMemoryLimit = (memoryLimit != null && memoryLimit > 0) ? memoryLimit : defaultMemoryLimit;
            body.put("time_limit", effectiveTimeLimit);
            body.put("memory_limit", effectiveMemoryLimit);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            String submitUrl = judge0BaseUrl + "/submissions?base64_encoded=true&wait=false";
            long submitStart = System.nanoTime();
            ResponseEntity<Map> submitResponse = restTemplate.postForEntity(
                    submitUrl, entity, Map.class);
            long submitElapsedMs = elapsedMillis(submitStart);
            Map<String, Object> submitBody = submitResponse.getBody();

            if (submitBody == null || submitBody.get("token") == null) {
                throw new RuntimeException("Judge0 submission failed: no token received");
            }

            String token = String.valueOf(submitBody.get("token"));
            log.info("[PERF] judge0 submitRequest={}ms", submitElapsedMs);

            // Step 2: Poll for result
            return pollForResult(token);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Judge0 execution was interrupted", e);
        } catch (RestClientException e) {
            log.error("Judge0 REST error: {}", e.getMessage(), e);
            throw new RuntimeException("Sandbox connection failure", e);
        } catch (Exception e) {
            log.error("Judge0 execution exception: {}", e.getMessage(), e);
            throw new RuntimeException("Sandbox processing failure", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Judge0SubmissionResponse pollForResult(String token) throws InterruptedException {
        String resultUrl = judge0BaseUrl + "/submissions/" + token + "?base64_encoded=true";
        long pollStart = System.nanoTime();
        long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(pollingTimeoutMs);
        long delayMs = pollingInitialIntervalMs;
        long requestTimeMs = 0;
        long firstProcessingAt = -1;
        long finalResultFetchMs = -1;
        int attempt = 0;
        int queuedResponses = 0;
        int processingResponses = 0;

        while (true) {
            long remainingNanos = timeoutNanos - (System.nanoTime() - pollStart);
            if (remainingNanos <= 0) {
                break;
            }
            long sleepMs = Math.min(delayMs, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
            if (sleepMs > 0) {
                Thread.sleep(sleepMs);
            }
            if (timeoutNanos - (System.nanoTime() - pollStart) <= 0) {
                break;
            }

            long requestStart = System.nanoTime();
            try {
                ResponseEntity<Map> response = restTemplate.getForEntity(resultUrl, Map.class);
                long requestElapsedMs = elapsedMillis(requestStart);
                requestTimeMs += requestElapsedMs;
                attempt++;
                Map<String, Object> responseBody = response.getBody();

                if (responseBody == null) {
                    delayMs = nextPollingDelay(delayMs);
                    continue;
                }

                Judge0SubmissionResponse result = mapToDto(responseBody);
                if (timeoutNanos - (System.nanoTime() - pollStart) <= 0) {
                    break;
                }
                Integer statusId = result.getStatus() == null ? null : result.getStatus().getId();
                if (Integer.valueOf(1).equals(statusId)) {
                    queuedResponses++;
                } else if (Integer.valueOf(2).equals(statusId)) {
                    processingResponses++;
                    if (firstProcessingAt < 0) {
                        firstProcessingAt = System.nanoTime();
                    }
                }

                // If the status is a finished state, return the result immediately
                if (isFinishedStatus(result.getStatus())) {
                    finalResultFetchMs = requestElapsedMs;
                    logPollingSummary(attempt, pollStart, requestTimeMs,
                            queuedResponses, processingResponses, firstProcessingAt,
                            finalResultFetchMs, result);
                    return result;
                }
            } catch (RestClientException e) {
                requestTimeMs += elapsedMillis(requestStart);
                attempt++;
                log.warn("[Judge0Service] Poll request failed (attempt={}): {}", attempt, e.getMessage());
            }
            delayMs = nextPollingDelay(delayMs);
        }

        logPollingSummary(attempt, pollStart, requestTimeMs,
                queuedResponses, processingResponses, firstProcessingAt,
                finalResultFetchMs, null);

        // Timeout
        Judge0SubmissionResponse timeoutResult = new Judge0SubmissionResponse();
        Judge0SubmissionResponse.Status timeoutStatus = new Judge0SubmissionResponse.Status();
        timeoutStatus.setId(5);
        timeoutStatus.setDescription("Time Limit Exceeded");
        timeoutResult.setStatus(timeoutStatus);
        timeoutResult.setMessage("Submission timed out waiting for Judge0");
        return timeoutResult;
    }

    long nextPollingDelay(long currentDelayMs) {
        if (currentDelayMs >= pollingMaxIntervalMs) {
            return pollingMaxIntervalMs;
        }
        if (pollingBackoffMultiplier == 1.0) {
            return currentDelayMs;
        }
        double backedOffDelay = Math.ceil(currentDelayMs * pollingBackoffMultiplier);
        if (!Double.isFinite(backedOffDelay) || backedOffDelay >= pollingMaxIntervalMs) {
            return pollingMaxIntervalMs;
        }
        return Math.max(currentDelayMs + 1, (long) backedOffDelay);
    }

    private void logPollingSummary(
            int attempts,
            long pollStart,
            long requestTimeMs,
            int queuedResponses,
            int processingResponses,
            long firstProcessingAt,
            long finalResultFetchMs,
            Judge0SubmissionResponse result
    ) {
        long pollingElapsedMs = elapsedMillis(pollStart);
        String queueObservedMs = firstProcessingAt < 0
                ? "not-observed"
                : String.valueOf(TimeUnit.NANOSECONDS.toMillis(firstProcessingAt - pollStart));
        String processingObservedMs = firstProcessingAt < 0
                ? "not-observed"
                : String.valueOf(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - firstProcessingAt));
        String status = result == null || result.getStatus() == null
                ? "timeout"
                : result.getStatus().getDescription();
        String judge0ExecutionTime = result == null || result.getTime() == null
                ? "unavailable"
                : result.getTime() + "s";

        log.info(
                "[PERF] judge0 polling elapsed={}ms attempts={} queuedResponses={} "
                        + "processingResponses={} queueObserved={} processingObserved={} "
                        + "pollRequestTime={}ms finalResultFetch={} status={} reportedExecutionTime={}",
                pollingElapsedMs, attempts, queuedResponses, processingResponses,
                queueObservedMs.equals("not-observed") ? queueObservedMs : queueObservedMs + "ms",
                processingObservedMs.equals("not-observed")
                        ? processingObservedMs : processingObservedMs + "ms",
                requestTimeMs,
                finalResultFetchMs < 0 ? "not-retrieved" : finalResultFetchMs + "ms",
                status, judge0ExecutionTime);
    }

    private long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private boolean isFinishedStatus(Judge0SubmissionResponse.Status status) {
        if (status == null || status.getId() == null) return false;
        int id = status.getId();
        // Judge0 status IDs 1 and 2 are queued and processing; 3 and above are final.
        return id >= 3;
    }

    @SuppressWarnings("unchecked")
    private Judge0SubmissionResponse mapToDto(Map<String, Object> responseBody) {
        Judge0SubmissionResponse result = new Judge0SubmissionResponse();

        if (responseBody.get("token") != null) {
            result.setToken((String) responseBody.get("token"));
        }

        if (responseBody.get("message") != null) {
            result.setMessage(String.valueOf(responseBody.get("message")));
        }

        if (responseBody.get("status") != null) {
            Map<String, Object> statusMap = (Map<String, Object>) responseBody.get("status");
            String description = (String) statusMap.get("description");
            Number idNum = (Number) statusMap.get("id");
            Integer id = idNum != null ? idNum.intValue() : null;

            Judge0SubmissionResponse.Status status = new Judge0SubmissionResponse.Status();
            status.setId(id);
            status.setDescription(description);
            result.setStatus(status);
        }

        if (responseBody.get("stdout") != null) {
            result.setStdout(decodeBase64Field((String) responseBody.get("stdout")));
        }

        if (responseBody.get("stderr") != null) {
            result.setStderr(decodeBase64Field((String) responseBody.get("stderr")));
        }

        if (responseBody.get("compile_output") != null) {
            result.setCompileOutput(decodeBase64Field((String) responseBody.get("compile_output")));
        }

        if (responseBody.get("time") != null) {
            result.setTime(parseNumber(responseBody.get("time"), "time").doubleValue());
        }

        if (responseBody.get("memory") != null) {
            result.setMemory(parseNumber(responseBody.get("memory"), "memory").intValue());
        }

        return result;
    }

    private Number parseNumber(Object value, String field) {
        if (value instanceof Number number) {
            return number;
        }
        if (value instanceof String text) {
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid Judge0 " + field + " value", e);
            }
        }
        throw new IllegalArgumentException("Invalid Judge0 " + field + " value type");
    }

    /**
     * Judge0 wraps base64 payloads at ~60 characters, so internal line breaks must be
     * removed before decoding. Leaving them in makes the decoder throw and the raw
     * base64 text leaks into stdout, which breaks batched-output parsing.
     */
    static String decodeBase64Field(String base64Str) {
        if (base64Str == null || base64Str.isBlank()) {
            return "";
        }
        try {
            String compact = base64Str.replaceAll("\\s", "");
            byte[] decodedBytes = Base64.getDecoder().decode(compact);
            return new String(decodedBytes, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return base64Str;
        }
    }
}
