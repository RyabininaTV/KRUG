package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record FriendRequestSentApiResponse(

        @JsonProperty(value = "id", required = true)
        long id,
        @JsonProperty(value = "requester_id", required = true)
        long requesterId,
        @JsonProperty(value = "recipient_id", required = true)
        long recipientId,
        @JsonProperty(value = "status", required = true)
        String status

) {}
