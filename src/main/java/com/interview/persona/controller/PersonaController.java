package com.interview.persona.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.dto.CurrentUser;
import com.interview.common.web.ListResponse;
import com.interview.persona.dto.BadgeColor;
import com.interview.persona.dto.PersonaDtos;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaService;

import lombok.RequiredArgsConstructor;

/** API 명세 2.12 면접 페르소나. 면접마다 고르는 경로는 없앴다(2026-12-06. 면접위원이 질문을 다시 만들 때 고른다). */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PersonaController {

    private final PersonaService personaService;

    @GetMapping("/personas")
    public ListResponse<PersonaDtos.PersonaDto> list() {
        List<PersonaDtos.PersonaDto> items = new ArrayList<PersonaDtos.PersonaDto>();
        for (Persona p : personaService.list()) {
            items.add(new PersonaDtos.PersonaDto(p));
        }
        return ListResponse.of(items);
    }

    @GetMapping("/admin/personas/badge-colors")
    @PreAuthorize("hasRole('ADMIN')")
    public PersonaDtos.BadgeColors badgeColors() {
        List<PersonaDtos.BadgeColor> items = new ArrayList<PersonaDtos.BadgeColor>();
        for (BadgeColor c : personaService.badgeColors()) {
            items.add(new PersonaDtos.BadgeColor(c.getCode(), c.getLabel(), c.getLight(), c.getDark()));
        }
        return new PersonaDtos.BadgeColors(items, personaService.nextTone());
    }

    @PostMapping("/admin/personas")
    @PreAuthorize("hasRole('ADMIN')")
    public PersonaDtos.PersonaDto create(@RequestBody PersonaDtos.SaveRequest request, @AuthenticationPrincipal CurrentUser user) {
        return new PersonaDtos.PersonaDto(personaService.create(request, user));
    }

    @PatchMapping("/admin/personas/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public PersonaDtos.PersonaDto patch(@PathVariable String id, @RequestBody PersonaDtos.SaveRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return new PersonaDtos.PersonaDto(personaService.patch(id, request, user));
    }

    @DeleteMapping("/admin/personas/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        personaService.delete(id, user);
        return ResponseEntity.noContent().build();
    }
}
