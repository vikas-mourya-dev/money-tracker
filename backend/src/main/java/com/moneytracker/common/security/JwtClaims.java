package com.moneytracker.common.security;

/** Claim names in our access tokens. */
public final class JwtClaims {

    public static final String EMAIL = "email";
    public static final String ROLES = "roles";
    public static final String PERMISSIONS = "perms";
    public static final String TOKEN_VERSION = "tv";

    private JwtClaims() {
    }
}
