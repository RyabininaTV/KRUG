package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GetReferralsApiResponse(
        @JsonProperty(value = "items", required = true) @JsonInclude(JsonInclude.Include.ALWAYS)
        List<ReferralItemApiResponse> items,
        @JsonProperty(value = "total", required = true) long total
) {
    public record ReferralItemApiResponse(
            @JsonProperty(value = "id", required = true) long id,
            @JsonProperty(value = "username", required = true) String username
    ) {}
}
