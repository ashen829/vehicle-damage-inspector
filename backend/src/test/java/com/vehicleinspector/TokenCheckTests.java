package com.vehicleinspector;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sends real requests with good and bad tokens to the running API. */
@Import({TestDatabase.class, TestTokens.class, TokenCheckTests.Endpoints.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class TokenCheckTests {

    private static final String SECRET = "KY-1234 belongs to Jane";

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();
    private final HttpClient client = HttpClient.newHttpClient();
    @LocalServerPort private int port;

    @BeforeEach
    void createTwoTenants() throws SQLException {
        try (Connection migrator = TestDatabase.connect("inspector_migrator")) {
            migrator.setAutoCommit(false);
            for (UUID tenant : List.of(tenantA, tenantB)) {
                for (String sql :
                        List.of(
                                "SELECT set_config('app.tenant_id', ?, true)",
                                "INSERT INTO tenant (tenant_id, name) VALUES (?::uuid, 'T')")) {
                    try (PreparedStatement statement = migrator.prepareStatement(sql)) {
                        statement.setString(1, tenant.toString());
                        statement.execute();
                    }
                }
            }
            migrator.commit();
        }
    }

    @AfterEach
    void close() {
        client.close();
    }

    static Stream<Arguments> badTokens() throws JOSEException {
        String tenant = UUID.randomUUID().toString();
        JWTClaimsSet.Builder good = TestTokens.claims(tenant);
        Date past = Date.from(Instant.now().minusSeconds(120));
        byte[] publicKey = TestTokens.KEY.toRSAPublicKey().getEncoded();
        return Stream.of(
                Arguments.of("not a token", "abc"),
                Arguments.of("forged signature", TestTokens.sign(good, TestTokens.newKey("test"))),
                Arguments.of("no signature", new PlainJWT(good.build()).serialize()),
                Arguments.of(
                        "public key used as a password",
                        TestTokens.sign(
                                good, JWSAlgorithm.HS256, "test", new MACSigner(publicKey))),
                bad("expired", tenant, claims -> claims.expirationTime(past)),
                bad("no expiry", tenant, claims -> claims.expirationTime(null)),
                bad(
                        "wrong issuer",
                        tenant,
                        claims -> claims.issuer("http://127.0.0.1:8190/realms/x")),
                bad("no issuer", tenant, claims -> claims.issuer(null)),
                bad("wrong audience", tenant, claims -> claims.audience("account")),
                bad("no audience", tenant, claims -> claims.audience((String) null)),
                bad("no tenant", null, claims -> {}),
                bad("empty tenant", "", claims -> {}),
                bad("tenant is not a UUID", "a' OR 1=1", claims -> {}),
                bad("tenant is a short UUID", "1-1-1-1-1", claims -> {}),
                bad("two tenants", List.of(tenant, tenant), claims -> {}),
                bad("list of one tenant", List.of(tenant), claims -> {}));
    }

    private static Arguments bad(
            String name, Object tenant, Consumer<JWTClaimsSet.Builder> change) {
        JWTClaimsSet.Builder claims = TestTokens.claims(tenant);
        change.accept(claims);
        return Arguments.of(name, TestTokens.sign(claims));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("badTokens")
    void aBadTokenIsRefused(String name, String token) throws Exception {
        HttpResponse<String> response = get("/test/tenants", token);

        assertProblem(response, 401, "token_invalid");
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValue("Bearer error=\"invalid_token\"");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/test/tenants",
                "/unknown",
                "/error",
                "/login",
                "/logout",
                "/actuator/health/db",
                "/.well-known/oauth-protected-resource",
                "/.well-known/oauth-protected-resource/test"
            })
    void everythingNeedsAToken(String path) throws Exception {
        for (String method : List.of("GET", "POST")) {
            HttpResponse<String> response =
                    send(request(path).method(method, BodyPublishers.noBody()));

            assertProblem(response, 401, "token_missing");
            assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        }
    }

    @Test
    void protectionAgainstForgedRequestsIsOn() throws Exception {
        // The health check needs no login, so only this protection can refuse the request.
        assertProblem(
                send(request("/actuator/health").POST(BodyPublishers.noBody())),
                401,
                "token_missing");
    }

    @Test
    void aTokenOutsideTheHeaderDoesNotCount() throws Exception {
        String token = TestTokens.token(tenantA);

        assertProblem(send(request("/test/tenants?access_token=" + token)), 401, "token_missing");
        assertProblem(
                send(
                        request("/test/tenants")
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(BodyPublishers.ofString("access_token=" + token))),
                401,
                "token_missing");
    }

    @Test
    void aTenantSeesOnlyItsOwnRows() throws Exception {
        assertThat(get("/test/tenants", TestTokens.token(tenantA)).body())
                .isEqualTo("[\"" + tenantA + "\"]");
        assertThat(get("/test/tenants", TestTokens.token(tenantB)).body())
                .isEqualTo("[\"" + tenantB + "\"]");
    }

    @Test
    void aTenantInTheRequestIsIgnored() throws Exception {
        String form = "tenant_id=" + tenantB + "&app.tenant_id=" + tenantB;

        HttpResponse<String> response =
                send(
                        request("/test/tenants/" + tenantB + "?" + form)
                                .header("Authorization", "Bearer " + TestTokens.token(tenantA))
                                .header("tenant_id", tenantB.toString())
                                .header("X-Tenant-ID", tenantB.toString())
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(BodyPublishers.ofString(form)));

        assertThat(response.body()).isEqualTo("[\"" + tenantA + "\"]");
    }

    @Test
    void parallelRequestsDoNotMixTenants() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(16)) {
            List<Future<Boolean>> answers = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                UUID tenant = i % 2 == 0 ? tenantA : tenantB;
                String token = TestTokens.token(tenant);
                answers.add(
                        threads.submit(() ->
                                get("/test/tenants", token).body().equals("[\"" + tenant + "\"]")));
            }
            for (Future<Boolean> answer : answers) {
                assertThat(answer.get()).isTrue();
            }
        }
    }

    @Test
    void onlyOurRolesCount() throws Exception {
        String staff = TestTokens.token(tenantA, "reviewer", "tenant_admin", "offline_access");
        String machine = TestTokens.token(tenantA);
        String odd =
                TestTokens.sign(TestTokens.claims(tenantA.toString()).claim("realm_access", 1));

        assertThat(get("/test/roles", staff).body())
                .isEqualTo("[\"ROLE_reviewer\",\"ROLE_tenant_admin\"]");
        assertThat(get("/test/roles", machine).body()).isEqualTo("[]");
        assertThat(get("/test/roles", odd).body()).isEqualTo("[]");
        assertThat(get("/test/reviewers", staff).statusCode()).isEqualTo(200);
        assertProblem(get("/test/reviewers", machine), 403, "not_allowed");
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /unknown/KY-1234, 404, not_found",
        "GET, /error, 404, not_found",
        "POST, /logout, 404, not_found",
        "DELETE, /test/roles, 405, method_not_allowed",
        "GET, /test/number?value=KY-1234, 400, invalid_request",
        "GET, /test/a;b=KY-1234, 400, invalid_request",
        "GET, /test/broken, 500, internal_error",
        "GET, /test/sql, 500, internal_error"
    })
    void errorsHaveOneFormatAndRevealNothing(
            String method, String path, int status, String code, CapturedOutput output)
            throws Exception {
        String token = TestTokens.token(tenantA);

        HttpResponse<String> response =
                send(
                        request(path)
                                .method(method, BodyPublishers.noBody())
                                .header("Accept", "text/html")
                                .header("Authorization", "Bearer " + token));

        assertProblem(response, status, code);
        assertThat(output.getAll()).doesNotContain(token, "KY-1234", "Jane", "SELECT", "\tat ");
        if (status == 500) {
            String id = response.body().replaceAll(".*urn:uuid:([0-9a-f-]+).*", "$1");
            assertThat(output.getAll()).contains(id, "TokenCheckTests$Endpoints");
        }
    }

    @Test
    void anUnreachableLoginServiceIsNotTheCallersFault(CapturedOutput output) throws Exception {
        TestTokens.keysAvailable = false;
        try {
            // An unknown key makes the API ask for the keys again.
            String token =
                    TestTokens.sign(
                            TestTokens.claims(tenantA.toString()), TestTokens.newKey("new"));

            assertProblem(get("/test/tenants", token), 503, "unavailable");
            assertThat(output.getAll()).contains("AuthenticationServiceException");
            assertThat(output.getAll()).doesNotContain(token, "\tat ");
        } finally {
            TestTokens.keysAvailable = true;
        }
    }

    private static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValue("application/problem+json");
        // The whole body, so that nothing internal can hide in it.
        assertThat(response.body())
                .matches(
                        "\\{\"instance\":\"urn:uuid:[0-9a-f-]{36}\",\"status\":%d,"
                                        .formatted(status)
                                + "\"title\":\"[A-Za-z ]+\",\"code\":\"%s\"}".formatted(code));
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
    }

    private HttpResponse<String> get(String path, String token)
            throws IOException, InterruptedException {
        return send(request(path).header("Authorization", "Bearer " + token));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request)
            throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Exist only in this test. */
    @RestController
    @RequestMapping("/test")
    static class Endpoints {

        private final JdbcTemplate jdbc;

        Endpoints(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @RequestMapping({"/tenants", "/tenants/{tenant_id}"})
        @Transactional
        public List<String> tenants() {
            return jdbc.queryForList("SELECT tenant_id::text FROM tenant", String.class);
        }

        @GetMapping("/roles")
        List<String> roles(Authentication login) {
            return login.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(name -> name.startsWith("ROLE_"))
                    .sorted()
                    .toList();
        }

        @GetMapping("/reviewers")
        @PreAuthorize("hasRole('reviewer')")
        public String reviewers() {
            return "";
        }

        @GetMapping("/number")
        int number(int value) {
            return value;
        }

        @GetMapping("/broken")
        String broken() {
            throw new IllegalStateException(SECRET);
        }

        @GetMapping("/sql")
        List<String> sql() {
            return jdbc.queryForList("SELECT 'KY-1234'::int", String.class);
        }
    }
}
