package com.pharmasmart.security;

import com.pharmasmart.constants.Roles;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** URL-level authorization; @PreAuthorize on services/controllers narrows individual actions. CSRF stays on. */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    /** The rate-limit filter is added to the security chain only, not registered a second time as a servlet filter. */
    @Bean
    public FilterRegistrationBean<LoginRateLimitFilter> rateLimitRegistration(LoginRateLimitFilter f) {
        FilterRegistrationBean<LoginRateLimitFilter> r = new FilterRegistrationBean<>(f);
        r.setEnabled(false);
        return r;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, LoginRateLimitFilter rateLimit) throws Exception {
        final String A = Roles.ADMIN, P = Roles.PHARMACIST, C = Roles.CASHIER, I = Roles.INVENTORY_MANAGER;
        http.addFilterBefore(rateLimit, UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/css/**", "/js/**", "/images/**", "/error", "/error/**", "/actuator/health", "/login").permitAll()
                .requestMatchers("/users/**", "/audit/**", "/settings/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").hasRole(A)
                .requestMatchers("/suppliers/**", "/purchases/**").hasAnyRole(A, I)
                .requestMatchers("/inventory/**", "/expiry/**").hasAnyRole(A, I, P)
                .requestMatchers("/prescriptions/**", "/compliance/**").hasAnyRole(A, P)
                .requestMatchers("/sales/**", "/customers/**", "/alternatives/**", "/api/sales/**", "/api/fefo/**").hasAnyRole(A, P, C)
                .requestMatchers("/returns/**").hasAnyRole(A, P, C, I)
                .requestMatchers("/reports/**").hasAnyRole(A, I)
                .anyRequest().authenticated())
            .formLogin(f -> f.loginPage("/login").defaultSuccessUrl("/", true).failureUrl("/login?error").permitAll())
            .logout(l -> l.logoutUrl("/logout").logoutSuccessUrl("/login?logout").invalidateHttpSession(true).deleteCookies("JSESSIONID"))
            .sessionManagement(s -> s.sessionFixation(f -> f.migrateSession()).maximumSessions(5))
            .headers(h -> h.frameOptions(f -> f.sameOrigin()));
        return http.build();
    }
}
