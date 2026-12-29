package pt.lareiradoninho.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.lareiradoninho.dto.DashboardRestanteDto;
import pt.lareiradoninho.dto.DashboardResumoDto;
import pt.lareiradoninho.dto.GastoCategoriaGraficoDto;
import pt.lareiradoninho.security.UtilizadorAutenticado;
import pt.lareiradoninho.service.DashboardService;

import java.time.LocalDate;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboardService;

    @GetMapping("/resumo")
    public DashboardResumoDto obterResumo(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return dashboardService.obterResumo(user);
    }

    @GetMapping("/gastos-categoria")
    public GastoCategoriaGraficoDto gastosPorCategoria(
            @AuthenticationPrincipal UtilizadorAutenticado user,
            @RequestParam(required = false) Integer ano,
            @RequestParam(required = false) Integer mes
    ) {
        LocalDate hoje = LocalDate.now(ZoneId.of("Europe/Lisbon"));
        int anoAlvo = ano != null ? ano : hoje.getYear();
        return dashboardService.gastosPorCategoria(user, anoAlvo, mes);
    }

    @GetMapping("/restante")
    public DashboardRestanteDto obterRestante(@AuthenticationPrincipal UtilizadorAutenticado user) {
        return dashboardService.obterRestanteMes(user);
    }
}