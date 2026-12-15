package com.cirotafuri.booking;

import com.cirotafuri.booking.domain.Role;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminTests extends TestSupport {
    @Autowired UserRepository users;
    @Autowired BookingRepository bookings;
    @Autowired JwtEncoder encoder;

    String tokenFor(long userId, Role role) {
        var claims = JwtClaimsSet.builder().issuer("booking-demo").audience(List.of("booking-demo-web"))
                .subject(String.valueOf(userId)).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("role", role.name()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    String patch(String url, String token, String json) throws Exception {
        return call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url)
                .contentType(MediaType.APPLICATION_JSON).content(json), token).andReturn().getResponse().getContentAsString();
    }

    @Test
    void demoUsersAreProtected() throws Exception {
        var a = admin();
        for (var email : List.of("cliente@demo.it", "reception@demo.it", "admin@demo.it")) {
            long id = users.findByEmailIgnoreCase(email).orElseThrow().getId();
            call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"), a).andExpect(status().isForbidden());
            call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CUSTOMER\"}"), a).andExpect(status().isForbidden());
        }
        assertThat(users.findByEmailIgnoreCase("admin@demo.it").orElseThrow().isActive()).isTrue();
    }

    @Test
    void deactivatedOrDemotedUserLosesAccessImmediately() throws Exception {
        var a = admin();
        var valentina = users.findByEmailIgnoreCase("valentina.leone@example.com").orElseThrow();
        var token = tokenFor(valentina.getId(), Role.STAFF);
        call(get("/api/calendar").param("date", "2027-01-13"), token).andExpect(status().isOk());

        patch("/api/admin/users/" + valentina.getId(), a, "{\"role\":\"CUSTOMER\"}");
        call(get("/api/me"), token).andExpect(status().isUnauthorized());

        var customerToken = tokenFor(valentina.getId(), Role.CUSTOMER);
        call(get("/api/me"), customerToken).andExpect(status().isOk());
        patch("/api/admin/users/" + valentina.getId(), a, "{\"active\":false}");
        call(get("/api/me"), customerToken).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithForgedRoleIsRejected() throws Exception {
        long annaId = users.findByEmailIgnoreCase("cliente@demo.it").orElseThrow().getId();
        call(get("/api/admin/users"), tokenFor(annaId, Role.ADMIN)).andExpect(status().isUnauthorized());
    }

    @Test
    void adminUpdatesSpaceWithValidation() throws Exception {
        var a = admin();
        long room = spaceId(a, "Sala Posillipo");
        var body = patch("/api/admin/spaces/" + room, a, "{\"openTime\":\"09:00\",\"closeTime\":\"13:00\",\"openDays\":[\"MONDAY\",\"SATURDAY\"],\"requiresApproval\":true}");
        assertThat((String) JsonPath.read(body, "$.closeTime")).isEqualTo("13:00:00");
        assertThat((Boolean) JsonPath.read(body, "$.requiresApproval")).isTrue();
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/spaces/" + room)
                .contentType(MediaType.APPLICATION_JSON).content("{\"openTime\":\"09:00\",\"closeTime\":\"09:10\"}"), a)
                .andExpect(status().isUnprocessableContent());
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/spaces/" + room)
                .contentType(MediaType.APPLICATION_JSON).content("{\"openDays\":[]}"), a)
                .andExpect(status().isUnprocessableContent());
        // la risorsa disattivata sparisce per i clienti
        patch("/api/admin/spaces/" + room, a, "{\"active\":false}");
        call(get("/api/spaces"), customer()).andExpect(jsonPath("$[*].name", not(hasItem("Sala Posillipo"))));
    }

    @Test
    void resetRestoresDemoData() throws Exception {
        var a = admin();
        long room = spaceId(a, "Sala Posillipo");
        patch("/api/admin/spaces/" + room, a, "{\"active\":false}");
        long count = bookings.count();
        postJson("/api/admin/reset", a, "").andExpect(status().isNoContent());
        assertThat(bookings.count()).isEqualTo(count);
        // dopo il reset gli id cambiano: il vecchio token non vale più
        call(get("/api/me"), a).andExpect(status().isUnauthorized());
        call(get("/api/spaces"), customer()).andExpect(jsonPath("$[*].name", hasItem("Sala Posillipo")));
        postJson("/api/admin/reset", customer(), "").andExpect(status().isForbidden());
    }
}
