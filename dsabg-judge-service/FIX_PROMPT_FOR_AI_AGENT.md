# DSABG Judge Service — Complete Fix Prompt for AI Agent

## Objective

Fix the DSABG Judge Service so that it works end-to-end: users submit Java code, the service generates a wrapper, sends it to Judge0, executes it, and returns correct results. Currently, **nothing is working** — submissions fail at various points. You need to diagnose and fix all issues systematically.

---

## 1. Project Overview

### What It Is

**DSA Battle Grounds (DSABG)** is a LeetCode-style coding platform. The **Judge Service** is the backend microservice responsible for:

1. Receiving code submissions from the frontend
2. Fetching problem configuration and test cases from the Problem Service
3. Generating a Java wrapper that converts JSON inputs to Java objects, invokes the user's solution, and formats the output as JSON
4. Submitting the generated code to Judge0 for compilation and execution
5. Comparing actual output with expected output
6. Returning pass/fail results per test case

### Technology Stack

- **Java 21** with **Spring Boot 4.1.2**
- **Spring Cloud** (Eureka, Config Server, OpenFeign)
- **MySQL** database (`dsabg_judge_db`)
- **Judge0** for code execution sandbox (REST API at `http://localhost:2358`)
- **Maven** for build
- **Lombok** for boilerplate reduction

### Project Root

```
D:\workspace\DSA_BattleGrounds\dsabg-judge-service\
```

### Required Infrastructure

The service depends on these running services:

| Service | Host | Port | Purpose |
|---------|------|------|---------|
| MySQL | localhost | 3306 | Database `dsabg_judge_db` |
| Eureka Server | localhost | 8761 | Service discovery |
| Config Server | localhost | 8888 | Externalized configuration |
| Judge0 | localhost | 2358 | Code execution sandbox |
| Problem Service | (via Eureka) | — | Provides problem config and test cases |

Environment variables needed:
- `DB_PASSWORD` — MySQL root password
- `JUDGE0_BASE_URL` (default: `http://localhost:2358`)
- `JUDGE0_API_KEY` (optional)

---

## 2. Complete File Inventory

### Main Source Files (32 files)

#### Application Entry Point
- `src/main/java/com/dsabg/dsabgjudgeservice/DsabgJudgeServiceApplication.java`

#### Controllers (3 files)
- `src/main/java/com/dsabg/dsabgjudgeservice/controller/JudgeTestController.java` — **Main API endpoints**: `/judge/run`, `/judge/submit`
- `src/main/java/com/dsabg/dsabgjudgeservice/controller/Judge0TestController.java` — Direct Judge0 testing
- `src/main/java/com/dsabg/dsabgjudgeservice/controller/ProblemConfigTestController.java` — Config testing

#### Services (5 files) — **CORE LOGIC**
- `src/main/java/com/dsabg/dsabgjudgeservice/service/CodeExecutionService.java` (514 lines) — Orchestrates execution: fetches config, generates wrapper, submits to Judge0, compares output
- `src/main/java/com/dsabg/dsabgjudgeservice/service/JavaWrapperGenerator.java` (359 lines) — Generates Java wrapper code, delegates to execution strategies
- `src/main/java/com/dsabg/dsabgjudgeservice/service/Judge0Service.java` (301 lines) — Judge0 REST client: submits code, polls for results
- `src/main/java/com/dsabg/dsabgjudgeservice/service/WrapperTemplate.java` (293 lines) — Generates the Java wrapper template using StringBuilder (avoids text block escaping issues)

#### Execution Strategies (3 files)
- `src/main/java/com/dsabg/dsabgjudgeservice/service/strategy/ExecutionStrategy.java` — Interface: `canHandle()`, `generateWrapper()`
- `src/main/java/com/dsabg/dsabgjudgeservice/service/strategy/StandardMethodExecutionStrategy.java` (198 lines) — Single method invocation (e.g., `twoSum`, `isValid`)
- `src/main/java/com/dsabg/dsabgjudgeservice/service/strategy/DesignProblemExecutionStrategy.java` (139 lines) — ops/vals format (e.g., MinStack)

#### Type Handlers (8 files)
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/TypeHandler.java` — Interface: `handles()`, `toJavaExpression()`, `toOutputFormatter()`
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/TypeHandlerRegistry.java` (60 lines) — Registry for handler lookup by type string
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/PrimitiveTypeHandler.java` (103 lines) — int, long, double, float, short, byte, boolean, char
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/StringTypeHandler.java` (50 lines) — String, java.lang.String
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/ArrayTypeHandler.java` (101 lines) — `T[]` including multidimensional
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/CollectionTypeHandler.java` (167 lines) — List, Set, Map, Collection, Iterable
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/ListNodeTypeHandler.java` (65 lines) — Linked list JSON ↔ Java
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/TreeNodeTypeHandler.java` (88 lines) — Binary tree JSON ↔ Java
- `src/main/java/com/dsabg/dsabgjudgeservice/service/type/ObjectTypeHandler.java` (67 lines) — Dynamic Object type

#### Client (1 file)
- `src/main/java/com/dsabg/dsabgjudgeservice/client/ProblemServiceClient.java` (25 lines) — Feign client for Problem Service

#### DTOs (9 files)
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/request/CodeSubmissionRequest.java` — Request: problemId, language, sourceCode
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/request/ExecutionMode.java` — Enum: RUN, SUBMIT
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/request/Judge0SubmissionRequest.java`
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/CodeExecutionResponse.java` — Response: verdict, passedTestCases, testCaseResults
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/TestCaseResult.java` — Per-test-case: inputData, expectedOutput, actualOutput, status, executionTime, memory
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/TestCaseResponse.java` — From Problem Service: testCaseId, inputData, expectedOutput, isHidden
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/ProblemLanguageConfigResponse.java` — Config: className, methodName, returnType, parameterTypes, parameterNames, starterCode, timeLimit, memoryLimit
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/Judge0SubmissionResponse.java` — Judge0 response: stdout, stderr, status, time, memory
- `src/main/java/com/dsabg/dsabgjudgeservice/dto/response/ErrorResponse.java`

#### Configuration (1 file)
- `src/main/java/com/dsabg/dsabgjudgeservice/config/Judge0Config.java`

#### Exception Handling (1 file)
- `src/main/java/com/dsabg/dsabgjudgeservice/exception/GlobalExceptionHandler.java`

#### Configuration
- `src/main/resources/application.properties` (33 lines)

### Test Files (10 files)

- `src/test/java/com/dsabg/dsabgjudgeservice/DsabgJudgeServiceApplicationTests.java` — Spring context test (fails without infrastructure)
- `src/test/java/com/dsabg/dsabgjudgeservice/service/JavaWrapperGeneratorTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/OutputNormalizerTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/WrapperTemplateTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/strategy/StandardMethodExecutionStrategyTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/strategy/DesignProblemExecutionStrategyTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/type/CollectionTypeHandlerTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/type/ListNodeTypeHandlerTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/type/TreeNodeTypeHandlerTest.java`
- `src/test/java/com/dsabg/dsabgjudgeservice/service/type/TypeHandlerRegistryTest.java`

### Build
- `pom.xml` (153 lines) — Spring Boot 4.1.2, Java 21, Spring Cloud 2025.1.4

### Documentation
- `FRONTEND_INTEGRATION_GUIDE.md` — 1,048-line guide for frontend integration

---

## 3. Architecture — How It Works

### Execution Flow

```
Frontend POST /judge/run or /judge/submit
    |
    v
JudgeTestController
    |
    v
CodeExecutionService.execute()
    |
    ├── 1. ProblemServiceClient.getLanguageConfig(problemId, language)
    |      → ProblemLanguageConfigResponse (className, methodName, returnType, parameterTypes, parameterNames)
    |
    ├── 2. Judge0Service.resolveLanguageId(language)
    |      → Judge0 language ID (cached)
    |
    ├── 3. ProblemServiceClient.getTestCases(problemId, mode)
    |      → List<TestCaseResponse> (inputData, expectedOutput, isHidden)
    |
    ├── 4. JavaWrapperGenerator.generateForAllTestCases()
    |      → Single Java source string executing ALL test cases
    |      |
    |      ├── Detects design problem (ops/vals) vs standard method
    |      ├── For each test case:
    |      │   ├── TypeHandlerRegistry.toJavaExpression() — JSON → Java expression
    |      │   ├── Generates method invocation code
    |      │   └── Generates output formatting code
    |      └── WrapperTemplate.build() — Assembles complete Java source
    |
    ├── 5. Judge0Service.execute()
    |      → Base64 encode, submit, poll for result
    |
    ├── 6. parseBatchedOutput()
    |      → Parse JSON lines from stdout into TestCaseResult objects
    |
    └── 7. outputsMatch() — JSON-structure-aware comparison
           → Build CodeExecutionResponse with verdict
```

### Generated Java Wrapper Structure

The wrapper generated by `WrapperTemplate.build()` looks like:

```java
import java.util.*;
import java.lang.reflect.Array;

// User's submitted code (e.g., class Solution { ... })

public class Main {
    public static void main(String[] args) {
        try {
            // Test case execution code (one try-catch per test case)
            // Each test case outputs: {"output":"...","error":null,"time":0.001,"memory":12345}
        } catch (Throwable e) {
            System.err.println(e.getClass().getSimpleName() + ": " + e.getMessage());
            System.exit(1);
        }
    }

    // Helper methods:
    // - buildResult() — formats per-test-case JSON output
    // - format() — converts Java objects to JSON strings
    // - quoteJson() — escapes strings for JSON
    // - map() — creates LinkedHashMap from varargs
    // - formatListNode() — linked list to JSON array (conditional)
    // - formatTreeNode() — binary tree to JSON array (conditional)
}
```

### Key Design Decisions

1. **Batched execution**: All test cases are executed in ONE Judge0 submission to avoid redundant Java compilation.
2. **Type handler system**: Extensible type conversion via `TypeHandler` interface with registry pattern.
3. **Execution strategy pattern**: `StandardMethodExecutionStrategy` for single-method problems, `DesignProblemExecutionStrategy` for ops/vals format.
4. **Output comparison**: JSON-structure-aware with numeric coercion (int vs float), not raw string comparison.
5. **Automatic imports**: `import java.util.*;` and `import java.lang.reflect.Array;` are added automatically.

---

## 4. API Endpoints

### Main Endpoints

```
POST /judge/run
POST /judge/submit
```

**Request body:**
```json
{
  "problemId": 1,
  "language": "java",
  "sourceCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        // solution\n    }\n}"
}
```

**Response:**
```json
{
  "verdict": "Accepted",
  "passedTestCases": 5,
  "totalTestCases": 5,
  "executionTime": 0.012,
  "memory": 12345,
  "testCaseResults": [
    {
      "testCaseId": 1,
      "inputData": {"nums": [2,7,11,15], "target": 9},
      "expectedOutput": [0, 1],
      "actualOutput": [0, 1],
      "status": "Accepted",
      "passed": true,
      "executionTime": 0.001,
      "memory": 12345
    }
  ]
}
```

**Verdict values:** `Accepted`, `Wrong Answer`, `Compilation Error`, `Runtime Error`, `Time Limit Exceeded`

### Testing Endpoints

```
GET  /judge/test/{problemId}/config/{language}     — Problem config
GET  /judge/test/{problemId}/test-cases            — Test cases
POST /judge/test/{problemId}/generate/{language}   — Wrapper generation
```

---

## 5. Problem Configuration Format

The `ProblemLanguageConfigResponse` contains:

| Field | Type | Example |
|-------|------|---------|
| `className` | String | `"Solution"` |
| `methodName` | String | `"twoSum"` |
| `returnType` | String | `"int[]"` |
| `parameterTypes` | JSON array string | `["int[]", "int"]` |
| `parameterNames` | JSON array string | `["nums", "target"]` |
| `starterCode` | String | Starter code for editor |
| `timeLimit` | Double | `8.0` |
| `memoryLimit` | Integer | `128000` |

### Test Case Format

Each `TestCaseResponse` contains:

| Field | Type | Example |
|-------|------|---------|
| `testCaseId` | Long | `1` |
| `inputData` | JSON string | `{"nums": [2,7,11,15], "target": 9}` |
| `expectedOutput` | JSON string | `[0, 1]` |
| `isHidden` | Boolean | `false` |

---

## 6. Supported Problem Types

### 1. Standard Method Problems

**Config:**
```
className: "Solution"
methodName: "twoSum"
returnType: "int[]"
parameterTypes: ["int[]", "int"]
parameterNames: ["nums", "target"]
```

**Input:** `{"nums": [2,7,11,15], "target": 9}`
**Expected:** `[0, 1]`

### 2. Linked List Problems

**Config:**
```
className: "Solution"
methodName: "reverseList"
returnType: "ListNode"
parameterTypes: ["ListNode"]
parameterNames: ["head"]
```

**Input:** `{"head": [1, 2, 3]}`
**Expected:** `[3, 2, 1]`

### 3. Binary Tree Problems

**Config:**
```
className: "Solution"
methodName: "levelOrder"
returnType: "List<List<Integer>>"
parameterTypes: ["TreeNode"]
parameterNames: ["root"]
```

**Input:** `{"root": [1, 2, 3, null, 4]}`
**Expected:** `[[1], [2, 3], [4]]`

### 4. Design Problems (ops/vals format)

**Config:**
```
className: "MinStack"
methodName: "push"
returnType: "void"
parameterTypes: ["int"]
parameterNames: ["val"]
```

**Input:**
```json
{
  "ops": ["MinStack", "push", "push", "getMin"],
  "vals": [[], [1], [2], []]
}
```

**Expected:** `[null, null, null, 1]`

### 5. Collection Problems

**Config:**
```
className: "Solution"
methodName: "someMethod"
returnType: "List<Integer>"
parameterTypes: ["List<Integer>"]
parameterNames: ["nums"]
```

### 6. Void Methods with Mutable Parameters

The output is derived from the modified parameter.

---

## 7. Known Issues — What's Broken

### Issue 1: Generated Java Compilation Errors

**Symptom:** Judge0 returns compilation errors like:
```
Main.java:79: error: ')' expected
Main.java:79: error: ';' expected
Main.java:79: error: unclosed string literal
14 errors
```

**Root cause:** The `WrapperTemplate.java` file generates Java code using `StringBuilder.append()`. The escaping of backslashes and quotes in the `buildResult()`, `quoteJson()`, and `format()` helper methods may produce malformed Java source code. Specifically:

- `WrapperTemplate.java` lines 99-148 (`appendBuildResult`): The JSON string escaping uses complex backslash patterns that may not produce valid Java.
- `WrapperTemplate.java` lines 191-228 (`appendQuoteJson`): Same issue with character escaping.

**What to check:** Generate a wrapper for a simple Two Sum problem and inspect the actual generated Java source. Look for:
- Unclosed string literals
- Incorrect escape sequences
- Missing semicolons
- Unbalanced braces

### Issue 2: Application Startup Failures

**Symptom:** Spring Boot fails to start with circular dependency or bean instantiation errors.

**Previous fixes applied:**
- `ArrayTypeHandler` and `CollectionTypeHandler` use `ObjectProvider<TypeHandler>` for lazy resolution
- `@Autowired` annotation on Spring constructors
- Separate `List<TypeHandler>` constructor for unit tests

**What to verify:** The application context loads without circular dependency errors. If it still fails, check the exact error message.

### Issue 3: Batched Execution Output Parsing

**Symptom:** The batched execution generates output, but `parseBatchedOutput()` in `CodeExecutionService.java` fails to parse it correctly.

**Root cause:** The `buildResult()` method in the generated wrapper produces JSON lines, but the escaping may not match what `parseBatchedOutput()` expects.

**What to check:** The `buildResult()` method output format must exactly match the parsing logic in `CodeExecutionService.parseBatchedOutput()` (lines 446-512).

### Issue 4: Type Handler Resolution

**Symptom:** `toJavaExpression()` throws `IllegalArgumentException: Unsupported Java parameter type` for certain types.

**What to check:**
- `PrimitiveTypeHandler` handles: int, long, double, float, short, byte, boolean, char (and wrappers)
- `StringTypeHandler` handles: String, java.lang.String
- `ArrayTypeHandler` handles: types ending with `[]`
- `CollectionTypeHandler` handles: List<T>, Set<T>, Map<K,V>, etc.
- `ListNodeTypeHandler` handles: `ListNode`
- `TreeNodeTypeHandler` handles: `TreeNode`
- `ObjectTypeHandler` handles: Object, java.lang.Object

**Gap:** `Character` type is handled by `PrimitiveTypeHandler` (priority 100), but `StringTypeHandler` also has priority 100. Check if there's a conflict.

### Issue 5: Judge0 Integration

**Symptom:** Submissions to Judge0 fail, timeout, or return unexpected results.

**What to check:**
- Judge0 is running at `http://localhost:2358`
- The base64 encoding/decoding works correctly
- Polling interval is 500ms with max 120 attempts (60s timeout)
- Language ID resolution works (cached language list)

### Issue 6: Problem Service Connectivity

**Symptom:** Feign client calls to Problem Service fail.

**What to check:**
- Problem Service is registered with Eureka
- Feign client URL paths match the Problem Service endpoints
- Network connectivity between services

---

## 8. What You Need to Do

### Phase 1: Make the Application Start

1. **Verify Spring Boot context loads** without circular dependency errors.
2. **Run the unit tests** to confirm the type handlers and wrapper generation work:
   ```
   .\mvnw.cmd test -Dtest="!*ApplicationTests"
   ```
3. If tests fail, fix the failing tests first before proceeding.

### Phase 2: Fix Generated Java Code

1. **Generate a wrapper for Two Sum** and inspect the actual Java source code:
   - Use `JavaWrapperGenerator.generateForAllTestCases()` with a simple Two Sum config
   - Print the generated source to console
   - Check for syntax errors, unclosed strings, incorrect escaping

2. **Fix `WrapperTemplate.java`** if the generated code has issues:
   - The `appendBuildResult()` method must produce valid Java that correctly escapes JSON strings
   - The `appendQuoteJson()` method must produce valid Java that escapes special characters
   - The `appendFormat()` method must produce valid Java that converts objects to JSON

3. **Verify the generated code compiles** by:
   - Copying the generated source to a temporary file
   - Compiling it with `javac`
   - Fixing any compilation errors in the template

### Phase 3: Fix Judge0 Integration

1. **Test Judge0 connectivity:**
   ```
   curl http://localhost:2358/languages
   ```
2. **Test a simple submission** using the `Judge0TestController` or direct curl.
3. **Verify base64 encoding/decoding** in `Judge0Service.java`.
4. **Check polling** — ensure the service stops polling when Judge0 returns a terminal status.

### Phase 4: Fix End-to-End Execution

1. **Start all required services:** MySQL, Eureka, Config Server, Judge0, Problem Service
2. **Start the Judge Service**
3. **Submit a Two Sum solution** via POST `/judge/run`
4. **Check logs** for `[PERF]` timing measurements
5. **Verify the response** contains correct verdict and test case results

### Phase 5: Test All Problem Types

1. **Standard method:** Two Sum, Valid Parentheses
2. **Linked list:** Reverse Linked List
3. **Binary tree:** Level Order Traversal
4. **Design problem:** MinStack
5. **Collections:** Problems using List, Set, Map
6. **Void methods:** Problems with mutable parameter output

### Phase 6: Performance Verification

1. **Measure RUN latency** for a simple problem (target: < 10 seconds)
2. **Measure SUBMIT latency** (target: < 20 seconds)
3. **Count Judge0 submissions** — should be 1 per RUN/SUBMIT (batched execution)
4. **Check `[PERF]` logs** for bottleneck identification

---

## 9. Critical Files to Focus On

### Most Likely to Contain Bugs

1. **`WrapperTemplate.java`** — The generated Java code escaping is the #1 suspect for compilation errors. Every `sb.append()` call that contains backslashes or quotes needs careful verification.

2. **`JavaWrapperGenerator.java`** — The batched wrapper generation logic. Check `generateBatchedStandardMethodWrapper()` and `generateBatchedDesignProblemWrapper()`.

3. **`CodeExecutionService.java`** — The `parseBatchedOutput()` method must correctly parse the JSON lines produced by `buildResult()`.

4. **`Judge0Service.java`** — Base64 encoding, submission, and polling logic.

5. **`StandardMethodExecutionStrategy.java`** — Single test case wrapper generation.

6. **`TypeHandlerRegistry.java`** — Handler lookup and type resolution.

### Configuration

7. **`application.properties`** — Service URLs, database config, Judge0 settings.

8. **`ProblemServiceClient.java`** — Feign client paths must match Problem Service endpoints.

---

## 10. Debugging Tips

### Generate and Inspect Wrapper Code

Add a temporary debug endpoint or log statement to print the generated Java source:

```java
log.info("=== GENERATED WRAPPER ===\n{}", wrapperSource);
```

Look for:
- Unclosed string literals (`"` without matching `"`)
- Incorrect escape sequences (`\"` vs `\\"`)
- Missing semicolons at end of statements
- Unbalanced braces `{}`
- Correct Java syntax in all helper methods

### Test Judge0 Directly

Use curl to test Judge0 without the Judge Service:

```bash
curl -X POST http://localhost:2358/submissions?base64_encoded=true&wait=false \
  -H "Content-Type: application/json" \
  -d '{
    "source_code": "<base64_encoded_java_code>",
    "language_id": 91,
    "time_limit": 8,
    "memory_limit": 128000
  }'
```

Language ID 91 is Java (OpenJDK 21).

### Check Service Connectivity

```bash
# Eureka
curl http://localhost:8761/eureka/apps

# Config Server
curl http://localhost:8888/actuator/health

# Judge0
curl http://localhost:2358/languages

# Problem Service (via Eureka or direct)
curl http://localhost:8082/problem/internal/1/language-config/java
```

### Log Analysis

Look for these log patterns:
- `[PERF]` — Performance timing measurements
- `[Judge0Service]` — Judge0 submission and polling
- `ERROR` — Any errors in the application logs
- `WARN` — Warnings about fallback execution

---

## 11. Test Data

### Two Sum Example

**Problem ID:** 1 (check your database)

**Config:**
```json
{
  "className": "Solution",
  "methodName": "twoSum",
  "returnType": "int[]",
  "parameterTypes": ["int[]", "int"],
  "parameterNames": ["nums", "target"]
}
```

**Test Case:**
```json
{
  "inputData": "{\"nums\":[2,7,11,15],\"target\":9}",
  "expectedOutput": "[0,1]"
}
```

**User Code:**
```java
class Solution {
    public int[] twoSum(int[] nums, int target) {
        HashMap<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            int complement = target - nums[i];
            if (map.containsKey(complement)) {
                return new int[] { map.get(complement), i };
            }
            map.put(nums[i], i);
        }
        return new int[] {};
    }
}
```

### Valid Parentheses Example

**Config:**
```json
{
  "className": "Solution",
  "methodName": "isValid",
  "returnType": "boolean",
  "parameterTypes": ["String"],
  "parameterNames": ["s"]
}
```

**Test Case:**
```json
{
  "inputData": "{\"s\":\"()\"}",
  "expectedOutput": "true"
}
```

### MinStack Design Problem Example

**Config:**
```json
{
  "className": "MinStack",
  "methodName": "push",
  "returnType": "void",
  "parameterTypes": ["int"],
  "parameterNames": ["val"]
}
```

**Test Case:**
```json
{
  "inputData": "{\"ops\":[\"MinStack\",\"push\",\"push\",\"getMin\"],\"vals\":[[],[1],[2],[]]}",
  "expectedOutput": "[null,null,null,1]"
}
```

---

## 12. Common Pitfalls

1. **String escaping in generated code:** The `WrapperTemplate.java` uses `sb.append()` with escaped characters. A single wrong backslash can break the entire generated Java source.

2. **JSON parsing in `parseBatchedOutput()`:** The output from `buildResult()` must be valid JSON. If escaping is wrong, parsing fails silently.

3. **Type handler priority conflicts:** `PrimitiveTypeHandler` and `StringTypeHandler` both have priority 100. The registry sorts by priority descending, so the order is undefined for equal priorities.

4. **Judge0 language ID:** The language ID resolution caches the list. If Judge0 changes its language list, the cache must be invalidated.

5. **Feign client timeouts:** If Problem Service is slow, Feign may timeout before returning config/test cases.

6. **Base64 encoding:** Judge0 expects base64-encoded source code. If encoding fails, Judge0 returns a compilation error.

7. **Batched vs individual execution:** The service tries batched first, falls back to individual. If batched always fails, you'll see N Judge0 submissions instead of 1.

---

## 13. Success Criteria

The fix is complete when:

1. ✅ Application starts without errors (with all required services running)
2. ✅ All 83+ unit tests pass
3. ✅ Two Sum submission returns `Accepted` with correct test case results
4. ✅ Valid Parentheses submission works
5. ✅ Linked list problem works (if configured)
6. ✅ Design problem (MinStack) works (if configured)
7. ✅ Generated Java code compiles without errors in Judge0
8. ✅ RUN mode returns results in < 10 seconds for simple problems
9. ✅ SUBMIT mode works with hidden test case masking
10. ✅ No circular dependency or bean instantiation errors

---

## 14. Build and Run Commands

### Build
```powershell
cd D:\workspace\DSA_BattleGrounds\dsabg-judge-service
.\mvnw.cmd clean compile
```

### Run Tests
```powershell
.\mvnw.cmd test -Dtest="!*ApplicationTests"
```

### Run Application
```powershell
$env:DB_PASSWORD="your_mysql_password"
.\mvnw.cmd spring-boot:run
```

### Package
```powershell
.\mvnw.cmd clean package -DskipTests
```

---

## 15. Important Notes

- **Do NOT modify the database schema.** The existing `problem_language_configs` and `problem_test_cases` tables are correct.
- **Do NOT change the API contract.** The request/response DTOs must remain compatible with the frontend.
- **Do NOT break existing Judge0 integration.** Preserve the submission, polling, and result parsing flow.
- **Do NOT hardcode problem IDs.** All logic must be configuration-driven.
- **Preserve batched execution.** The optimization of executing all test cases in one Judge0 submission is critical for performance.
- **The `WrapperTemplate.java` file is the most likely source of bugs.** Focus your debugging effort there first.
