package com.dsabg.customroom.client;

import com.dsabg.customroom.dto.request.CreateRoomBattleRequest;
import com.dsabg.customroom.dto.response.BattleResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "dsabg-battle-service")
public interface BattleClient {

    @PostMapping("/battle/room")
    BattleResponse createRoomBattle(@RequestBody CreateRoomBattleRequest request);

    @GetMapping("/battle/{battleId}/results")
    BattleResponse getBattleResults(@PathVariable Long battleId);
}
