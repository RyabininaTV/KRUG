package com.krug.friendservice.model.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterUserApiRequest(
        @JsonProperty("username") @NotBlank @Size(max = 64) String username,
        @JsonProperty("referral_code") String referralCode
) {}
