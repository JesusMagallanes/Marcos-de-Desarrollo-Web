import { DestroyRef, Directive, ElementRef, OnInit, inject, input } from '@angular/core';
import { DesplazamientoService } from './desplazamiento.service';

/**
 * Mueve una capa a otra velocidad que el scroll.
 *
 * `[appParallax]="0.2"` la retrasa un 20 % respecto a la página, o sea, la aleja;
 * un valor negativo la adelanta y la acerca. Solo toca `transform`, así que no
 * provoca recálculo de la página.
 *
 * En las capas fijas del fondo hace falta un límite o acabarían saliéndose:
 * `ciclo` para un mosaico que se repite cada tantos píxeles (vuelve a empezar sin
 * que se note) y `tope` para una capa que no se repite.
 */
@Directive({ selector: '[appParallax]', host: { style: 'will-change: transform' } })
export class Parallax implements OnInit {
  readonly appParallax = input.required<number>();
  readonly ciclo = input<number>();
  readonly tope = input<number>();

  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly desplazamiento = inject(DesplazamientoService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.destroyRef.onDestroy(this.desplazamiento.escuchar((y) => this.mover(y)));
  }

  private mover(y: number): void {
    const ciclo = this.ciclo();
    const tope = this.tope();
    let distancia = y * this.appParallax();
    if (ciclo) {
      distancia %= ciclo;
    }
    if (tope) {
      distancia = Math.max(-tope, Math.min(tope, distancia));
    }
    this.elemento.style.transform = `translate3d(0, ${distancia.toFixed(1)}px, 0)`;
  }
}
