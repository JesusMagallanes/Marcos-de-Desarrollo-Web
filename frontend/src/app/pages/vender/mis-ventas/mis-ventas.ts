import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Envio, EnvioService, ErrorApi, EstadoPeticion } from '../../../core';
import { Cargando } from '../../../shared/cargando/cargando';
import { CambioDeEnvio, TableroEnvios } from '../../../shared/envios/tablero-envios';

/** Lo que un vendedor tiene que enviar: su parte de cada pedido. */
@Component({
  selector: 'app-mis-ventas',
  imports: [RouterLink, Cargando, TableroEnvios],
  templateUrl: './mis-ventas.html',
})
export class MisVentas {
  private servicio = inject(EnvioService);

  protected estado = new EstadoPeticion(5000);
  protected ventas = signal<Envio[]>([]);

  constructor() {
    this.estado.iniciar();
    this.servicio.ventas().subscribe({
      next: (ventas) => {
        this.ventas.set(ventas);
        this.estado.exito();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  protected cambiar({ envio, estado }: CambioDeEnvio): void {
    this.estado.limpiarError();
    this.servicio.cambiarMiVenta(envio.id, estado).subscribe({
      next: (nuevo) => {
        this.ventas.update((lista) => lista.map((v) => (v.id === nuevo.id ? nuevo : v)));
        this.estado.mostrarAviso(
          `${nuevo.numeroPedido} está ${nuevo.estadoEnvio === 'ENTREGADO' ? 'entregado' : 'en camino'}. ` +
            'El cliente ya lo ve en sus compras.',
        );
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }
}
