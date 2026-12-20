import { Component } from '@angular/core';
import { Parallax } from '../../shared/parallax/parallax';

/**
 * El fondo de todas las vistas, tienda y panel: una malla de grises y, encima,
 * el hexágono del logo muy grande, como un plano apenas más oscuro. Cada capa se mueve
 * a su velocidad al desplazar. Va fijo detrás de todo y es puro adorno, así que no existe para el
 * lector de pantalla ni recibe clics.
 *
 * El `ciclo` es la altura del mosaico de la imagen (ver fondo.css).
 */
@Component({
  selector: 'app-fondo',
  imports: [Parallax],
  host: { 'aria-hidden': 'true' },
  template: `
    <div class="malla" [appParallax]="-0.05" [tope]="420"></div>
    <div class="planos" [appParallax]="-0.16" [ciclo]="1400"></div>
  `,
  styleUrl: './fondo.css',
})
export class Fondo {}
