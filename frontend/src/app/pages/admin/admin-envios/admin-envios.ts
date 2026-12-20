import { Component, computed, inject, signal } from '@angular/core';
import { Envio, EnvioService, ErrorApi, EstadoPeticion } from '../../../core';
import { Cargando } from '../../../shared/cargando/cargando';
import { CambioDeEnvio, TableroEnvios } from '../../../shared/envios/tablero-envios';

/** Los envíos de todas las tiendas: uno por tienda y pedido. */
@Component({
  selector: 'app-admin-envios',
  imports: [Cargando, TableroEnvios],
  templateUrl: './admin-envios.html',
  styleUrls: ['../admin-tabla.css'],
})
export class AdminEnvios {
  private servicio = inject(EnvioService);

  protected estado = new EstadoPeticion(8000);
  protected envios = signal<Envio[]>([]);
  /** Nombre de la tienda elegida; vacío, todas. */
  protected tienda = signal('');
  protected tiendas = computed(() => [...new Set(this.envios().map((e) => e.tienda))].sort());
  protected visibles = computed(() =>
    this.envios().filter((e) => !this.tienda() || e.tienda === this.tienda()),
  );

  constructor() {
    this.estado.iniciar();
    this.servicio.listar().subscribe({
      next: (envios) => {
        this.envios.set(envios);
        this.estado.exito();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  protected cambiar({ envio, estado }: CambioDeEnvio): void {
    this.estado.limpiarError();
    this.servicio.cambiarEstado(envio.id, estado).subscribe({
      next: (nuevo) => {
        this.envios.update((lista) => lista.map((e) => (e.id === nuevo.id ? nuevo : e)));
        this.estado.mostrarAviso(this.aviso(nuevo));
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  private aviso(e: Envio): string {
    const quien = `El envío de ${e.tienda} del pedido ${e.numeroPedido}`;
    if (e.estadoEnvio !== 'CANCELADO') {
      return `${quien} está ${e.estadoEnvio === 'ENTREGADO' ? 'entregado' : 'en camino'}.`;
    }
    const devolver = e.contraEntrega
      ? ''
      : ` Devuelve S/ ${(e.subtotal + e.costoEnvio).toFixed(2)} al cliente: no se hace solo.`;
    return `${quien} se canceló y sus unidades vuelven a la venta.${devolver}`;
  }
}
