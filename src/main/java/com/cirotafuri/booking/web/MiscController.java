package com.cirotafuri.booking.web;

import com.cirotafuri.booking.repo.EmailRepository;
import com.cirotafuri.booking.service.*;
import com.cirotafuri.booking.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

import java.util.List;

@RestController
public class MiscController {
    private final EmailRepository emails;
    private final DashboardService dashboard;
    private final AdminService admin;
    private final DemoSeeder seeder;
    private final JdbcTemplate jdbc;

    public MiscController(EmailRepository emails, DashboardService dashboard, AdminService admin, DemoSeeder seeder, JdbcTemplate jdbc) {
        this.emails = emails;
        this.dashboard = dashboard;
        this.admin = admin;
        this.seeder = seeder;
        this.jdbc = jdbc;
    }

    /** Casella email simulata: il cliente vede le proprie, l'amministratore tutte. */
    @GetMapping("/api/emails")
    @Transactional(readOnly = true)
    public List<EmailDto> emails(@AuthenticationPrincipal CurrentUser me) {
        var list = me.isAdmin() ? emails.findLatest() : emails.findForRecipient(me.id());
        return list.stream().map(EmailDto::of).toList();
    }

    @GetMapping("/api/dashboard")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public DashboardService.Dashboard dashboard() {
        return dashboard.build();
    }

    @GetMapping("/api/admin/users")
    public List<UserDto> users() {
        return admin.users().stream().map(UserDto::of).toList();
    }

    @PatchMapping("/api/admin/users/{id}")
    public UserDto updateUser(@PathVariable long id, @RequestBody UserUpdate req, @AuthenticationPrincipal CurrentUser me) {
        return UserDto.of(admin.updateUser(me, id, req.active(), req.role()));
    }

    @PatchMapping("/api/admin/spaces/{id}")
    public SpaceDto updateSpace(@PathVariable long id, @Valid @RequestBody Dtos.SpaceUpdate req) {
        return SpaceDto.of(admin.updateSpace(id, new AdminService.SpaceUpdate(req.name(), req.description(), req.capacity(),
                req.openTime(), req.closeTime(), req.openDays(), req.maxSlots(), req.requiresApproval(), req.hourlyRateCents(), req.active())));
    }

    @PostMapping("/api/admin/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset() {
        seeder.reset();
    }

    /**
     * Usato da Render e dalla pagina di attesa sul sito del portfolio, che si aspetta
     * il testo semplice "Healthy" (stesso formato dell'health check di ASP.NET Core).
     */
    @GetMapping(value = "/health", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> health() {
        try {
            jdbc.queryForObject("select 1", Integer.class);
            return ResponseEntity.ok("Healthy");
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Unhealthy");
        }
    }

    @GetMapping("/swagger")
    public RedirectView swagger() {
        return new RedirectView("/swagger-ui/index.html");
    }
}
