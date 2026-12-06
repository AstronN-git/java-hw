package hw7.demo5;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Адаптация demo5 из https://gitverse.ru/kataus/hse_samples.
 * Запуск — ./gradlew demo5.
 *
 * Запросы к /api/secret дали 401, 403 и 200 соответственно.
 * curl -i http://127.0.0.1:8081/api/secret
 * curl -i -u anna:qwerty123 http://127.0.0.1:8081/api/secret
 * curl -i -u kate:study789 http://127.0.0.1:8081/api/secret
 *
 * Анна получила 200 для своего профиля и 403 для профиля Кейт.
 * curl -i -u anna:qwerty123 http://127.0.0.1:8081/api/profile/anna
 * curl -i -u anna:qwerty123 http://127.0.0.1:8081/api/profile/kate
 * Кейт тоже получила 200 для своего профиля и 403 для профиля Анны.
 */
@SpringBootApplication
public class Demo5Roles {
    public static void main(String[] args) {
        SpringApplication.run(Demo5Roles.class, args);
        System.out.println("Демо 5 запущено: http://localhost:8081   (остановить — Ctrl+C)\n");
    }
}

@Configuration
@EnableMethodSecurity                                         // без этой строки @PreAuthorize молча не работает
class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/public").permitAll()           // всем, даже без входа
                .requestMatchers("/admin/**", "/api/secret").hasRole("ADMIN")
                .anyRequest().authenticated());                   // остальное — любому, кто вошёл
        http.httpBasic(Customizer.withDefaults());
        return http.build();
    }

    // Готовая реализация UserDetailsService: пользователи в памяти. Для учебных примеров и тестов
    @Bean
    UserDetailsService users(PasswordEncoder encoder) {
        UserDetails anna = User.withUsername("anna").password(encoder.encode("qwerty123")).roles("USER").build();
        UserDetails boss = User.withUsername("boss").password(encoder.encode("secret456")).roles("ADMIN").build();
        UserDetails kate = User.withUsername("kate").password(encoder.encode("study789")).roles("USER", "ADMIN").build();
        return new InMemoryUserDetailsManager(anna, boss, kate);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

@RestController
class PagesController {
    private final ReportService reports;

    PagesController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/public")
    String publicPage() {
        return "Открытая страница\n";
    }

    @GetMapping("/api/me")
    String me(Authentication authentication) {
        return authentication.getName() + " " + Who.names(authentication) + "\n";
    }

    @GetMapping("/api/secret")
    String secret() {
        return "Страница для администратора\n";
    }

    @GetMapping("/api/profile/{login}")
    @PreAuthorize("#login == authentication.name")
    public String profile(@PathVariable String login, Authentication authentication) {
        return "Профиль: " + login + " " + Who.names(authentication) + "\n";
    }

    @GetMapping("/admin/users")                               // закрыт правилом по адресу: /admin/**
    String users() {
        return "Список пользователей: anna, boss, kate\n";
    }

    @GetMapping("/api/report")                                // по адресу сюда можно любому вошедшему...
    String report() {
        return reports.build();                               // ...но метод сервиса защищён сам
    }

    // Кто вошёл — лежит в SecurityContextHolder. У каждого потока он свой
    @GetMapping("/api/thread")
    String thread() throws InterruptedException {
        StringBuilder answer = new StringBuilder();
        answer.append(Who.inThisThread());                    // поток, который обслуживает запрос
        Thread other = new Thread(() -> answer.append(Who.inThisThread()));   // новый поток, как на лекции про потоки
        other.start();
        other.join();
        return answer.toString();
    }
}

@Service
class ReportService {
    @PreAuthorize("hasRole('ADMIN')")                         // проверка перед каждым вызовом метода у этого бина
    public String build() {
        return "Отчёт: продажи за месяц\n";
    }
}

class Who {
    static String inThisThread() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String name = "никто (null)";
        if (authentication != null) {
            name = authentication.getName();
        }
        return "поток " + Thread.currentThread().getName() + ": вошёл " + name + "\n";
    }

    // Права одной строкой: [ROLE_USER, FACTOR_PASSWORD]
    static String names(Authentication authentication) {
        List<String> names = new ArrayList<>();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            names.add(authority.getAuthority());
        }
        return names.toString();
    }
}
