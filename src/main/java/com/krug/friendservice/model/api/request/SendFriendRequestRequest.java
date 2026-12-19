package com.krug.friendservice.model.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SendFriendRequestRequest(

        @JsonProperty("recipient_id")
        @NotNull(message = "Не указан идентификатор получателя")
        @Positive(message = "Идентификатор получателя должен быть положительным числом")
        Long recipientId

) {}
