package com.cirotafuri.booking.web;

import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.repo.SpaceRepository;
import com.cirotafuri.booking.service.AvailabilityService;
import com.cirotafuri.booking.service.CurrentUser;
import com.cirotafuri.booking.web.Dtos.SpaceDto;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/spaces")
public class SpaceController {
    private final SpaceRepository spaces;
    private final AvailabilityService availability;

    public SpaceController(SpaceRepository spaces, AvailabilityService availability) {
        this.spaces = spaces;
        this.availability = availability;
    }

    /** I clienti vedono solo le risorse attive; reception e amministratore anche quelle disattivate. */
    @GetMapping
    public List<SpaceDto> list(@AuthenticationPrincipal CurrentUser me) {
        var list = me.isStaff() ? spaces.findAllByOrderByIdAsc() : spaces.findByActiveTrueOrderByIdAsc();
        return list.stream().map(SpaceDto::of).toList();
    }

    @GetMapping("/{id}")
    public SpaceDto get(@PathVariable long id, @AuthenticationPrincipal CurrentUser me) {
        return spaces.findById(id).filter(s -> s.isActive() || me.isStaff()).map(SpaceDto::of)
                .orElseThrow(() -> DomainException.notFound("Risorsa"));
    }

    @GetMapping("/{id}/availability")
    public List<AvailabilityService.Day> availability(@PathVariable long id,
                                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                      @RequestParam(defaultValue = "7") int days,
                                                      @AuthenticationPrincipal CurrentUser me) {
        return availability.forSpace(id, from, days, me);
    }
}
