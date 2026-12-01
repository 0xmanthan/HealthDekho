package com.healthDekho.backend.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Resolves the logged-in customer id from the verified JWT. Never trust a customer id sent by the client. */
@Component
public class CurrentCustomer {

    public static final String CUSTOMER_ID_CLAIM = "cid";

    public static final String STAFF_SCOPE = "SCOPE_STAFF";

    /** Staff log in from STAFF_EMAILS and have no customer id; SecurityConfig keeps them to policy search. */
    public boolean isStaff() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && token.getAuthorities().stream().anyMatch(a -> STAFF_SCOPE.equals(a.getAuthority()));
    }

    /** Email of the logged-in user (the token subject). */
    public String email() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            return token.getToken().getSubject();
        }
        throw new AuthenticationCredentialsNotFoundException("No authenticated user");
    }

    public long id() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && token.getToken().getClaim(CUSTOMER_ID_CLAIM) instanceof Number id) {
            return id.longValue();
        }
        throw new AuthenticationCredentialsNotFoundException("No authenticated customer");
    }
}
