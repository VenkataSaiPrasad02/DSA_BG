package com.dsabg.customroom.dto.request;

import jakarta.validation.constraints.NotNull;

public record CompleteBattleRequest(
        @NotNull Long battleId
) {
}
