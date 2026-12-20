package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GetOutgoingFriendRequestsApiResponse(

        @JsonProperty(value = "items", required = true)
        @JsonInclude(JsonInclude.Include.ALWAYS)
        List<OutgoingFriendRequestApiResponse> items

) {

    public record OutgoingFriendRequestApiResponse(

            @JsonProperty(value = "id", required = true)
            long id,
            @JsonProperty(value = "recipient_id", required = true)
            long recipientId,
            @JsonProperty(value = "status", required = true)
            String status

    ) {}

}
