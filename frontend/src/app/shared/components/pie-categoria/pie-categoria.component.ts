import { Component, computed, input } from '@angular/core';
import { CommonModule, DecimalPipe } from '@angular/common';

export interface FatiaCategoria {
  categoriaId: number;
  nome: string;
  corHex: string;
  valor: number;
  percentagem: number;
}

interface FatiaRenderizada extends FatiaCategoria {
  pathD: string;
}

@Component({
  selector: 'app-pie-categoria',
  standalone: true,
  imports: [CommonModule, DecimalPipe],
  templateUrl: './pie-categoria.component.html',
  styleUrl: './pie-categoria.component.scss'
})
export class PieCategoriaComponent {
  itens = input<FatiaCategoria[]>([]);
  total = input<number>(0);

  private readonly raio = 70;
  private readonly cx = 90;
  private readonly cy = 90;

  fatias = computed<FatiaRenderizada[]>(() => {
    const lista = this.itens() ?? [];
    const soma = lista.reduce((acc, item) => acc + Number(item.valor || 0), 0);
    if (soma <= 0) return [];

    let anguloAtual = -90; // começa no topo (12h)
    return lista
      .filter((item) => Number(item.valor) > 0)
      .map((item) => {
        const valorNum = Number(item.valor);
        const frac = valorNum / soma;
        const deltaAngulo = frac >= 0.9999 ? 359.99 : frac * 360;
        const anguloFim = anguloAtual + deltaAngulo;

        const inicioRad = (anguloAtual * Math.PI) / 180;
        const fimRad = (anguloFim * Math.PI) / 180;

        const x1 = this.cx + this.raio * Math.cos(inicioRad);
        const y1 = this.cy + this.raio * Math.sin(inicioRad);
        const x2 = this.cx + this.raio * Math.cos(fimRad);
        const y2 = this.cy + this.raio * Math.sin(fimRad);

        const largeArc = deltaAngulo > 180 ? 1 : 0;
        const pathD = [
          `M ${this.cx} ${this.cy}`,
          `L ${x1.toFixed(2)} ${y1.toFixed(2)}`,
          `A ${this.raio} ${this.raio} 0 ${largeArc} 1 ${x2.toFixed(2)} ${y2.toFixed(2)}`,
          'Z'
        ].join(' ');

        anguloAtual = anguloFim;
        return {
          ...item,
          valor: valorNum,
          pathD
        };
      });
  });
}
