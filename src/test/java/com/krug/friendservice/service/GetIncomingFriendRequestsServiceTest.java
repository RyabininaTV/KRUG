package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessErrorType;
import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetIncomingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.GetIncomingFriendRequestsApiResponse.IncomingFriendRequestApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.sql.response.IncomingFriendRequestSqlResponse;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetIncomingFriendRequestsServiceTest {

    private static final long RECIPIENT = 3L;

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendRequestRepository friendRequestRepository = mock(FriendRequestRepository.class);
    private final GetIncomingFriendRequestsService service = new GetIncomingFriendRequestsService(
            sessions, userRepository, friendRequestRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(userRepository.exists(session, RECIPIENT)).thenReturn(true);
    }

    @Test
    void mapsIncomingRequestsOfCurrentUser() {
        when(friendRequestRepository.getIncoming(session, RECIPIENT)).thenReturn(List.of(
                new IncomingFriendRequestSqlResponse(41L, 2L, FriendRequest.PENDING),
                new IncomingFriendRequestSqlResponse(44L, 5L, FriendRequest.PENDING)));

        GetIncomingFriendRequestsApiResponse response = service.getIncoming(RECIPIENT);

        assertEquals(new GetIncomingFriendRequestsApiResponse(List.of(
                new IncomingFriendRequestApiResponse(41L, 2L, FriendRequest.PENDING),
                new IncomingFriendRequestApiResponse(44L, 5L, FriendRequest.PENDING))), response);
        verify(friendRequestRepository).getIncoming(session, RECIPIENT);
    }

    @Test
    void returnsEmptyItemsWhenNoIncomingRequests() {
        when(friendRequestRepository.getIncoming(session, RECIPIENT)).thenReturn(List.of());

        GetIncomingFriendRequestsApiResponse response = service.getIncoming(RECIPIENT);

        assertEquals(new GetIncomingFriendRequestsApiResponse(List.of()), response);
        verify(friendRequestRepository).getIncoming(session, RECIPIENT);
    }

    @Test
    void rejectsUnknownCurrentUser() {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.getIncoming(42L));

        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        assertEquals(BusinessErrorType.USER_NOT_IDENTIFIED.getStatus(), 401);
        verify(friendRequestRepository, never()).getIncoming(any(), anyLong());
    }
}
