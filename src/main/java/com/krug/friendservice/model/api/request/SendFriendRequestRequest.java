package com.krug.friendservice.model.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.exc.InputCoercionException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.io.IOException;

public record SendFriendRequestRequest(

        @JsonProperty("recipient_id")
        @JsonDeserialize(using = RecipientIdDeserializer.class)
        @NotNull(message = "Не указан идентификатор получателя")
        @Positive(message = "Идентификатор получателя должен быть положительным числом")
        Long recipientId

) {
    public static final class RecipientIdDeserializer extends JsonDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "recipient_id должен быть целым числом");
            }
            try {
                return parser.getLongValue();
            } catch (InputCoercionException overflow) {
                return context.reportInputMismatch(Long.class, "recipient_id вне диапазона long");
            }
        }
    }
}
