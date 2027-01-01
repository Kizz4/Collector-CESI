package shop.collector.catalog.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Signe des jetons à la place de Keycloak, avec une clé tirée au hasard à chaque lancement des tests. */
public final class Tokens {

    static final String ISSUER = "https://collector.localhost:30443/auth/realms/collector";

    private static final RSAKey SIGNING_KEY = newKey();

    private Tokens() {
    }

    public static String camille() {
        return sign(claims("camille", "BUYER", "SELLER"), SIGNING_KEY);
    }

    public static String lou() {
        return sign(claims("lou", "SELLER"), SIGNING_KEY);
    }

    public static String sacha() {
        return sign(claims("sacha", "BUYER"), SIGNING_KEY);
    }

    public static String admin() {
        return sign(claims("admin-collector", "ADMIN"), SIGNING_KEY);
    }

    public static String expired() {
        return sign(claims("camille", "SELLER").expirationTime(Date.from(Instant.now().minusSeconds(120))), SIGNING_KEY);
    }

    public static String signedByAnotherKey() {
        return sign(claims("camille", "SELLER"), newKey());
    }

    public static String fromAnotherIssuer() {
        return sign(claims("camille", "SELLER").issuer("https://other.example/realms/collector"), SIGNING_KEY);
    }

    public static String forAnotherService() {
        return sign(claims("camille", "SELLER").audience("other-service"), SIGNING_KEY);
    }

    static String publishedKeys() {
        return new JWKSet(SIGNING_KEY.toPublicJWK()).toString();
    }

    private static JWTClaimsSet.Builder claims(String user, String... roles) {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("catalog-service")
                .subject("id-" + user)
                .claim("preferred_username", user)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .expirationTime(Date.from(Instant.now().plus(Duration.ofMinutes(5))));
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key) {
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
        try {
            token.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }
}
