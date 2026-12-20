import { Component, computed, input } from '@angular/core';

/** El logo de una tienda afiliada o, si no ha subido uno, su inicial. */
@Component({
  selector: 'app-logo-tienda',
  host: { 'aria-hidden': 'true' },
  template: `
    @if (logo(); as src) {
      <img [src]="src" alt="" />
    } @else {
      {{ inicial() }}
    }
  `,
  styles: `
    :host {
      display: inline-grid;
      flex: none;
      place-items: center;
      align-self: flex-start;
      width: var(--lado, 64px);
      aspect-ratio: 1;
      overflow: hidden;
      border: 1px solid var(--sz-borde);
      border-radius: 12px;
      background: var(--sz-superficie);
      color: var(--sz-verde);
      font-size: calc(var(--lado, 64px) * 0.45);
      font-weight: 700;
      line-height: 1;
    }
    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  `,
})
export class LogoTienda {
  readonly nombre = input.required<string>();
  readonly logo = input<string | null>();
  protected readonly inicial = computed(() => this.nombre().trim().charAt(0).toUpperCase());
}
