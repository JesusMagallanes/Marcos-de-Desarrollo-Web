/** Las tiendas de los vendedores — módulo `catalogo` del backend. La madre es {@link Tienda}. */

export type EstadoTienda = 'ACTIVA' | 'SUSPENDIDA';

/** Lo que su dueño escribe de ella. */
export interface MiTiendaRequest {
  nombre: string;
  descripcion: string | null;
  logoUrl: string | null;
  portadaUrl: string | null;
  informacionEnvio: string | null;
  /** Al editarla, `null` aplica la tarifa de SmartZone. En su página ya viene la que se cobra. */
  costoEnvio: number | null;
  /** `null`: el envío se cobra siempre. */
  envioGratisDesde: number | null;
}

/** Lo que ve su dueño. */
export interface MiTienda extends MiTiendaRequest {
  /** No cambia al cambiar el nombre: es el enlace que ya compartió. */
  slug: string;
  estado: EstadoTienda;
  motivoSuspension: string | null;
}

/** Lo que ve cualquiera. */
export interface TiendaAfiliada extends MiTiendaRequest {
  slug: string;
  creadaEn: string;
  totalProductos: number;
}

/** Lo que ve la tienda madre para supervisarla. */
export interface TiendaSupervisada {
  id: number;
  propietarioId: number;
  nombre: string;
  slug: string;
  logoUrl: string | null;
  estado: EstadoTienda;
  motivoSuspension: string | null;
  creadaEn: string;
  enVenta: number;
  pendientes: number;
  total: number;
  unidades: number;
}
