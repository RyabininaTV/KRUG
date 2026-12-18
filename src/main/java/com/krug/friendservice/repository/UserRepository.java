package com.krug.friendservice.repository;

import com.krug.friendservice.model.sql.response.GetReferralCodeSqlResponse;
import lombok.RequiredArgsConstructor;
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
}
