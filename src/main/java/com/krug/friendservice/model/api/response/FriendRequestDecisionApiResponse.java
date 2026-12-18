package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record FriendRequestDecisionApiResponse(

        @JsonProperty(value = "id", required = true)
        long id,
        @JsonProperty(value = "status", required = true)
        String status

) {}