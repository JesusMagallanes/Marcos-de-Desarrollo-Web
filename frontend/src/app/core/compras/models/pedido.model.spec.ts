import { describe, expect, it } from 'vitest';
import { CLASE_ESTADO_PEDIDO, ETIQUETA_ESTADO_PEDIDO, EstadoPedido } from './pedido.model';

describe('estados del pedido', () => {
  it('todos los estados tienen etiqueta y clase para pintar', () => {
    for (const estado of Object.keys(ETIQUETA_ESTADO_PEDIDO) as EstadoPedido[]) {
      expect(ETIQUETA_ESTADO_PEDIDO[estado]).toBeTruthy();
      expect(CLASE_ESTADO_PEDIDO[estado]).toBeTruthy();
    }
  });
});
