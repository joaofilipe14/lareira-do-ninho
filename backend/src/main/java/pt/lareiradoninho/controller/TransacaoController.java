package pt.lareiradoninho.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import pt.lareiradoninho.dto.AlterarCategoriaTransacaoRequest;
import pt.lareiradoninho.dto.DividirTransacaoRequest;
import pt.lareiradoninho.dto.TransacaoItemDto;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.ImportacaoCsvService;
import pt.lareiradoninho.service.TransacaoService;

import java.util.List;

@RestController
@RequestMapping("/api/transacoes")
@RequiredArgsConstructor
public class TransacaoController {

    private final ImportacaoCsvService importacaoCsvService;
    private final TransacaoService transacaoService;

    @PostMapping(value = "/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportacaoCsvService.ResultadoImportacao importarCsv(
            @RequestParam("ficheiro") MultipartFile ficheiro,
            @RequestParam("contaId") Long contaId,
            @AuthenticationPrincipal UtilizadorAutenticado user) {
        return importacaoCsvService.importar(ficheiro, contaId, user);
    }

    @GetMapping
    public List<TransacaoItemDto> listar(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @RequestParam(required = false) Integer ano,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Long contaId,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String tipoMovimento,
            @RequestParam(required = false) String pesquisa
    ) {
        return transacaoService.listar(user, ano, mes, contaId, categoriaId, tipoMovimento, pesquisa);
    }

    @PostMapping("/{id}/dividir")
    public List<TransacaoItemDto> dividir(
            @PathVariable Long id,
            @RequestBody DividirTransacaoRequest req,
            @AuthenticationPrincipal UtilizadorAutenticado user) {
        return transacaoService.dividir(id, req, user);
    }

    @PatchMapping("/{id}/categoria")
    public TransacaoItemDto alterarCategoria(
            @PathVariable Long id,
            @RequestBody AlterarCategoriaTransacaoRequest req,
            @AuthenticationPrincipal UtilizadorAutenticado user) {
        return transacaoService.alterarCategoria(id, req, user);
    }
}