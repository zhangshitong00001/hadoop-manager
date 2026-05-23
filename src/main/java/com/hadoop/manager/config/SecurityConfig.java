package com.hadoop.manager.config;

import com.hadoop.manager.security.JwtAuthenticationFilter;
import com.hadoop.manager.security.CustomUserDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig extends WebSecurityConfigurerAdapter {

    private final CustomUserDetailsService userDetailsService;
    private final JwtAuthenticationFilter jwtFilter;
    private final com.hadoop.manager.security.RateLimitFilter rateLimitFilter;

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .cors().configurationSource(corsConfigSource()).and()
            .csrf().disable()
            .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
            .authorizeRequests()
                .antMatchers("/", "/index.html", "/assets/**", "/favicon.ico").permitAll()
                .antMatchers("/login", "/login/**").permitAll()
                // SPA 前端路由放行（否则刷新页面会被安全拦截）
                .antMatchers("/monitor", "/monitor/**").permitAll()
                .antMatchers("/users", "/users/**").permitAll()
                .antMatchers("/alerts", "/alerts/**").permitAll()
                .antMatchers("/hive", "/hive/**").permitAll()
                .antMatchers("/nodes", "/nodes/**").permitAll()
                .antMatchers("/audit", "/audit/**").permitAll()
                .antMatchers("/api/auth/login", "/api/auth/refresh").permitAll()
                .antMatchers("/api/captcha/**").permitAll()
                .antMatchers("/ws/**").permitAll()
                .antMatchers("/actuator/health").permitAll()
                .antMatchers("/api/cluster/health").permitAll()
                .antMatchers("/api/components/**").hasAnyRole("SUPER_ADMIN", "CLUSTER_ADMIN")
                .antMatchers(HttpMethod.POST, "/api/alerts/rules/**").hasAnyRole("SUPER_ADMIN", "CLUSTER_ADMIN")
                .antMatchers(HttpMethod.PUT, "/api/alerts/rules/**").hasAnyRole("SUPER_ADMIN", "CLUSTER_ADMIN")
                .antMatchers(HttpMethod.DELETE, "/api/alerts/rules/**").hasRole("SUPER_ADMIN")
                .antMatchers("/api/users/**").hasRole("SUPER_ADMIN")
                .antMatchers("/api/permissions/**").hasAnyRole("SUPER_ADMIN", "CLUSTER_ADMIN")
                .anyRequest().authenticated().and()
.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
    }

    @Override
    protected void configure(AuthenticationManagerBuilder auth) throws Exception {
        auth.userDetailsService(userDetailsService).passwordEncoder(passwordEncoder());
    }

    @Bean
    @Override
    public AuthenticationManager authenticationManagerBean() throws Exception {
        return super.authenticationManagerBean();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private CorsConfigurationSource corsConfigSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList("*"));
        config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(Arrays.asList("*"));
        config.setExposedHeaders(Arrays.asList("Authorization"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
