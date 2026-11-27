package com.cts.healthcare_appointment_system.services;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.cts.healthcare_appointment_system.models.User;

public class ApiUserDetails implements UserDetails{

    private User user;

    public ApiUserDetails(User user){
        this.user = user;
    }

    public User getUser() {
        return user;
    }

    @Override
    public boolean isEnabled() {
        return user.getDeletedAt() == null;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(user.getRole().name()));
    }

    @Override
    public String getPassword() {
        return user.getPassword();
    }

    @Override
    public String getUsername() {
        return user.getEmail();
    }

}
