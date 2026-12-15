package com.cirotafuri.booking.service;

import com.cirotafuri.booking.config.AppProperties;
import com.cirotafuri.booking.domain.AppUser;
import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.repo.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AuthService {
    // Hash calcolato una volta: con email inesistente si esegue comunque un confronto BCrypt,
    // così i tempi di risposta non rivelano quali email sono registrate.
    private final String dummyHash;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final AppProperties.Jwt jwt;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtEncoder jwtEncoder, AppProperties props, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.jwt = props.jwt();
        this.clock = clock;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    public record LoginResult(String token, Instant expiresAt, AppUser user) { }

    @Transactional(readOnly = true)
    public LoginResult login(String email, String password) {
        var user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        boolean ok = encoder.matches(password, user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !ok || !user.isActive()) {
            throw new DomainException(HttpStatus.UNAUTHORIZED, "Email o password non corrette");
        }
        var now = clock.instant();
        var expires = now.plus(jwt.lifetime());
        var claims = JwtClaimsSet.builder()
                .issuer(jwt.issuer())
                .audience(List.of(jwt.audience()))
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(expires)
                .claim("name", user.getFullName())
                .claim("role", user.getRole().name())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResult(token, expires, user);
    }
}
