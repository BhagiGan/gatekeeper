package in.coderarmy.gatekeeper.management.dto.requestDto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrganizationRequestDto(
        @NotBlank(message = "Organization name is required")
        @Size(min = 2, max = 150)
        String name,

        @NotBlank(message = "Organization slug is required")
        @Pattern(regexp = "^[a-z0-9-]+$", message = "Slug may only contain lowercase letters, numbers, and hyphens")
        @Size(min = 2, max = 100)
        String slug,

        @Size(min = 3, max = 100)
        String adminUsername,

        @Size(min = 8, max = 100)
        String adminPassword
) {}
