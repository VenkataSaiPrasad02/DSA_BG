---
sessionId: session-261102-204854-1h45
---

# Current State Analysis

### Existing Architecture Overview

The Judge Service (port 8087) is a Spring Boot 4.1.2 / Java 21 microservice with the following structure:

**Key Files:**
- `CodeExecutionService.java` — orchestrates the full execution pipeline (fetch config → generate wrapper → execute via Judge0 → compare outputs → return verdict)
- `JavaWrapperGenerator.java` — dynamically generates Java wrapper code from problem metadata (class name, method name, parameter types/names, return type). Supports primitives, arrays, Lists, Sets, Maps, Strings, booleans, chars, and void return types with mutable parameter detection.
- `Judge0Service.java` — communicates with Judge0 (Base64 encoding, async submission, polling, language ID resolution, response parsing with safe number handling)
- `ProblemServiceClient.java` — OpenFeign client to Problem Service for `/problem/internal/{problemId}/test-cases` and `/problem/internal/{problemId}/language-config/{language}`
- `JudgeTestController.java` — REST endpoints: `POST /judge/run`, `POST /judge/submit`, `POST /judge/test/{id}/generate/{lang}`, `GET /judge/test/{id}/test-cases`
- DTOs: `CodeSubmissionRequest`, `CodeExecutionResponse`, `TestCaseResult`, `TestCaseResponse`, `ProblemLanguageConfigResponse`, `Judge0SubmissionResponse`, `ExecutionMode`

### What is Already Generic
- `JavaWrapperGenerator` reads metadata from `ProblemLanguageConfigResponse` and generates wrappers dynamically — **no hardcoded problem logic**.
- `CodeExecutionService` iterates over test cases generically, compares JSON outputs using `ObjectMapper`.
- `Judge0Service` handles any language ID, Base64 encoding, and safe number parsing.
- Verdicts (Accepted, Wrong Answer, Compilation Error, Runtime Error, Time Limit Exceeded) are already computed.
- Hidden test case masking in SUBMIT mode is implemented.

### Hardcoded Logic Found
1. **`Judge0TestController.java`** — hardcoded `public class Main` with `System.out.println("Hello Judge0")` in `/judge/test/execute` endpoint. This is a test-only endpoint but still hardcoded.
2. **`JudgeTestController.runCode()`** — calls `request.setExecutionMode(ExecutionMode.RUN)` which mutates the request DTO (minor issue, not problem-specific).
3. **`CodeExecutionService` compilation check** — runs only the first test case for compilation check; if test cases are reordered, this could be inconsistent (minor).
4. **`outputsMatch()` method** — handles JSON comparison but doesn't handle whitespace-insensitive array comparison (e.g., `[1, 2]` vs `[1,2]` vs `[2, 1]` for unordered results).

### Missing Metadata Fields
The current `ProblemLanguageConfigResponse` already contains all fields needed for generic execution:
- `className`, `methodName`, `returnType`, `parameterNames` (JSON array string), `parameterTypes` (JSON array string), `language`, `starterCode`

No additional fields are needed from Problem Service for the core execution engine.

### What Needs to be Done
The codebase is **already ~90% generic**. The remaining work is:
1. Remove hardcoded test code in `Judge0TestController`
2. Improve output comparison to handle whitespace and type coercion edge cases
3. Add validation and error handling improvements
4. Add a `ProblemConfigTestController` cleanup (already generic)
5. Ensure the engine supports all 5 problem types (Two Sum, Reverse String, Palindrome Number, Maximum Subarray, Binary Search) through metadata only
6. Build and verify compilation


# Requirements & Scope

### Key Decisions

1. **Preserve existing architecture** — The current design (CodeExecutionService → JavaWrapperGenerator → Judge0Service) is already metadata-driven and follows clean separation of concerns. No architectural changes needed.

2. **Use Jackson (already available)** — The project already uses `ObjectMapper` from Spring Boot's default Jackson dependency. No new JSON library needed. Gson is in pom.xml but unused in the core execution path.

3. **Keep existing DTOs** — All DTOs (`CodeSubmissionRequest`, `CodeExecutionResponse`, `TestCaseResult`, `TestCaseResponse`, `ProblemLanguageConfigResponse`, `Judge0SubmissionResponse`) are already sufficient.

4. **No database changes needed** — The Judge Service uses MySQL but only for its own config; all problem metadata comes from Problem Service via Feign.

### Proposed Changes

#### 1. Remove Hardcoded Test Code in `Judge0TestController`
- **File:** `Judge0TestController.java`
- Replace the hardcoded `public class Main` source code with a parameterized endpoint that accepts source code, language, and stdin as request parameters.
- Add a `POST /judge/test/execute` endpoint that accepts a `Judge0SubmissionRequest` body.

#### 2. Improve Output Comparison in `CodeExecutionService`
- **File:** `CodeExecutionService.java`
- Enhance `outputsMatch()` to handle:
  - Whitespace normalization for both JSON and plain text
  - Numeric type coercion (e.g., `1` vs `1.0` for integer comparisons)
  - Array order-insensitive comparison when metadata indicates unordered output

#### 3. Add Input Validation
- **File:** `JudgeTestController.java`
- Add `@Valid` annotation and validation constraints to `CodeSubmissionRequest` (problemId required, language required, sourceCode required and non-blank).
- Add `@NotNull`, `@NotBlank`, `@Min(1)` annotations to `CodeSubmissionRequest`.

#### 4. Fix Request Mutation in Controller
- **File:** `JudgeTestController.java`
- Remove `request.setExecutionMode()` calls — pass the mode directly without mutating the request DTO.

#### 5. Add Global Exception Handler
- **New file:** `GlobalExceptionHandler.java`
- Handle `IllegalStateException`, `IllegalArgumentException`, `RuntimeException` with appropriate HTTP status codes (400, 500) and structured error responses.

#### 6. Add Time and Memory Limit Configuration
- **File:** `Judge0Service.java`
- Add configurable `timeLimit` and `memoryLimit` fields from `ProblemLanguageConfigResponse` (if Problem Service provides them) or from application properties.
- Pass limits to Judge0 submission body.

### Components Summary

| Component | Status | Action |
|---|---|---|
| `CodeExecutionService` | Already generic | Improve `outputsMatch()`, add validation |
| `JavaWrapperGenerator` | Already generic | No changes needed |
| `Judge0Service` | Already generic | Add time/memory limit config |
| `JudgeTestController` | Minor issues | Fix mutation, add validation |
| `Judge0TestController` | Hardcoded test | Remove hardcoded code, parameterize |
| `ProblemServiceClient` | Already generic | No changes needed |
| `GlobalExceptionHandler` | Missing | Create new |
| `CodeSubmissionRequest` | Missing validation | Add validation annotations |

### Architecture Diagram

``` mermaid
graph LR
  A[Client] -->|POST /judge/run or /submit| B[JudgeTestController]
  B -->|problemId, language, code| C[CodeExecutionService]
  C -->|Fetch config| D[ProblemServiceClient]
  D -->|Feign| E[Problem Service :8085]
  E -->|LanguageConfig + TestCases| D
  D -->|Config + TestCases| C
  C -->|Generate wrapper| F[JavaWrapperGenerator]
  F -->|Wrapper source| C
  C -->|Submit to Judge0| G[Judge0Service]
  G -->|Base64 submission| H[Judge0 :2358]
  H -->|Execution result| G
  G -->|Parsed result| C
  C -->|Compare outputs| C
  C -->|CodeExecutionResponse| B
  B -->|Response JSON| A
```

### Data Flow

1. Client submits `CodeSubmissionRequest` (problemId, language, sourceCode) to `POST /judge/run` or `POST /judge/submit`
2. `JudgeTestController` delegates to `CodeExecutionService.execute()`
3. `CodeExecutionService` fetches `ProblemLanguageConfigResponse` and `List<TestCaseResponse>` via `ProblemServiceClient`
4. For each test case, `JavaWrapperGenerator.generateForTestCase()` creates a complete Java `Main` class with the user's code + execution logic
5. `Judge0Service.execute()` submits the wrapper to Judge0, polls for result
6. `CodeExecutionService` compares actual vs expected output using `outputsMatch()`
7. Final verdict computed and returned as `CodeExecutionResponse`

### Risks and Mitigations

| Risk | Mitigation |
|---|---|
| Problem Service unavailable | Feign will throw; GlobalExceptionHandler returns 502 Bad Gateway |
| Judge0 unavailable | Judge0Service throws RuntimeException; caught by GlobalExceptionHandler |
| Malformed metadata from Problem Service | JavaWrapperGenerator validates and throws with clear error messages |
| Large test case payloads | No streaming; acceptable for typical coding problems (< 1MB) |
| Judge0 language ID changes | Cached language list refreshed on startup; add manual refresh endpoint if needed |


# Testing & Validation

### Validation Approach

The plan focuses on code-level changes only — removing hardcoding, improving comparison logic, adding validation, and adding error handling. Validation will be:

1. **Build verification** — Run `mvnw.cmd clean compile` to ensure all changes compile without errors.
2. **Code review** — Verify no hardcoded problem-specific logic remains in production code paths.
3. **Existing functionality preserved** — The Two Sum execution path should work identically after changes.

### Key Scenarios

| Scenario | Expected Outcome |
|---|---|
| Two Sum submission | Same result as before (all 8 test cases pass) |
| Reverse String submission | Works with metadata from Problem Service, no Judge Service code change |
| Palindrome Number submission | Works with boolean return type |
| Maximum Subarray submission | Works with array input, integer return |
| Binary Search submission | Works with multi-parameter method |
| Compilation error code | Returns "Compilation Error" verdict with error message |
| Runtime error code | Returns "Runtime Error" verdict |
| Invalid problemId | Returns 400 Bad Request |
| Missing language | Returns 400 Bad Request |

### Edge Cases

- Empty source code → validation error (400)
- Null problemId → validation error (400)
- Judge0 timeout → "Time Limit Exceeded" verdict
- Hidden test case masking in SUBMIT mode → expected/actual output nullified for hidden cases
- JSON output with different whitespace → `outputsMatch()` normalizes and compares correctly

### Test Changes

No new test files will be created. The existing `DsabgJudgeServiceApplicationTests.java` (Spring Boot application context test) remains unchanged. Validation is through build compilation and manual API testing.


# Delivery Steps

### ✓ Step 1: Remove hardcoded test code and fix controller issues
Remove hardcoded Two Sum test code from Judge0TestController and fix request mutation in JudgeTestController.
- Replace hardcoded source code in `Judge0TestController.execute()` with a parameterized `POST /judge/test/execute` endpoint accepting `Judge0SubmissionRequest`.
- Remove `request.setExecutionMode()` calls in `JudgeTestController` — pass mode directly without mutating the DTO.
- Add `@Valid` and validation annotations (`@NotNull`, `@NotBlank`, `@Min(1)`) to `CodeSubmissionRequest` fields.
- Update `JudgeTestController` methods to use `@Valid @RequestBody`.

### ✓ Step 2: Improve output comparison and add global exception handler
Enhance the output comparison logic and add centralized error handling.
- Improve `outputsMatch()` in `CodeExecutionService` to handle whitespace normalization for JSON arrays and numeric type coercion (e.g., integer vs float).
- Create new `GlobalExceptionHandler.java` with handlers for `IllegalStateException` (502), `IllegalArgumentException` (400), and `RuntimeException` (500), returning structured JSON error responses.
- Add a new `ErrorResponse` DTO for consistent error response format.

### ✓ Step 3: Add time/memory limit configuration and build verification
Add configurable execution limits and verify the build compiles.
- Add `timeLimit` and `memoryLimit` fields to `ProblemLanguageConfigResponse` (optional — only used if Problem Service provides them).
- Update `Judge0Service.execute()` to pass `time_limit` and `memory_limit` in the Judge0 submission body when available.
- Add corresponding properties in `application.properties` as fallback defaults.
- Run `mvnw.cmd clean compile` to verify the build succeeds with no compilation errors.
- Fix any compilation errors that arise.

### ✓ Step 4: Integration testing and multi-problem verification
Start the Judge Service and run end-to-end API tests against real Judge0 and Problem Service.
- Check that required services (Judge0 on port 2358, Problem Service on port 8085) are running.
- Start the Judge Service application on port 8087.
- Test the Two Sum problem (problemId 1) via `POST /judge/run` to verify the 8/8 test case flow still works.
- Test other problem types (Reverse String, Palindrome Number, Maximum Subarray, Binary Search) if available in Problem Service.
- Test error scenarios: invalid problemId, missing fields, compilation errors.
- Test the parameterized `POST /judge/test/execute` endpoint.
- Report test results and any remaining limitations.