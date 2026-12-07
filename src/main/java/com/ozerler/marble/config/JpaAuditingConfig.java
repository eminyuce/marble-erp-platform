package com.ozerler.marble.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ozerler.marble.repository.BaseRepositoryImpl;

/**
 * Spring Data JPA Auditing and base repository configuration.
 * Automatically resolves the authenticated user's email as the auditor identifier
 * and binds {@link BaseRepositoryImpl} as the shared repository base class.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
@EnableJpaRepositories(basePackages = "com.ozerler.marble.repository", repositoryBaseClass = BaseRepositoryImpl.class)
public class JpaAuditingConfig {

    public static final String DEFAULT_SYSTEM_USER = "system@ozerler.com";

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()
                    || authentication instanceof AnonymousAuthenticationToken) {
                return Optional.of(DEFAULT_SYSTEM_USER);
            }

            String email = authentication.getName();
            if (email == null || email.isBlank()) {
                return Optional.of(DEFAULT_SYSTEM_USER);
            }

            return Optional.of(email);
        };
    }
}
