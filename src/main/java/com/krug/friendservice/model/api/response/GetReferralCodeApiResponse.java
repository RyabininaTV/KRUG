package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GetReferralCodeApiResponse(

        @JsonProperty(value = "referral_code", required = true)
        String referralCode

) {}
