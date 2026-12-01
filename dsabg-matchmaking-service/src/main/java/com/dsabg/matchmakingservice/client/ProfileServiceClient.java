package com.dsabg.matchmakingservice.client;

import com.dsabg.matchmakingservice.dto.response.FriendListProfileResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "dsabg-profile-service")
public interface ProfileServiceClient {

    @GetMapping("/profile/{userId}")
    FriendListProfileResponse getProfileByUserId(
            @PathVariable("userId") String userId
    );
}