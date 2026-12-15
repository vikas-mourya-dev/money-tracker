package com.moneytracker.common.security;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** RS256 key pair used to sign and verify our own access tokens. */
@Configuration
class JwtKeyConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyConfig.class);

    @Bean
    RSAKey jwtSigningKey(AppSecurityProperties props,
            @Value("${app.security.require-jwt-key:false}") boolean requireKey) {
        RSAPublicKey publicKey;
        RSAPrivateKey privateKey;
        if (hasText(props.jwtPrivateKey()) && hasText(props.jwtPublicKey())) {
            privateKey = RsaKeyConverters.pkcs8().convert(stream(props.jwtPrivateKey()));
            publicKey = RsaKeyConverters.x509().convert(stream(props.jwtPublicKey()));
        } else if (requireKey) {
            throw new IllegalStateException("APP_JWT_PRIVATE_KEY and APP_JWT_PUBLIC_KEY must be set in production."
                    + " See README, section Deploy.");
        } else {
            log.warn("No JWT key configured (APP_JWT_PRIVATE_KEY / APP_JWT_PUBLIC_KEY): generating a temporary key."
                    + " Tokens will stop working on restart. Configure a key outside local development.");
            KeyPair pair = generate();
            publicKey = (RSAPublicKey) pair.getPublic();
            privateKey = (RSAPrivateKey) pair.getPrivate();
        }
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID("mt-1").build();
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    @Bean
    JwtDecoder jwtDecoder(RSAKey key, AppSecurityProperties props, TokenVersionValidator tokenVersionValidator)
            throws Exception {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(props.jwtIssuer()), tokenVersionValidator));
        return decoder;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static ByteArrayInputStream stream(String pem) {
        return new ByteArrayInputStream(pem.replace("\\n", "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
