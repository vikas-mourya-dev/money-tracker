package com.moneytracker.auth;

/** Checks a Google ID token from the Android app and returns who it belongs to. */
public interface GoogleIdTokenVerifier {

    GoogleUser verify(String idToken);

    /**
     * @param subject       Google's stable user id
     * @param emailVerified whether Google has verified the email
     */
    record GoogleUser(String subject, String email, boolean emailVerified, String name) {
    }
}
