package pt.lareiradoninho.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.lareiradoninho.domain.Agregado;
import pt.lareiradoninho.domain.Conta;
import pt.lareiradoninho.domain.Utilizador;
import pt.lareiradoninho.repository.AgregadoRepository;
import pt.lareiradoninho.repository.ContaRepository;
import pt.lareiradoninho.repository.UtilizadorRepository;

import java.math.BigDecimal;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final AgregadoRepository agregadoRepository;
    private final UtilizadorRepository utilizadorRepository;
    private final ContaRepository contaRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed.joao-password:troca-esta-pass}")
    private String joaoPassword;

    @Value("${app.seed.laura-password:troca-esta-pass}")
    private String lauraPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if (agregadoRepository.count() > 0) {
            return; // Já inicializado: não faz nada
        }

        log.info("A criar agregado, utilizadores e contas iniciais...");

        Agregado agregado = agregadoRepository.save(Agregado.builder()
                .nome("Lareira do Ninho")
                .regraDivisao("METADE")
                .build());

        Utilizador joao = utilizadorRepository.save(Utilizador.builder()
                .agregado(agregado)
                .nome("João")
                .email("joao@lareiradoninho.local")
                .passwordHash(passwordEncoder.encode(joaoPassword))
                .salarioBase(new BigDecimal("1569.09"))
                .subsidioAlimentacao(new BigDecimal("219.66"))
                .seguroCapitalizacao(new BigDecimal("601.23"))
                .build());

        Utilizador laura = utilizadorRepository.save(Utilizador.builder()
                .agregado(agregado)
                .nome("Laura")
                .email("laura@lareiradoninho.local")
                .passwordHash(passwordEncoder.encode(lauraPassword))
                .build());

        // Conta Conjunta CGD
        contaRepository.save(Conta.builder()
                .agregado(agregado)
                .nome("Conta Conjunta CGD")
                .banco("CGD")
                .tipo("CORRENTE")
                .origem("IMPORTADA")
                .eConjunta(true)
                .visibilidade("PARTILHADO")
                .build());

        // Contas pessoais e Certificados de Aforro
        contaRepository.save(Conta.builder()
                .agregado(agregado).dono(joao)
                .nome("Moey João").banco("MOEY").tipo("CORRENTE").origem("IMPORTADA")
                .build());

        contaRepository.save(Conta.builder()
                .agregado(agregado).dono(laura)
                .nome("Revolut Laura").banco("REVOLUT").tipo("CORRENTE").origem("IMPORTADA")
                .build());

        contaRepository.save(Conta.builder()
                .agregado(agregado)
                .nome("Certificados de Aforro").banco("AFORRO").tipo("POUPANCA")
                .origem("MANUAL").saldoAtual(new BigDecimal("6025.44")).eConjunta(true)
                .build());

        log.info("Seed inicial concluído com sucesso.");
    }
}