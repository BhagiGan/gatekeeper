package in.coderarmy.gatekeeper.management.controller;

import in.coderarmy.gatekeeper.management.dto.requestDto.CreateOrganizationRequestDto;
import in.coderarmy.gatekeeper.management.dto.requestDto.UpdateOrganizationStatusRequestDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.OrganizationResponseDto;
import in.coderarmy.gatekeeper.management.service.OrganizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/organizations")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class OrganizationController {

    private final OrganizationService organizationService;

    @PostMapping
    public ResponseEntity<OrganizationResponseDto> create(
            @Valid @RequestBody CreateOrganizationRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.createOrganization(request));
    }

    @GetMapping
    public ResponseEntity<List<OrganizationResponseDto>> list() {
        return ResponseEntity.ok(organizationService.listOrganizations());
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrganizationResponseDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(organizationService.getOrganization(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<OrganizationResponseDto> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrganizationStatusRequestDto request) {
        return ResponseEntity.ok(organizationService.updateStatus(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        organizationService.softDelete(id);
        return ResponseEntity.noContent().build();
    }
}
