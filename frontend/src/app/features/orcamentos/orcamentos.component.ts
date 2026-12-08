import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { SidebarComponent } from '../../shared/components/sidebar/sidebar.component';
import { AuthService } from '../../core/auth/auth.service';

export interface OrcamentoCategoria {
  categoriaId: number;
  nome: string;
  corHex: string;
  limiteMensal: number | null;
  gastoMes: number;
  restante: number;
  percentagemUsada: number;
  ultrapassado: boolean;
  ignorarAlertasDesvio: boolean;
}

@Component({
  selector: 'app-orcamentos',
  standalone: true,
  imports: [CommonModule, FormsModule, DecimalPipe, SidebarComponent],
  templateUrl: './orcamentos.component.html',
  styleUrl: './orcamentos.component.scss'
})
export class OrcamentosComponent implements OnInit {
  auth = inject(AuthService);
  private http = inject(HttpClient);

  orcamentos = signal<OrcamentoCategoria[]>([]);
  loading = signal(true);
  mensagem = signal<string | null>(null);
  erro = signal<string | null>(null);
  gravandoId = signal<number | null>(null);

  limitesEdicao: Record<number, number | null> = {};
  ignorarEdicao: Record<number, boolean> = {};

  resumoGlobal = computed(() => {
    const lista = this.orcamentos();
    const totalLimite = lista.reduce(
      (acc, c) => acc + (c.limiteMensal !== null && Number(c.limiteMensal) > 0 ? Number(c.limiteMensal) : 0),
      0
    );
    const totalGasto = lista.reduce((acc, c) => acc + Number(c.gastoMes || 0), 0);
    const maxEscala = lista.reduce(
      (max, c) => Math.max(max, Number(c.limiteMensal || 0), Number(c.gastoMes || 0)),
      1
    );
    const pctGlobal = totalLimite > 0 ? Number(((totalGasto / totalLimite) * 100).toFixed(1)) : 0;
    return { totalLimite, totalGasto, maxEscala, pctGlobal };
  });

  ngOnInit() {
    this.carregar();
  }

  carregar() {
    this.loading.set(true);
    this.erro.set(null);

    this.http.get<OrcamentoCategoria[]>('/api/orcamentos/mes-atual').subscribe({
      next: (lista) => {
        this.orcamentos.set(lista ?? []);
        for (const item of lista ?? []) {
          this.limitesEdicao[item.categoriaId] = item.limiteMensal;
          this.ignorarEdicao[item.categoriaId] = item.ignorarAlertasDesvio;
        }
        this.loading.set(false);
      },
      error: () => {
        this.erro.set('Não foi possível carregar os orçamentos mensais.');
        this.loading.set(false);
      }
    });
  }

  guardar(item: OrcamentoCategoria) {
    this.gravandoId.set(item.categoriaId);
    this.mensagem.set(null);
    this.erro.set(null);

    const valorLimite = this.limitesEdicao[item.categoriaId];
    const limiteNormalizado = (valorLimite === null || valorLimite === undefined || Number(valorLimite) <= 0)
      ? null
      : Number(valorLimite);

    this.http.put(`/api/orcamentos/categorias/${item.categoriaId}`, {
      limiteMensal: limiteNormalizado,
      ignorarAlertasDesvio: Boolean(this.ignorarEdicao[item.categoriaId])
    }).subscribe({
      next: () => {
        this.mensagem.set(`Orçamento de "${item.nome}" guardado.`);
        this.gravandoId.set(null);
        this.carregar();
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Erro ao guardar orçamento.');
        this.gravandoId.set(null);
      }
    });
  }

  larguraBarra(pct: number): string {
    return `${Math.min(100, Math.max(0, pct))}%`;
  }

  larguraRelativa(valor: number, max: number): string {
    if (!max || max <= 0) return '0%';
    return `${Math.min(100, Math.max(0, (Number(valor) / Number(max)) * 100))}%`;
  }
}
