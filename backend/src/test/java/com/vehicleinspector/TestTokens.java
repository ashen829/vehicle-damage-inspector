package com.vehicleinspector;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** Stands in for Keycloak: signs tokens, and serves its public key as Keycloak does. */
@TestConfiguration(proxyBeanMethods = false)
public class TestTokens {

    static final RSAKey KEY = newKey("test");
    static volatile boolean keysAvailable = true;
    private static final HttpServer KEYCLOAK = start();

    @Bean
    DynamicPropertyRegistrar tokenProperties() {
        // The issuer and audience stay as they are in the main settings.
        return registry ->
                registry.add(
                        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                        () -> "http://127.0.0.1:" + KEYCLOAK.getAddress().getPort() + "/certs");
    }

    /** What Keycloak puts in a token, with only the parts that the API reads. */
    static JWTClaimsSet.Builder claims(Object tenant, String... roles) {
        return new JWTClaimsSet.Builder()
                .issuer("http://127.0.0.1:8190/realms/inspector")
                .audience(List.of("inspector-api", "account"))
                .subject(UUID.randomUUID().toString())
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("tenant_id", tenant)
                .claim("realm_access", Map.of("roles", List.of(roles)));
    }

    static String token(UUID tenant, String... roles) {
        return sign(claims(tenant.toString(), roles));
    }

    static String sign(JWTClaimsSet.Builder claims) {
        return sign(claims, KEY);
    }

    static String sign(JWTClaimsSet.Builder claims, RSAKey key) {
        try {
            return sign(claims, JWSAlgorithm.RS256, key.getKeyID(), new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sign(
            JWTClaimsSet.Builder claims, JWSAlgorithm algorithm, String key, JWSSigner signer) {
        try {
            SignedJWT token =
                    new SignedJWT(
                            new JWSHeader.Builder(algorithm).keyID(key).build(), claims.build());
            token.sign(signer);
            return token.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    static RSAKey newKey(String id) {
        try {
            return new RSAKeyGenerator(2048).keyID(id).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer start() {
        try {
            byte[] keys = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server =
                    HttpServer.create(
                            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext(
                    "/certs",
                    exchange -> {
                        exchange.getResponseHeaders().add("Content-Type", "application/json");
                        exchange.sendResponseHeaders(keysAvailable ? 200 : 500, keys.length);
                        exchange.getResponseBody().write(keys);
                        exchange.close();
                    });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
