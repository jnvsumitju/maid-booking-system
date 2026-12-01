package com.rupeek.maid.api;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.ServiceType;
import com.rupeek.maid.dto.MaidResponseDTO;
import com.rupeek.maid.dto.OnboardMaidRequestDTO;
import com.rupeek.maid.service.MaidService;
import com.rupeek.maid.service.discovery.MaidSearchService;
import com.rupeek.maid.service.discovery.MaidSort;
import com.rupeek.maid.service.discovery.SearchCriteria;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Onboarding and discovery. Controllers stay thin: map, delegate, map back. */
@RestController
@RequestMapping("/api/v1/maids")
public class MaidController {

    private final MaidService maidService;
    private final MaidSearchService searchService;

    public MaidController(MaidService maidService, MaidSearchService searchService) {
        this.maidService = maidService;
        this.searchService = searchService;
    }

    @PostMapping
    public ResponseEntity<MaidResponseDTO> onboard(@Valid @RequestBody OnboardMaidRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MaidResponseDTO.from(maidService.onboard(request.toBO())));
    }

    @GetMapping("/{maidId}")
    public MaidResponseDTO get(@PathVariable String maidId) {
        return MaidResponseDTO.from(maidService.findById(maidId));
    }

    @GetMapping("/search")
    public List<MaidResponseDTO> search(
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) ServiceType serviceType,
            @RequestParam(required = false) Set<ServiceType> skills,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
            @RequestParam(required = false) Integer durationMinutes,
            @RequestParam(required = false) Double minRating,
            @RequestParam(required = false) BigDecimal maxHourlyRate,
            @RequestParam(required = false) Gender gender,
            @RequestParam(required = false) MaidSort sort) {

        TimeSlot slot = startAt == null || durationMinutes == null
                ? null
                : TimeSlot.of(startAt, Duration.ofMinutes(durationMinutes));

        SearchCriteria criteria = SearchCriteria.builder()
                .locality(locality)
                .serviceType(serviceType)
                .requiredSkills(skills)
                .slot(slot)
                .minRating(minRating)
                .maxHourlyRate(maxHourlyRate == null ? null : Money.of(maxHourlyRate))
                .preferredGender(gender)
                .sort(sort)
                .build();

        return searchService.search(criteria).stream().map(MaidResponseDTO::from).toList();
    }
}
