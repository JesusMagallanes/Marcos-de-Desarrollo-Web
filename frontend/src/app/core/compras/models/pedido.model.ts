/**
 * Estados del pedido. Definidos aquí porque son del dominio de compras.
 *
 * `CONFIRMADO` es el pedido contra entrega: existe y va de camino, pero el
 * dinero llega con el repartidor. No es `PAGADO` —sería mentira— ni `PENDIENTE`,
 * que es un checkout abandonado y no se le enseña al comprador.
 */
export type EstadoPedido =
  'PENDIENTE' | 'CONFIRMADO' | 'PAGADO' | 'EN_TRANSITO' | 'ENTREGADO' | 'CANCELADO';

/** Módulo `compras` del backend. */
export interface DetallePedido {
  productoId: number;
  /** Copia guardada al comprar: no cambia si luego se edita el producto. */
  productoNombre: string;
  imagen: string | null;
  cantidad: number;
  precioUnitario: number;
  total: number;
  /** La tienda que lo vende: enlaza con {@link ParteDelPedido}. */
  parteId: number;
}

/** Lo que vende y envía una tienda dentro de un pedido. */
export interface ParteDelPedido {
  id: number;
  propietarioId: number | null;
  tienda: string;
  subtotal: number;
  costoEnvio: number;
}

export interface Pedido {
  id: number;
  /**
   * El número que ve el comprador: `SZ-000042`.
   *
   * Se enseñaba el id de la tabla en crudo —«Pedido #7»—, que no parece un
   * número de pedido y de paso dice cuántas compras lleva la tienda. Lo compone
   * el backend para que el número que ve el comprador y el del panel sean el
   * mismo; `id` sigue siendo la clave con la que se llama a la API.
   */
  numero: string;
  usuarioId: number;
  fecha: string;
  estado: EstadoPedido;
  /* El desglose de lo que se cobró. Las líneas del detalle suman `subtotal`, y
   * `total` es eso más el envío: sin los tres, la tabla del detalle no cuadra. */
  subtotal: number;
  costoEnvio: number;
  total: number;
  /** Nombre del método de pago, no su id. */
  metodoPago: string;
  detalles: DetallePedido[];
  partes: ParteDelPedido[];
}

/**
 * Un pedido contra entrega se paga al recibirlo: hasta entonces el comprador no
 * ha pagado nada, y decírselo evita la llamada preguntando si se le cobró.
 */
export function pagaAlRecibir(pedido: Pedido): boolean {
  return pedido.estado === 'CONFIRMADO';
}

export interface CambioEstadoPedido {
  estado: EstadoPedido;
}

/** Etiquetas para mostrar; los valores crudos son los del backend. */
export const ETIQUETA_ESTADO_PEDIDO: Record<EstadoPedido, string> = {
  PENDIENTE: 'Pendiente',
  // Dice lo que le importa al comprador —que pagará al recibirlo— y no
  // «Confirmado», que no le aclara si le han cobrado ya o no.
  CONFIRMADO: 'Pago al recibir',
  PAGADO: 'Pagado',
  EN_TRANSITO: 'En camino',
  ENTREGADO: 'Entregado',
  CANCELADO: 'Cancelado',
};

/** Clase de Bootstrap por estado, para no repetir el switch en cada vista. */
export const CLASE_ESTADO_PEDIDO: Record<EstadoPedido, string> = {
  PENDIENTE: 'bg-secondary',
  CONFIRMADO: 'bg-warning text-dark',
  PAGADO: 'bg-primary',
  EN_TRANSITO: 'bg-info text-dark',
  ENTREGADO: 'bg-success',
  CANCELADO: 'bg-danger',
};
