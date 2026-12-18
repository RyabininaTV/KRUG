package com.krug.friendservice.repository;

import com.krug.friendservice.model.entity.FriendRequest;
import jakarta.persistence.LockModeType;
import org.hibernate.Session;

import java.util.Optional;

public class FriendRequestRepository {

    /**
     * Читает заявку с блокировкой строки до конца транзакции (SELECT ... FOR UPDATE).
     * Одновременные решения по одной заявке выполняются по очереди.
     */
    public Optional<FriendRequest> findForUpdate(Session session, long requestId) {
        return Optional.ofNullable(session.find(FriendRequest.class, requestId, LockModeType.PESSIMISTIC_WRITE));
    }
}