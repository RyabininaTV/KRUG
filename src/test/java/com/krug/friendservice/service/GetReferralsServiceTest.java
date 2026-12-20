package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetReferralsApiResponse;
import com.krug.friendservice.model.api.response.GetReferralsApiResponse.ReferralItemApiResponse;
import com.krug.friendservice.model.sql.response.ReferralSqlResponse;
import com.krug.friendservice.repository.ReferralRepository;
import com.krug.friendservice.repository.UserRepository;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetReferralsServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ReferralRepository referrals = mock(ReferralRepository.class);
    private final GetReferralsService service = new GetReferralsService(sessions, users, referrals);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
    }

    @Test
    void returnsInvitedUsersAndCountForCurrentUser() {
        when(users.exists(session, 1L)).thenReturn(true);
        when(referrals.getReferrals(session, 1L)).thenReturn(List.of(
                new ReferralSqlResponse(6L, "user6"), new ReferralSqlResponse(7L, "user7")));

        GetReferralsApiResponse expected = new GetReferralsApiResponse(List.of(
                new ReferralItemApiResponse(6L, "user6"), new ReferralItemApiResponse(7L, "user7")), 2);
        assertEquals(expected, service.getReferrals(1L));
        assertEquals(expected, service.getReferrals(1L));
        verify(referrals, times(2)).getReferrals(session, 1L);
    }

    @Test
    void returnsEmptyListAndZeroWhenNoInvitations() {
        when(users.exists(session, 2L)).thenReturn(true);
        when(referrals.getReferrals(session, 2L)).thenReturn(List.of());

        assertEquals(new GetReferralsApiResponse(List.of(), 0), service.getReferrals(2L));
    }

    @Test
    void rejectsUnknownCurrentUser() {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.getReferrals(42L));
        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        verify(referrals, never()).getReferrals(any(), anyLong());
    }
}
