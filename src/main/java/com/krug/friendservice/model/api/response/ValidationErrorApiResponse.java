package com.krug.friendservice.model.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ValidationErrorApiResponse(

        @JsonProperty(value = "error_code", required = true)
        int errorCode,
        @JsonProperty(value = "message", required = true)
        String message,
        @JsonProperty(value = "field_errors", required = true)
        @JsonInclude(JsonInclude.Include.ALWAYS)
        List<FieldErrorItemApiResponse> fieldErrors

) {

    public record FieldErrorItemApiResponse(

            @JsonProperty(value = "field", required = true)
            String field,
            @JsonProperty(value = "message", required = true)
            String message

    ) {}

}
