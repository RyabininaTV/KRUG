package com.krug.friendservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.model.sql.response.GetReferralCodeSqlResponse;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import org.hibernate.SessionFactory;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FriendServiceHttpTest {

    private static final String ENDPOINT = "/me/referral-code";
    private static final String ISSUER = "https://issuer.example.test";
    private static final String AUDIENCE = "friend-service";

    private final UserRepository users = mock(UserRepository.class);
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

        when(users.getReferralCode(3L)).thenReturn(Optional.of(new GetReferralCodeSqlResponse("DEMO0003")));
        when(users.getReferralCode(4L)).thenReturn(Optional.empty());
        when(users.getReferralCode(5L)).thenThrow(new IllegalStateException("Test repository failure"));
        api = startApi(true);
    }

    @BeforeEach
    void clearCalls() {
        clearInvocations(users);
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

    @Test
    void returnsCodeForVerifiedSubjectEvenWhenAnotherIdIsSupplied() throws Exception {
        HttpResponse<String> response = get(api, ENDPOINT, bearer(claims("3")), "4");

        assertEquals(200, response.statusCode());
        assertJson(response, """
                {"referral_code":"DEMO0003"}
                """);
        verify(users).getReferralCode(3L);
    }

    @Test
    void rejectsUnidentifiedUserEvenWithValidSignature() throws Exception {
        assertUnauthorized(get(api, ENDPOINT, bearer(claims("4")), null));
        verify(users).getReferralCode(4L);
    }

    @Test
    void hidesRepositoryFailure() throws Exception {
        HttpResponse<String> response = get(api, ENDPOINT, bearer(claims("5")), null);

        assertEquals(500, response.statusCode());
        assertJson(response, """
                {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                """);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Basic invalid", "Bearer invalid"})
    void rejectsMissingOrMalformedAuthorization(String authorization) throws Exception {
        assertUnauthorized(get(api, ENDPOINT, authorization, null));
        verifyNoInteractions(users);
    }

    @Test
    void rejectsUserIdHeaderAlone() throws Exception {
        assertUnauthorized(get(api, ENDPOINT, null, "3"));
        verifyNoInteractions(users);
    }

    @Test
    void rejectsEvenValidTokenWhenVerificationIsDisabled() throws Exception {
        HttpServer disabled = startApi(false);
        try {
            assertUnauthorized(get(disabled, ENDPOINT, bearer(claims("3")), null));
            verifyNoInteractions(users);
        } finally {
            disabled.stop(0);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-3", "03", "not-a-number", "9223372036854775808"})
    void rejectsInvalidSubject(String subject) throws Exception {
        assertUnauthorized(get(api, ENDPOINT, bearer(claims(subject)), null));
        verifyNoInteractions(users);
    }

    @Test
    void rejectsUntrustedSignature() throws Exception {
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID(signingKey.getKeyID()).generate();
        assertUnauthorized(get(api, ENDPOINT, bearer(claims("3"), otherKey), null));
        verifyNoInteractions(users);
    }

    @ParameterizedTest
    @MethodSource("invalidClaims")
    void rejectsInvalidClaims(JWTClaimsSet.Builder invalidClaims) throws Exception {
        assertUnauthorized(get(api, ENDPOINT, bearer(invalidClaims), null));
        verifyNoInteractions(users);
    }

    private Stream<Named<JWTClaimsSet.Builder>> invalidClaims() {
        return Stream.of(
                Named.of("wrong issuer", claims("3").issuer("other")),
                Named.of("wrong audience", claims("3").audience("other")),
                Named.of("expired token", claims("3").expirationTime(new Date(0))),
                Named.of("missing expiration", claims("3").expirationTime(null))
        );
    }

    @Test
    void publishesOpenApiWithActualSecurityAndResponses() throws Exception {
        HttpResponse<String> response = get(api, "/openapi", null, null);

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        JsonNode spec = json.readTree(response.body());
        JsonNode operation = spec.path("paths").path(ENDPOINT).path("get");
        assertTrue(operation.at("/security/0").has("bearerAuth"));
        assertEquals("bearer", spec.at("/components/securitySchemes/bearerAuth/scheme").asText());
        assertEquals("JWT", spec.at("/components/securitySchemes/bearerAuth/bearerFormat").asText());
        assertEquals("#/components/schemas/GetReferralCodeApiResponse",
                operation.at("/responses/200/content/application~1json/schema/$ref").asText());
        assertTrue(spec.at("/components/schemas/GetReferralCodeApiResponse/properties").has("referral_code"));
        assertTrue(operation.at("/responses/401/headers").has("WWW-Authenticate"));
        for (String status : new String[]{"401", "500"}) {
            assertEquals("#/components/schemas/ErrorApiResponse",
                    operation.at("/responses/" + status + "/content/application~1json/schema/$ref").asText());
        }
    }

    @Test
    void servesSwaggerPageWithoutAuthentication() throws Exception {
        HttpResponse<String> response = get(api, "/swagger", null, null);

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
        assertTrue(response.body().contains("/openapi"));
        assertTrue(response.body().contains("/swagger/assets/swagger-ui.css"));
        assertTrue(response.body().contains("/swagger/assets/swagger-ui-bundle.js"));
    }

    @ParameterizedTest
    @CsvSource({"swagger-ui.css,text/css", "swagger-ui-bundle.js,application/javascript"})
    void servesBundledResourcesWithoutAuthentication(String file, String mediaType) throws Exception {
        HttpResponse<String> resource = get(api, "/swagger/assets/" + file, null, null);

        assertEquals(200, resource.statusCode());
        assertTrue(resource.headers().firstValue("Content-Type").orElseThrow().startsWith(mediaType));
        assertFalse(resource.body().isBlank());
    }

    @Test
    void rejectsUnknownSwaggerAsset() throws Exception {
        assertEquals(404, get(api, "/swagger/assets/unknown.js", null, null).statusCode());
    }

    private HttpServer startApi(boolean enabled) throws Exception {
        ApplicationConfig config = mock(ApplicationConfig.class);
        when(config.value("MICRONAUT_ENVIRONMENTS", "")).thenReturn("");
        when(config.value("JWT_ENABLED", "false")).thenReturn(Boolean.toString(enabled));
        when(config.require("JWT_ISSUER", "jwt.issuer")).thenReturn(ISSUER);
        when(config.require("JWT_AUDIENCE", "jwt.audience")).thenReturn(AUDIENCE);
        when(config.require("JWT_JWKS_URL", "jwt.jwks-url"))
                .thenReturn("http://127.0.0.1:" + keys.getAddress().getPort() + "/jwks");
        return JdkHttpServerFactory.createHttpServer(URI.create("http://127.0.0.1:0/"),
                Application.resources(mock(SessionFactory.class), users, mock(FriendRequestRepository.class),
                        mock(FriendshipRepository.class), JwtAuthentication.create(config)));
    }

    private JWTClaimsSet.Builder claims(String subject) {
        return new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(subject)
                .expirationTime(Date.from(Instant.now().plusSeconds(300)));
    }

    private String bearer(JWTClaimsSet.Builder claims) throws JOSEException {
        return bearer(claims, signingKey);
    }

    private String bearer(JWTClaimsSet.Builder claims, RSAKey key) throws JOSEException {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build();
        SignedJWT token = new SignedJWT(header, claims.build());
        token.sign(new RSASSASigner(key));
        return "Bearer " + token.serialize();
    }

    private HttpResponse<String> get(HttpServer server, String path, String authorization, String userId)
            throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (userId != null) {
            request.header("X-User-Id", userId);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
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
