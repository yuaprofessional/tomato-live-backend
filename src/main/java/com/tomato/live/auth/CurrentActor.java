package com.tomato.live.auth;

import com.tomato.live.api.ApiException;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentActor {
    private CurrentActor() {}
    public static ActorPrincipal get() {
        Object p = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (p instanceof ActorPrincipal a) return a;
        throw ApiException.forbidden();
    }
    public static void requireRole(String... roles) {
        String role = get().role();
        for (String allowed : roles) if (allowed.equals(role)) return;
        throw ApiException.forbidden();
    }
    public static void requireActor(java.util.UUID id) { if (!get().id().equals(id) && !"admin".equals(get().role())) throw ApiException.forbidden(); }
}
