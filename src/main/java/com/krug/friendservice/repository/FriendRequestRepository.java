package com.krug.friendservice.repository;

import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.sql.response.IncomingFriendRequestSqlResponse;
import com.krug.friendservice.model.sql.response.OutgoingFriendRequestSqlResponse;
import jakarta.persistence.LockModeType;
import org.hibernate.Session;

import java.util.List;
import java.util.Optional;

public class FriendRequestRepository {

    /**
     * Читает заявку с блокировкой строки до конца транзакции (SELECT ... FOR UPDATE).
     * Одновременные решения по одной заявке выполняются по очереди.
     */
    public Optional<FriendRequest> findForUpdate(Session session, long requestId) {
        return Optional.ofNullable(session.find(FriendRequest.class, requestId, LockModeType.PESSIMISTIC_WRITE));
    }

    /**
     * Читает открытую (pending) заявку пары в любом из двух направлений с блокировкой строки
     * до конца транзакции, чтобы одновременные отправки не миновали проверку пары.
     */
    public Optional<FriendRequest> findPendingBetween(Session session, long firstUserId, long secondUserId) {
        return session.createSelectionQuery("""
                        select r from FriendRequest r
                        where r.status = :status
                          and ((r.senderId = :first and r.receiverId = :second)
                              or (r.senderId = :second and r.receiverId = :first))
                        """, FriendRequest.class)
                .setParameter("status", FriendRequest.PENDING)
                .setParameter("first", firstUserId)
                .setParameter("second", secondUserId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .uniqueResultOptional();
    }

    /**
     * Входящие pending-заявки текущего пользователя. Свои исходящие, чужие
     * и закрытые заявки отсекаются фильтром запроса, а не в памяти.
     */
    public List<IncomingFriendRequestSqlResponse> getIncoming(Session session, long userId) {
        return session.createSelectionQuery("""
                        select new com.krug.friendservice.model.sql.response.IncomingFriendRequestSqlResponse(
                                r.id, r.senderId, r.status)
                        from FriendRequest r
                        where r.status = :status and r.receiverId = :userId
                        order by r.id asc
                        """, IncomingFriendRequestSqlResponse.class)
                .setParameter("status", FriendRequest.PENDING)
                .setParameter("userId", userId)
                .getResultList();
    }

    public List<OutgoingFriendRequestSqlResponse> getOutgoing(Session session, long userId) {
        return session.createSelectionQuery("""
                        select new com.krug.friendservice.model.sql.response.OutgoingFriendRequestSqlResponse(
                                r.id, r.receiverId, r.status)
                        from FriendRequest r
                        where r.status = :status and r.senderId = :userId
                        order by r.id asc
                        """, OutgoingFriendRequestSqlResponse.class)
                .setParameter("status", FriendRequest.PENDING)
                .setParameter("userId", userId)
                .getResultList();
    }
}
