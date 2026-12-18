package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessErrorType;
import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AcceptFriendRequestServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendRequestRepository friendRequestRepository = mock(FriendRequestRepository.class);
    private final FriendshipRepository friendshipRepository = mock(FriendshipRepository.class);
    private final AcceptFriendRequestService service = new AcceptFriendRequestService(
            sessions, userRepository, friendRequestRepository, friendshipRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(userRepository.exists(session, 3L)).thenReturn(true);
        when(userRepository.exists(session, 4L)).thenReturn(true);
    }

    @Test
    void acceptsPendingRequestAndCreatesOneFriendship() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        FriendRequestDecisionApiResponse response = service.accept(3L, 41L);

        assertEquals(new FriendRequestDecisionApiResponse(41L, "accepted"), response);
        assertNotNull(request.getDecidedAt());
        verify(friendshipRepository).create(session, 2L, 3L);
    }

    @Test
    void repeatedAcceptReturnsAcceptedWithoutNewFriendship() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.ACCEPTED);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        FriendRequestDecisionApiResponse response = service.accept(3L, 41L);

        assertEquals(new FriendRequestDecisionApiResponse(41L, "accepted"), response);
        verify(friendshipRepository, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void doesNotCreateDuplicateWhenFriendshipAlreadyExists() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));
        when(friendshipRepository.exists(session, 2L, 3L)).thenReturn(true);

        service.accept(3L, 41L);

        verify(friendshipRepository, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void rejectsAcceptOfRejectedRequest() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.REJECTED);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        assertError(FRIEND_REQUEST_ALREADY_DECIDED, () -> service.accept(3L, 41L));
        assertEquals(FriendRequest.REJECTED, request.getStatus());
        verify(friendshipRepository, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void forbidsAcceptByNotReceiver() {
        FriendRequest request = new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING);
        when(friendRequestRepository.findForUpdate(session, 41L)).thenReturn(Optional.of(request));

        assertError(FRIEND_REQUEST_ACCESS_DENIED, () -> service.accept(4L, 41L));
        assertEquals(FriendRequest.PENDING, request.getStatus());
        assertNull(request.getDecidedAt());
        verify(friendshipRepository, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void returnsNotFoundForUnknownRequest() {
        when(friendRequestRepository.findForUpdate(session, 99L)).thenReturn(Optional.empty());

        assertError(FRIEND_REQUEST_NOT_FOUND, () -> service.accept(3L, 99L));
    }

    @Test
    void rejectsUnknownCurrentUser() {
        assertError(USER_NOT_IDENTIFIED, () -> service.accept(42L, 41L));
        verify(friendRequestRepository, never()).findForUpdate(any(), anyLong());
    }

    private static void assertError(BusinessErrorType expected, Runnable action) {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class, action::run);
        assertSame(expected, exception.getErrorType());
    }
}