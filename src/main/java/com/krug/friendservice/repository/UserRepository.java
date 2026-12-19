package com.krug.friendservice.repository;

import com.krug.friendservice.model.sql.response.GetReferralCodeSqlResponse;
import com.krug.friendservice.model.entity.User;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.hibernate.SessionFactory;

import java.util.Optional;

@RequiredArgsConstructor
public class UserRepository {

    private final SessionFactory sessions;

    public Optional<GetReferralCodeSqlResponse> getReferralCode(long userId) {
        return sessions.fromTransaction(session -> session.createSelectionQuery(
                        "select u.referralCode from FriendUser u where u.id = :userId", String.class)
                .setParameter("userId", userId)
                .uniqueResultOptional()
                .map(GetReferralCodeSqlResponse::new));
    }

    public boolean exists(Session session, long userId) {
        return session.createSelectionQuery(
                        "select count(u) from FriendUser u where u.id = :userId", Long.class)
                .setParameter("userId", userId)
                .getSingleResult() > 0;
    }

    public Optional<Long> findIdByReferralCode(Session session, String code) {
        return session.createSelectionQuery(
                        "select u.id from FriendUser u where u.referralCode = :code", Long.class)
                .setParameter("code", code)
                .uniqueResultOptional();
    }

    public long create(Session session, String username, String referralCode) {
        User user = new User(username, referralCode);
        session.persist(user);
        return user.getId();
    }
}
