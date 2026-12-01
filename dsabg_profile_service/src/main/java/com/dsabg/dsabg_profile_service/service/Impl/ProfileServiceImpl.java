package com.dsabg.dsabg_profile_service.service.Impl;


import com.dsabg.dsabg_profile_service.dto.request.ProfileUpdateRequest;
import com.dsabg.dsabg_profile_service.dto.response.AuthUserResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.dsabg.dsabg_profile_service.dto.response.FriendListProfileResponse;
import com.dsabg.dsabg_profile_service.dto.response.ProfileResponse;
import com.dsabg.dsabg_profile_service.entity.Profile;
import com.dsabg.dsabg_profile_service.repository.ProfileRepository;
import com.dsabg.dsabg_profile_service.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProfileServiceImpl implements ProfileService {

    private final ProfileRepository profileRepository;
    private final ObjectMapper objectMapper;




    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getMyProfile(String userId) {

        Profile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() ->
                        new RuntimeException("Profile not found"));

        return new ProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getAvatarUrl(),
                profile.getBio(),
                profile.getLevel(),
                profile.getBattlesPlayed(),
                profile.getWins(),
                profile.getLosses(),
                profile.getProblemsSolved()
        );
    }


    @Override
    @Transactional
    public ProfileResponse updateMyProfile(
            String userId,
            ProfileUpdateRequest request
    ) {
        // 1. Fetch or initialize the profile
        Profile profile = profileRepository.findByUserId(userId)
                .orElseGet(() -> {
                    Profile newProfile = new Profile();
                    newProfile.setUserId(userId);
                    return newProfile;
                });

        // 2. Convert the incoming DTO record into a Map using Jackson
        Map<String, Object> fieldsToUpdate = objectMapper.convertValue(request, Map.class);

        // 3. Reflectively loop through properties and apply updates without explicit null checks
        for (Map.Entry<String, Object> entry : fieldsToUpdate.entrySet()) {
            String fieldName = entry.getKey();
            Object newValue = entry.getValue();

            // Skip null inputs entirely
            if (newValue == null) {
                continue;
            }

            try {
                // Inspect the matching field inside your Profile entity
                java.lang.reflect.Field field = Profile.class.getDeclaredField(fieldName);

                // Bypass private access constraints to change the value directly
                field.setAccessible(true);
                field.set(profile, newValue);

            } catch (NoSuchFieldException e) {
                // Safely skip any metadata fields or fields that don't match the entity
            } catch (IllegalAccessException e) {
                throw new RuntimeException("Failed to dynamically update field: " + fieldName, e);
            }
        }

        // 4. Save and return response payload
        Profile savedProfile = profileRepository.save(profile);
        return mapToResponse(savedProfile);
    }


    private ProfileResponse mapToResponse(Profile profile) {
        return new ProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getAvatarUrl(),
                profile.getBio(),
                profile.getLevel(),
                profile.getBattlesPlayed(),
                profile.getWins(),
                profile.getLosses(),
                profile.getProblemsSolved()
        );
    }

    @Override
    public FriendListProfileResponse getProfileByUserId(String userId) {
        Profile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));

        return new FriendListProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getAvatarUrl()
        );
    }
}
