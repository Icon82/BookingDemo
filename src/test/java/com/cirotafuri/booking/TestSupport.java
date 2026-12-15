package com.cirotafuri.booking;

import com.cirotafuri.booking.config.ClockConfig;
import com.cirotafuri.booking.config.RequestGuardFilter;
import com.cirotafuri.booking.service.DemoSeeder;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.TestClock.class)
public abstract class TestSupport {

    @TestConfiguration
    static class TestClock {
        @Bean
        Clock clock() {
            return new MutableClock(ClockConfig.ZONE);
        }
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected DemoSeeder seeder;
    @Autowired protected RequestGuardFilter guard;
    @Autowired protected Clock clock;

    @BeforeEach
    void resetState() {
        ((MutableClock) clock).reset();
        seeder.reset();
        guard.clear();
    }

    protected String login(String email) throws Exception {
        var body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + DemoSeeder.DEMO_PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    protected String customer() throws Exception { return login(DemoSeeder.CUSTOMER_EMAIL); }
    protected String staff() throws Exception { return login(DemoSeeder.STAFF_EMAIL); }
    protected String admin() throws Exception { return login(DemoSeeder.ADMIN_EMAIL); }

    protected ResultActions call(MockHttpServletRequestBuilder req, String token) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
    }

    protected ResultActions postJson(String url, String token, String json) throws Exception {
        return call(post(url).contentType(MediaType.APPLICATION_JSON).content(json), token);
    }

    protected long spaceId(String token, String name) throws Exception {
        var body = call(get("/api/spaces"), token).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$[?(@.name == '" + name + "')].id");
        return ids.getFirst();
    }

    /** Primo inizio libero, in quel giorno, con n slot consecutivi liberi. */
    protected String freeStart(String token, long spaceId, LocalDate day, int n) throws Exception {
        var body = call(get("/api/spaces/" + spaceId + "/availability").param("from", day.toString()).param("days", "1"), token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, String>> slots = JsonPath.read(body, "$[0].slots");
        for (int i = 0; i + n <= slots.size(); i++) {
            boolean ok = true;
            for (int k = 0; k < n; k++) ok &= "FREE".equals(slots.get(i + k).get("state"));
            if (ok) return slots.get(i).get("start");
        }
        throw new AssertionError("Nessuno slot libero");
    }

    protected String book(String token, long spaceId, String start, int slots, int attendees) throws Exception {
        return "{\"spaceId\":" + spaceId + ",\"start\":\"" + start + "\",\"slots\":" + slots + ",\"attendees\":" + attendees + "}";
    }

    protected long createBooking(String token, long spaceId, String start, int slots) throws Exception {
        var body = postJson("/api/bookings", token, book(token, spaceId, start, slots, 2))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
