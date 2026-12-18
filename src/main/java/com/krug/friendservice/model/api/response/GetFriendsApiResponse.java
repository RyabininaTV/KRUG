package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GetFriendsApiResponse(

        @JsonProperty(value = "items", required = true)
        @JsonInclude(JsonInclude.Include.ALWAYS)
        List<FriendItemApiResponse> items

) {

    public record FriendItemApiResponse(

            @JsonProperty(value = "id", required = true)
            long id,
            @JsonProperty(value = "username", required = true)
            String username

    ) {}

}