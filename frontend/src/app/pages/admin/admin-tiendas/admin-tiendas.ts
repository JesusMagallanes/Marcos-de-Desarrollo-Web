import { Component, OnDestroy, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ErrorApi, EstadoPeticion, TiendaAfiliadaService, TiendaSupervisada } from '../../../core';
import { Cargando } from '../../../shared/cargando/cargando';
import { LogoTienda } from '../../../shared/logo-tienda/logo-tienda';

/** La tienda madre vigila a las afiliadas: cuánto venden, qué falta revisar y cuál se retira. */
@Component({
  selector: 'app-admin-tiendas',
  imports: [RouterLink, Cargando, LogoTienda],
  templateUrl: './admin-tiendas.html',
  styleUrl: '../admin-tabla.css',
})
export class AdminTiendas implements OnDestroy {
  private servicio = inject(TiendaAfiliadaService);

  protected estado = new EstadoPeticion(5000);
  protected tiendas = signal<TiendaSupervisada[]>([]);
  protected trabajando = signal(false);

  /** La tienda que se va a suspender, con el motivo a medio escribir. */
  protected suspendiendo = signal<TiendaSupervisada | null>(null);
  protected motivo = signal('');
  protected errorMotivo = signal('');

  constructor() {
    this.estado.iniciar();
    this.servicio.supervisar().subscribe({
      next: (t) => {
        this.tiendas.set(t);
        this.estado.exito();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  ngOnDestroy(): void {
    this.estado.destruir();
  }

  protected pedirMotivo(tienda: TiendaSupervisada): void {
    this.motivo.set('');
    this.errorMotivo.set('');
    this.suspendiendo.set(tienda);
  }

  protected suspender(tienda: TiendaSupervisada): void {
    const motivo = this.motivo().trim();
    if (motivo.length < 10) {
      this.errorMotivo.set('Explica el motivo en al menos 10 letras: el vendedor lo va a leer.');
      return;
    }
    this.aplicar(this.servicio.suspender(tienda.id, motivo), `${tienda.nombre} ya no se ve en la web.`);
  }

  protected reactivar(tienda: TiendaSupervisada): void {
    this.aplicar(this.servicio.reactivar(tienda.id), `${tienda.nombre} vuelve a estar a la venta.`);
  }

  private aplicar(peticion: Observable<TiendaSupervisada>, aviso: string): void {
    this.trabajando.set(true);
    this.estado.limpiarError();
    peticion.subscribe({
      next: (nueva) => {
        this.tiendas.update((lista) => lista.map((t) => (t.id === nueva.id ? nueva : t)));
        this.suspendiendo.set(null);
        this.trabajando.set(false);
        this.estado.mostrarAviso(aviso);
      },
      error: (e: ErrorApi) => {
        this.suspendiendo.set(null);
        this.trabajando.set(false);
        this.estado.fallo(e);
      },
    });
  }
}
