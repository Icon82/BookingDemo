package com.cirotafuri.booking.service;

import com.cirotafuri.booking.repo.UserRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Il token vale finché l'utente esiste, è attivo e ha ancora lo stesso ruolo:
 * un utente disattivato o declassato perde l'accesso subito, non alla scadenza del token.
 */
@Component
public class CurrentUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final UserRepository users;

    public CurrentUserConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("Token non valido");
        }
        var user = users.findById(id)
                .filter(u -> u.isActive() && u.getRole().name().equals(jwt.getClaimAsString("role")))
                .orElseThrow(() -> new InvalidBearerTokenException("Utente non più valido"));
        var principal = CurrentUser.of(user);
        return new UserAuthentication(principal, jwt, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }

    public static class UserAuthentication extends AbstractAuthenticationToken {
        private final CurrentUser user;
        private final Jwt jwt;

        UserAuthentication(CurrentUser user, Jwt jwt, List<SimpleGrantedAuthority> authorities) {
            super(authorities);
            this.user = user;
            this.jwt = jwt;
            setAuthenticated(true);
        }

        @Override public Object getCredentials() { return jwt; }
        @Override public CurrentUser getPrincipal() { return user; }
        @Override public String getName() { return user.email(); }
    }
}
