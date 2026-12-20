import { DOCUMENT, Injectable, inject } from '@angular/core';

/**
 * Un solo oyente de scroll para todas las capas con parallax.
 *
 * Cada capa con su propio `addEventListener` serían diez lecturas de `scrollY`
 * por evento. Aquí hay una por fotograma y se reparte.
 *
 * Quien pide menos movimiento en su sistema no tiene parallax: las capas se
 * quedan donde las puso el CSS, que es una composición válida por sí sola.
 */
@Injectable({ providedIn: 'root' })
export class DesplazamientoService {
  private readonly ventana = inject(DOCUMENT).defaultView;
  private readonly oyentes = new Set<(y: number) => void>();
  private pendiente = false;

  /** Llama a `oyente` ahora y en cada fotograma con scroll. Devuelve cómo dejar de oír. */
  escuchar(oyente: (y: number) => void): () => void {
    const ventana = this.ventana;
    if (!ventana || ventana.matchMedia?.('(prefers-reduced-motion: reduce)').matches) {
      return () => undefined;
    }
    if (this.oyentes.size === 0) {
      ventana.addEventListener('scroll', this.alDesplazar, { passive: true });
    }
    this.oyentes.add(oyente);
    oyente(ventana.scrollY);

    return () => {
      this.oyentes.delete(oyente);
      if (this.oyentes.size === 0) {
        ventana.removeEventListener('scroll', this.alDesplazar);
      }
    };
  }

  private readonly alDesplazar = (): void => {
    if (this.pendiente) {
      return;
    }
    this.pendiente = true;
    this.ventana?.requestAnimationFrame(() => {
      this.pendiente = false;
      const y = this.ventana?.scrollY ?? 0;
      this.oyentes.forEach((oyente) => oyente(y));
    });
  };
}
