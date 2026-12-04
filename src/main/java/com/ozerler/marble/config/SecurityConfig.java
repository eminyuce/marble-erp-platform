package com.ozerler.marble.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.security.CsrfCookieFilter;
import com.ozerler.marble.security.CustomUserDetailsService;
import com.ozerler.marble.security.LoginFailureHandler;
import com.ozerler.marble.security.LoginGuardFilter;
import com.ozerler.marble.security.MathCaptchaService;
import com.ozerler.marble.security.TwoFactorAuthenticationSuccessHandler;
import com.ozerler.marble.security.TwoFactorEnforcementFilter;
import com.ozerler.marble.security.TwoFactorRememberMeServices;
import com.ozerler.marble.service.LoginAttemptService;
import com.ozerler.marble.service.TwoFactorService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String LEGACY_CONTAINER_SESSION_COOKIE = "JSESSIONID";
    private static final String REMEMBER_ME_COOKIE = "remember-me";
    private static final int REMEMBER_ME_SECONDS = 14 * 24 * 60 * 60;

    private final CustomUserDetailsService customUserDetailsService;
    private final RateLimitFilter rateLimitFilter;
    private final String sessionCookieName;
    private final String rememberMeKey;

    public SecurityConfig(CustomUserDetailsService customUserDetailsService,
                          RateLimitFilter rateLimitFilter,
                          @Value("${server.servlet.session.cookie.name:SESSION}") String sessionCookieName,
                          @Value("${app.security.remember-me-key}") String rememberMeKey) {
        this.customUserDetailsService = customUserDetailsService;
        this.rateLimitFilter = rateLimitFilter;
        this.sessionCookieName = sessionCookieName;
        if (rememberMeKey == null || rememberMeKey.isBlank()) {
            throw new IllegalStateException("app.security.remember-me-key is required");
        }
        this.rememberMeKey = rememberMeKey;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(customUserDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    /**
     * Same storage as Spring Security's default, shared with the 2FA completion step.
     *
     * @return the repository
     */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
                new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /**
     * Remember-me that is issued only after the second factor.
     *
     * @param twoFactorService 2FA decisions
     * @return the services
     */
    @Bean
    public TwoFactorRememberMeServices rememberMeServices(TwoFactorService twoFactorService) {
        TwoFactorRememberMeServices services =
                new TwoFactorRememberMeServices(rememberMeKey, customUserDetailsService, twoFactorService);
        services.setTokenValiditySeconds(REMEMBER_ME_SECONDS);
        return services;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           SecurityContextRepository securityContextRepository,
                                           TwoFactorRememberMeServices rememberMeServices,
                                           TwoFactorService twoFactorService,
                                           LoginAttemptService loginAttemptService,
                                           MathCaptchaService captchaService) throws Exception {
        http.addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);
        http.securityContext(context -> context.securityContextRepository(securityContextRepository))
                .addFilterBefore(new LoginGuardFilter(loginAttemptService, captchaService),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new TwoFactorEnforcementFilter(twoFactorService), AuthorizationFilter.class);
        http.cors(Customizer.withDefaults())
                .headers(headers -> headers.addHeaderWriter(
                        new StaticHeadersWriter(
                                Constants.HEADER_X_ROBOTS_TAG, Constants.X_ROBOTS_TAG_VALUE)))
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .authenticationProvider(authenticationProvider())
                .csrf(
                        csrf ->
                                csrf.csrfTokenRepository(
                                                CookieCsrfTokenRepository.withHttpOnlyFalse())
                                        // The page token and the HTMX header must be the same value.
                                        // The XOR handler would make the meta tag differ from the cookie.
                                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                                        .ignoringRequestMatchers(
                                                "/actuator/health",
                                                "/actuator/health/**",
                                                "/health/**",
                                                "/health"))
                .authorizeHttpRequests(
                        auth ->
                                auth
                                        // Static assets & public endpoints
                                        .requestMatchers(
                                                "/css/**",
                                                "/js/**",
                                                "/vendor/**",
                                                "/fonts/**",
                                                "/images/**",
                                                "/favicon.ico",
                                                "/apple-touch-icon.png",
                                                "/site.webmanifest",
                                                "/robots.txt",
                                                "/icons/**",
                                                "/brand/**",
                                                "/error",
                                                "/login",
                                                "/account/adminlogin/**",
                                                "/account/adminlogin",
                                                "/auth/2fa/**",
                                                "/access-denied",
                                                "/passport/**",
                                                "/health/**",
                                                "/health",
                                                "/actuator/health",
                                                "/actuator/health/**")
                                        .permitAll()
                                        .requestMatchers("/actuator/**")
                                        .hasRole("ADMIN")
                                        // System health dashboard accessible to all authenticated
                                        // users
                                        .requestMatchers(
                                                "/admin/dashboard/systemhealth/**",
                                                "/admin/dashboard/systemhealth")
                                        .authenticated()
                                        // Customer & Supplier definitions accessible to operational
                                        // roles (Cari Yönetimi)
                                        .requestMatchers(
                                                "/admin/definitions/customers/**",
                                                "/admin/definitions/customers",
                                                "/admin/definitions/suppliers/**",
                                                "/admin/definitions/suppliers",
                                                "/accounts/**",
                                                "/accounts")
                                        .hasAnyRole(
                                                "ADMIN",
                                                "EXECUTIVE",
                                                "SALES",
                                                "FINANCE",
                                                "QUARRY_CHIEF",
                                                "FACTORY_MANAGER",
                                                "WORKSHOP_CHIEF",
                                                "SITE_ENGINEER")
                                        // Admin area strictly restricted to ROLE_ADMIN &
                                        // ROLE_EXECUTIVE
                                        .requestMatchers("/admin/**")
                                        .hasAnyRole("ADMIN", "EXECUTIVE")
                                        // OpenAPI / Swagger UI — authenticated admins only;
                                        // disabled in prod via springdoc
                                        .requestMatchers(
                                                "/v3/api-docs/**",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html")
                                        .hasAnyRole("ADMIN", "EXECUTIVE")
                                        // All other operations require authentication
                                        .anyRequest()
                                        .authenticated())
                .sessionManagement(session -> session.sessionFixation().changeSessionId())
                .formLogin(
                        form ->
                                form.loginPage("/account/adminlogin/")
                                        .loginProcessingUrl("/account/adminlogin/")
                                        .successHandler(new TwoFactorAuthenticationSuccessHandler(
                                                twoFactorService, loginAttemptService, captchaService,
                                                securityContextRepository))
                                        .failureHandler(new LoginFailureHandler(loginAttemptService, captchaService))
                                        .usernameParameter("username")
                                        .passwordParameter("password")
                                        .permitAll())
                .logout(
                        logout ->
                                logout.logoutUrl("/logout")
                                        .logoutSuccessUrl("/account/adminlogin/?logout=true")
                                        .deleteCookies(
                                                sessionCookieName,
                                                LEGACY_CONTAINER_SESSION_COOKIE,
                                                REMEMBER_ME_COOKIE)
                                        .invalidateHttpSession(true)
                                        .permitAll())
                .rememberMe(
                        remember ->
                                remember.key(rememberMeKey)
                                        .rememberMeServices(rememberMeServices))
                .exceptionHandling(ex -> ex.accessDeniedPage("/access-denied"));

        return http.build();
    }
}
