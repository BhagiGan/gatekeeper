package in.coderarmy.gatekeeper.management.service;

import in.coderarmy.gatekeeper.management.dto.requestDto.LoginRequestDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.LoginResponseDto;
import in.coderarmy.gatekeeper.management.entity.ManagementUser;
import in.coderarmy.gatekeeper.management.entity.Role;
import in.coderarmy.gatekeeper.management.exception.ConflictException;
import in.coderarmy.gatekeeper.management.exception.TenantAccessDeniedException;
import in.coderarmy.gatekeeper.management.repository.ManagementUserRepository;
import in.coderarmy.gatekeeper.management.repository.RoleRepository;
import in.coderarmy.gatekeeper.management.security.CustomUserDetails;
import in.coderarmy.gatekeeper.management.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final ManagementUserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${gatekeeper.bootstrap.allow-public-register:false}")
    private boolean allowPublicRegister;

    public LoginResponseDto login(LoginRequestDto request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username().trim(), request.password())
        );

        String token = jwtService.generateToken(authentication);
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        Long organizationId = null;
        String role = authorities.isEmpty() ? "USER" : authorities.get(0).replaceFirst("^ROLE_", "");
        if (authentication.getPrincipal() instanceof CustomUserDetails details) {
            organizationId = details.getOrganizationId();
            role = details.getRoleName();
        }

        return new LoginResponseDto(
                token,
                authentication.getName(),
                role,
                organizationId,
                authorities,
                jwtService.getExpirySeconds()
        );
    }

    @Transactional
    public LoginResponseDto registerPlatformAdmin(LoginRequestDto request) {
        if (!allowPublicRegister) {
            throw new TenantAccessDeniedException("Public registration is disabled");
        }
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username already exists: " + username);
        }

        Role role = roleRepository.findByName("PLATFORM_ADMIN")
                .orElseThrow(() -> new IllegalStateException("PLATFORM_ADMIN role missing"));

        ManagementUser user = new ManagementUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setEnabled(true);
        userRepository.save(user);

        return login(request);
    }
}
