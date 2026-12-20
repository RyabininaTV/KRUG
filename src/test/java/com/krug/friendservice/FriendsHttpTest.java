package com.krug.friendservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.sql.response.FriendSqlResponse;
import com.krug.friendservice.model.sql.response.IncomingFriendRequestSqlResponse;
import com.krug.friendservice.model.sql.response.OutgoingFriendRequestSqlResponse;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import com.krug.friendservice.security.JwtAuthentication;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.glassfish.jersey.jdkhttp.JdkHttpServerFactory;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * HTTP-тесты принятия и отклонения заявок, списка друзей и удаления из друзей.
 * Jersey и тестовый JWKS работают на свободных портах, слой данных подменяется моками.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FriendsHttpTest {

    private static final String ISSUER = "https://issuer.example.test";
    private static final String AUDIENCE = "friend-service";

    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FriendRequestRepository friendRequests = mock(FriendRequestRepository.class);
    private final FriendshipRepository friendships = mock(FriendshipRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private RSAKey signingKey;
    private HttpServer keys;
    private HttpServer api;

    @BeforeAll
    void startServers() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("test").generate();
        byte[] jwks = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        keys = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        keys.createContext("/jwks", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwks.length);
                exchange.getResponseBody().write(jwks);
            }
        });
        keys.start();
        api = startApi();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepareData() {
        reset(sessions, session, users, friendRequests, friendships);
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
        doAnswer(call -> {
            ((Consumer<Session>) call.getArgument(0)).accept(session);
            return null;
        }).when(sessions).inTransaction(any());
        doAnswer(call -> {
            assignId(call.getArgument(0), 41L);
            return null;
        }).when(session).persist(any());
        for (long existing : new long[]{1L, 2L, 3L, 4L, 6L}) {
            when(users.exists(session, existing)).thenReturn(true);
        }
    }

    @AfterAll
    void stopServers() {
        client.close();
        if (api != null) {
            api.stop(0);
        }
        if (keys != null) {
            keys.stop(0);
        }
    }

    // ---------- POST /friend-requests/{id}/accept ----------

    @Test
    void receiverAcceptsPendingRequestAndFriendshipIsCreated() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("POST", "/friend-requests/41/accept", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"status":"accepted"}
                """);
        verify(friendships).create(session, 2L, 3L);
    }

    @Test
    void repeatedAcceptReturnsSameResultWithoutSecondFriendship() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.ACCEPTED);

        HttpResponse<String> response = send("POST", "/friend-requests/41/accept", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"status":"accepted"}
                """);
        verify(friendships, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void anotherUserCannotAcceptRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("POST", "/friend-requests/41/accept", "4");

        assertEquals(403, response.statusCode());
        assertJson(response, """
                {"error_code":1402,"message":"Решение по заявке может принять только её получатель"}
                """);
        verify(friendships, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void acceptOfUnknownRequestReturnsNotFound() throws Exception {
        when(friendRequests.findForUpdate(session, 99L)).thenReturn(Optional.empty());

        HttpResponse<String> response = send("POST", "/friend-requests/99/accept", "3");

        assertEquals(404, response.statusCode());
        assertJson(response, """
                {"error_code":1401,"message":"Заявка в друзья не найдена"}
                """);
    }

    @Test
    void cannotAcceptRejectedRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.REJECTED);

        HttpResponse<String> response = send("POST", "/friend-requests/41/accept", "3");

        assertEquals(409, response.statusCode());
        assertJson(response, """
                {"error_code":1403,"message":"По заявке уже принято другое решение"}
                """);
    }

    // ---------- POST /friend-requests/{id}/reject ----------

    @Test
    void receiverRejectsPendingRequest() throws Exception {
        givenRequest(42L, 4L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("POST", "/friend-requests/42/reject", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":42,"status":"rejected"}
                """);
        verify(friendships, never()).create(any(), anyLong(), anyLong());
    }

    @Test
    void repeatedRejectReturnsSameResult() throws Exception {
        givenRequest(42L, 4L, 3L, FriendRequest.REJECTED);

        HttpResponse<String> response = send("POST", "/friend-requests/42/reject", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":42,"status":"rejected"}
                """);
    }

    @Test
    void cannotRejectAcceptedRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.ACCEPTED);

        HttpResponse<String> response = send("POST", "/friend-requests/41/reject", "3");

        assertEquals(409, response.statusCode());
        assertJson(response, """
                {"error_code":1403,"message":"По заявке уже принято другое решение"}
                """);
    }

    @Test
    void senderCannotRejectOwnRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("POST", "/friend-requests/41/reject", "2");

        assertEquals(403, response.statusCode());
        assertJson(response, """
                {"error_code":1402,"message":"Решение по заявке может принять только её получатель"}
                """);
    }

    // ---------- POST /friend-requests ----------

    @Test
    void senderSendsNewRequest() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", """
                {"recipient_id":3}
                """);

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"requester_id":2,"recipient_id":3,"status":"pending"}
                """);
        verify(session).persist(any(FriendRequest.class));
        verify(friendRequests).findPendingBetween(session, 2L, 3L);
    }

    @Test
    void repeatedSendOfOwnPendingRequestReturnsSameRecord() throws Exception {
        when(friendRequests.findPendingBetween(session, 2L, 3L))
                .thenReturn(Optional.of(new FriendRequest(41L, 2L, 3L, FriendRequest.PENDING)));

        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":3}");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"requester_id":2,"recipient_id":3,"status":"pending"}
                """);
        verify(session, never()).persist(any());
    }

    @Test
    void counterPendingRequestConflicts() throws Exception {
        when(friendRequests.findPendingBetween(session, 2L, 3L))
                .thenReturn(Optional.of(new FriendRequest(43L, 3L, 2L, FriendRequest.PENDING)));

        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":3}");

        assertEquals(409, response.statusCode());
        assertJson(response, """
                {"error_code":1407,"message":"Уже есть открытая встречная заявка в друзья"}
                """);
        verify(session, never()).persist(any());
    }

    @Test
    void cannotSendRequestToSelf() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":2}");

        assertEquals(400, response.statusCode());
        assertJson(response, """
                {"error_code":1404,"message":"Нельзя отправить заявку в друзья самому себе"}
                """);
        verify(session, never()).persist(any());
    }

    @Test
    void unknownRecipientReturnsNotFound() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":7}");

        assertEquals(404, response.statusCode());
        assertJson(response, """
                {"error_code":1405,"message":"Получатель не найден"}
                """);
        verify(session, never()).persist(any());
    }

    @Test
    void existingFriendshipConflicts() throws Exception {
        when(friendships.exists(session, 2L, 3L)).thenReturn(true);

        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":3}");

        assertEquals(409, response.statusCode());
        assertJson(response, """
                {"error_code":1406,"message":"Дружба между пользователями уже существует"}
                """);
        verify(session, never()).persist(any());
    }

    /**
     * Тело с null вместо recipient_id даёт документированный ответ 400/9001 с field_errors.
     * Имя поля зафиксировано по фактическому ответу; текст сообщения сознательно
     * не привязывается, проверяется только его наличие.
     */
    @Test
    void rejectsSendWithoutRecipientId() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":null}");

        assertEquals(400, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        JsonNode payload = json.readTree(response.body());
        assertEquals(9001, payload.get("error_code").asInt());
        assertEquals("Ошибка валидации запроса", payload.get("message").asText());
        assertEquals(1, payload.get("field_errors").size());
        assertEquals("request.recipient_id", payload.get("field_errors").get(0).get("field").asText());
        assertFalse(payload.get("field_errors").get(0).get("message").asText().isBlank());
        verify(session, never()).persist(any());
    }

    /**
     * Пустой JSON-объект отвечает так же, как тело с null: после отказа от required creator
     * property десериализация проходит и запрос уходит в bean-validation, которая даёт
     * 400/9001 с field_errors по контракту ошибок проекта.
     */
    @Test
    void rejectsEmptyJsonObjectWithDocumentedValidationError() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{}");

        assertEquals(400, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        JsonNode payload = json.readTree(response.body());
        assertEquals(9001, payload.get("error_code").asInt());
        assertEquals("Ошибка валидации запроса", payload.get("message").asText());
        assertEquals("request.recipient_id", payload.get("field_errors").get(0).get("field").asText());
        verify(session, never()).persist(any());
    }

    /** Сломанный JSON перехватывается read-side маппером Jackson: 400/9001 с пустым field_errors. */
    @Test
    void rejectsMalformedJsonBodyWithValidationError() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "not json");

        assertEquals(400, response.statusCode());
        assertJson(response, """
                {"error_code":9001,"message":"Ошибка валидации запроса","field_errors":[]}
                """);
        verify(session, never()).persist(any());
    }

    /** При неверном типе поля возвращается 400/9001 с пустым field_errors. */
    @Test
    void rejectsRecipientIdOfWrongTypeWithValidationError() throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", "{\"recipient_id\":\"abc\"}");

        assertEquals(400, response.statusCode());
        assertJson(response, """
                {"error_code":9001,"message":"Ошибка валидации запроса","field_errors":[]}
                """);
        verify(session, never()).persist(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "{\"recipient_id\":3.9}",
            "{\"recipient_id\":3.0}",
            "{\"recipient_id\":3e0}",
            "{\"recipient_id\":\"3\"}",
            "{\"recipient_id\":9223372036854775808}"
    })
    void rejectsNullBodyOrInvalidRecipientIdBeforeWriting(String body) throws Exception {
        HttpResponse<String> response = send("POST", "/friend-requests", "2", body);

        assertEquals(400, response.statusCode());
        assertEquals(9001, json.readTree(response.body()).path("error_code").asInt());
        verify(session, never()).persist(any());
    }

    // ---------- GET /friend-requests/incoming ----------

    @Test
    void returnsIncomingRequestsOfCurrentUser() throws Exception {
        when(friendRequests.getIncoming(session, 3L))
                .thenReturn(List.of(new IncomingFriendRequestSqlResponse(41L, 2L, FriendRequest.PENDING)));

        HttpResponse<String> response = send("GET", "/friend-requests/incoming", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"items":[{"id":41,"requester_id":2,"status":"pending"}]}
                """);
        verify(friendRequests).getIncoming(session, 3L);
    }

    @Test
    void returnsEmptyItemsWhenNoIncomingRequests() throws Exception {
        when(friendRequests.getIncoming(session, 3L)).thenReturn(List.of());

        HttpResponse<String> response = send("GET", "/friend-requests/incoming", "3");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"items":[]}
                """);
        verify(friendRequests).getIncoming(session, 3L);
    }

    // ---------- GET /friend-requests/outgoing ----------

    @Test
    void returnsOutgoingRequestsOfCurrentSenderOnRepeatedReads() throws Exception {
        when(friendRequests.getOutgoing(session, 2L))
                .thenReturn(List.of(new OutgoingFriendRequestSqlResponse(41L, 3L, FriendRequest.PENDING)));

        for (int attempt = 0; attempt < 2; attempt++) {
            HttpResponse<String> response = send("GET", "/friend-requests/outgoing", "2");

            assertEquals(200, response.statusCode());
            assertJson(response, """
                    {"items":[{"id":41,"recipient_id":3,"status":"pending"}]}
                    """);
        }
        verify(friendRequests, times(2)).getOutgoing(session, 2L);
        verify(session, never()).persist(any());
    }

    @Test
    void returnsEmptyItemsWhenNoOutgoingRequests() throws Exception {
        when(friendRequests.getOutgoing(session, 4L)).thenReturn(List.of());

        HttpResponse<String> response = send("GET", "/friend-requests/outgoing", "4");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"items":[]}
                """);
        verify(friendRequests).getOutgoing(session, 4L);
    }

    // ---------- DELETE /friend-requests/{id} ----------

    @Test
    void senderCancelsPendingRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("DELETE", "/friend-requests/41", "2");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"status":"cancelled"}
                """);
    }

    @Test
    void repeatedCancelReturnsCancelled() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.CANCELLED);

        HttpResponse<String> response = send("DELETE", "/friend-requests/41", "2");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"id":41,"status":"cancelled"}
                """);
    }

    @Test
    void cannotCancelAcceptedRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.ACCEPTED);

        HttpResponse<String> response = send("DELETE", "/friend-requests/41", "2");

        assertEquals(409, response.statusCode());
        assertJson(response, """
                {"error_code":1409,"message":"Отменить можно только заявку в статусе pending"}
                """);
    }

    @Test
    void receiverCannotCancelRequest() throws Exception {
        givenRequest(41L, 2L, 3L, FriendRequest.PENDING);

        HttpResponse<String> response = send("DELETE", "/friend-requests/41", "3");

        assertEquals(403, response.statusCode());
        assertJson(response, """
                {"error_code":1408,"message":"Отменить заявку может только её отправитель"}
                """);
    }

    @Test
    void cancelOfUnknownRequestReturnsNotFound() throws Exception {
        when(friendRequests.findForUpdate(session, 99L)).thenReturn(Optional.empty());

        HttpResponse<String> response = send("DELETE", "/friend-requests/99", "2");

        assertEquals(404, response.statusCode());
        assertJson(response, """
                {"error_code":1401,"message":"Заявка в друзья не найдена"}
                """);
    }

    // ---------- GET /me/friends ----------

    @Test
    void returnsFriendsOfCurrentUser() throws Exception {
        when(friendships.getFriends(session, 2L)).thenReturn(List.of(new FriendSqlResponse(3L, "user3")));

        HttpResponse<String> response = send("GET", "/me/friends", "2");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"items":[{"id":3,"username":"user3"}]}
                """);
        verify(friendships).getFriends(session, 2L);
    }

    @Test
    void returnsEmptyItemsWhenNoFriends() throws Exception {
        when(friendships.getFriends(session, 4L)).thenReturn(List.of());

        HttpResponse<String> response = send("GET", "/me/friends", "4");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"items":[]}
                """);
    }

    // ---------- DELETE /me/friends/{friendId} ----------

    @Test
    void deleteReturnsNoContentAlsoOnRepeat() throws Exception {
        HttpResponse<String> first = send("DELETE", "/me/friends/1", "6");
        HttpResponse<String> second = send("DELETE", "/me/friends/1", "6");

        assertEquals(204, first.statusCode());
        assertEquals(204, second.statusCode());
        assertTrue(first.body().isEmpty());
        assertTrue(second.body().isEmpty());
        verify(friendships, times(2)).delete(session, 6L, 1L);
    }

    // ---------- Идентификация ----------

    @ParameterizedTest
    @CsvSource(value = {
            "POST,/friend-requests/41/accept,",
            "POST,/friend-requests/41/reject,",
            "GET,/me/friends,",
            "DELETE,/me/friends/1,",
            "POST,/friend-requests,'{\"recipient_id\":3}'",
            "GET,/friend-requests/incoming,",
            "GET,/friend-requests/outgoing,",
            "DELETE,/friend-requests/41,"
    }, quoteCharacter = '\'')
    void rejectsRequestWithoutToken(String method, String path, String body) throws Exception {
        assertUnauthorized(send(method, path, null, body));
        verifyNoInteractions(friendRequests, friendships);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "POST,/friend-requests/41/accept,",
            "POST,/friend-requests/41/reject,",
            "GET,/me/friends,",
            "DELETE,/me/friends/1,",
            "POST,/friend-requests,'{\"recipient_id\":3}'",
            "GET,/friend-requests/incoming,",
            "GET,/friend-requests/outgoing,",
            "DELETE,/friend-requests/41,"
    }, quoteCharacter = '\'')
    void rejectsTokenOfUnknownUser(String method, String path, String body) throws Exception {
        assertUnauthorized(send(method, path, "42", body));
        verifyNoInteractions(friendRequests, friendships);
    }

    // ---------- OpenAPI ----------

    @Test
    void publishesOpenApiForFriendOperations() throws Exception {
        HttpResponse<String> response = send("GET", "/openapi", null);

        assertEquals(200, response.statusCode());
        JsonNode paths = json.readTree(response.body()).path("paths");

        for (String decision : new String[]{"accept", "reject"}) {
            JsonNode operation = paths.path("/friend-requests/{id}/" + decision).path("post");
            assertTrue(operation.at("/security/0").has("bearerAuth"), decision);
            assertEquals("#/components/schemas/FriendRequestDecisionApiResponse",
                    operation.at("/responses/200/content/application~1json/schema/$ref").asText());
            for (String status : new String[]{"401", "403", "404", "409", "500"}) {
                assertEquals("#/components/schemas/ErrorApiResponse",
                        operation.at("/responses/" + status + "/content/application~1json/schema/$ref").asText(),
                        decision + " " + status);
            }
        }

        JsonNode getFriends = paths.path("/me/friends").path("get");
        assertTrue(getFriends.at("/security/0").has("bearerAuth"));
        assertEquals("#/components/schemas/GetFriendsApiResponse",
                getFriends.at("/responses/200/content/application~1json/schema/$ref").asText());

        JsonNode deleteFriend = paths.path("/me/friends/{friendId}").path("delete");
        assertTrue(deleteFriend.at("/security/0").has("bearerAuth"));
        assertTrue(deleteFriend.path("responses").has("204"));
        assertFalse(deleteFriend.at("/responses/204").has("content"));
    }

    @Test
    void publishesOpenApiForFriendRequestEndpoints() throws Exception {
        HttpResponse<String> response = send("GET", "/openapi", null);

        assertEquals(200, response.statusCode());
        JsonNode paths = json.readTree(response.body()).path("paths");

        JsonNode sendRequest = paths.path("/friend-requests").path("post");
        assertTrue(sendRequest.at("/security/0").has("bearerAuth"));
        assertEquals("#/components/schemas/FriendRequestSentApiResponse",
                sendRequest.at("/responses/200/content/application~1json/schema/$ref").asText());
        JsonNode badRequest = sendRequest.at("/responses/400/content/application~1json/schema");
        assertEquals("#/components/schemas/ErrorApiResponse", badRequest.at("/oneOf/0/$ref").asText());
        assertEquals("#/components/schemas/ValidationErrorApiResponse", badRequest.at("/oneOf/1/$ref").asText());
        for (String status : new String[]{"401", "404", "409", "500"}) {
            assertEquals("#/components/schemas/ErrorApiResponse",
                    sendRequest.at("/responses/" + status + "/content/application~1json/schema/$ref").asText(),
                    "send " + status);
        }

        assertRequestListContract(paths, "/friend-requests/incoming", "GetIncomingFriendRequestsApiResponse");
        assertRequestListContract(paths, "/friend-requests/outgoing", "GetOutgoingFriendRequestsApiResponse");

        JsonNode cancel = paths.path("/friend-requests/{id}").path("delete");
        assertTrue(cancel.at("/security/0").has("bearerAuth"));
        assertEquals("#/components/schemas/FriendRequestDecisionApiResponse",
                cancel.at("/responses/200/content/application~1json/schema/$ref").asText());
        for (String status : new String[]{"401", "403", "404", "409", "500"}) {
            assertEquals("#/components/schemas/ErrorApiResponse",
                    cancel.at("/responses/" + status + "/content/application~1json/schema/$ref").asText(),
                    "cancel " + status);
        }
    }

    // ---------- Вспомогательные методы ----------

    private void assertRequestListContract(JsonNode paths, String path, String responseSchema) {
        JsonNode operation = paths.path(path).path("get");
        assertTrue(operation.at("/security/0").has("bearerAuth"), path);
        assertEquals("#/components/schemas/" + responseSchema,
                operation.at("/responses/200/content/application~1json/schema/$ref").asText(), path);
        assertTrue(operation.at("/responses/401/headers").has("WWW-Authenticate"), path);
        for (String status : new String[]{"401", "500"}) {
            assertEquals("#/components/schemas/ErrorApiResponse",
                    operation.at("/responses/" + status + "/content/application~1json/schema/$ref").asText(),
                    path + " " + status);
        }
    }

    private void givenRequest(long id, long senderId, long receiverId, String status) {
        when(friendRequests.findForUpdate(session, id))
                .thenReturn(Optional.of(new FriendRequest(id, senderId, receiverId, status)));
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

    private HttpServer startApi() throws Exception {
        ApplicationConfig config = mock(ApplicationConfig.class);
        when(config.value("MICRONAUT_ENVIRONMENTS", "")).thenReturn("");
        when(config.value("JWT_ENABLED", "false")).thenReturn("true");
        when(config.require("JWT_ISSUER", "jwt.issuer")).thenReturn(ISSUER);
        when(config.require("JWT_AUDIENCE", "jwt.audience")).thenReturn(AUDIENCE);
        when(config.require("JWT_JWKS_URL", "jwt.jwks-url"))
                .thenReturn("http://127.0.0.1:" + keys.getAddress().getPort() + "/jwks");
        return JdkHttpServerFactory.createHttpServer(URI.create("http://127.0.0.1:0/"),
                Application.resources(sessions, users, friendRequests, friendships,
                        JwtAuthentication.create(config)));
    }

    /** Отправляет запрос без тела; subject = ID пользователя в JWT, null — без токена. */
    private HttpResponse<String> send(String method, String path, String subject) throws Exception {
        return send(method, path, subject, null);
    }

    /** Отправляет запрос; body != null добавляет JSON-тело с Content-Type application/json. */
    private HttpResponse<String> send(String method, String path, String subject, String body) throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + api.getAddress().getPort() + path);
        boolean hasBody = body != null && !body.isEmpty();
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .method(method, hasBody
                        ? HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)
                        : HttpRequest.BodyPublishers.noBody());
        if (hasBody) {
            request.header("Content-Type", "application/json");
        }
        if (subject != null) {
            request.header("Authorization", bearer(subject));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String bearer(String subject) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(subject)
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build();
        SignedJWT token = new SignedJWT(header, claims);
        token.sign(new RSASSASigner(signingKey));
        return "Bearer " + token.serialize();
    }

    private void assertUnauthorized(HttpResponse<String> response) throws Exception {
        assertEquals(401, response.statusCode());
        assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElseThrow());
        assertJson(response, """
                {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                """);
    }

    private void assertJson(HttpResponse<String> response, String expected) throws Exception {
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        assertEquals(json.readTree(expected), json.readTree(response.body()));
    }
}