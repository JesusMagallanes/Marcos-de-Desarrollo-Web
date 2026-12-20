import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ErrorApi, TiendaAfiliada, TiendaAfiliadaService } from '../../core';
import { Cargando } from '../../shared/cargando/cargando';
import { LogoTienda } from '../../shared/logo-tienda/logo-tienda';
import { PortadaVista } from '../../shared/portada-vista/portada-vista';

/** El directorio de tiendas afiliadas. El servidor solo manda las que ya venden algo. */
@Component({
  selector: 'app-tiendas',
  imports: [RouterLink, Cargando, LogoTienda, PortadaVista],
  template: `
    <div class="container py-4">
      <app-portada-vista titulo="Tiendas en SmartZone"
        texto="Vendedores que aprobamos uno por uno. También revisamos cada producto antes de que salga a la venta." />

      @if (error()) {
        <div class="alert alert-danger" role="alert">{{ error() }}</div>
      }

      <ul class="lista">
        @for (t of tiendas(); track t.slug) {
          <li>
            <a [routerLink]="['/tienda', t.slug]">
              <app-logo-tienda [nombre]="t.nombre" [logo]="t.logoUrl" />
              <span class="texto">
                <strong>{{ t.nombre }}</strong>
                @if (t.descripcion) {
                  <span class="descripcion">{{ t.descripcion }}</span>
                }
                <span class="conteo">{{ t.totalProductos }} {{ t.totalProductos === 1 ? 'producto' : 'productos' }}</span>
              </span>
            </a>
          </li>
        }
      </ul>

      @if (cargando()) {
        <app-cargando />
      } @else if (hayMas()) {
        <div class="text-center mt-4">
          <button type="button" class="btn btn-outline-secondary" (click)="cargar()">Ver más tiendas</button>
        </div>
      } @else if (!tiendas().length && !error()) {
        <p>Todavía no hay tiendas con productos a la venta.</p>
        <a class="btn btn-success" routerLink="/vender">Abrir mi tienda</a>
      }
    </div>
  `,
  styleUrl: './tiendas.css',
})
export class Tiendas {
  private servicio = inject(TiendaAfiliadaService);

  protected tiendas = signal<TiendaAfiliada[]>([]);
  protected cargando = signal(false);
  protected hayMas = signal(false);
  protected error = signal('');
  private siguiente = 0;

  constructor() {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.error.set('');
    this.servicio.listar(this.siguiente).subscribe({
      next: (p) => {
        this.tiendas.update((t) => [...t, ...p.content]);
        this.siguiente = p.number + 1;
        this.hayMas.set(this.siguiente < p.totalPages);
        this.cargando.set(false);
      },
      error: (e: ErrorApi) => {
        this.error.set(e.mensaje);
        this.cargando.set(false);
      },
    });
  }
}
