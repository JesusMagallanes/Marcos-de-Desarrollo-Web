import { Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { BloqueCategoria, EnvioService, TiendaService, iconoCategoria } from '../../../core';
import { Parallax } from '../../../shared/parallax/parallax';

/** Cuántas categorías abren el bento: la primera ocupa el hueco grande. */
export const CATEGORIAS_EN_PORTADA = 4;

/** Los bloques de más a menos productos: el mismo orden en el bento y en el resto del Home. */
export function porSurtido(bloques: BloqueCategoria[]): BloqueCategoria[] {
  return [...bloques].sort((a, b) => b.categoria.totalProductos - a.categoria.totalProductos);
}

/** Lo primero que se ve de la tienda: la foto con parallax y el bento de seis tarjetas. */
@Component({
  selector: 'app-portada',
  imports: [RouterLink, Parallax],
  templateUrl: './portada.html',
  styleUrl: './portada.css',
})
export class Portada {
  /** Las categorías con productos, tal como las manda el servidor. */
  readonly bloques = input.required<BloqueCategoria[]>();

  protected readonly tienda = inject(TiendaService).datos;
  protected readonly tarifa = toSignal(
    inject(EnvioService)
      .tarifa()
      .pipe(catchError(() => of(null))),
    { initialValue: null },
  );

  protected readonly iconoCategoria = iconoCategoria;
  private readonly ordenados = computed(() => porSurtido(this.bloques()));

  protected readonly fichas = computed(() =>
    this.ordenados()
      .slice(0, CATEGORIAS_EN_PORTADA)
      .map((b) => b.categoria),
  );

  /** Dos productos con foto de la misma categoría: comparar un ratón con una silla no dice nada. */
  protected readonly duelo = computed(() => {
    for (const bloque of this.ordenados()) {
      const conFoto = bloque.productos.filter((p) => p.imageUrl);
      if (conFoto.length >= 2) {
        return conFoto.slice(0, 2);
      }
    }
    return [];
  });
  protected readonly idsDuelo = computed(() =>
    this.duelo()
      .map((p) => p.id)
      .join(','),
  );

  /** Baja hasta una sección, con animación solo si el sistema no pide lo contrario. */
  protected irA(seccion: HTMLElement): void {
    const quieto = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    seccion.scrollIntoView({ behavior: quieto ? 'auto' : 'smooth', block: 'start' });
  }
}
