package br.com.startjob.acesso.entrypoint.api.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final LoginRateLimitFilter loginRateLimitFilter;

    public SecurityConfig(
            RestAuthenticationEntryPoint authenticationEntryPoint,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            LoginRateLimitFilter loginRateLimitFilter
    ) {
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.loginRateLimitFilter = loginRateLimitFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(authenticationEntryPoint))
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()"))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(
                                "/restful-services/login/**",
                                "/restful-services/access/action",
                                "/restful-services/access/getLastVersion",
                                "/restful-services/photo/action",
                                "/restful-services/app/login",
                                "/restful-services/app/health",
                                "/restful-services/app/solicitar-login",
                                // Token fixo da integração, conferido no controller
                                "/restful-services/educacional/alunos",
                                "/api/login",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/h2-console/**",
                                // Upgrade WebSocket: autenticação e tenant validados no WebSocketAuthHandshakeInterceptor
                                "/ws/cadastro/**",
                                "/ws/local/**",
                                "/ws/comando/**",
                                "/ws/liberacao/**",
                                // Aprovação pública do totem: autenticada por cliente + token válido
                                "/api/v1/public/aprovacoes-totem",
                                "/api/v1/public/aprovacoes-totem/**",
                                // Link de cadastro facial: autenticado pelo cliente + token do link
                                "/api/v1/public/cadastro-facial",
                                "/api/v1/public/cadastro-facial/**",
                                // Links antigos do legado: só redirecionam ao painel
                                "/cadastroFacialPorLink.xhtml",
                                "/cadastroAutoatendimento.xhtml",
                                // Esqueci minha senha: pedido e troca pelo token enviado por e-mail
                                "/api/v1/public/senha/**",
                                // Fale conosco da página inicial: limite por IP no controller, campo oculto contra robô
                                "/api/v1/public/contato"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(loginRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
