package com.moneytracker.auth;

import java.time.Instant;

import com.moneytracker.common.security.AppSecurityProperties;
import com.moneytracker.common.security.JwtClaims;
import com.moneytracker.user.User;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues signed RS256 access tokens. */
@Service
class AccessTokenService {

    private final JwtEncoder encoder;
    private final AppSecurityProperties props;

    AccessTokenService(JwtEncoder encoder, AppSecurityProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    String issue(User user, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.jwtIssuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTokenTtl()))
                .claim(JwtClaims.EMAIL, user.getEmail())
                .claim(JwtClaims.ROLES, user.roleNames())
                .claim(JwtClaims.PERMISSIONS, user.permissionNames())
                .claim(JwtClaims.TOKEN_VERSION, user.getTokenVersion())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId("mt-1").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
