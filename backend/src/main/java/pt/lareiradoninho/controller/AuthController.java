package pt.lareiradoninho.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.Utilizador;
import pt.lareiradoninho.repository.UtilizadorRepository;
import pt.lareiradoninho.security.JwtService;
import pt.lareiradoninho.security.UtilizadorAutenticado;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UtilizadorRepository utilizadorRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}
    public record LoginResponse(String token, Long id, String nome, String email, Long agregadoId) {}

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        Utilizador utilizador = utilizadorRepository.findByEmailIgnoreCase(request.email())
                .filter(Utilizador::getAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas"));

        if (!passwordEncoder.matches(request.password(), utilizador.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
        }

        String token = jwtService.gerarToken(utilizador);
        return new LoginResponse(
                token,
                utilizador.getId(),
                utilizador.getNome(),
                utilizador.getEmail(),
                utilizador.getAgregado().getId()
        );
    }

    @GetMapping("/me")
    public UtilizadorAutenticado me(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return user;
    }
}