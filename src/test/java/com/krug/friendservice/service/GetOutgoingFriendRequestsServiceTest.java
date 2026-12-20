package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetOutgoingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.GetOutgoingFriendRequestsApiResponse.OutgoingFriendRequestApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.sql.response.OutgoingFriendRequestSqlResponse;
import com.krug.friendservice.repository.FriendRequestRepository;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GetOutgoingFriendRequestsServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FriendRequestRepository friendRequests = mock(FriendRequestRepository.class);
    private final GetOutgoingFriendRequestsService service = new GetOutgoingFriendRequestsService(
            sessions, users, friendRequests);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
    }

    @Test
    void mapsOutgoingRequestsOfCurrentSender() {
        when(users.exists(session, 2L)).thenReturn(true);
        when(friendRequests.getOutgoing(session, 2L)).thenReturn(List.of(
                new OutgoingFriendRequestSqlResponse(41L, 3L, FriendRequest.PENDING),
                new OutgoingFriendRequestSqlResponse(44L, 5L, FriendRequest.PENDING)));

        GetOutgoingFriendRequestsApiResponse response = service.getOutgoing(2L);

        assertEquals(new GetOutgoingFriendRequestsApiResponse(List.of(
                new OutgoingFriendRequestApiResponse(41L, 3L, FriendRequest.PENDING),
                new OutgoingFriendRequestApiResponse(44L, 5L, FriendRequest.PENDING))), response);
        verify(friendRequests).getOutgoing(session, 2L);
        verifyNoInteractions(session);
    }

    @Test
    void returnsEmptyItemsWhenSenderHasNoOutgoingRequests() {
        when(users.exists(session, 4L)).thenReturn(true);
        when(friendRequests.getOutgoing(session, 4L)).thenReturn(List.of());

        GetOutgoingFriendRequestsApiResponse response = service.getOutgoing(4L);

        assertEquals(new GetOutgoingFriendRequestsApiResponse(List.of()), response);
        verify(friendRequests).getOutgoing(session, 4L);
        verifyNoInteractions(session);
    }

    @Test
    void rejectsUnknownSenderBeforeReadingRequests() {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.getOutgoing(42L));

        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        verify(users).exists(session, 42L);
        verifyNoInteractions(friendRequests, session);
    }
}
