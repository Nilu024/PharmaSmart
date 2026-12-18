package com.pharmasmart.security;

import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {
    private CurrentUser() { }

    public static AppUserDetails get() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof AppUserDetails d ? d : null;
    }

    public static Long id() { AppUserDetails d = get(); return d == null ? null : d.getId(); }

    public static Set<String> roles() { AppUserDetails d = get(); return d == null ? Set.of() : d.getRoleNames(); }

    public static boolean hasAny(String... roles) {
        Set<String> mine = roles();
        for (String r : roles) { if (mine.contains(r)) { return true; } }
        return false;
    }
}
