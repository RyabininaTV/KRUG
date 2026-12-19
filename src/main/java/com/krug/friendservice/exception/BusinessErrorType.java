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
    REFERRAL_CODE_NOT_FOUND(1201, 400, "Код приглашения не найден"),
    USERNAME_ALREADY_EXISTS(1202, 409, "Логин уже занят"),
    FRIEND_REQUEST_NOT_FOUND(1401, 404, "Заявка в друзья не найдена"),
    FRIEND_REQUEST_ACCESS_DENIED(1402, 403, "Решение по заявке может принять только её получатель"),
    FRIEND_REQUEST_ALREADY_DECIDED(1403, 409, "По заявке уже принято другое решение"),
    ;

    int code;
    int status;
    String message;

}
