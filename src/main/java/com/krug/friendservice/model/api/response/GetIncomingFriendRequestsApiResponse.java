package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GetIncomingFriendRequestsApiResponse(

        @JsonProperty(value = "items", required = true)
        @JsonInclude(JsonInclude.Include.ALWAYS)
        List<IncomingFriendRequestApiResponse> items

) {

    public record IncomingFriendRequestApiResponse(

            @JsonProperty(value = "id", required = true)
            long id,
            @JsonProperty(value = "requester_id", required = true)
            long requesterId,
            @JsonProperty(value = "status", required = true)
            String status

    ) {}

}
