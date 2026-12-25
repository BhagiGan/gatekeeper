package in.coderarmy.gatekeeper.management.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final long expirySeconds;

    public JwtService(
            JwtEncoder jwtEncoder,
            @Value("${gatekeeper.jwt.issuer}") String issuer,
            @Value("${gatekeeper.jwt.expiry-seconds}") long expirySeconds
    ) {
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.expirySeconds = expirySeconds;
    }

    public String generateToken(Authentication authentication) {
        Instant now = Instant.now();
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expirySeconds))
                .subject(authentication.getName())
                .claim("authorities", authorities);

        if (authentication.getPrincipal() instanceof CustomUserDetails userDetails
                && userDetails.getOrganizationId() != null) {
            builder.claim("organizationId", userDetails.getOrganizationId());
        }

        Jwt jwt = jwtEncoder.encode(JwtEncoderParameters.from(builder.build()));
        return jwt.getTokenValue();
    }

    public long getExpirySeconds() {
        return expirySeconds;
    }
}
