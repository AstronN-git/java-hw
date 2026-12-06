package hw7.demo4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Адаптация demo4 из https://gitverse.ru/kataus/hse_samples.
 * Запуск — ./gradlew demo4.
 * curl -i -u kate:study789 http://127.0.0.1:8081/me
 * Получили HTTP 200 и имя kate с ролью ROLE_USER. Метод register сохранил в Map хеш BCrypt.
 */
@SpringBootApplication
public class Demo4LoginPath {
    public static void main(String[] args) {
        SpringApplication.run(Demo4LoginPath.class, args);
        System.out.println("Демо 4 запущено: http://localhost:8081   (остановить — Ctrl+C)\n");
    }
}

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) {
        http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
        http.httpBasic(Customizer.withDefaults());
        http.addFilterBefore(new LogFilter(), BasicAuthenticationFilter.class);
        return http.build();
    }

    // Два бина — UserDetailsService (ниже) и PasswordEncoder: остальное Spring Security соберёт сам
    @Bean
    PasswordEncoder passwordEncoder() {
        return new TalkingPasswordEncoder();
    }
}

// Пользователь, как он лежит у нас в «базе»: логин, ХЕШ пароля (не сам пароль) и роль
class AppUser {
    final String login;
    final String passwordHash;
    final String role;

    AppUser(String login, String passwordHash, String role) {
        this.login = login;
        this.passwordHash = passwordHash;
        this.role = role;
    }
}

// Интерфейс UserDetailsService обещает один метод: «найди пользователя по имени».
// Где искать — решаем мы. Здесь Map вместо таблицы users; в настоящем проекте — запрос в базу
@Service
class MyUserDetailsService implements UserDetailsService {
    private final Map<String, AppUser> table = new ConcurrentHashMap<>();
    private final PasswordEncoder encoder;

    MyUserDetailsService(PasswordEncoder encoder) {
        this.encoder = encoder;
        table.put("anna", new AppUser("anna", "$2a$10$UKSRtU9VQhqeIBVBpG/xpObP6FZ5f/yRU0iNV3LLg3p1enmOF4WOi", "USER"));    // qwerty123
        table.put("boss", new AppUser("boss", "$2a$10$wCCyaTU55N7UrtMG/5IWne8ImrAllSAc1wYOeO6GmSkTFXi3d9nQ.", "ADMIN"));   // secret456
        register("kate", "study789");
    }

    public void register(String login, String password) {
        AppUser user = new AppUser(login, encoder.encode(password), "USER");
        if (table.putIfAbsent(login, user) != null) {
            throw new IllegalArgumentException("Логин уже занят: " + login);
        }
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        System.out.println("2. UserDetailsService: loadUserByUsername(\"" + username + "\")");
        Trace.printCallers();
        AppUser user = table.get(username);
        if (user == null) {
            System.out.println("   такого нет: бросаю UsernameNotFoundException");
            throw new UsernameNotFoundException("нет пользователя " + username);
        }
        System.out.println("   нашёл: хеш " + Trace.shorten(user.passwordHash) + ", роль " + user.role);
        // UserDetails — «анкета» пользователя в том виде, который понимает Spring Security
        return User.withUsername(user.login)
                .password(user.passwordHash)
                .roles(user.role)                    // роль USER превращается в право ROLE_USER
                .build();
    }
}

// BCryptPasswordEncoder проверяет пароль, а обёртка печатает результат проверки.
class TalkingPasswordEncoder implements PasswordEncoder {
    private final PasswordEncoder bcrypt = new BCryptPasswordEncoder();

    @Override
    public String encode(CharSequence rawPassword) {
        return bcrypt.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String hash) {
        boolean result = bcrypt.matches(rawPassword, hash);
        System.out.println("3. PasswordEncoder: проверка для хеша " + Trace.shorten(hash) + " → " + result);
        return result;
    }
}

// Spring Security сообщает о каждом входе событием. Метод с @EventListener получает события своего типа
@Component
class LoginEvents {
    @EventListener
    void onSuccess(AuthenticationSuccessEvent event) {
        Authentication authentication = event.getAuthentication();
        System.out.println("4. вход успешен: " + authentication.getName() + ", права " + Trace.names(authentication));
    }

    @EventListener
    void onFailure(AbstractAuthenticationFailureEvent event) {
        System.out.println("4. вход отклонён: " + event.getException().getClass().getSimpleName());
    }
}

@RestController
class MeController {
    // Spring сам передаёт в метод того, кто вошёл: объект Authentication
    @GetMapping("/me")
    String me(Authentication authentication) {
        System.out.println("5. контроллер: вошёл " + authentication.getName());
        return "имя:    " + authentication.getName() + "\n"
                + "права:  " + Trace.names(authentication) + "\n"
                + "кто:    объект " + authentication.getPrincipal().getClass().getSimpleName() + " — тот самый UserDetails из loadUserByUsername\n";
    }
}

class LogFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        System.out.println("→ " + request.getMethod() + " " + request.getRequestURI());
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Basic ")) {
            System.out.println("1. получен заголовок Basic Authorization");
        }
        chain.doFilter(request, response);
        System.out.println("← ответ " + response.getStatus());
        System.out.println();
    }
}

class Trace {
    // Печатает, кто нас вызвал: классы Spring Security от фильтра до текущего метода, без повторов подряд
    static void printCallers() {
        List<String> path = new ArrayList<>();
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            String className = frame.getClassName();
            if (!className.startsWith("org.springframework.security")) {
                continue;                                                    // наши классы пропускаем
            }
            String step = className.substring(className.lastIndexOf('.') + 1) + "." + frame.getMethodName() + "()";
            if (path.isEmpty() || !path.get(0).equals(step)) {
                path.add(0, step);                                           // в начало: кто вызвал раньше — выше
            }
            if (className.endsWith("AuthenticationFilter")) {
                break;                                                       // дошли до фильтра — дальше не интересно
            }
        }
        System.out.println("   меня вызвали по цепочке:");
        for (String step : path) {
            System.out.println("     → " + step);
        }
    }

    // Права одной строкой: [ROLE_USER, FACTOR_PASSWORD]
    static String names(Authentication authentication) {
        List<String> names = new ArrayList<>();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            names.add(authority.getAuthority());
        }
        return names.toString();
    }

    static String shorten(String hash) {
        return hash.substring(0, 10) + "…";
    }
}
