package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

public record RegisterUserApiResponse(
        @JsonProperty(value = "id", required = true) long id,
        @JsonProperty(value = "username", required = true) String username,
        @JsonProperty(value = "referral_code", required = true) String referralCode,
        @JsonProperty("inviter_id") @JsonInclude(JsonInclude.Include.ALWAYS) Long inviterId
) {}
