package com.krug.friendservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import com.krug.friendservice.security.JwtAuthentication;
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
import org.hibernate.query.SelectionQuery;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RegistrationHttpTest {

    private static final String ISSUER = "https://issuer.example.test";
    private static final String AUDIENCE = "friend-service";
    private final SessionFactory sessions = mock(SessionFactory.class);
    private final Session session = mock(Session.class);
    private final SelectionQuery<Object[]> referralQuery = mock(SelectionQuery.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer keys;
    private HttpServer api;
    private RSAKey signingKey;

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
        ApplicationConfig config = mock(ApplicationConfig.class);
        when(config.value("MICRONAUT_ENVIRONMENTS", "")).thenReturn("");
        when(config.value("JWT_ENABLED", "false")).thenReturn("true");
        when(config.require("JWT_ISSUER", "jwt.issuer")).thenReturn(ISSUER);
        when(config.require("JWT_AUDIENCE", "jwt.audience")).thenReturn(AUDIENCE);
        when(config.require("JWT_JWKS_URL", "jwt.jwks-url"))
                .thenReturn("http://127.0.0.1:" + keys.getAddress().getPort() + "/jwks");
        api = JdkHttpServerFactory.createHttpServer(URI.create("http://127.0.0.1:0/"),
                Application.resources(sessions, users, mock(FriendRequestRepository.class),
                        mock(FriendshipRepository.class), JwtAuthentication.create(config)));
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepareData() {
        reset(sessions, session, users, referralQuery);
        when(sessions.fromTransaction(any()))
                .thenAnswer(call -> ((Function<Session, Object>) call.getArgument(0)).apply(session));
    }

    @AfterAll
    void stopServers() {
        client.close();
        if (api != null) api.stop(0);
        if (keys != null) keys.stop(0);
    }

    @Test
    void registersWithoutAuthenticationAndIncludesNullInviter() throws Exception {
        when(users.create(any(), anyString(), anyString())).thenReturn(6L);
        HttpResponse<String> response = post("{\"username\":\"user6\"}");
        assertEquals(200, response.statusCode());
        JsonNode body = json.readTree(response.body());
        assertEquals(6, body.path("id").asLong());
        assertEquals("user6", body.path("username").asText());
        assertTrue(body.path("referral_code").asText().matches("[A-Z0-9]{8}"));
        assertTrue(body.has("inviter_id"));
        assertTrue(body.path("inviter_id").isNull());
    }

    @Test
    void registersWithInviter() throws Exception {
        when(users.findIdByReferralCode(session, "DEMO0001")).thenReturn(Optional.of(1L));
        when(users.create(any(), anyString(), anyString())).thenReturn(6L);
        HttpResponse<String> response = post("{\"username\":\"user6\",\"referral_code\":\"DEMO0001\"}");
        assertEquals(200, response.statusCode());
        assertEquals(1, json.readTree(response.body()).path("inviter_id").asLong());
    }

    @Test
    void registersWith64CharacterUsername() throws Exception {
        String username = "a".repeat(64);
        when(users.create(eq(session), eq(username), anyString())).thenReturn(6L);
        HttpResponse<String> response = post("{\"username\":\"" + username + "\"}");
        assertEquals(200, response.statusCode());
        assertEquals(username, json.readTree(response.body()).path("username").asText());
        verify(users).create(eq(session), eq(username), anyString());
    }

    @Test
    void rejects65CharacterUsernameBeforeWriting() throws Exception {
        String username = "a".repeat(65);
        HttpResponse<String> response = post("{\"username\":\"" + username + "\"}");
        assertEquals(400, response.statusCode());
        JsonNode body = json.readTree(response.body());
        assertEquals(9001, body.path("error_code").asInt());
        assertEquals("request.username", body.at("/field_errors/0/field").asText());
        verify(users, never()).create(any(), anyString(), anyString());
    }

    @Test
    void rejectsBlankUsernameBeforeWriting() throws Exception {
        HttpResponse<String> response = post("{\"username\":\" \"}");
        assertEquals(400, response.statusCode());
        JsonNode body = json.readTree(response.body());
        assertEquals(9001, body.path("error_code").asInt());
        assertTrue(body.path("field_errors").isArray());
        assertFalse(body.path("field_errors").isEmpty());
        verify(users, never()).create(any(), anyString(), anyString());
    }

    @Test
    void rejectsMissingOrMalformedRequestBody() throws Exception {
        for (String body : new String[]{"", "null", "{}", "{"}) {
            assertEquals(400, post(body).statusCode(), "Request body: " + body);
        }
        verify(users, never()).create(any(), anyString(), anyString());
    }

    @Test
    void returnsConflictForDuplicateUsername() throws Exception {
        when(users.create(any(), anyString(), anyString())).thenThrow(
                new ConstraintViolationException("Duplicate login", new SQLException("Duplicate", "23505"), "uq_users_login"));
        HttpResponse<String> response = post("{\"username\":\"user6\"}");
        assertEquals(409, response.statusCode());
        assertEquals(1202, json.readTree(response.body()).path("error_code").asInt());
    }

    @Test
    void rejectsUnknownReferralCode() throws Exception {
        when(users.findIdByReferralCode(session, "UNKNOWN1")).thenReturn(Optional.empty());
        HttpResponse<String> response = post("{\"username\":\"user6\",\"referral_code\":\"UNKNOWN1\"}");
        assertEquals(400, response.statusCode());
        assertEquals(1201, json.readTree(response.body()).path("error_code").asInt());
        verify(users, never()).create(any(), anyString(), anyString());
    }

    @Test
    void returnsOnlyCurrentUsersInvitations() throws Exception {
        when(users.exists(session, 1L)).thenReturn(true);
        when(session.createSelectionQuery(anyString(), eq(Object[].class))).thenReturn(referralQuery);
        when(referralQuery.setParameter(eq("inviterId"), anyLong())).thenReturn(referralQuery);
        when(referralQuery.getResultList()).thenReturn(List.<Object[]>of(new Object[]{6L, "user6"}));
        HttpResponse<String> response = get("/me/referrals", "1");
        assertEquals(200, response.statusCode());
        assertEquals(json.readTree("{\"items\":[{\"id\":6,\"username\":\"user6\"}],\"total\":1}"), json.readTree(response.body()));
        verify(users).exists(session, 1L);
        verify(referralQuery).setParameter("inviterId", 1L);
    }

    @Test
    void returnsEmptyListAndCountForUserWithoutInvitations() throws Exception {
        when(users.exists(session, 2L)).thenReturn(true);
        when(session.createSelectionQuery(anyString(), eq(Object[].class))).thenReturn(referralQuery);
        when(referralQuery.setParameter(eq("inviterId"), anyLong())).thenReturn(referralQuery);
        when(referralQuery.getResultList()).thenReturn(List.of());
        HttpResponse<String> response = get("/me/referrals", "2");
        assertEquals(200, response.statusCode());
        assertEquals(json.readTree("{\"items\":[],\"total\":0}"), json.readTree(response.body()));
    }

    @Test
    void rejectsMissingAndUnknownIdentity() throws Exception {
        for (String subject : new String[]{null, "42"}) {
            HttpResponse<String> response = get("/me/referrals", subject);
            assertEquals(401, response.statusCode());
            assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElseThrow());
            assertEquals(1101, json.readTree(response.body()).path("error_code").asInt());
        }
    }

    @Test
    void publishesRegistrationAndReferralsContracts() throws Exception {
        HttpResponse<String> response = get("/openapi", null);
        assertEquals(200, response.statusCode());
        JsonNode paths = json.readTree(response.body()).path("paths");
        JsonNode register = paths.path("/users").path("post");
        assertTrue(register.path("requestBody").path("required").asBoolean());
        assertTrue(register.path("responses").has("409"));
        assertFalse(register.has("security"));
        JsonNode referrals = paths.path("/me/referrals").path("get");
        assertTrue(referrals.at("/security/0").has("bearerAuth"));
        assertTrue(referrals.path("responses").has("401"));
        assertEquals("#/components/schemas/GetReferralsApiResponse",
                referrals.at("/responses/200/content/application~1json/schema/$ref").asText());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + api.getAddress().getPort() + path);
    }

    private HttpResponse<String> post(String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri("/users")).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String subject) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
        if (subject != null) {
            JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(subject)
                    .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
            SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(signingKey.getKeyID()).build(), claims);
            token.sign(new RSASSASigner(signingKey));
            request.header("Authorization", "Bearer " + token.serialize());
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
