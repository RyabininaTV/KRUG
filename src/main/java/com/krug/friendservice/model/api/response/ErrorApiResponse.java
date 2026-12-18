package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ErrorApiResponse(

        @JsonProperty(value = "error_code", required = true)
        int errorCode,
        @JsonProperty(value = "message", required = true)
        String message

) {}
