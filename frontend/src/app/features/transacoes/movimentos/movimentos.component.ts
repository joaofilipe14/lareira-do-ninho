import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule, DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { SidebarComponent } from '../../../shared/components/sidebar/sidebar.component';
import { AuthService } from '../../../core/auth/auth.service';
import { ContaItem } from '../../contas/contas.component';
import { OrcamentoCategoria } from '../../orcamentos/orcamentos.component';

export interface TransacaoItem {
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

interface ParcelaMovimentoForm {
  categoriaId: number | null;
  valor: number;
  descricao: string;
  etiquetas: string;
}

@Component({
  selector: 'app-movimentos',
  standalone: true,
  imports: [CommonModule, FormsModule, DecimalPipe, DatePipe, SidebarComponent],
  templateUrl: './movimentos.component.html',
  styleUrl: './movimentos.component.scss'
})
export class MovimentosComponent implements OnInit {
  auth = inject(AuthService);
  private http = inject(HttpClient);

  movimentos = signal<TransacaoItem[]>([]);
  contas = signal<ContaItem[]>([]);
  categorias = signal<OrcamentoCategoria[]>([]);
  loading = signal(true);
  erro = signal<string | null>(null);
  mensagem = signal<string | null>(null);

  aAtualizarCategoriaId = signal<number | null>(null);

  // Estado para dividir um movimento existente
  transacaoEmDivisao = signal<TransacaoItem | null>(null);
  parcelasEdicao: ParcelaMovimentoForm[] = [];
  aDividir = signal(false);

  diferencaDivisao = computed(() => {
    const orig = this.transacaoEmDivisao();
    if (!orig) return 0;
    const soma = this.parcelasEdicao.reduce((acc, p) => acc + Number(p.valor || 0), 0);
    return Number((Number(orig.valor) - soma).toFixed(2));
  });

  // Gráfico reativo aos filtros ativos em Movimentos
  resumoFluxo = computed(() => {
    let entradas = 0;
    let saidas = 0;
    let transferencias = 0;

    for (const t of this.movimentos()) {
      const tipo = (t.tipoMovimento || '').toUpperCase();
      const val = Number(t.valor || 0);

      if (tipo === 'RECEITA') {
        entradas += Math.abs(val);
      } else if (tipo === 'TRANSFERENCIA') {
        transferencias += Math.abs(val);
      } else {
        saidas += Math.abs(val);
      }
    }

    const balanco = Number((entradas - saidas).toFixed(2));
    const maxEscala = Math.max(entradas, saidas, transferencias, 1);
    const totalEntradasSaidas = entradas + saidas;
    const pctEntradas = totalEntradasSaidas > 0 ? Number(((entradas / totalEntradasSaidas) * 100).toFixed(1)) : 0;
    const pctSaidas = totalEntradasSaidas > 0 ? Number(((saidas / totalEntradasSaidas) * 100).toFixed(1)) : 0;

    return {
      entradas,
      saidas,
      transferencias,
      balanco,
      maxEscala,
      pctEntradas,
      pctSaidas
    };
  });

  pesquisa = '';
  contaIdFiltro: number | null = null;
  categoriaIdFiltro: number | null = null;
  tipoFiltro = 'TODOS';
  anoFiltro: number | null = 2026;
  mesFiltro: number | null = null;

  meses = [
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

  anos = [2024, 2025, 2026, 2027];

  ngOnInit() {
    this.carregarApoios();
    this.carregarMovimentos();
  }

  larguraFluxo(valor: number, max: number): string {
    if (!max || max <= 0) return '0%';
    return `${Math.min(100, Math.max(0, (Number(valor) / Number(max)) * 100))}%`;
  }

  private carregarApoios() {
    this.http.get<ContaItem[]>('/api/contas').subscribe({
      next: (lista) => this.contas.set(lista ?? [])
    });
    this.http.get<OrcamentoCategoria[]>('/api/orcamentos/mes-atual').subscribe({
      next: (lista) => this.categorias.set(lista ?? [])
    });
  }

  carregarMovimentos() {
    this.loading.set(true);
    this.erro.set(null);

    let params = new HttpParams();
    if (this.anoFiltro !== null) params = params.set('ano', String(this.anoFiltro));
    if (this.mesFiltro !== null) params = params.set('mes', String(this.mesFiltro));
    if (this.contaIdFiltro !== null) params = params.set('contaId', String(this.contaIdFiltro));
    if (this.categoriaIdFiltro !== null) params = params.set('categoriaId', String(this.categoriaIdFiltro));
    if (this.tipoFiltro && this.tipoFiltro !== 'TODOS') params = params.set('tipoMovimento', this.tipoFiltro);
    if (this.pesquisa.trim()) params = params.set('pesquisa', this.pesquisa.trim());

    this.http.get<TransacaoItem[]>('/api/transacoes', { params }).subscribe({
      next: (lista) => {
        this.movimentos.set(lista ?? []);
        this.loading.set(false);
      },
      error: () => {
        this.erro.set('Não foi possível carregar os movimentos.');
        this.loading.set(false);
      }
    });
  }

  limparFiltros() {
    this.pesquisa = '';
    this.contaIdFiltro = null;
    this.categoriaIdFiltro = null;
    this.tipoFiltro = 'TODOS';
    this.anoFiltro = 2026;
    this.mesFiltro = null;
    this.carregarMovimentos();
  }

  onAlterarCategoria(item: TransacaoItem, novaCategoriaId: number | null) {
    if (!novaCategoriaId || novaCategoriaId === item.categoriaId) return;

    this.aAtualizarCategoriaId.set(item.id);
    this.erro.set(null);
    this.mensagem.set(null);

    this.http.patch<TransacaoItem>(`/api/transacoes/${item.id}/categoria`, {
      categoriaId: novaCategoriaId,
      etiquetas: item.etiquetas
    }).subscribe({
      next: (atualizada) => {
        this.movimentos.update(lista => lista.map(m => m.id === atualizada.id ? atualizada : m));
        this.mensagem.set(`Categoria de "${atualizada.descricao}" atualizada para ${atualizada.categoriaNome}.`);
        this.aAtualizarCategoriaId.set(null);
      },
      error: (err) => {
        this.erro.set(err.error?.message || 'Não foi possível alterar a categoria.');
        this.aAtualizarCategoriaId.set(null);
      }
    });
  }

  abrirDivisao(item: TransacaoItem) {
    this.mensagem.set(null);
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
    this.mensagem.set(null);

    const payload = {
      parcelas: this.parcelasEdicao.map(p => ({
        categoriaId: p.categoriaId,
        valor: Number(p.valor),
        descricao: p.descricao?.trim() || null,
        etiquetas: p.etiquetas?.trim() || null
      }))
    };

    this.http.post<TransacaoItem[]>(`/api/transacoes/${orig.id}/dividir`, payload).subscribe({
      next: (novasParcelas) => {
        const atual = this.movimentos();
        const idx = atual.findIndex(t => t.id === orig.id);
        if (idx !== -1) {
          const copia = [...atual];
          copia.splice(idx, 1, ...(novasParcelas ?? []));
          this.movimentos.set(copia);
        }
        this.mensagem.set(`"${orig.descricao}" dividido em ${novasParcelas.length} parcelas.`);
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
