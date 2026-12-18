package com.krug.friendservice.repository;

import com.krug.friendservice.model.entity.Friendship;
import com.krug.friendservice.model.sql.response.FriendSqlResponse;
import org.hibernate.Session;

import java.util.List;

public class FriendshipRepository {

    public boolean exists(Session session, long firstUserId, long secondUserId) {
        return session.createSelectionQuery("""
                        select count(*) from Friendship f
                        where f.userLowId = :low and f.userHighId = :high
                        """, Long.class)
                .setParameter("low", Math.min(firstUserId, secondUserId))
                .setParameter("high", Math.max(firstUserId, secondUserId))
                .getSingleResult() > 0;
    }

    public void create(Session session, long firstUserId, long secondUserId) {
        session.persist(new Friendship(firstUserId, secondUserId));
    }

    public List<FriendSqlResponse> getFriends(Session session, long userId) {
        return session.createSelectionQuery("""
                        select new com.krug.friendservice.model.sql.response.FriendSqlResponse(u.id, u.username)
                        from FriendUser u
                        where u.id in (select f.userHighId from Friendship f where f.userLowId = :userId)
                           or u.id in (select f.userLowId from Friendship f where f.userHighId = :userId)
                        order by u.id
                        """, FriendSqlResponse.class)
                .setParameter("userId", userId)
                .getResultList();
    }

    public void delete(Session session, long firstUserId, long secondUserId) {
        session.createMutationQuery("""
                        delete from Friendship f
                        where f.userLowId = :low and f.userHighId = :high
                        """)
                .setParameter("low", Math.min(firstUserId, secondUserId))
                .setParameter("high", Math.max(firstUserId, secondUserId))
                .executeUpdate();
    }
}