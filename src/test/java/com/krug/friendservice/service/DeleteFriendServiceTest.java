package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeleteFriendServiceTest {

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendshipRepository friendshipRepository = mock(FriendshipRepository.class);
    private final DeleteFriendService service = new DeleteFriendService(sessions, userRepository, friendshipRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        doAnswer(call -> {
            ((Consumer<Session>) call.getArgument(0)).accept(session);
            return null;
        }).when(sessions).inTransaction(any());
    }

    @Test
    void deletesFriendshipOfCurrentUserAndFriend() {
        when(userRepository.exists(session, 6L)).thenReturn(true);

        service.deleteFriend(6L, 1L);

        verify(friendshipRepository).delete(session, 6L, 1L);
    }

    @Test
    void repeatedDeleteDoesNotFail() {
        when(userRepository.exists(session, 6L)).thenReturn(true);

        assertDoesNotThrow(() -> service.deleteFriend(6L, 1L));
        assertDoesNotThrow(() -> service.deleteFriend(6L, 1L));
        verify(friendshipRepository, times(2)).delete(session, 6L, 1L);
    }

    @Test
    void rejectsUnknownCurrentUser() {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.deleteFriend(42L, 1L));

        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        verify(friendshipRepository, never()).delete(any(), anyLong(), anyLong());
    }
}