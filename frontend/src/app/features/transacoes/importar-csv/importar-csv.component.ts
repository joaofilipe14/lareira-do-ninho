import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule, DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { DashboardResumo } from '../../dashboard/dashboard.component';
import { SidebarComponent } from '../../../shared/components/sidebar/sidebar.component';
import { OrcamentoCategoria } from '../../orcamentos/orcamentos.component';

export interface ContaOpcao {
  id: number;
  nome: string;
  banco: string;
  tipo: string;
  saldo: number;
  eConjunta: boolean;
  donoNome: string;
}

export interface TransacaoInserida {
  id: number;
  data: string;
  descricao: string;
  valor: number;
  tipoMovimento: string;
  contaId: number;
  contaNome: string;
  categoriaId: number | null;
  categoriaNome: string;
  categoriaCor: string;
  pagadorNome: string;
  ePartilhado: boolean;
  etiquetas: string | null;
}

interface ResultadoImportacao {
  inseridos: number;
  duplicados: number;
  erros: number;
  saldoAtualConta?: number;
  backupFicheiro?: string | null;
  transacoesInseridas?: TransacaoInserida[];
}

interface ParcelaForm {
  categoriaId: number | null;
  valor: number;
  descricao: string;
  etiquetas: string;
}

@Component({
  selector: 'app-importar-csv',
  standalone: true,
  imports: [CommonModule, FormsModule, DecimalPipe, DatePipe, RouterLink, SidebarComponent],
  templateUrl: './importar-csv.component.html',
  styleUrl: './importar-csv.component.scss'
})
export class ImportarCsvComponent implements OnInit {
  auth = inject(AuthService);
  private http = inject(HttpClient);

  contas = signal<ContaOpcao[]>([]);
  contaId = signal<number | null>(null);
  carregandoContas = signal(true);

  categorias = signal<OrcamentoCategoria[]>([]);
  aAtualizarCategoriaId = signal<number | null>(null);

  ficheiro = signal<File | null>(null);
  loading = signal(false);
  resultado = signal<ResultadoImportacao | null>(null);
  inseridosLista = signal<TransacaoInserida[]>([]);
  erro = signal<string | null>(null);

  // Estado de divisão de movimento no resumo dos inserts
  transacaoEmDivisao = signal<TransacaoInserida | null>(null);
  parcelasEdicao: ParcelaForm[] = [];
  aDividir = signal(false);
  mensagemDivisao = signal<string | null>(null);

  diferencaDivisao = computed(() => {
    const orig = this.transacaoEmDivisao();
    if (!orig) return 0;
    const soma = this.parcelasEdicao.reduce((acc, p) => acc + Number(p.valor || 0), 0);
    return Number((Number(orig.valor) - soma).toFixed(2));
  });

  ngOnInit() {
    this.carregarContas();
    this.carregarCategorias();
  }

  carregarContas() {
    this.carregandoContas.set(true);
    this.http.get<DashboardResumo>('/api/dashboard/resumo').subscribe({
      next: (res) => {
        this.contas.set(res.contas ?? []);
        if (res.contas?.length && this.contaId() === null) {
          this.contaId.set(res.contas[0].id);
        }
        this.carregandoContas.set(false);
      },
      error: () => {
        this.erro.set('Não foi possível carregar as contas do agregado.');
        this.carregandoContas.set(false);
      }
    });
  }

  private carregarCategorias() {
    this.http.get<OrcamentoCategoria[]>('/api/orcamentos/mes-atual').subscribe({
      next: (lista) => this.categorias.set(lista ?? [])
    });
  }

  onContaChange(valor: string) {
    const id = Number(valor);
    this.contaId.set(Number.isNaN(id) ? null : id);
    this.resultado.set(null);
    this.inseridosLista.set([]);
    this.transacaoEmDivisao.set(null);
    this.erro.set(null);
  }

  onFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    this.ficheiro.set(input.files?.[0] ?? null);
    this.resultado.set(null);
    this.inseridosLista.set([]);
    this.transacaoEmDivisao.set(null);
    this.erro.set(null);
  }

  importar() {
    const file = this.ficheiro();
    const id = this.contaId();
    if (!file || id === null) return;

    this.loading.set(true);
    this.erro.set(null);
    this.mensagemDivisao.set(null);
    this.transacaoEmDivisao.set(null);

    const formData = new FormData();
    formData.append('ficheiro', file);
    formData.append('contaId', String(id));

    this.http.post<ResultadoImportacao>('/api/transacoes/importar', formData).subscribe({
      next: (res) => {
        this.resultado.set(res);
        this.inseridosLista.set(res.transacoesInseridas ?? []);
        this.loading.set(false);
        this.carregarContas();
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Erro ao importar CSV.');
        this.loading.set(false);
      }
    });
  }

  onAlterarCategoria(item: TransacaoInserida, novaCategoriaId: number | null) {
    this.alterarCategoriaLinha(item, novaCategoriaId, (atualizada: TransacaoInserida) => {
      this.inseridosLista.update(lista => lista.map(m => m.id === atualizada.id ? atualizada : m));
      this.mensagemDivisao.set(`Categoria de "${atualizada.descricao}" atualizada para ${atualizada.categoriaNome}.`);
    });
  }

  alterarCategoriaLinha(
    item: { id: number; categoriaId: number | null; etiquetas: string | null },
    novaCategoriaId: number | null,
    onSucesso: (atualizada: TransacaoInserida) => void
  ) {
    if (!novaCategoriaId || novaCategoriaId === item.categoriaId) return;

    this.aAtualizarCategoriaId.set(item.id);
    this.erro.set(null);

    this.http.patch<TransacaoInserida>(`/api/transacoes/${item.id}/categoria`, {
      categoriaId: novaCategoriaId,
      etiquetas: item.etiquetas
    }).subscribe({
      next: (atualizada) => {
        onSucesso(atualizada);
        this.aAtualizarCategoriaId.set(null);
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Não foi possível alterar a categoria.');
        this.aAtualizarCategoriaId.set(null);
      }
    });
  }

  abrirDivisao(item: TransacaoInserida) {
    this.mensagemDivisao.set(null);
    this.erro.set(null);
    this.transacaoEmDivisao.set(item);

    const catPadrao = item.categoriaId ?? this.categorias()[0]?.categoriaId ?? null;
    const segundaCat = this.categorias().find(c => c.categoriaId !== catPadrao)?.categoriaId ?? catPadrao;

    this.parcelasEdicao = [
      {
        categoriaId: catPadrao,
        valor: Number(item.valor),
        descricao: item.descricao,
        etiquetas: item.etiquetas ?? ''
      },
      {
        categoriaId: segundaCat,
        valor: 0,
        descricao: item.descricao,
        etiquetas: ''
      }
    ];
  }

  cancelarDivisao() {
    this.transacaoEmDivisao.set(null);
    this.parcelasEdicao = [];
  }

  adicionarParcela() {
    const fallbackCat = this.categorias()[0]?.categoriaId ?? null;
    const origDesc = this.transacaoEmDivisao()?.descricao ?? '';
    this.parcelasEdicao.push({
      categoriaId: fallbackCat,
      valor: 0,
      descricao: origDesc,
      etiquetas: ''
    });
  }

  removerParcela(index: number) {
    if (this.parcelasEdicao.length <= 2) return;
    this.parcelasEdicao.splice(index, 1);
  }

  confirmarDivisao() {
    const orig = this.transacaoEmDivisao();
    if (!orig || this.diferencaDivisao() !== 0) return;

    this.aDividir.set(true);
    this.erro.set(null);
    this.mensagemDivisao.set(null);

    const payload = {
      parcelas: this.parcelasEdicao.map(p => ({
        categoriaId: p.categoriaId,
        valor: Number(p.valor),
        descricao: p.descricao?.trim() || null,
        etiquetas: p.etiquetas?.trim() || null
      }))
    };

    this.http.post<TransacaoInserida[]>(`/api/transacoes/${orig.id}/dividir`, payload).subscribe({
      next: (novasParcelas) => {
        const atual = this.inseridosLista();
        const idx = atual.findIndex(t => t.id === orig.id);
        if (idx !== -1) {
          const copia = [...atual];
          copia.splice(idx, 1, ...(novasParcelas ?? []));
          this.inseridosLista.set(copia);
        }
        this.mensagemDivisao.set(`"${orig.descricao}" dividido em ${novasParcelas.length} parcelas.`);
        this.aDividir.set(false);
        this.cancelarDivisao();
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Não foi possível dividir o movimento.');
        this.aDividir.set(false);
      }
    });
  }

  aoAlterarValorParcela(indexAlterado: number, novoValorRaw: number | string) {
    const orig = this.transacaoEmDivisao();
    if (!orig || this.parcelasEdicao.length < 2) return;

    const novoValor = Number(novoValorRaw ?? 0);
    this.parcelasEdicao[indexAlterado].valor = Number.isNaN(novoValor) ? 0 : novoValor;

    const totalOriginal = Number(orig.valor);
    const ultimoIdx = this.parcelasEdicao.length - 1;

    // Escolhe a parcela de compensação:
    // - se mexeste na última, ajusta a anterior;
    // - caso contrário, ajusta a última parcela.
    const idxCompensar = indexAlterado === ultimoIdx ? ultimoIdx - 1 : ultimoIdx;

    let somaRestantes = 0;
    for (let i = 0; i < this.parcelasEdicao.length; i++) {
      if (i !== idxCompensar) {
        somaRestantes += Number(this.parcelasEdicao[i].valor || 0);
      }
    }

    this.parcelasEdicao[idxCompensar].valor = Number((totalOriginal - somaRestantes).toFixed(2));
  }

  recalcularUltimaParcela() {
    const orig = this.transacaoEmDivisao();
    if (!orig || this.parcelasEdicao.length < 2) return;

    const totalOriginal = Number(orig.valor);
    const ultimoIdx = this.parcelasEdicao.length - 1;
    let somaAnteriores = 0;
    for (let i = 0; i < ultimoIdx; i++) {
      somaAnteriores += Number(this.parcelasEdicao[i].valor || 0);
    }
    this.parcelasEdicao[ultimoIdx].valor = Number((totalOriginal - somaAnteriores).toFixed(2));
  }
}
