import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth/auth.service';
import { SidebarComponent } from '../../shared/components/sidebar/sidebar.component';

export interface ContaItem {
  id: number;
  nome: string;
  banco: string;
  tipo: string;
  origem: string;
  eConjunta: boolean;
  donoNome: string;
  saldoAtual: number;
  dataSaldoManual: string | null;
  visibilidade: string;
  visivelApos: string | null;
}

@Component({
  selector: 'app-contas',
  standalone: true,
  imports: [CommonModule, FormsModule, DecimalPipe, DatePipe, SidebarComponent],
  templateUrl: './contas.component.html',
  styleUrl: './contas.component.scss'
})
export class ContasComponent implements OnInit {
  auth = inject(AuthService);
  private http = inject(HttpClient);

  contas = signal<ContaItem[]>([]);
  loading = signal(true);
  mensagem = signal<string | null>(null);
  erro = signal<string | null>(null);

  // Formulário nova conta manual
  nome = '';
  banco = 'AFORRO';
  tipo = 'AFORRO';
  eConjunta = true;
  saldoInicial = 0;
  dataSaldo = new Date().toISOString().substring(0, 10);
  visibilidade = 'PARTILHADO';
  visivelApos: string | null = null;

  // Edição rápida de saldo por contaId
  saldosEdicao: Record<number, number> = {};
  datasEdicao: Record<number, string> = {};
  gravandoId = signal<number | null>(null);

  ngOnInit() {
    this.carregarContas();
  }

  carregarContas() {
    this.loading.set(true);
    this.erro.set(null);

    this.http.get<ContaItem[]>('/api/contas').subscribe({
      next: (lista) => {
        this.contas.set(lista);
        const hoje = new Date().toISOString().substring(0, 10);
        for (const c of lista) {
          this.saldosEdicao[c.id] = c.saldoAtual;
          this.datasEdicao[c.id] = c.dataSaldoManual ? c.dataSaldoManual.substring(0, 10) : hoje;
        }
        this.loading.set(false);
      },
      error: () => {
        this.erro.set('Erro ao carregar as contas.');
        this.loading.set(false);
      }
    });
  }

  criarContaManual() {
    if (!this.nome.trim()) return;
    this.mensagem.set(null);
    this.erro.set(null);

    this.http.post<ContaItem>('/api/contas', {
      nome: this.nome.trim(),
      banco: this.banco,
      tipo: this.tipo,
      origem: 'MANUAL',
      eConjunta: this.eConjunta,
      saldoInicial: this.saldoInicial,
      dataSaldo: this.dataSaldo,
      visibilidade: this.visibilidade,
      visivelApos: this.visibilidade === 'OCULTA_ATE_DATA' ? this.visivelApos : null
    }).subscribe({
      next: (criada) => {
        this.mensagem.set(`Conta "${criada.nome}" criada.`);
        this.nome = '';
        this.saldoInicial = 0;
        this.visivelApos = null;
        this.carregarContas();
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Erro ao criar conta manual.');
      }
    });
  }

  guardarSaldo(conta: ContaItem) {
    const novoSaldo = this.saldosEdicao[conta.id];
    if (novoSaldo === undefined || novoSaldo === null || Number.isNaN(Number(novoSaldo))) return;

    this.gravandoId.set(conta.id);
    this.mensagem.set(null);
    this.erro.set(null);

    this.http.patch<ContaItem>(`/api/contas/${conta.id}/saldo`, {
      novoSaldo: Number(novoSaldo),
      dataSaldo: this.datasEdicao[conta.id],
      registarAjusteComoTransferencia: false
    }).subscribe({
      next: (atualizada) => {
        this.mensagem.set(`Saldo de "${atualizada.nome}" atualizado.`);
        this.gravandoId.set(null);
        this.carregarContas();
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Erro ao atualizar saldo.');
        this.gravandoId.set(null);
      }
    });
  }
}
