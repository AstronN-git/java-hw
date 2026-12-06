package hw7.demo7;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Адаптация demo7 из https://gitverse.ru/kataus/hse_samples.
 * Запуск — ./gradlew demo7.
 *
 * token=$(curl -fsS -X POST -u anna:qwerty123 http://127.0.0.1:8081/token)
 * curl -i -H "Authorization: Bearer $token" http://127.0.0.1:8081/api/me
 *
 * Повторяли второй запрос с тем же токеном каждые 10 секунд.
 * На отметках от 0 до 80 секунд получили 200, на 90-й секунде впервые получили 401.
 * В токене exp наступает через 30 секунд после iat. JwtTimestampValidator по умолчанию
 * допускает 60 секунд расхождения часов, поэтому срок при проверке истёк примерно через 90 секунд.
 */
@SpringBootApplication
public class Demo7Jwt {
    public static void main(String[] args) {
        SpringApplication.run(Demo7Jwt.class, args);
        System.out.println("Демо 7 запущено: http://localhost:8081   (остановить — Ctrl+C)\n");
    }
}

@Configuration
class SecurityConfig {
    // У каждого запуска демо свой ключ подписи.
    private final SecretKey key = new SecretKeySpec(
            KeyGenerators.secureRandom(32).generateKey(), "HmacSHA256");

    @Bean
    JwtEncoder jwtEncoder() {                                 // создаёт токен и подписывает его ключом
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder() {                                 // проверяет подпись и срок действия
        return NimbusJwtDecoder.withSecretKey(key).build();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtDecoder decoder) {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()            // страница ошибки: её показывает сам сервер
                .requestMatchers("/token").hasAuthority("FACTOR_PASSWORD")   // токен — только тому, кто сейчас вошёл по паролю:
                                                                  // старый токен на новый не обменять
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated());
        http.httpBasic(Customizer.withDefaults());            // имя и пароль — чтобы получить токен. В настоящем проекте
                                                              // вход — отдельный адрес, а Basic для остальных выключен
        http.addFilterBefore(new JwtFilter(decoder), BasicAuthenticationFilter.class);   // наш фильтр читает токен
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));   // сессий нет
        http.csrf(csrf -> csrf.disable());                    // этим API пользуются программы, а не страницы в браузере:
                                                              // токен в заголовке браузер сам не подставит. Для входа
                                                              // по cookie или по Basic из браузера CSRF не выключают
        return http.build();
    }

    @Bean
    UserDetailsService users(PasswordEncoder encoder) {
        UserDetails anna = User.withUsername("anna").password(encoder.encode("qwerty123")).roles("USER").build();
        UserDetails boss = User.withUsername("boss").password(encoder.encode("secret456")).roles("ADMIN").build();
        return new InMemoryUserDetailsManager(anna, boss);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

// Свой фильтр входа. Делает то же, что BasicAuthenticationFilter, только вместо имени и пароля у него токен:
// проверил — положил объект Authentication в SecurityContextHolder. Дальше всё работает как обычно
class JwtFilter extends OncePerRequestFilter {
    private final JwtDecoder decoder;

    JwtFilter(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");                  // Bearer eyJhbGciOiJIUzI1NiJ9...
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Jwt jwt = decoder.decode(header.substring(7));               // подпись не сошлась или срок вышел — исключение
                List<GrantedAuthority> authorities = new ArrayList<>();
                List<String> roles = jwt.getClaimAsStringList("roles");
                if (roles != null) {                                         // в токене может не быть поля roles
                    for (String role : roles) {
                        authorities.add(new SimpleGrantedAuthority(role));
                    }
                }
                Authentication authentication =
                        new UsernamePasswordAuthenticationToken(jwt.getSubject(), null, authorities);
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);                   // с этой строки запрос считается вошедшим
                System.out.println("JwtFilter: подпись верна → " + jwt.getSubject() + " " + authorities
                        + ". Пароль не проверяли, пользователя не искали");
            } catch (JwtException e) {
                System.out.println("JwtFilter: токен отклонён — " + e.getMessage());
            }                                                                // не вошёл: дальше запрос получит 401
        }
        chain.doFilter(request, response);
    }
}

@RestController
class ApiController {
    private final JwtEncoder encoder;

    ApiController(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    // Сюда приходят с именем и паролем (Basic), уходят с токеном. С одним токеном сюда не пустят: правило выше
    @PostMapping("/token")
    String token(Authentication authentication) {
        List<String> roles = new ArrayList<>();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (authority.getAuthority().startsWith("ROLE_")) {
                roles.add(authority.getAuthority());
            }
        }
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(authentication.getName())                           // sub: кто
                .claim("roles", roles)                                       // что ему можно
                .issuedAt(now)                                               // iat: когда выдан
                .expiresAt(now.plusSeconds(30))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();       // алгоритм подписи
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue() + "\n";
    }

    @GetMapping("/api/me")
    String me(Authentication authentication) {
        return authentication.getName() + " " + authentication.getAuthorities() + "\n";
    }

    @GetMapping("/admin/users")
    String users() {
        return "Список пользователей: anna, boss\n";
    }
}

@Component
class LoginEvents {
    @EventListener
    void onSuccess(AuthenticationSuccessEvent event) {
        System.out.println("Вход по паролю: нашли пользователя " + event.getAuthentication().getName()
                + " и проверили пароль (BCrypt)");
    }
}
