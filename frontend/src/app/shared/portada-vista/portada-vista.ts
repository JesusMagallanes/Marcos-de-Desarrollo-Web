import { Component, input } from '@angular/core';
import { Parallax } from '../parallax/parallax';

/**
 * La cabecera de las vistas de la tienda: título, una frase y, si la vista tiene
 * una, su foto a la derecha en parallax. Sin foto queda el título solo, sin caja.
 *
 * Lo que se ponga dentro (`<app-portada-vista>…`) sale debajo del texto; por
 * ejemplo, cuántos productos hay en la categoría.
 */
@Component({
  selector: 'app-portada-vista',
  imports: [Parallax],
  host: { '[class.con-foto]': '!!foto()' },
  template: `
    <div class="texto">
      <h1>{{ titulo() }}</h1>
      @if (texto()) {
        <p>{{ texto() }}</p>
      }
      <ng-content />
    </div>
    @if (foto(); as src) {
      <div class="foto" aria-hidden="true">
        <div class="foto__capa" [appParallax]="0.22" [tope]="80"><img [src]="src" alt="" /></div>
      </div>
    }
  `,
  styleUrl: './portada-vista.css',
})
export class PortadaVista {
  readonly titulo = input.required<string>();
  readonly texto = input<string | null>();
  readonly foto = input<string | null>();
}
