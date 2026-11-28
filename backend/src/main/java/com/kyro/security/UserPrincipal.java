package com.kyro.security;

import com.kyro.model.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Getter
public class UserPrincipal implements UserDetails {

    private final User user;

    public UserPrincipal(User user) {
        this.user = user;
    }

    public Long getId() {
        return user.getId();
    }

    public String getName() {
        return user.getName();
    }

    public String getRole() {
        return user.getRole();
    }

    public Long getInstitutionId() {
        return user.getInstitutionId();
    }

    public boolean isAuthenticated() {
        return true;
    }

    public boolean is_authenticated() {
        return true;
    }

    public boolean isStaff() {
        return user.isStaff();
    }

    public boolean is_staff() {
        return user.isStaff();
    }

    public String getDashboardEndpoint() {
        return user.getDashboardEndpoint();
    }

    public String getDashboard_endpoint() {
        return user.getDashboardEndpoint();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().toUpperCase()));
    }

    @Override
    public String getPassword() {
        return user.getPasswordHash();
    }

    @Override
    public String getUsername() {
        return user.getEmail();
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

    @Override
    public boolean isEnabled() {
        return user.isActive();
    }
}
