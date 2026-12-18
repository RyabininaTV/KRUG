package com.krug.friendservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.sql.response.FriendSqlResponse;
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
    @CsvSource({
            "POST,/friend-requests/41/accept",
            "POST,/friend-requests/41/reject",
            "GET,/me/friends",
            "DELETE,/me/friends/1"
    })
    void rejectsRequestWithoutToken(String method, String path) throws Exception {
        assertUnauthorized(send(method, path, null));
        verifyNoInteractions(friendRequests, friendships);
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/friend-requests/41/accept",
            "POST,/friend-requests/41/reject",
            "GET,/me/friends",
            "DELETE,/me/friends/1"
    })
    void rejectsTokenOfUnknownUser(String method, String path) throws Exception {
        assertUnauthorized(send(method, path, "42"));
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

    // ---------- Вспомогательные методы ----------

    private void givenRequest(long id, long senderId, long receiverId, String status) {
        when(friendRequests.findForUpdate(session, id))
                .thenReturn(Optional.of(new FriendRequest(id, senderId, receiverId, status)));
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
        URI uri = URI.create("http://127.0.0.1:" + api.getAddress().getPort() + path);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .method(method, HttpRequest.BodyPublishers.noBody());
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