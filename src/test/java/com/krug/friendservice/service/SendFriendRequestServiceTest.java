package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessErrorType;
import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.request.SendFriendRequestRequest;
import com.krug.friendservice.model.api.response.FriendRequestSentApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import jakarta.persistence.PersistenceException;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.util.Optional;
import java.util.function.Function;

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_COUNTER_EXISTS;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_SELF;
import static com.krug.friendservice.exception.BusinessErrorType.FRIENDSHIP_ALREADY_EXISTS;
import static com.krug.friendservice.exception.BusinessErrorType.RECIPIENT_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SendFriendRequestServiceTest {

    private static final long SENDER = 2L;
    private static final long RECIPIENT = 3L;

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FriendRequestRepository friendRequestRepository = mock(FriendRequestRepository.class);
    private final FriendshipRepository friendshipRepository = mock(FriendshipRepository.class);
    private final SendFriendRequestService service = new SendFriendRequestService(
            sessions, userRepository, friendRequestRepository, friendshipRepository);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runInTransaction() {
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        when(userRepository.exists(session, SENDER)).thenReturn(true);
        when(userRepository.exists(session, RECIPIENT)).thenReturn(true);
    }

    @Test
    void persistsNewRequestForPairWithoutOpenRequests() {
        doAnswer(call -> {
            assignId(call.getArgument(0), 41L);
            return null;
        }).when(session).persist(any());

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        ArgumentCaptor<FriendRequest> saved = ArgumentCaptor.forClass(FriendRequest.class);
        verify(session).persist(saved.capture());
        assertEquals(SENDER, saved.getValue().getSenderId());
        assertEquals(RECIPIENT, saved.getValue().getReceiverId());
        assertEquals(FriendRequest.PENDING, saved.getValue().getStatus());
        assertNull(saved.getValue().getDecidedAt());
        verify(session).flush();
        verify(userRepository).exists(session, SENDER);
        verify(userRepository).exists(session, RECIPIENT);
        verify(friendshipRepository).exists(session, SENDER, RECIPIENT);
        verify(friendRequestRepository).findPendingBetween(session, SENDER, RECIPIENT);
    }

    @Test
    void returnsSameRequestWhenOwnRequestIsPending() {
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(41L, SENDER, RECIPIENT, FriendRequest.PENDING)));

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        verify(session, never()).persist(any());
        verify(session, never()).flush();
    }

    @Test
    void rejectsSendWhenCounterRequestIsPending() {
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(43L, RECIPIENT, SENDER, FriendRequest.PENDING)));

        assertError(FRIEND_REQUEST_COUNTER_EXISTS, () -> service.send(SENDER, request(RECIPIENT)));

        verify(session, never()).persist(any());
        verify(session, never()).flush();
    }

    @Test
    void rejectsSendToExistingFriend() {
        when(friendshipRepository.exists(session, SENDER, RECIPIENT)).thenReturn(true);

        assertError(FRIENDSHIP_ALREADY_EXISTS, () -> service.send(SENDER, request(RECIPIENT)));

        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
        verify(session, never()).persist(any());
    }

    @Test
    void rejectsRequestToSelf() {
        assertError(FRIEND_REQUEST_SELF, () -> service.send(SENDER, request(SENDER)));

        verify(userRepository, never()).exists(session, RECIPIENT);
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
        verify(session, never()).persist(any());
    }

    @Test
    void rejectsUnknownRecipient() {
        assertError(RECIPIENT_NOT_FOUND, () -> service.send(SENDER, request(7L)));

        verify(friendshipRepository, never()).exists(any(), anyLong(), anyLong());
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
        verify(session, never()).persist(any());
    }

    @Test
    void rejectsUnknownCurrentUser() {
        assertError(USER_NOT_IDENTIFIED, () -> service.send(42L, request(RECIPIENT)));

        verify(userRepository, never()).exists(session, RECIPIENT);
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
        verify(session, never()).persist(any());
    }

    @Test
    void resolvesRaceToOwnPendingRequestAfterUniqueViolation() {
        loseInsertRace();
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(41L, SENDER, RECIPIENT, FriendRequest.PENDING)));

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        verify(session, never()).persist(any());
        verify(friendRequestRepository, times(1)).findPendingBetween(session, SENDER, RECIPIENT);
    }

    @Test
    void resolvesRaceBySqlStateWhenConstraintNameIsMissing() {
        restubFirstTransactionToThrow(new PersistenceException(new SQLException(
                "duplicate key value violates unique constraint", "23505", 0, null)));
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(41L, SENDER, RECIPIENT, FriendRequest.PENDING)));

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        verify(session, never()).persist(any());
    }

    @Test
    void resolvesRaceWhenViolationIsThrownWithoutWrapping() {
        restubFirstTransactionToThrow(uniqueViolation("uq_fr_one_pending_per_pair", "23505"));
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(41L, SENDER, RECIPIENT, FriendRequest.PENDING)));

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        verify(session, never()).persist(any());
    }

    @Test
    void resolvesRaceBySqlStateEvenWhenAnotherConstraintIsReported() {
        restubFirstTransactionToThrow(uniqueViolation("uq_fr_sender_receiver", "23505"));
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(41L, SENDER, RECIPIENT, FriendRequest.PENDING)));

        FriendRequestSentApiResponse response = service.send(SENDER, request(RECIPIENT));

        assertEquals(new FriendRequestSentApiResponse(41L, SENDER, RECIPIENT, FriendRequest.PENDING), response);
        verify(session, never()).persist(any());
    }

    @Test
    void rejectsCounterRequestFoundAfterRace() {
        loseInsertRace();
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.of(new FriendRequest(43L, RECIPIENT, SENDER, FriendRequest.PENDING)));

        assertError(FRIEND_REQUEST_COUNTER_EXISTS, () -> service.send(SENDER, request(RECIPIENT)));

        verify(session, never()).persist(any());
        verify(friendRequestRepository, times(1)).findPendingBetween(session, SENDER, RECIPIENT);
    }

    @Test
    void throwsIllegalStateWhenPendingPairDisappearsAfterRace() {
        loseInsertRace();
        when(friendRequestRepository.findPendingBetween(session, SENDER, RECIPIENT))
                .thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.send(SENDER, request(RECIPIENT)));
    }

    @Test
    void rethrowsUniqueViolationOfAnotherConstraintAsIs() {
        PersistenceException conflict = new PersistenceException(uniqueViolation("uq_fr_sender_receiver", "23000"));
        restubFirstTransactionToThrow(conflict);

        assertSame(conflict, assertThrows(PersistenceException.class, () -> service.send(SENDER, request(RECIPIENT))));
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
        verify(session, never()).persist(any());
    }

    @Test
    void rethrowsNonUniqueSqlFailureAsIs() {
        PersistenceException failure = new PersistenceException(new SQLException(
                "insert or update on table violates foreign key constraint", "23503", 0, null));
        restubFirstTransactionToThrow(failure);

        assertSame(failure, assertThrows(PersistenceException.class, () -> service.send(SENDER, request(RECIPIENT))));
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
    }

    @Test
    void rethrowsPersistenceExceptionWithoutSqlCauseAsIs() {
        PersistenceException failure = new PersistenceException("connection lost");
        restubFirstTransactionToThrow(failure);

        assertSame(failure, assertThrows(PersistenceException.class, () -> service.send(SENDER, request(RECIPIENT))));
        verify(friendRequestRepository, never()).findPendingBetween(any(), anyLong(), anyLong());
    }

    /** Первый вызов транзакции падает с опознаваемым конфликтом уникальности, второй читает исход пары. */
    private void loseInsertRace() {
        restubFirstTransactionToThrow(new PersistenceException(uniqueViolation("uq_fr_one_pending_per_pair", "23505")));
    }

    /** Перестановка заглушки через do-семейство: when() выполнял бы прежний ответ с аргументом-заглушкой. */
    @SuppressWarnings("unchecked")
    private void restubFirstTransactionToThrow(RuntimeException conflict) {
        doThrow(conflict)
                .doAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session))
                .when(sessions)
                .fromTransaction(any());
    }

    private static SendFriendRequestRequest request(long recipientId) {
        return new SendFriendRequestRequest(recipientId);
    }

    private static ConstraintViolationException uniqueViolation(String constraintName, String sqlState) {
        return new ConstraintViolationException("could not execute statement",
                new SQLException("duplicate key value violates unique constraint", sqlState, 0, null), constraintName);
    }

    /** Имитирует присвоение id базой данных при вставке: у сущности нет сеттера. */
    private static void assignId(Object entity, long id) {
        try {
            Field idField = FriendRequest.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(entity, id);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Не удалось присвоить id созданной заявке", failure);
        }
    }

    private static void assertError(BusinessErrorType expected, Runnable action) {
        BusinessLogicException exception = assertThrows(BusinessLogicException.class, action::run);
        assertSame(expected, exception.getErrorType());
    }
}
