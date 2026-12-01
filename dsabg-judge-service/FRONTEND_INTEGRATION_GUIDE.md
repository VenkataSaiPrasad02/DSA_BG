# DSABG Judge Service — Frontend Integration Guide

## Complete API Specification for Frontend AI Agent

This document provides everything a frontend AI agent needs to integrate with the DSABG Judge Service. It covers all API endpoints, request/response formats, supported problem types, error handling, and the complete execution flow.

---

## 1. Service Overview

### What is the Judge Service?

The DSABG Judge Service is a **Spring Boot microservice** that receives code submissions, compiles and executes them via **Judge0** (a sandboxed code execution engine), and returns detailed results. It is **configuration-driven** — no problem-specific Java code is needed. The service reads problem configuration from the Problem Service, generates a Java wrapper dynamically, submits it to Judge0, and compares the output against expected results.

### Key Facts

| Property | Value |
|---|---|
| **Service Name** | `dsabg-judge-service` |
| **Port** | `8087` |
| **Base Path** | `/judge` |
| **Language** | Java (Spring Boot) |
| **Execution Engine** | Judge0 (sandboxed) |
| **Service Discovery** | Eureka (port 8761) |
| **Config Server** | Spring Cloud Config (port 8888) |

### Supported Problem Types

1. **Standard Method Problems** — Single method invocation (e.g., Two Sum, Palindrome)
2. **Linked List Problems** — JSON array ↔ ListNode conversion
3. **Binary Tree Problems** — JSON array ↔ TreeNode conversion
4. **Design Problems** — Sequence of operations on a class instance (e.g., MinStack)
5. **Collection Problems** — List, Set, Map input/output
6. **Void Methods** — Methods that modify parameters in-place

---

## 1.5 LeetCode-Style Java Coding Experience

### What Users Write

Users write **only the solution class and method**. The platform handles everything else automatically:

```java
class Solution {
    public int[] twoSum(int[] nums, int target) {
        HashMap<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            int complement = target - nums[i];
            if (map.containsKey(complement)) {
                return new int[]{map.get(complement), i};
            }
            map.put(nums[i], i);
        }
        return new int[]{};
    }
}
```

### What Users Do NOT Need to Write

The platform automatically provides:

- **Imports**: `java.util.*`, `java.io.*`, `java.math.*` are included automatically. Users can use `HashMap`, `Stack`, `ArrayList`, etc. without writing `import` statements.
- **Main method**: The platform generates a `public class Main` with `main(String[] args)` that invokes the user's solution.
- **Input parsing**: JSON test case inputs are automatically converted to Java types (`int[]`, `String`, `ListNode`, etc.).
- **Output formatting**: Method return values are automatically converted to JSON-compatible output.
- **Wrapper code**: No Judge0-specific code, no class renaming, no boilerplate.

### How It Works

1. User writes `class Solution { public int[] twoSum(...) { ... } }`
2. Frontend sends the source code to `/judge/run` or `/judge/submit`
3. Judge Service reads the problem configuration (`class_name`, `method_name`, `parameter_types`, `return_type`)
4. Judge Service generates a wrapper that:
   - Adds `import java.util.*; import java.lang.reflect.Array;`
   - Includes the user's code as-is
   - Creates `public class Main` with `main()` that invokes the configured method
   - Converts JSON inputs to Java types
   - Converts the method's return value to JSON output
5. The generated code is compiled and executed by Judge0
6. Output is compared against expected results

### Supported Data Types (Automatic Conversion)

| Java Type | JSON Input | Notes |
|---|---|---|
| `int`, `long`, `double`, `boolean` | `42`, `3.14`, `true` | Primitives and wrappers |
| `String` | `"hello"` | Quoted string |
| `int[]`, `String[]` | `[1, 2, 3]` | Including multidimensional arrays |
| `List<Integer>`, `Set<String>` | `[1, 2, 3]` | Generic collections |
| `Map<String, Integer>` | `{"key": 1}` | Key-value maps |
| `ListNode` | `[1, 2, 3]` | Linked list (user's starter code defines the class) |
| `TreeNode` | `[1, 2, 3, null, 4]` | Binary tree (level-order, user's starter code defines the class) |

---

## 2. API Endpoints

### 2.1 Submit Code for Execution (Main Endpoint)

These are the **primary endpoints** the frontend should use.

#### RUN Mode — Execute Public Test Cases

```
POST http://localhost:8087/judge/run
Content-Type: application/json
```

**Request Body:**

```json
{
  "problemId": 1,
  "language": "java",
  "sourceCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        // user code here\n        return new int[]{0, 1};\n    }\n}"
}
```

**Behavior:** Executes only **public** test cases. Used for the "Run Code" button.

#### SUBMIT Mode — Execute All Test Cases Including Hidden

```
POST http://localhost:8087/judge/submit
Content-Type: application/json
```

**Request Body:** Same as RUN mode.

**Behavior:** Executes **all active** test cases, including hidden ones. Used for the "Submit" button. In the response, hidden test case details (input/output) are masked.

### 2.2 Request DTO — `CodeSubmissionRequest`

```java
@Data
public class CodeSubmissionRequest {
    @NotNull(message = "Problem ID is required")
    private Long problemId;

    @NotBlank(message = "Language is required")
    private String language;

    @NotBlank(message = "Source code is required")
    private String sourceCode;

    private ExecutionMode executionMode;  // Optional: RUN or SUBMIT
}
```

**Field Descriptions:**

| Field | Type | Required | Description |
|---|---|---|---|
| `problemId` | `Long` | ✅ Yes | The unique ID of the problem (from Problem Service) |
| `language` | `String` | ✅ Yes | Programming language identifier (e.g., `"java"`, `"python"`, `"cpp"`) |
| `sourceCode` | `String` | ✅ Yes | The user's complete source code as a string |
| `executionMode` | `Enum` | ❌ No | `RUN` or `SUBMIT`. Defaults to `SUBMIT` if not specified |

**Language Values:** The `language` field is matched against Judge0's available languages. Common values: `"java"`, `"python"`, `"cpp"`, `"c"`, `"javascript"`. The service resolves the language name to a Judge0 language ID automatically.

### 2.3 Response DTO — `CodeExecutionResponse`

```json
{
  "executionMode": "RUN",
  "verdict": "Accepted",
  "passedTestCases": 5,
  "totalTestCases": 5,
  "executionTime": 1.234,
  "memory": 35840,
  "testCaseResults": [
    {
      "testCaseId": 1,
      "passed": true,
      "expectedOutput": "[0,1]",
      "actualOutput": "[0,1]",
      "status": "Accepted",
      "executionTime": 0.234,
      "memory": 35840
    }
  ]
}
```

**Field Descriptions:**

| Field | Type | Description |
|---|---|---|
| `executionMode` | `String` | `"RUN"` or `"SUBMIT"` |
| `verdict` | `String` | Overall result: `"Accepted"`, `"Wrong Answer"`, `"Compilation Error"`, `"Runtime Error"`, `"Time Limit Exceeded"` |
| `passedTestCases` | `int` | Number of test cases that passed |
| `totalTestCases` | `int` | Total number of test cases executed |
| `executionTime` | `double` | Total execution time across all test cases (seconds) |
| `memory` | `int` | Maximum memory used across all test cases (KB) |
| `testCaseResults` | `Array` | Detailed result for each test case |

### 2.4 Test Case Result — `TestCaseResult`

```json
{
  "testCaseId": 1,
  "passed": true,
  "inputData": "{\"nums\":[2,7,11,15],\"target\":9}",
  "expectedOutput": "[0,1]",
  "actualOutput": "[0,1]",
  "status": "Accepted",
  "executionTime": 0.234,
  "memory": 35840
}
```

**Field Descriptions:**

| Field | Type | Description |
|---|---|---|
| `testCaseId` | `Long` | Unique ID of the test case |
| `passed` | `boolean` | `true` if this test case passed |
| `inputData` | `String` | Input data (JSON string) for this test case. `null` for hidden test cases in SUBMIT mode. |
| `expectedOutput` | `String` | Expected output (JSON string). `null` for hidden test cases in SUBMIT mode. |
| `actualOutput` | `String` | Actual output from execution. `null` for hidden test cases in SUBMIT mode. |
| `status` | `String` | `"Accepted"`, `"Wrong Answer"`, `"Compilation Error"`, `"Runtime Error"`, `"Time Limit Exceeded"`, `"Error"` |
| `executionTime` | `double` | Execution time for this test case (seconds) |
| `memory` | `int` | Memory used for this test case (KB) |

### 2.5 Test Endpoints (Development/Testing Only)

These endpoints are for **testing and debugging**. The frontend should **not** use them in production.

#### Get Problem Configuration

```
GET http://localhost:8087/judge/test/{problemId}/config/{language}
```

Returns the `ProblemLanguageConfigResponse` for a problem:

```json
{
  "className": "Solution",
  "language": "java",
  "methodName": "twoSum",
  "parameterNames": "[\"nums\", \"target\"]",
  "parameterTypes": "[\"int[]\", \"int\"]",
  "returnType": "int[]",
  "starterCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        \n    }\n}",
  "timeLimit": 8.0,
  "memoryLimit": 128000
}
```

#### Get Test Cases

```
GET http://localhost:8087/judge/test/{problemId}/test-cases?executionMode=RUN
```

Returns a list of `TestCaseResponse` objects:

```json
[
  {
    "testCaseId": 1,
    "inputData": "{\"nums\":[2,7,11,15],\"target\":9}",
    "expectedOutput": "[0,1]",
    "isHidden": false,
    "isPublic": true,
    "isActive": true,
    "displayOrder": 1
  }
]
```

#### Direct Judge0 Execution (Advanced Testing)

```
POST http://localhost:8087/judge/test/execute
Content-Type: application/json
```

```json
{
  "source_code": "public class Main { public static void main(String[] args) { System.out.println(\"Hello\"); } }",
  "language_id": 91,
  "stdin": ""
}
```

Returns `Judge0SubmissionResponse` with raw Judge0 output.

---

## 3. Execution Flow

### Complete Request-to-Response Flow

```
Frontend sends POST /judge/run or /judge/submit
        |
        v
Judge Service receives CodeSubmissionRequest
        |
        v
Fetch problem configuration from Problem Service
        |  GET /problem/internal/{problemId}/language-config/{language}
        v
Fetch test cases from Problem Service
        |  GET /problem/internal/{problemId}/test-cases?executionMode=RUN|SUBMIT
        v
Resolve language name to Judge0 language ID
        |
        v
Generate single batched Java wrapper (all test cases in one submission)
        |
        v
Submit to Judge0 (async, base64 encoded) — ONE submission for ALL test cases
        |
        v
Poll for result (500ms interval, max 120 attempts = 60s)
        |  ┌─ Compilation Error → Return error response immediately
        |  └─ Success → Parse batched output
        v
Parse batched output (one JSON result per test case)
        |
        v
Compare each test case's actual output with expected output
        |
        v
Determine overall verdict:
    - Time Limit Exceeded (if any test case exceeded time limit)
    - Runtime Error (if any test case had a runtime error)
    - Accepted (if all test cases passed)
    - Wrong Answer (if any test case failed)
        |
        v
In SUBMIT mode: mask hidden test case details
        |
        v
Return CodeExecutionResponse to frontend
```

**Key Optimization:** All test cases are executed in a **single Judge0 submission** instead of one submission per test case. This eliminates redundant Java compilation and reduces Judge0 queue wait time. If batched execution fails for any reason, the service falls back to individual test case execution.

### Estimated Response Time

- **Configuration fetch**: ~50-200ms
- **Batched wrapper generation**: ~10-50ms
- **Single Judge0 submission**: ~2-10 seconds (compilation + all test cases)
- **Total (RUN, 3-5 test cases)**: ~3-15 seconds
- **Total (SUBMIT, 5-10 test cases)**: ~5-20 seconds
- **Maximum timeout**: ~60 seconds (120 polling attempts × 500ms)

**Before optimization:** Each test case required a separate Judge0 submission with its own Java compilation (~2-10s per test case). For 5 test cases, this meant 5 compilations + 5 queue waits = 20-40 seconds total.

**After optimization:** One Judge0 submission compiles once and runs all test cases. For 5 test cases, this is 1 compilation + 1 queue wait = 3-15 seconds total.

**Important:** The API is **synchronous** — the frontend should show a loading indicator and handle potential timeouts.

---

## 4. Supported Problem Types and Input/Output Formats

### 4.1 Standard Method Problems

**Configuration Example:**

```json
{
  "className": "Solution",
  "methodName": "twoSum",
  "returnType": "int[]",
  "parameterTypes": ["int[]", "int"],
  "parameterNames": ["nums", "target"],
  "starterCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        \n    }\n}"
}
```

**Test Case Input Format:**

```json
{
  "nums": [2, 7, 11, 15],
  "target": 9
}
```

**Expected Output Format:**

```json
[0, 1]
```

**How it works:**
1. The service reads `parameterTypes` and `parameterNames` from config
2. For each parameter, it converts the JSON value to a Java expression
3. It creates `new Solution().twoSum(nums, target)`
4. The result is serialized back to JSON and compared

### 4.2 Linked List Problems

**Configuration Example:**

```json
{
  "className": "Solution",
  "methodName": "reverseList",
  "returnType": "ListNode",
  "parameterTypes": ["ListNode"],
  "parameterNames": ["head"]
}
```

**Test Case Input Format:**

```json
{
  "head": [1, 2, 3]
}
```

**Expected Output Format:**

```json
[3, 2, 1]
```

**How it works:**
1. JSON array `[1, 2, 3]` is converted to `new ListNode(1, new ListNode(2, new ListNode(3)))`
2. Empty array `[]` is converted to `null`
3. Single element `[5]` is converted to `new ListNode(5)`
4. The returned `ListNode` is serialized back to a JSON array
5. Cycle detection prevents infinite traversal (max 10,000 nodes)

**Note:** The user's starter code should define the `ListNode` class. The service does not generate duplicate class definitions.

### 4.3 Binary Tree Problems

**Configuration Example:**

```json
{
  "className": "Solution",
  "methodName": "invertTree",
  "returnType": "TreeNode",
  "parameterTypes": ["TreeNode"],
  "parameterNames": ["root"]
}
```

**Test Case Input Format:**

```json
{
  "root": [1, 2, 3, null, 4]
}
```

**Expected Output Format:**

```json
[1, 3, 2, 4, null]
```

**How it works:**
1. JSON array is converted to a `TreeNode` structure using level-order traversal
2. `null` values represent missing nodes
3. Empty array `[]` is converted to `null`
4. The returned `TreeNode` is serialized back to a level-order JSON array
5. Trailing `null` values are trimmed from the output

### 4.4 Design Problems (Operation Sequence)

**Configuration Example:**

```json
{
  "className": "MinStack",
  "methodName": "push",
  "returnType": "void",
  "parameterTypes": ["int"],
  "parameterNames": ["val"]
}
```

**Test Case Input Format:**

```json
{
  "ops": ["MinStack", "push", "push", "getMin", "pop", "getMin"],
  "vals": [[], [1], [2], [], [], []]
}
```

**Expected Output Format:**

```json
[null, null, null, 1, null, 1]
```

**How it works:**
1. The service detects `ops` and `vals` fields in the input JSON
2. First operation matching `className` is treated as the constructor
3. Each subsequent operation is invoked on the same object instance
4. Constructor and void operations produce `null` in the output array
5. Value-returning operations produce their return value
6. The output is an array matching the operation sequence

### 4.5 Collection Problems

**Supported Types:**

| Type | JSON Input | Example |
|---|---|---|
| `List<Integer>` | Array | `[1, 2, 3]` |
| `List<List<Integer>>` | Nested array | `[[1, 2], [3, 4]]` |
| `Set<String>` | Array | `["a", "b", "c"]` |
| `Map<String, Integer>` | Object | `{"a": 1, "b": 2}` |
| `int[][]` | Nested array | `[[1, 2], [3, 4]]` |

### 4.6 Void Methods with Mutable Parameters

**Configuration Example:**

```json
{
  "className": "Solution",
  "methodName": "sortColors",
  "returnType": "void",
  "parameterTypes": ["int[]"],
  "parameterNames": ["nums"]
}
```

**Test Case Input:**

```json
{
  "nums": [2, 0, 2, 1, 1, 0]
}
```

**Expected Output:**

```json
[0, 0, 1, 1, 2, 2]
```

**How it works:**
1. The method is invoked with the parameter
2. Since the return type is `void`, the service outputs the modified parameter value
3. If the expected output is a JSON object, the service maps parameter names to output keys

---

## 5. Type Conversion Reference

### Supported Java Types and Their JSON Representations

| Java Type | JSON Input | JSON Output | Notes |
|---|---|---|---|
| `int` | `42` | `"42"` | Primitive, no null |
| `long` | `42` | `"42"` | Suffix `L` in generated code |
| `double` | `3.14` | `"3.14"` | Suffix `d` in generated code |
| `float` | `3.14` | `"3.14"` | Suffix `f` in generated code |
| `boolean` | `true` | `"true"` | |
| `char` | `"a"` | `"a"` | Single character string |
| `String` | `"hello"` | `""hello""` | Quoted in JSON output |
| `Integer` | `42` or `null` | `"42"` or `"null"` | Wrapper allows null |
| `int[]` | `[1, 2, 3]` | `"[1,2,3]"` | |
| `int[][]` | `[[1,2],[3,4]]` | `"[[1,2],[3,4]]"` | Multidimensional |
| `String[]` | `["a","b"]` | `"[\"a\",\"b\"]"` | |
| `List<Integer>` | `[1, 2, 3]` | `"[1,2,3]"` | |
| `List<List<Integer>>` | `[[1,2],[3,4]]` | `"[[1,2],[3,4]]"` | Nested |
| `Set<String>` | `["a","b"]` | `"[\"a\",\"b\"]"` | |
| `Map<String, Integer>` | `{"a":1}` | `"{\"a\":1}"` | |
| `ListNode` | `[1,2,3]` | `"[1,2,3]"` | Linked list |
| `TreeNode` | `[1,2,3,null,4]` | `"[1,2,3,null,4]"` | Binary tree |
| `Object` | Any JSON | Depends on shape | Dynamic dispatch |

### Null and Empty Handling

| Scenario | Behavior |
|---|---|
| `null` for primitive type | **Error** — throws `IllegalArgumentException` |
| `null` for wrapper type (e.g., `Integer`) | Converted to Java `null` |
| `null` for `ListNode` | Converted to Java `null` |
| `null` for `TreeNode` | Converted to Java `null` |
| Empty array `[]` for `ListNode` | Converted to Java `null` |
| Empty array `[]` for `TreeNode` | Converted to Java `null` |
| Empty array `[]` for `List<T>` | Converted to empty `ArrayList` |
| Empty array `[]` for `int[]` | Converted to `new int[]{}` |

---

## 6. Output Comparison Logic

The service uses **JSON-structure-aware comparison**, not raw string comparison. This means:

### Equivalent Outputs

```
[1,2,3]     ==  [1, 2, 3]        (whitespace tolerance)
[1,2,3]     ==  [1,2,3]          (exact match)
1           ==  1.0              (numeric coercion: int vs float)
true        ==  true             (boolean match)
"hello"     ==  "hello"          (string match)
```

### Non-Equivalent Outputs

```
[1,2,3]     !=  [1,2,4]          (different values)
[1,2]       !=  [1,2,3]          (different lengths)
{"a":1}     !=  {"a":2}          (different values)
null        !=  []               (null vs empty array)
```

### Comparison Rules

1. **JSON parsing**: Both expected and actual output are parsed as JSON
2. **Numeric coercion**: `1` equals `1.0` (double comparison)
3. **Array comparison**: Order-sensitive, element-by-element
4. **Object comparison**: Key-by-key, value comparison
5. **Text comparison**: Trimmed whitespace
6. **Fallback**: If JSON parsing fails, falls back to plain text comparison with whitespace normalization

---

## 7. Error Handling

### 7.1 Verdict Values

| Verdict | Meaning | Frontend Action |
|---|---|---|
| `Accepted` | All test cases passed | Show success message, green indicator |
| `Wrong Answer` | At least one test case failed | Show which test cases failed, red indicator |
| `Compilation Error` | Code did not compile | Show compilation error message |
| `Runtime Error` | Code crashed at runtime | Show runtime error message |
| `Time Limit Exceeded` | Code took too long | Show timeout message |

### 7.2 HTTP Error Responses

| HTTP Status | Cause | Frontend Action |
|---|---|---|
| `400 Bad Request` | Missing/invalid request fields | Show validation error |
| `500 Internal Server Error` | Judge0 unavailable, Problem Service error | Show generic error, retry option |
| `408 Request Timeout` | Execution took too long | Show timeout message |

### 7.3 Common Error Scenarios

1. **No test cases found**: Returns 500 with message "No test cases found for problem: X"
2. **No language config found**: Returns 500 from Problem Service
3. **Judge0 unavailable**: Returns 500 with "Sandbox connection failure"
4. **Unsupported type**: Returns 500 with "Unsupported Java parameter type: X"
5. **Missing input parameter**: Returns 500 with "Missing test input for parameter: X"

---

## 8. Frontend Integration Checklist

### 8.1 Code Submission Component

The frontend needs a component that:

1. **Displays a code editor** with the starter code pre-filled
2. **Has a "Run Code" button** → `POST /judge/run`
3. **Has a "Submit" button** → `POST /judge/submit`
4. **Shows a loading indicator** during execution (can take 5-60 seconds)
5. **Displays results** with verdict, passed/total test cases, and per-test-case details
6. **Handles errors** gracefully (compilation errors, runtime errors, timeouts)

### 8.2 Test Case Display

**Important:** `testCaseResults` is returned for **both** RUN and SUBMIT modes. The frontend should render per-test-case results for both modes.

For RUN mode, the frontend should show:

- Each test case's input (`inputData`), expected output, and actual output
- Whether it passed or failed
- Execution time and memory for each case

For SUBMIT mode, the frontend should show:

- Overall verdict and passed/total count
- **Per-test-case pass/fail status for ALL test cases** (including hidden ones)
- For visible test cases: input, expected output, actual output, execution time, and memory
- For hidden test cases: only `passed`, `status`, `executionTime`, and `memory` (input, expected output, and actual output are `null`)

**Key fields in `TestCaseResult`:**

| Field | RUN mode | SUBMIT (visible case) | SUBMIT (hidden case) |
|---|---|---|---|
| `testCaseId` | ✅ | ✅ | ✅ |
| `passed` | ✅ | ✅ | ✅ |
| `inputData` | ✅ | ✅ | `null` |
| `expectedOutput` | ✅ | ✅ | `null` |
| `actualOutput` | ✅ | ✅ | `null` |
| `status` | ✅ | ✅ | ✅ |
| `executionTime` | ✅ | ✅ | ✅ |
| `memory` | ✅ | ✅ | ✅ |

### 8.3 Starter Code Source

**Production code should use the public problem response** from the Problem Service, which already includes `languageConfigs` with `starterCode`. Do not use `/judge/test/{id}/config/{language}` in production — that endpoint is for development and testing only.

The public problem response structure includes:

```json
{
  "problemId": 1,
  "title": "Two Sum",
  "languageConfigs": [
    {
      "language": "java",
      "starterCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        \n    }\n}"
    }
  ]
}
```

Use `languageConfigs` filtered by the selected language to pre-fill the code editor.

### 8.4 Custom Test Input (Optional)

The frontend may allow users to input custom test cases. To do this:

1. Use `parameterNames` and `parameterTypes` from the public problem response's `languageConfigs`
2. Parse these fields to generate input fields
3. Let the user enter values matching the parameter structure
4. The custom test case is handled the same way as stored test cases

---

## 9. Example API Calls

### 9.1 Two Sum — RUN Mode

**Request:**

```bash
curl -X POST http://localhost:8087/judge/run \
  -H "Content-Type: application/json" \
  -d '{
    "problemId": 1,
    "language": "java",
    "sourceCode": "class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        for(int i=0;i<nums.length;i++){\n            for(int j=i+1;j<nums.length;j++){\n                if(nums[i]+nums[j]==target) return new int[]{i,j};\n            }\n        }\n        return new int[]{};\n    }\n}"
  }'
```

**Response:**

```json
{
  "executionMode": "RUN",
  "verdict": "Accepted",
  "passedTestCases": 3,
  "totalTestCases": 3,
  "executionTime": 2.456,
  "memory": 38400,
  "testCaseResults": [
    {
      "testCaseId": 1,
      "passed": true,
      "inputData": "{\"nums\":[2,7,11,15],\"target\":9}",
      "expectedOutput": "[0,1]",
      "actualOutput": "[0,1]",
      "status": "Accepted",
      "executionTime": 0.812,
      "memory": 38400
    },
    {
      "testCaseId": 2,
      "passed": true,
      "inputData": "{\"nums\":[3,2,4],\"target\":6}",
      "expectedOutput": "[2,3]",
      "actualOutput": "[2,3]",
      "status": "Accepted",
      "executionTime": 0.798,
      "memory": 37200
    },
    {
      "testCaseId": 3,
      "passed": true,
      "inputData": "{\"nums\":[3,3],\"target\":6}",
      "expectedOutput": "[0,1]",
      "actualOutput": "[0,1]",
      "status": "Accepted",
      "executionTime": 0.846,
      "memory": 39100
    }
  ]
}
```

### 9.2 Linked List — SUBMIT Mode

**Request:**

```bash
curl -X POST http://localhost:8087/judge/submit \
  -H "Content-Type: application/json" \
  -d '{
    "problemId": 2,
    "language": "java",
    "sourceCode": "class Solution {\n    public ListNode reverseList(ListNode head) {\n        ListNode prev = null;\n        ListNode curr = head;\n        while(curr != null) {\n            ListNode next = curr.next;\n            curr.next = prev;\n            prev = curr;\n            curr = next;\n        }\n        return prev;\n    }\n}"
  }'
```

**Response:**

```json
{
  "executionMode": "SUBMIT",
  "verdict": "Accepted",
  "passedTestCases": 5,
  "totalTestCases": 5,
  "executionTime": 3.120,
  "memory": 36800,
  "testCaseResults": [
    {
      "testCaseId": 1,
      "passed": true,
      "inputData": "{\"head\":[1,2,3]}",
      "expectedOutput": "[3,2,1]",
      "actualOutput": "[3,2,1]",
      "status": "Accepted",
      "executionTime": 0.624,
      "memory": 36800
    },
    {
      "testCaseId": 2,
      "passed": true,
      "inputData": "{\"head\":[]}",
      "expectedOutput": "null",
      "actualOutput": "null",
      "status": "Accepted",
      "executionTime": 0.610,
      "memory": 35200
    },
    {
      "testCaseId": 3,
      "passed": true,
      "inputData": "{\"head\":[1]}",
      "expectedOutput": "[1]",
      "actualOutput": "[1]",
      "status": "Accepted",
      "executionTime": 0.618,
      "memory": 36100
    },
    {
      "testCaseId": 4,
      "passed": true,
      "inputData": null,
      "expectedOutput": null,
      "actualOutput": null,
      "status": "Accepted",
      "executionTime": 0.634,
      "memory": 37000
    },
    {
      "testCaseId": 5,
      "passed": true,
      "inputData": null,
      "expectedOutput": null,
      "actualOutput": null,
      "status": "Accepted",
      "executionTime": 0.634,
      "memory": 36500
    }
  ]
}
```

Note: Test cases 4 and 5 are hidden — `inputData`, `expectedOutput`, and `actualOutput` are all `null`. The frontend should still show the pass/fail status and timing for these cases.

### 9.3 Design Problem — MinStack

**Request:**

```bash
curl -X POST http://localhost:8087/judge/run \
  -H "Content-Type: application/json" \
  -d '{
    "problemId": 3,
    "language": "java",
    "sourceCode": "class MinStack {\n    private java.util.Deque<Integer> stack;\n    private java.util.Deque<Integer> minStack;\n    public MinStack() {\n        stack = new java.util.ArrayDeque<>();\n        minStack = new java.util.ArrayDeque<>();\n    }\n    public void push(int val) {\n        stack.push(val);\n        if(minStack.isEmpty() || val <= minStack.peek()) minStack.push(val);\n    }\n    public void pop() {\n        int val = stack.pop();\n        if(val == minStack.peek()) minStack.pop();\n    }\n    public int top() { return stack.peek(); }\n    public int getMin() { return minStack.peek(); }\n}"
  }'
```

**Response:**

```json
{
  "executionMode": "RUN",
  "verdict": "Accepted",
  "passedTestCases": 2,
  "totalTestCases": 2,
  "executionTime": 1.890,
  "memory": 37500,
  "testCaseResults": [
    {
      "testCaseId": 1,
      "passed": true,
      "expectedOutput": "[null,null,null,1,null,1]",
      "actualOutput": "[null,null,null,1,null,1]",
      "status": "Accepted",
      "executionTime": 0.945,
      "memory": 37500
    },
    {
      "testCaseId": 2,
      "passed": true,
      "expectedOutput": "[null,null,null,null,-1,-1]",
      "actualOutput": "[null,null,null,null,-1,-1]",
      "status": "Accepted",
      "executionTime": 0.945,
      "memory": 37200
    }
  ]
}
```

### 9.4 Compilation Error Example

**Response:**

```json
{
  "executionMode": "RUN",
  "verdict": "Compilation Error",
  "passedTestCases": 0,
  "totalTestCases": 3,
  "executionTime": 0.0,
  "memory": 0,
  "testCaseResults": [
    {
      "passed": false,
      "expectedOutput": null,
      "actualOutput": "Main.java:5: error: ';' expected",
      "status": "Compilation Error"
    },
    {
      "passed": false,
      "expectedOutput": null,
      "actualOutput": "Main.java:5: error: ';' expected",
      "status": "Compilation Error"
    },
    {
      "passed": false,
      "expectedOutput": null,
      "actualOutput": "Main.java:5: error: ';' expected",
      "status": "Compilation Error"
    }
  ]
}
```

---

## 10. Architecture Overview

### Service Dependencies

```
Frontend (Browser)
    │
    │  POST /judge/run or /judge/submit
    ▼
DSABG Judge Service (Port 8087)
    │
    ├──→ Problem Service (via Feign, Eureka-discovered)
    │     ├── GET /problem/internal/{id}/language-config/{lang}
    │     └── GET /problem/internal/{id}/test-cases?executionMode=RUN|SUBMIT
    │
    └──→ Judge0 (via REST, configured URL)
          ├── POST /submissions (async, base64 encoded) — ONE submission for ALL test cases
          └── GET /submissions/{token} (polling, 500ms interval)
```

### Internal Components

```
JudgeTestController
    ├── /judge/run          → CodeExecutionService.execute(RUN)
    └── /judge/submit       → CodeExecutionService.execute(SUBMIT)

CodeExecutionService
    ├── ProblemServiceClient (fetch config + test cases)
    ├── JavaWrapperGenerator (batched wrapper for all test cases)
    ├── Judge0Service (single submission, 500ms polling)
    └── Output comparison (JSON-structure-aware)

JavaWrapperGenerator
    └── ExecutionStrategy (auto-selected)
          ├── StandardMethodExecutionStrategy (default)
          └── DesignProblemExecutionStrategy (ops/vals format)

TypeHandlerRegistry
    ├── PrimitiveTypeHandler (int, long, double, float, boolean, char)
    ├── StringTypeHandler (String)
    ├── ArrayTypeHandler (int[], String[], int[][])
    ├── CollectionTypeHandler (List, Set, Map)
    ├── ObjectTypeHandler (dynamic Object)
    ├── ListNodeTypeHandler (linked list)
    └── TreeNodeTypeHandler (binary tree)
```

---

## 11. Configuration and Environment Variables

### Judge Service Configuration

| Property | Default | Description |
|---|---|---|
| `server.port` | `8087` | HTTP port |
| `judge0.base-url` | `http://localhost:2358` | Judge0 API base URL |
| `judge0.api-key` | (empty) | Judge0 API key (optional) |
| `judge0.default-time-limit` | `8` | Default time limit in seconds |
| `judge0.default-memory-limit` | `128000` | Default memory limit in KB |
| `eureka.client.service-url.defaultZone` | `http://localhost:8761/eureka/` | Eureka server URL |
| `spring.config.import` | `configserver:http://localhost:8888` | Config server URL |

### Required Infrastructure

For the Judge Service to work, the following must be running:

1. **Judge0** — Code execution sandbox (Docker-based)
2. **Eureka Server** — Service discovery (port 8761)
3. **Config Server** — Spring Cloud Config (port 8888)
4. **Problem Service** — Provides problem config and test cases
5. **MySQL Database** — Judge Service database (for any local persistence)

---

## 12. Frontend Component Design Recommendations

### 12.1 Code Editor

- Use a code editor library (e.g., Monaco, CodeMirror, Ace)
- Pre-fill with `starterCode` from the problem config
- Support Java syntax highlighting
- Show line numbers

### 12.2 Submission Panel

```
┌─────────────────────────────────────────────┐
│  [Run Code]  [Submit]                       │
│                                             │
│  Status: ⏳ Executing...                     │
│                                             │
│  Verdict: —                                 │
│  Passed: 0 / 0                              │
│  Time: — ms    Memory: — KB                 │
└─────────────────────────────────────────────┘
```

### 12.3 Results Panel

```
┌─────────────────────────────────────────────┐
│  ✅ Accepted                                │
│  Passed: 5 / 5    Time: 2.4s    Memory: 38MB│
├─────────────────────────────────────────────┤
│  Test Case 1  ✅ Accepted  0.8s  38MB       │
│  Test Case 2  ✅ Accepted  0.8s  37MB       │
│  Test Case 3  ✅ Accepted  0.8s  39MB       │
│  Test Case 4  ❌ Wrong Answer              │
│    Expected: [0,1]                          │
│    Actual: [1,0]                            │
│  Test Case 5  ✅ Accepted  0.8s  36MB       │
└─────────────────────────────────────────────┘
```

### 12.4 Custom Test Input Panel (Optional)

```
┌─────────────────────────────────────────────┐
│  Custom Test Input                          │
│                                             │
│  nums: [2, 7, 11, 15]                       │
│  target: 9                                  │
│                                             │
│  Expected Output: [0, 1]                    │
│  Actual Output: [0, 1]                      │
│  Status: ✅ Passed                           │
└─────────────────────────────────────────────┘
```

---

## 13. Known Limitations

### Current Limitations

1. **Synchronous API**: The endpoint blocks until all test cases are executed. With batched execution, this typically takes 3-20 seconds. Consider implementing WebSocket or polling for real-time updates.

2. **Java-only execution**: While the service can resolve different language IDs, the wrapper generation is Java-specific. Multi-language support would require language-specific wrapper generators.

3. **N-ary tree support**: `Node` (N-ary tree) type is not yet supported. Only `ListNode` and `TreeNode` (binary) are supported.

4. **Design problem method discovery**: For design problems, the return type of methods not matching the configured `method_name` defaults to `Object`. This works for most cases but may not handle all overloaded method scenarios.

5. **No real-time progress**: The frontend receives the result only after all test cases are complete. There is no intermediate progress reporting.

6. **No submission history**: The service does not store submission results. If the frontend needs submission history, it should implement its own storage or request a new endpoint.

7. **Batched execution fallback**: If batched execution fails (e.g., due to runtime errors in the wrapper), the service falls back to individual test case execution, which is slower. This fallback ensures correctness but may increase response time for edge cases.

### Performance Optimizations

The following optimizations have been implemented to reduce execution latency:

1. **Batched Test Case Execution**: All test cases are executed in a single Judge0 submission instead of one submission per test case. This eliminates redundant Java compilation and reduces Judge0 queue wait time.

2. **Optimized Polling Interval**: Judge0 polling interval reduced from 2000ms to 500ms, allowing faster detection of completed executions.

3. **Performance Logging**: The service logs timing measurements for each step (config fetch, wrapper generation, Judge0 execution, output parsing) to help diagnose bottlenecks.

**Expected Performance Improvement:**
- **Before**: 20-40 seconds for 5 test cases (5 compilations + 5 queue waits)
- **After**: 3-15 seconds for 5 test cases (1 compilation + 1 queue wait)

### Error Recovery

- If Judge0 is unavailable, the service returns a 500 error. The frontend should show a retry button.
- If the Problem Service is unavailable, the service returns a 500 error. The frontend should show a service unavailable message.
- Compilation errors are returned immediately without running other test cases.

---

## 14. Summary for Frontend AI Agent

### What the Frontend Needs to Do

1. **Fetch problem data** from the Problem Service (problem details, starter code, language config)
2. **Display a code editor** with the starter code
3. **Send submissions** to `POST /judge/run` (Run) or `POST /judge/submit` (Submit)
4. **Show a loading state** during execution (5-60 seconds)
5. **Display results** with verdict, test case details, and error messages
6. **Handle errors** gracefully (compilation errors, runtime errors, timeouts, service unavailable)

### Key API Endpoints

| Endpoint | Method | Purpose |
|---|---|---|
| `/judge/run` | POST | Run code against public test cases |
| `/judge/submit` | POST | Submit code against all test cases |
| `/judge/test/{id}/config/{lang}` | GET | Get problem config (dev/testing) |
| `/judge/test/{id}/test-cases` | GET | Get test cases (dev/testing) |

### Request Format

```json
{
  "problemId": 1,
  "language": "java",
  "sourceCode": "class Solution { ... }"
}
```

### Response Format

```json
{
  "verdict": "Accepted",
  "passedTestCases": 5,
  "totalTestCases": 5,
  "testCaseResults": [...]
}
```

### Verdict Values

- `"Accepted"` — All passed ✅
- `"Wrong Answer"` — Some failed ❌
- `"Compilation Error"` — Code doesn't compile 🔴
- `"Runtime Error"` — Code crashed 💥
- `"Time Limit Exceeded"` — Code too slow ⏰
