package com.dsabg.problem.controller;

import com.dsabg.problem.dto.request.ProblemRequest;
import com.dsabg.problem.dto.response.ProblemResponse;
import com.dsabg.problem.dto.response.TestCaseResponse;
import com.dsabg.problem.entity.Problem;
import com.dsabg.problem.entity.Category;
import com.dsabg.problem.repository.CategoryRepository;
import com.dsabg.problem.repository.ProblemRepository;
import com.dsabg.problem.service.ProblemService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.tomcat.util.threads.ThreadPoolExecutor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/problem")
@RequiredArgsConstructor
public class ProblemController {

    private final ProblemService problemService;
    private final ProblemRepository problemRepository;
    private final CategoryRepository categoryRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @GetMapping("/{slug}")
    public ProblemResponse getProblemBySlug(@PathVariable String slug) {
        return problemService.getProblemBySlug(slug);
    }

    @GetMapping
    public ResponseEntity<Page<ProblemResponse>> getPublishedProblems(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Problem.Difficulty difficulty,
            @RequestParam(required = false) List<String> categories,
            @PageableDefault(sort = "problemId", direction = Sort.Direction.ASC)
            Pageable pageable
    ) {
        return ResponseEntity.ok(
                problemService.getPublishedProblems(
                        search, difficulty, categories, pageable
                )
        );
    }

    @PostMapping
    public ResponseEntity<ProblemResponse> createProblem(@Valid @RequestBody ProblemRequest request) {
        ProblemResponse response = problemService.createProblem(request);
        return ResponseEntity.status(201).body(response);
    }
    @GetMapping("/internal/eligible")
    public List<Long> getEligibleProblemIds(
            @RequestParam List<Long> categoryIds,
            @RequestParam Problem.Difficulty difficulty
    ) {
        return problemRepository.findEligibleProblemIds(
                categoryIds, difficulty
        );
    }

    @GetMapping("/internal/eligible-by-categories")
    public List<Long> getEligibleProblemIdsByCategories(
            @RequestParam List<String> categories,
            @RequestParam Problem.Difficulty difficulty
    ) {
        Set<String> normalizedNames = categories.stream()
                .map(ProblemController::normalizeCategoryName)
                .collect(Collectors.toSet());
        List<Long> categoryIds = categoryRepository.findAll()
                .stream()
                .filter(category -> normalizedNames.contains(
                        normalizeCategoryName(category.getName())
                ))
                .map(Category::getCategoryId)
                .toList();
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return problemRepository.findEligibleProblemIds(categoryIds, difficulty);
    }

    private static String normalizeCategoryName(String name) {
        return List.of(name.toLowerCase().split("[^a-z0-9]+"))
                .stream()
                .filter(token -> !token.isBlank())
                .map(token -> token.endsWith("s") && token.length() > 1
                        ? token.substring(0, token.length() - 1)
                        : token)
                .collect(Collectors.joining());
    }

    @GetMapping("/internal/{problemId}/test-cases")
    public List<TestCaseResponse> getTestCases(
            @PathVariable Long problemId,
            @RequestParam(defaultValue = "SUBMIT") String executionMode) {

        return problemService.getActiveTestCases(problemId, executionMode);
    }
    //testing purpose
    @GetMapping("/all")
    public ResponseEntity<List<Problem>> getAllProblems() throws Exception {


        List<Problem> problems=problemRepository.findAll();
        return ResponseEntity.ok(problems);
    }

}