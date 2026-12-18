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

import java.util.Optional;
import java.util.function.Function;

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_ACCESS_DENIED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_ALREADY_DECIDED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RejectFriendRequestServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendRequestRepository friendRequestRepository = mock(FriendRequestRepository.class);
    private final RejectFriendRequestService service = new RejectFriendRequestService(
            sessions, userRepository, friendRequestRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(userRepository.exists(session, 3L)).thenReturn(true);
        when(userRepository.exists(session, 2L)).thenReturn(true);
    }

    @Test
    void rejectsPendingRequest() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        FriendRequestDecisionApiResponse response = service.reject(3L, 41L);

        assertEquals(new FriendRequestDecisionApiResponse(41L, "rejected"), response);
        assertNotNull(request.getDecidedAt());
    }

    @Test
    void repeatedRejectReturnsRejected() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.REJECTED);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        assertEquals(new FriendRequestDecisionApiResponse(41L, "rejected"), service.reject(3L, 41L));
    }

    @Test
    void cannotRejectAcceptedRequest() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.ACCEPTED);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        assertError(FRIEND_REQUEST_ALREADY_DECIDED, () -> service.reject(3L, 41L));
        assertEquals(FriendRequest.ACCEPTED, request.getStatus());
    }

    @Test
    void senderCannotRejectOwnRequest() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        assertError(FRIEND_REQUEST_ACCESS_DENIED, () -> service.reject(2L, 41L));
        assertEquals(FriendRequest.PENDING, request.getStatus());
    }

    @Test
    void returnsNotFoundForUnknownRequest() {
        when(friendRequestRepository.findForUpdate(session, 99L)).thenReturn(Optional.empty());

        assertError(FRIEND_REQUEST_NOT_FOUND, () -> service.reject(3L, 99L));
    }

    @Test
    void rejectsUnknownCurrentUser() {
        assertError(USER_NOT_IDENTIFIED, () -> service.reject(42L, 41L));
        verify(friendRequestRepository, never()).findForUpdate(any(), anyLong());
    }

    private static void assertError(BusinessErrorType expected, Runnable action) {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class, action::run);
        assertSame(expected, exception.getErrorType());
    }
}