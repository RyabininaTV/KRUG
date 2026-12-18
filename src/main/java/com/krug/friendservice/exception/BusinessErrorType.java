package com.krug.friendservice.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import static lombok.AccessLevel.PRIVATE;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public enum BusinessErrorType {

    USER_NOT_IDENTIFIED(1101, 401, "Требуется действующий токен пользователя"),
    ;

    int code;
    int status;
    String message;

}
