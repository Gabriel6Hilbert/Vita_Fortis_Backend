package VitaFortis.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import VitaFortis.demo.v1.repository.UsuarioRepository;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(UsuarioRepository usuarios) {
        return email -> usuarios.findByEmail(email.trim().toLowerCase())
                .filter(usuario -> usuario.isAtivo())
                .map(usuario -> User.withUsername(usuario.getEmail()).password(usuario.getSenha())
                        .roles(usuario.getTipo().name()).build())
                .orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException("Usuario nao encontrado"));
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthRateLimitFilter authRateLimitFilter,
                                            UsuarioRepository usuarios) throws Exception {
        var csrfTokenRepository = new HttpSessionCsrfTokenRepository();
        csrfTokenRepository.setHeaderName("X-CSRF-TOKEN");
        return http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
                .cors(cors -> {})
                .headers(headers -> headers
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .permissionsPolicyHeader(policy -> policy.policy("camera=(), microphone=(), geolocation=()")))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index.html", "/assets/**", "/uploads/**", "/*.html", "/catalogo", "/marcas", "/objetivos", "/produto/**",
                                "/entrar", "/sacola", "/conta", "/pedidos", "/admin", "/colaborador", "/favoritos",
                                "/ofertas", "/novidades", "/kits", "/sobre", "/politicas", "/politica-de-privacidade",
                                "/politica-de-cookies", "/termos-de-uso-e-compra", "/entrega-e-retirada",
                                "/trocas-devolucoes-e-arrependimento", "/faq",
                                "/trabalhe-conosco", "/contato", "/central-de-atendimento", "/error").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/produtos/**", "/api/v1/atendimento", "/api/v1/home/secoes", "/api/v1/home/objetivos", "/api/v1/loja", "/api/v1/loja/versao").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/colaborador/**").hasRole("COLABORADOR")
                        .anyRequest().authenticated())
                // A autenticação da aplicação é feita pelo endpoint /auth/login e pela sessão.
                // Desabilitar Basic evita o popup nativo do navegador em respostas 401.
                .httpBasic(AbstractHttpConfigurer::disable)
                .addFilterBefore(new AccountSessionFilter(usuarios), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(authRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
