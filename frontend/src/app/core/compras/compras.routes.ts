import { API } from '../shared/config/api.base';

/** Rutas del módulo `compras` del backend. */
export const RUTAS_COMPRAS = {
  carrito: {
    base: `${API}/carrito`,
    items: `${API}/carrito/items`,
    item: (itemId: number) => `${API}/carrito/items/${itemId}`,
  },

  pedidos: {
    base: `${API}/pedidos`,
    mios: `${API}/pedidos/mios`,
    porId: (id: number) => `${API}/pedidos/${id}`,
    estado: (id: number) => `${API}/pedidos/${id}/estado`,
  },

  metodosPago: {
    base: `${API}/metodos-pago`,
    porId: (id: number) => `${API}/metodos-pago/${id}`,
  },

  envios: {
    base: `${API}/envios`,
    mios: `${API}/envios/mios`,
    tarifa: `${API}/envios/tarifa`,
    ventas: `${API}/envios/ventas`,
    estadoVenta: (id: number) => `${API}/envios/ventas/${id}/estado`,
    estado: (id: number) => `${API}/envios/${id}/estado`,
  },

  pagos: {
    preferencia: `${API}/pagos/preferencia`,
    confirmar: `${API}/pagos/confirmar`,
    verificar: `${API}/pagos/verificar`,
  },
} as const;
