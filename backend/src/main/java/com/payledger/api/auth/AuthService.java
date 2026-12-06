package com.payledger.api.auth;

import com.payledger.api.account.Account;
import com.payledger.api.account.AccountRepository;
import com.payledger.api.security.JwtService;
import com.payledger.api.user.User;
import com.payledger.api.user.UserRepository;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, AccountRepository accounts,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new UserAlreadyExistsException("E-mail ja cadastrado");
        }
        if (users.existsByCpf(request.cpf())) {
            throw new UserAlreadyExistsException("CPF ja cadastrado");
        }
        User user = users.save(new User(request.name().trim(), email, request.cpf(),
                passwordEncoder.encode(request.password())));
        Account account = accounts.save(Account.forUser(user.getId()));
        return new RegisterResponse(user.getId(), account.getId(), user.getName(), user.getEmail());
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        User user = users.findByEmail(normalize(request.email()))
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return new TokenResponse(jwtService.issueToken(user), "Bearer");
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
