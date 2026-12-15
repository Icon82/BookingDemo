package com.cirotafuri.booking;

import com.cirotafuri.booking.config.JwtKeyGuard;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityTests extends TestSupport {

    @Test
    void devKeyIsRefusedOutsideDevAndTest() {
        assertThatThrownBy(() -> JwtKeyGuard.ensureSafe(JwtKeyGuard.DEV_KEY, new String[]{"prod"}))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> JwtKeyGuard.ensureSafe(JwtKeyGuard.DEV_KEY, new String[]{}))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> JwtKeyGuard.ensureSafe("troppo-corta", new String[]{"prod"}))
                .isInstanceOf(IllegalStateException.class);
        assertThatCode(() -> JwtKeyGuard.ensureSafe(JwtKeyGuard.DEV_KEY, new String[]{"dev"})).doesNotThrowAnyException();
        assertThatCode(() -> JwtKeyGuard.ensureSafe("k".repeat(48), new String[]{"prod"})).doesNotThrowAnyException();
    }

    @Test
    void apiRequiresAValidToken() throws Exception {
        call(get("/api/spaces"), null).andExpect(status().isUnauthorized());
        call(get("/api/spaces"), "non-un-token").andExpect(status().isUnauthorized());
        call(get("/api/spaces"), customer()).andExpect(status().isOk());
    }

    private String sign(String key, String issuer, String audience, Instant expires) {
        var enc = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject("1")
                .issuedAt(expires.minusSeconds(3600)).expiresAt(expires).claim("role", "ADMIN").build();
        return enc.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @Test
    void forgedExpiredOrForeignTokensAreRejected() throws Exception {
        var later = Instant.now().plusSeconds(600);
        call(get("/api/me"), sign("un'altra-chiave-segreta-lunga-abbastanza-0123456789", "booking-demo", "booking-demo-web", later))
                .andExpect(status().isUnauthorized());
        call(get("/api/me"), sign(JwtKeyGuard.DEV_KEY, "altro-emittente", "booking-demo-web", later)).andExpect(status().isUnauthorized());
        call(get("/api/me"), sign(JwtKeyGuard.DEV_KEY, "booking-demo", "altra-app", later)).andExpect(status().isUnauthorized());
        call(get("/api/me"), sign(JwtKeyGuard.DEV_KEY, "booking-demo", "booking-demo-web", Instant.now().minusSeconds(600)))
                .andExpect(status().isUnauthorized());
        // alg "none"
        var b64 = Base64.getUrlEncoder().withoutPadding();
        var none = b64.encodeToString("{\"alg\":\"none\"}".getBytes()) + "."
                + b64.encodeToString(("{\"sub\":\"1\",\"role\":\"ADMIN\",\"iss\":\"booking-demo\",\"aud\":\"booking-demo-web\",\"exp\":"
                + later.getEpochSecond() + "}").getBytes()) + ".";
        call(get("/api/me"), none).andExpect(status().isUnauthorized());
    }

    @Test
    void securityHeadersOnPagesAndApi() throws Exception {
        mvc.perform(get("/index.html"))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self';")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().exists("Permissions-Policy"));
        call(get("/api/spaces"), customer()).andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(header().string("Content-Security-Policy", containsString("'unsafe-inline'")));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.info.title").value("Booking Demo API"));
    }

    @Test
    void healthAllowsOnlyThePortfolioOrigin() throws Exception {
        mvc.perform(get("/health").header("Origin", "https://www.cirotafuri.com"))
                .andExpect(status().isOk()).andExpect(content().string("Healthy"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://www.cirotafuri.com"));
        mvc.perform(get("/health").header("Origin", "https://evil.example")).andExpect(status().isForbidden());
        mvc.perform(get("/api/spaces").header("Origin", "https://www.cirotafuri.com"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void loginIsRateLimited() throws Exception {
        for (int i = 0; i < 10; i++) {
            postJson("/api/auth/login", null, "{\"email\":\"cliente@demo.it\",\"password\":\"x\"}").andExpect(status().isUnauthorized());
        }
        postJson("/api/auth/login", null, "{\"email\":\"cliente@demo.it\",\"password\":\"Demo123!\"}")
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void oversizedBodiesAreRejected() throws Exception {
        var big = "{\"purpose\":\"" + "x".repeat(70_000) + "\"}";
        call(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(big), customer())
                .andExpect(status().isContentTooLarge());
    }

    @Test
    void errorsDoNotLeakInternals() throws Exception {
        postJson("/api/bookings", customer(), "{not json").andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("Exception"))))
                .andExpect(content().string(not(containsString("at com."))));
    }

    @Test
    void textIsReturnedAsDataNotMarkup() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        var start = freeStart(t, room, java.time.LocalDate.of(2027, 1, 13), 1);
        postJson("/api/bookings", t, "{\"spaceId\":" + room + ",\"start\":\"" + start + "\",\"slots\":1,\"attendees\":1,\"purpose\":\"<img src=x onerror=alert(1)>\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Content-Type", containsString("application/json")));
    }
}
