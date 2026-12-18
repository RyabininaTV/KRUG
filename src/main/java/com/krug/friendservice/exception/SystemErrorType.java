package com.krug.friendservice.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import static lombok.AccessLevel.PRIVATE;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public enum SystemErrorType {

    VALIDATION_ERROR(9001, 400, "Ошибка валидации запроса"),
    ACCESS_DENIED(9002, 403, "Доступ запрещён"),
    INTERNAL_ERROR(9999, 500, "Внутренняя ошибка сервера"),
    ;

    int code;
    int status;
    String message;

}
