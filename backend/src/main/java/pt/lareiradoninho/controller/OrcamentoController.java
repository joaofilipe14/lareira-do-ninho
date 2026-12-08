package pt.lareiradoninho.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pt.lareiradoninho.dto.AtualizarOrcamentoRequest;
import pt.lareiradoninho.dto.OrcamentoCategoriaDto;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.OrcamentoService;

import java.util.List;

@RestController
@RequestMapping("/api/orcamentos")
@RequiredArgsConstructor
public class OrcamentoController {

    private final OrcamentoService orcamentoService;

    @GetMapping("/mes-atual")
    public List<OrcamentoCategoriaDto> listarMesAtual(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return orcamentoService.listarMesAtual(user);
    }

    @PutMapping("/categorias/{categoriaId}")
    public void atualizarOrcamento(@PathVariable Long categoriaId,
                                   @RequestBody AtualizarOrcamentoRequest req,
                                   @AuthenticationPrincipal UtilizadorAutenticado user) {
        orcamentoService.atualizarOrcamento(categoriaId, req, user);
    }
}