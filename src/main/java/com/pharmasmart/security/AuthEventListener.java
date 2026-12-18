package com.pharmasmart.security;

import com.pharmasmart.service.AuditService;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

@Component
public class AuthEventListener {
    private final AuditService audit;
    private final LoginRateLimiter limiter;

    public AuthEventListener(AuditService audit, LoginRateLimiter limiter) { this.audit = audit; this.limiter = limiter; }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent e) {
        if (e.getAuthentication().getPrincipal() instanceof AppUserDetails d) {
            limiter.reset(d.getUsername());
            audit.logLogin("LOGIN_SUCCESS", d.getUsername());
        }
    }

    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent e) {
        String user = String.valueOf(e.getAuthentication().getName());
        String ip = e.getAuthentication().getDetails() instanceof WebAuthenticationDetails w ? w.getRemoteAddress() : "unknown";
        limiter.recordFailure(ip, user);
        audit.logLogin("LOGIN_FAILURE", user);
    }
}
