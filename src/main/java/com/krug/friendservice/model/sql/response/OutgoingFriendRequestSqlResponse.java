package com.krug.friendservice.model.sql.response;

public record OutgoingFriendRequestSqlResponse(Long id, Long recipientId, String status) {}
