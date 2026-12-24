package ru.berezhnoy.taskmanager.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.berezhnoy.taskmanager.common.ConflictException;
import ru.berezhnoy.taskmanager.common.InvalidRequestException;
import ru.berezhnoy.taskmanager.common.UnauthorizedException;
import ru.berezhnoy.taskmanager.security.JwtService;
import ru.berezhnoy.taskmanager.user.Role;
import ru.berezhnoy.taskmanager.user.User;
import ru.berezhnoy.taskmanager.user.UserRepository;
import ru.berezhnoy.taskmanager.user.UserResponse;

import java.nio.charset.StandardCharsets;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Password is too long");
        }
        if (userRepository.existsByUsername(request.username()) || userRepository.existsByEmail(request.email())) {
            throw new ConflictException("Username or email already exists");
        }
        try {
            User user = userRepository.saveAndFlush(new User(
                    request.username(),
                    request.email(),
                    passwordEncoder.encode(request.password()),
                    Role.USER
            ));
            return UserResponse.from(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username or email already exists");
        }
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new UnauthorizedException("Invalid credentials");
        }
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new UnauthorizedException("Invalid credentials");
        }
        return new AuthResponse(jwtService.generateToken(user.getUsername()));
    }
}
