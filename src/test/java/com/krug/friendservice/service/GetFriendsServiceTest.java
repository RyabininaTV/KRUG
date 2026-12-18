package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetFriendsApiResponse;
import com.krug.friendservice.model.api.response.GetFriendsApiResponse.FriendItemApiResponse;
import com.krug.friendservice.model.sql.response.FriendSqlResponse;
import com.krug.friendservice.repository.FriendshipRepository;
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

class GetFriendsServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendshipRepository friendshipRepository = mock(FriendshipRepository.class);
    private final GetFriendsService service = new GetFriendsService(sessions, userRepository, friendshipRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
    }

    @Test
    void returnsFriendsOfCurrentUser() {
        when(userRepository.exists(session, 2L)).thenReturn(true);
        when(friendshipRepository.getFriends(session, 2L)).thenReturn(List.of(new FriendSqlResponse(3L, "user3")));

        GetFriendsApiResponse response = service.getFriends(2L);

        assertEquals(new GetFriendsApiResponse(List.of(new FriendItemApiResponse(3L, "user3"))), response);
    }

    @Test
    void returnsEmptyListWhenNoFriends() {
        when(userRepository.exists(session, 4L)).thenReturn(true);
        when(friendshipRepository.getFriends(session, 4L)).thenReturn(List.of());

        assertEquals(new GetFriendsApiResponse(List.of()), service.getFriends(4L));
    }

    @Test
    void rejectsUnknownCurrentUser() {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class, () -> service.getFriends(42L));

        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        verify(friendshipRepository, never()).getFriends(any(), anyLong());
    }
}