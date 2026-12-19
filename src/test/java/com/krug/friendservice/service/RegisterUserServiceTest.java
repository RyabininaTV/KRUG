package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.request.RegisterUserApiRequest;
import com.krug.friendservice.model.api.response.RegisterUserApiResponse;
import com.krug.friendservice.repository.ReferralRepository;
import com.krug.friendservice.repository.UserRepository;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.function.Function;

import static com.krug.friendservice.exception.BusinessErrorType.REFERRAL_CODE_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USERNAME_ALREADY_EXISTS;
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

class RegisterUserServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ReferralRepository referrals = mock(ReferralRepository.class);
    private final ReferralCodeGenerator codes = mock(ReferralCodeGenerator.class);
    private final RegisterUserService service = new RegisterUserService(sessions, users, referrals, codes);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(codes.nextCode()).thenReturn("K7M2Q9AZ");
    }

    @Test
    void registersWithoutInviter() {
        when(users.create(session, "user6", "K7M2Q9AZ")).thenReturn(6L);

        assertEquals(new RegisterUserApiResponse(6L, "user6", "K7M2Q9AZ", null),
                service.register(new RegisterUserApiRequest("user6", null)));
        verify(referrals, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void registersWithInviterInSameTransaction() {
        when(users.findIdByReferralCode(session, "DEMO0001")).thenReturn(Optional.of(1L));
        when(users.create(session, "user6", "K7M2Q9AZ")).thenReturn(6L);

        assertEquals(new RegisterUserApiResponse(6L, "user6", "K7M2Q9AZ", 1L),
                service.register(new RegisterUserApiRequest("user6", "DEMO0001")));
        verify(referrals).create(session, 6L, 1L);
    }

    @Test
    void rejectsUnknownReferralCodeWithoutCreatingUser() {
        when(users.findIdByReferralCode(session, "UNKNOWN1")).thenReturn(Optional.empty());

        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.register(new RegisterUserApiRequest("user6", "UNKNOWN1")));
        assertSame(REFERRAL_CODE_NOT_FOUND, exception.getErrorType());
        verify(users, never()).create(any(), any(), any());
        verify(referrals, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void rejectsDuplicateLogin() {
        ConstraintViolationException failure = constraint("uq_users_login");
        when(users.create(session, "user6", "K7M2Q9AZ")).thenThrow(failure);

        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.register(new RegisterUserApiRequest("user6", null)));
        assertSame(USERNAME_ALREADY_EXISTS, exception.getErrorType());
        verify(referrals, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void retriesCodeCollisionInNewTransaction() {
        when(codes.nextCode()).thenReturn("K7M2Q9AZ", "ABCD1234");
        ConstraintViolationException failure = constraint("uq_users_referral_code");
        when(users.create(session, "user6", "K7M2Q9AZ")).thenThrow(failure);
        when(users.create(session, "user6", "ABCD1234")).thenReturn(6L);

        assertEquals(new RegisterUserApiResponse(6L, "user6", "ABCD1234", null),
                service.register(new RegisterUserApiRequest("user6", null)));
        verify(sessions, times(2)).fromTransaction(any());
    }

    @Test
    void propagatesUnrelatedFailure() {
        IllegalStateException failure = new IllegalStateException("Database failure");
        when(users.create(session, "user6", "K7M2Q9AZ")).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.register(new RegisterUserApiRequest("user6", null))));
        verify(referrals, never()).create(any(), anyLong(), anyLong());
    }

    private ConstraintViolationException constraint(String name) {
        ConstraintViolationException exception = mock(ConstraintViolationException.class);
        when(exception.getConstraintName()).thenReturn(name);
        return exception;
    }
}
