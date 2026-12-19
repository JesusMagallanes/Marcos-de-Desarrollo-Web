/** Inventario: lo que ve el personal. El cliente solo ve `Producto.stock`. */
export type SituacionStock = 'AGOTADO' | 'BAJO' | 'NORMAL';

export interface ItemInventario {
  productoId: number;
  nombre: string;
  imageUrl: string | null;
  /** Lo que se puede vender ahora mismo. */
  stock: number;
  /** Apartado por compras que se están pagando; ya no cuenta en `stock`. */
  reservado: number;
  /** Con estas unidades o menos, avisa de que hay que reponer. */
  stockMinimo: number;
  situacion: SituacionStock;
}

export interface ResumenInventario {
  productos: number;
  unidades: number;
  bajos: number;
  agotados: number;
}

export type TipoMovimiento = 'ALTA' | 'RESERVA' | 'DEVOLUCION' | 'AJUSTE';

export interface MovimientoStock {
  id: number;
  tipo: TipoMovimiento;
  /** Con signo: lo que entra suma, lo que sale resta. */
  cantidad: number;
  stockResultante: number;
  motivo: string;
  referencia: string | null;
  /** Quién lo hizo a mano; `null` en compras y tareas automáticas. */
  usuarioId: number | null;
  creadoEn: string;
}

/**
 * Cuánto entra o sale, no cuánto queda: mandar el total pisaría las ventas hechas
 * con la pantalla abierta.
 */
export interface AjusteStockRequest {
  cantidad: number;
  motivo: string;
}
