import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';
import { SidebarComponent } from '../../shared/components/sidebar/sidebar.component';
import { PieCategoriaComponent, FatiaCategoria } from '../../shared/components/pie-categoria/pie-categoria.component';

export interface DashboardResumo {
  saldoTotal: number;
  receitasMes: number;
  despesasMes: number;
  poupancaEstimada: number;
  disponivelDiario: number;
  diasRestantesMes: number;
  contas: { id: number; nome: string; banco: string; tipo: string; saldo: number; eConjunta: boolean; donoNome: string }[];
  ultimasTransacoes: { id: number; descricao: string; valor: number; tipo: string; data: string; categoria: string; categoriaCor: string; contaNome: string }[];
}

export interface GastoCategoriaGrafico {
  ano: number;
  mes: number | null;
  total: number;
  categorias: FatiaCategoria[];
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, DecimalPipe, FormsModule, SidebarComponent, PieCategoriaComponent],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss'
})
export class DashboardComponent implements OnInit {
  auth = inject(AuthService);
  private http = inject(HttpClient);

  resumo = signal<DashboardResumo | null>(null);
  loading = signal(true);
  erro = signal<string | null>(null);

  mesesOpcoes = [
    { valor: 1, nome: 'Janeiro' },
    { valor: 2, nome: 'Fevereiro' },
    { valor: 3, nome: 'Março' },
    { valor: 4, nome: 'Abril' },
    { valor: 5, nome: 'Maio' },
    { valor: 6, nome: 'Junho' },
    { valor: 7, nome: 'Julho' },
    { valor: 8, nome: 'Agosto' },
    { valor: 9, nome: 'Setembro' },
    { valor: 10, nome: 'Outubro' },
    { valor: 11, nome: 'Novembro' },
    { valor: 12, nome: 'Dezembro' }
  ];

  anosOpcoes = [2024, 2025, 2026, 2027];

  anoMesGrafico = signal<number>(2026);
  mesGrafico = signal<number>(12);
  anoGrafico = signal<number>(2026);

  graficoMes = signal<GastoCategoriaGrafico | null>(null);
  graficoAno = signal<GastoCategoriaGrafico | null>(null);

  ngOnInit() {
    this.carregarDados();
  }

  carregarDados() {
    this.loading.set(true);
    this.http.get<DashboardResumo>('/api/dashboard/resumo').subscribe({
      next: (dados) => {
        this.resumo.set(dados);
        this.loading.set(false);
      },
      error: (err) => {
        this.erro.set('Não foi possível carregar os dados do dashboard.');
        this.loading.set(false);
      }
    });
  }

  carregarGraficoMes() {
    this.http.get<GastoCategoriaGrafico>('/api/dashboard/gastos-categoria', {
      params: { ano: this.anoMesGrafico(), mes: this.mesGrafico() }
    }).subscribe({
      next: (res) => this.graficoMes.set(res)
    });
  }

  carregarGraficoAno() {
    this.http.get<GastoCategoriaGrafico>('/api/dashboard/gastos-categoria', {
      params: { ano: this.anoGrafico() }
    }).subscribe({
      next: (res) => this.graficoAno.set(res)
    });
  }
}
