package com.krug.friendservice.model.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record RegisterUserApiRequest(
        @JsonProperty("username") @NotBlank String username,
        @JsonProperty("referral_code") String referralCode
) {}
