package pt.lareiradoninho.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pt.lareiradoninho.dto.*;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.ContaService;

import java.util.List;

@RestController
@RequestMapping("/api/contas")
@RequiredArgsConstructor
public class ContaController {

    private final ContaService contaService;

    @GetMapping
    public List<ContaDetalheDto> listar(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return contaService.listar(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContaDetalheDto criar(@RequestBody ContaCriarRequest req,
                                 @AuthenticationPrincipal UtilizadorAutenticado user) {
        return contaService.criar(req, user);
    }

    @PatchMapping("/{id}/saldo")
    public ContaDetalheDto atualizarSaldo(@PathVariable Long id,
                                          @RequestBody AtualizarSaldoRequest req,
                                          @AuthenticationPrincipal UtilizadorAutenticado user) {
        return contaService.atualizarSaldoManual(id, req, user);
    }
}