package in.coderarmy.gatekeeper.management.security;

import in.coderarmy.gatekeeper.management.entity.ManagementUser;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Getter
public class CustomUserDetails implements UserDetails {

    private final Long userId;
    private final String username;
    private final String password;
    private final boolean enabled;
    private final String roleName;
    private final Long organizationId;
    private final Collection<? extends GrantedAuthority> authorities;

    public CustomUserDetails(ManagementUser user) {
        this.userId = user.getId();
        this.username = user.getUsername();
        this.password = user.getPasswordHash();
        this.enabled = user.isEnabled();
        this.roleName = user.getRole().getName();
        this.organizationId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + this.roleName));
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
}
