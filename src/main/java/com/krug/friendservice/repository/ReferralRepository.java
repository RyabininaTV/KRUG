package com.krug.friendservice.repository;

import com.krug.friendservice.model.entity.Referral;
import com.krug.friendservice.model.sql.response.ReferralSqlResponse;
import org.hibernate.Session;

import java.util.List;

public class ReferralRepository {

    public void create(Session session, long inviteeId, long inviterId) {
        session.persist(new Referral(inviteeId, inviterId));
    }

    public List<ReferralSqlResponse> getReferrals(Session session, long inviterId) {
        return session.createSelectionQuery("""
                        select u.id, u.username from Referral r
                        join FriendUser u on u.id = r.inviteeId
                        where r.inviterId = :inviterId
                        """, Object[].class)
                .setParameter("inviterId", inviterId)
                .getResultList().stream()
                .map(row -> new ReferralSqlResponse((Long) row[0], (String) row[1]))
                .toList();
    }
}
