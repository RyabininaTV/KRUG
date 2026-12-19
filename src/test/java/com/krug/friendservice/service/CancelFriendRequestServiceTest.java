package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessErrorType;
import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.UserRepository;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.function.Function;

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_CANCEL_ACCESS_DENIED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_PENDING;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CancelFriendRequestServiceTest {

    private static final long SENDER = 2L;
    private static final long RECIPIENT = 3L;
    private static final long REQUEST_ID = 41L;

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendRequestRepository friendRequestRepository = mock(FriendRequestRepository.class);
    private final CancelFriendRequestService service = new CancelFriendRequestService(
            sessions, userRepository, friendRequestRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(userRepository.exists(session, SENDER)).thenReturn(true);
        when(userRepository.exists(session, RECIPIENT)).thenReturn(true);
        when(userRepository.exists(session, 4L)).thenReturn(true);
    }

    @Test
    void cancelsPendingRequestOfSender() {
        FriendRequest request = givenRequest(new FriendRequest(REQUEST_ID, SENDER, RECIPIENT, FriendRequest.PENDING));

        FriendRequestDecisionApiResponse response = service.cancel(SENDER, REQUEST_ID);

        assertEquals(new FriendRequestDecisionApiResponse(REQUEST_ID, "cancelled"), response);
        assertEquals(FriendRequest.CANCELLED, request.getStatus());
        assertNotNull(request.getDecidedAt());
    }

    @Test
    void repeatedCancelReturnsCancelledWithoutOverwritingDecision() {
        OffsetDateTime decidedAt = OffsetDateTime.parse("2026-02-01T10:00:00+03:00");
        FriendRequest request = new FriendRequest(REQUEST_ID, SENDER, RECIPIENT, FriendRequest.PENDING);
        request.decide(FriendRequest.CANCELLED, decidedAt);
        when(friendRequestRepository.findForUpdate(session, REQUEST_ID)).thenReturn(Optional.of(request));

        FriendRequestDecisionApiResponse response = service.cancel(SENDER, REQUEST_ID);

        assertEquals(new FriendRequestDecisionApiResponse(REQUEST_ID, "cancelled"), response);
        assertSame(decidedAt, request.getDecidedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {FriendRequest.ACCEPTED, FriendRequest.REJECTED})
    void rejectsCancelOfDecidedRequest(String status) {
        FriendRequest request = givenRequest(new FriendRequest(REQUEST_ID, SENDER, RECIPIENT, status));

        assertError(FRIEND_REQUEST_NOT_PENDING, () -> service.cancel(SENDER, REQUEST_ID));

        assertEquals(status, request.getStatus());
        assertNull(request.getDecidedAt());
    }

    @ParameterizedTest
    @ValueSource(longs = {RECIPIENT, 4L})
    void forbidsCancelByNotSender(long callerId) {
        FriendRequest request = givenRequest(new FriendRequest(REQUEST_ID, SENDER, RECIPIENT, FriendRequest.PENDING));

        assertError(FRIEND_REQUEST_CANCEL_ACCESS_DENIED, () -> service.cancel(callerId, REQUEST_ID));

        assertEquals(FriendRequest.PENDING, request.getStatus());
        assertNull(request.getDecidedAt());
    }

    @Test
    void returnsNotFoundForUnknownRequest() {
        when(friendRequestRepository.findForUpdate(session, 99L)).thenReturn(Optional.empty());

        assertError(FRIEND_REQUEST_NOT_FOUND, () -> service.cancel(SENDER, 99L));
    }

    @Test
    void rejectsUnknownCurrentUser() {
        assertError(USER_NOT_IDENTIFIED, () -> service.cancel(42L, REQUEST_ID));

        verify(friendRequestRepository, never()).findForUpdate(any(), anyLong());
    }

    private FriendRequest givenRequest(FriendRequest request) {
        when(friendRequestRepository.findForUpdate(session, REQUEST_ID)).thenReturn(Optional.of(request));
        return request;
    }

    private static void assertError(BusinessErrorType expected, Runnable action) {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class, action::run);
        assertSame(expected, exception.getErrorType());
    }
}
