package fit.iuh.innovation.support;

import fit.iuh.shared.entity.User;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Test login whose authorities follow the user's roles at the time of the check (ROLE_ + role
 * name), like the JWT the app issues. Services read the caller's roles from the token
 * (CurrentRoles), not from user.getRoles().
 */
public final class UserRolesAuthentication implements Authentication {
    private final String name;
    private final Supplier<User> user;
    private boolean authenticated = true;

    public UserRolesAuthentication(String name, Supplier<User> user) {
        this.name = name;
        this.user = user;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        User u = user.get();
        if (u == null || u.getRoles() == null) return List.of();
        return u.getRoles().stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r.getName()))
                .toList();
    }

    @Override
    public Object getCredentials() {
        return "pwd";
    }

    @Override
    public Object getDetails() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return name;
    }

    @Override
    public boolean isAuthenticated() {
        return authenticated;
    }

    @Override
    public void setAuthenticated(boolean value) {
        authenticated = value;
    }

    @Override
    public String getName() {
        return name;
    }
}
