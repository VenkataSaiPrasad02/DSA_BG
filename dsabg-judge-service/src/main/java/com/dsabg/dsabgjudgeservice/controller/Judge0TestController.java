
package com.dsabg.dsabgjudgeservice.controller;

import com.dsabg.dsabgjudgeservice.dto.request.Judge0SubmissionRequest;
import com.dsabg.dsabgjudgeservice.dto.response.Judge0SubmissionResponse;
import com.dsabg.dsabgjudgeservice.service.Judge0Service;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/judge/test")
@RequiredArgsConstructor
public class Judge0TestController {

    private final Judge0Service judge0Service;

    /**
     * Execute arbitrary source code via Judge0.
     * Accepts source code, language ID, and optional stdin as request parameters.
     */
    @PostMapping("/execute")
    public Judge0SubmissionResponse execute(@RequestBody Judge0SubmissionRequest request) {

        if (request.getSource_code() == null || request.getSource_code().isBlank()) {
            throw new IllegalArgumentException("Source code is required");
        }
        if (request.getLanguage_id() == null) {
            throw new IllegalArgumentException("Language ID is required");
        }


        String stdin = request.getStdin() != null ? request.getStdin() : "";

        return judge0Service.execute(
                request.getSource_code(),
                request.getLanguage_id(),
                stdin
        );
    }
}
