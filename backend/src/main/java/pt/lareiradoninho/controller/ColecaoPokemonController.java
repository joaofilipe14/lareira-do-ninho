package pt.lareiradoninho.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pt.lareiradoninho.dto.*;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.ColecaoPokemonService;

import java.util.List;

@RestController
@RequestMapping("/api/pokemon")
@RequiredArgsConstructor
public class ColecaoPokemonController {

    private final ColecaoPokemonService service;

    @GetMapping("/resumo")
    public ResumoPokemonDto resumo(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return service.obterResumo(user);
    }

    @GetMapping("/colecoes")
    public List<ColecaoPokemonDto> listarColecoes(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return service.listarColecoes(user);
    }

    @PostMapping("/colecoes")
    @ResponseStatus(HttpStatus.CREATED)
    public ColecaoPokemonDto criarColecao(@RequestBody ColecaoPokemonRequest req,
                                          @AuthenticationPrincipal UtilizadorAutenticado user) {
        return service.criarColecao(req, user);
    }

    @GetMapping("/cartas")
    public List<CartaPokemonDto> listarCartas(
            @RequestParam(required = false) Long colecaoId,
            @RequestParam(required = false) String pesquisa,
            @RequestParam(required = false) String filtro,
            @RequestParam(required = false) String variante,
            @AuthenticationPrincipal UtilizadorAutenticado user
    ) {
        return service.listarCartas(colecaoId, pesquisa, filtro, variante, user);
    }

    @PostMapping("/cartas")
    @ResponseStatus(HttpStatus.CREATED)
    public CartaPokemonDto criarCarta(@RequestBody CartaPokemonRequest req,
                                      @AuthenticationPrincipal UtilizadorAutenticado user) {
        return service.criarCarta(req, user);
    }

    @PatchMapping("/cartas/{id}")
    public CartaPokemonDto atualizarCarta(@PathVariable Long id,
                                          @RequestBody AtualizarCartaPokemonRequest req,
                                          @AuthenticationPrincipal UtilizadorAutenticado user) {
        return service.atualizarCarta(id, req, user);
    }

    @DeleteMapping("/cartas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarCarta(@PathVariable Long id,
                              @AuthenticationPrincipal UtilizadorAutenticado user) {
        service.eliminarCarta(id, user);
    }
}