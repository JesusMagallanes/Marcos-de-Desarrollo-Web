import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, input, output, signal } from '@angular/core';
import {
  Envio,
  EstadoEnvio,
  accionSiguienteEnvio,
  destinoCompleto,
  esEstadoFinalEnvio,
  siguienteEstadoEnvio,
} from '../../core';

export interface CambioDeEnvio {
  envio: Envio;
  estado: EstadoEnvio;
}

/**
 * Los envíos por estado, con el botón del paso que toca.
 *
 * Lo usan el panel, con los de todas las tiendas, y cada vendedor, con los suyos.
 */
@Component({
  selector: 'app-tablero-envios',
  imports: [CurrencyPipe, DatePipe],
  templateUrl: './tablero-envios.html',
  styleUrl: './tablero-envios.css',
})
export class TableroEnvios {
  readonly envios = input.required<Envio[]>();
  /** Solo la tienda madre cancela: es quien devuelve el dinero. */
  readonly puedeCancelar = input(false);
  readonly mostrarTienda = input(false);
  readonly cambiar = output<CambioDeEnvio>();

  protected readonly pestanas: { clave: EstadoEnvio; etiqueta: string; icono: string }[] = [
    { clave: 'PENDIENTE', etiqueta: 'Por enviar', icono: 'fa-box' },
    { clave: 'EN_TRANSITO', etiqueta: 'En camino', icono: 'fa-truck' },
    { clave: 'ENTREGADO', etiqueta: 'Entregados', icono: 'fa-circle-check' },
    { clave: 'CANCELADO', etiqueta: 'Cancelados', icono: 'fa-ban' },
  ];
  protected pestana = signal<EstadoEnvio>('PENDIENTE');
  protected visibles = computed(() =>
    this.envios().filter((e) => e.estadoEnvio === this.pestana()),
  );
  /** El envío que se está a punto de cancelar. */
  protected confirmando = signal<number | null>(null);

  protected readonly accion = accionSiguienteEnvio;
  protected readonly destino = destinoCompleto;
  protected readonly terminado = esEstadoFinalEnvio;

  protected contar(estado: EstadoEnvio): number {
    return this.envios().filter((e) => e.estadoEnvio === estado).length;
  }

  protected avanzar(envio: Envio): void {
    const estado = siguienteEstadoEnvio(envio.estadoEnvio);
    if (estado) this.cambiar.emit({ envio, estado });
  }

  protected cancelar(envio: Envio): void {
    this.confirmando.set(null);
    this.cambiar.emit({ envio, estado: 'CANCELADO' });
  }
}
