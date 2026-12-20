import { ImagenCaida } from '../../../shared/imagen/imagen-caida';
import { Cargando } from '../../../shared/cargando/cargando';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import {
  CLASE_ESTADO_ENVIO,
  CLASE_ESTADO_PEDIDO,
  DetallePedido,
  Envio,
  EnvioService,
  ErrorApi,
  ETIQUETA_ESTADO_ENVIO,
  ETIQUETA_ESTADO_PEDIDO,
  EstadoEnvio,
  EstadoPedido,
  ParteDelPedido,
  Pedido,
  PedidoService,
  destinoCompleto,
  pagaAlRecibir,
} from '../../../core';

/** Lo que llega junto: los productos de una tienda y cómo va su envío. */
interface Paquete {
  parte: ParteDelPedido;
  articulos: DetallePedido[];
  /** `null` mientras el envío no exista todavía o no se haya podido cargar. */
  envio: Envio | null;
}

/** Un pedido con sus envíos, que es como el comprador lo entiende: una compra. */
interface Compra {
  pedido: Pedido;
  paquetes: Paquete[];
  /** Todos los paquetes van al mismo sitio: la dirección se enseña una vez. */
  destino: Envio | null;
  /** Lo que falta pagar en la puerta, paquete a paquete. */
  porPagar: { tienda: string; importe: number }[];
}

function componer(pedido: Pedido, envios: Envio[]): Compra {
  const suyos = envios.filter((e) => e.pedidoId === pedido.id);
  return {
    pedido,
    paquetes: pedido.partes.map((parte) => ({
      parte,
      articulos: pedido.detalles.filter((d) => d.parteId === parte.id),
      envio: suyos.find((e) => e.parteId === parte.id) ?? null,
    })),
    destino: suyos[0] ?? null,
    porPagar:
      !suyos.length && pagaAlRecibir(pedido)
        ? [{ tienda: '', importe: pedido.total }]
        : suyos.filter((e) => e.aCobrar > 0).map((e) => ({ tienda: e.tienda, importe: e.aCobrar })),
  };
}

@Component({
  selector: 'app-mis-compras',
  imports: [CurrencyPipe, DatePipe, RouterLink, Cargando, ImagenCaida],
  templateUrl: './mis-compras.html',
  styleUrl: './mis-compras.css',
})
export class MisCompras implements OnInit {
  private pedidoService = inject(PedidoService);
  private envioService = inject(EnvioService);
  private ruta = inject(ActivatedRoute);

  protected cargando = signal(true);
  protected error = signal('');
  protected compras = signal<Compra[]>([]);
  protected expandido = signal<number | null>(null);
  protected recienCreado = signal<number | null>(null);

  /** El número del pedido recién hecho, para el mensaje de gracias. */
  protected numeroRecienCreado = computed(
    () => this.compras().find((c) => c.pedido.id === this.recienCreado())?.pedido.numero ?? '',
  );

  ngOnInit(): void {
    const nuevo = this.ruta.snapshot.queryParamMap.get('nuevo');
    if (nuevo) {
      this.recienCreado.set(+nuevo);
      this.expandido.set(+nuevo);
    }

    /*
     * Pedidos y envíos se piden a la vez y se cruzan aquí.
     *
     * El envío ya se creaba con el destino que el comprador eligió al pagar,
     * pero no se le enseñaba en ninguna pantalla: sabía qué había comprado y no
     * a dónde iba ni a nombre de quién, que es justo lo que se quiere comprobar
     * cuando se manda un pedido a otra persona.
     *
     * Si la lista de envíos falla, las compras se enseñan igual, sin la parte de
     * entrega: perder el detalle del reparto no puede dejar al comprador sin ver
     * lo que compró.
     */
    forkJoin({
      pedidos: this.pedidoService.mios(),
      envios: this.envioService.mios().pipe(catchError(() => of([] as Envio[]))),
    })
      .pipe(
        map(({ pedidos, envios }) => pedidos.map((p) => componer(p, envios))),
      )
      .subscribe({
        next: (compras) => {
          this.compras.set(compras);
          this.cargando.set(false);
        },
        error: (e: ErrorApi) => {
          this.error.set(e.mensaje);
          this.cargando.set(false);
        },
      });
  }

  protected alternar(id: number): void {
    this.expandido.set(this.expandido() === id ? null : id);
  }

  // Etiquetas, clases y reglas viven en los modelos: la vista solo las consulta.
  protected claseEstado(estado: EstadoPedido): string {
    return CLASE_ESTADO_PEDIDO[estado];
  }

  protected etiquetaEstado(estado: EstadoPedido): string {
    return ETIQUETA_ESTADO_PEDIDO[estado];
  }

  protected claseEstadoEnvio(estado: EstadoEnvio): string {
    return CLASE_ESTADO_ENVIO[estado];
  }

  protected etiquetaEstadoEnvio(estado: EstadoEnvio): string {
    return ETIQUETA_ESTADO_ENVIO[estado];
  }

  protected destino(envio: Envio): string {
    return destinoCompleto(envio);
  }
}
