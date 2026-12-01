package kz.iitu.springlab.perf;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * lab13 task 4: /api/slow is permitted explicitly, and only while the "perf" profile is active.
 * In every other profile neither this chain nor the endpoint exists, so the main chain's
 * denyAll() still applies to /api/slow in the merged code.
 */
@Configuration
@Profile("perf")
public class PerfSecurityConfiguration {

    @Bean
    @Order(0)
    SecurityFilterChain slowEndpointChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/api/slow")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable());
        return http.build();
    }
}
