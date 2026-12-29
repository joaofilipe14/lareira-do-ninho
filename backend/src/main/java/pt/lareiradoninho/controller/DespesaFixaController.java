package pt.lareiradoninho.controller;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pt.lareiradoninho.dto.DespesaFixaDto;
import pt.lareiradoninho.dto.DespesaFixaRequest;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.DespesaFixaService;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/despesas-fixas")
public class DespesaFixaController {

    private final DespesaFixaService despesaFixaService;

    public DespesaFixaController(DespesaFixaService despesaFixaService) {
        this.despesaFixaService = despesaFixaService;
    }

    @GetMapping
    public List<DespesaFixaDto> listar(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @RequestParam(required = false) Integer ano,
            @RequestParam(required = false) Integer mes
    ) {
        return despesaFixaService.listar(user.agregadoId(), ano, mes);
    }

    @PostMapping
    public ResponseEntity<DespesaFixaDto> criar(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @RequestBody DespesaFixaRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(despesaFixaService.criar(user.agregadoId(), request));
    }

    @PutMapping("/{id}")
    public DespesaFixaDto atualizar(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @PathVariable Long id,
            @RequestBody DespesaFixaRequest request
    ) {
        return despesaFixaService.atualizar(user.agregadoId(), id, request);
    }

    @PostMapping("/{id}/pagar")
    public DespesaFixaDto marcarPaga(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data
    ) {
        return despesaFixaService.marcarPaga(user.agregadoId(), id, data);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @PathVariable Long id
    ) {
        despesaFixaService.eliminar(user.agregadoId(), id);
    }
}