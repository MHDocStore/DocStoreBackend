package com.qicard.docstore.security.config;

import com.qicard.docstore.security.jwt.JwtAuthFilter;
import com.qicard.docstore.security.jwt.CookieCsrfFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
//import com.qicard.docstore.modules.auth.service.UserDetailsServiceImpl;
import com.qicard.docstore.security.jwt.AccessDeniedHandlerImpl;
import com.qicard.docstore.security.jwt.JwtAuthEntryPoint;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.web.cors.CorsConfigurationSource;
import java.util.Map;

@Configuration
@RequiredArgsConstructor
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

//    private final UserDetailsServiceImpl userDetailsService;
    private final JwtAuthFilter jwtAuthFilter;
    private final CookieCsrfFilter cookieCsrfFilter;
    private final JwtAuthEntryPoint jwtAuthEntryPoint;
    private final AccessDeniedHandler accessDeniedHandler;
    @Value("${app.security.swagger-enabled:false}") private boolean swaggerEnabled;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public FilterRegistrationBean<CookieCsrfFilter> cookieCsrfServletRegistration(CookieCsrfFilter filter) {
        FilterRegistrationBean<CookieCsrfFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // It runs inside Spring Security only.
        return registration;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http

                // ✅ CORS
                .cors(cors -> cors.configurationSource(corsConfigurationSource))

                // ✅ Stateless
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // ✅ Authorization
                .authorizeHttpRequests(auth -> {
                    // Allow internal error redispatches so a 401/403 response is not
                    // rejected again while the servlet container renders /error.
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();

                    // Allow browser preflight requests.
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();

                    // First-login token can only complete the password change.
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/password/change")
                            .hasAuthority("SCOPE_PASSWORD_CHANGE_ONLY");
                    // Logout can clear an expired browser cookie using the refresh cookie alone.
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/logout-all").authenticated();

                    auth.requestMatchers(HttpMethod.POST,
                            "/api/v1/auth/doctor/register/initiate", "/api/v1/auth/doctor/register/confirm",
                            "/api/v1/auth/login", "/api/v1/auth/verify-otp",
                            "/api/v1/auth/password/reset-initiate", "/api/v1/auth/password/reset-confirm",
                            "/api/v1/auth/refresh").permitAll();

                    auth.requestMatchers(HttpMethod.GET, "/api/v1/configs").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/configs/system-features").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/translations").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/translations/version").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/specialities/**").permitAll();

                    // Guest catalog browsing.
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/catalog/feed").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/catalog/products").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/products/*").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/catalog/brands").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/catalog/brands/*").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/advertisements").permitAll();

                    auth.requestMatchers(HttpMethod.POST, "/api/v1/configs/refresh", "/api/v1/translations/refresh")
                            .hasAnyRole("ADMIN", "SUPPORT");
                    auth.requestMatchers(HttpMethod.POST,
                            "/api/v1/payments/notificationDetails", "/api/v1/payments/finish").permitAll();

                    if (swaggerEnabled) {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }
                    auth.requestMatchers("/actuator/health").permitAll();

                    // Serve the SPA shell and static assets outside API/security paths.
                    auth.requestMatchers(new RegexRequestMatcher(
                            "^/(?!api/|actuator|v3/api-docs|swagger-ui|error).*$", "GET")).permitAll();
                    auth.anyRequest().authenticated();
                })

                // ✅ Error handling
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )

//                .userDetailsService(userDetailsService)
//                .httpBasic(Customizer.withDefaults())

                // ✅ JWT filter
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(cookieCsrfFilter, JwtAuthFilter.class);

        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    // -------------------------------------------------------------------------
    // RFC 7807 helper
    // -------------------------------------------------------------------------
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private void writeProblem(
            HttpServletResponse response,
            int status,
            String type,
            String title,
            String detail
    ) {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        try {
            response.getWriter().write(MAPPER.writeValueAsString(Map.of(
                    "type", type,
                    "title", title,
                    "status", status,
                    "detail", detail
            )));
        } catch (Exception ignored) {}
    }
}
