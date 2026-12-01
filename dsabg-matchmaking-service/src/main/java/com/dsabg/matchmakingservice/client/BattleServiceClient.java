
package com.dsabg.matchmakingservice.client;

import com.dsabg.matchmakingservice.dto.request.CreateBattleRequest;
import com.dsabg.matchmakingservice.dto.response.BattleResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "dsabg-battle-service")
public interface BattleServiceClient {

    @PostMapping("/battle")
    BattleResponse createBattle(
            @RequestBody CreateBattleRequest request
    );
}
