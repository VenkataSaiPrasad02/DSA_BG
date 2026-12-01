package com.dsabg.dsabgjudgeservice.client;

import com.dsabg.dsabgjudgeservice.dto.request.AcceptedSubmissionRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "dsabg-battle-service")
public interface BattleServiceClient {

    @PostMapping("/battle/internal/submission-accepted")
    void markProblemSolved(@RequestBody AcceptedSubmissionRequest request);
}
