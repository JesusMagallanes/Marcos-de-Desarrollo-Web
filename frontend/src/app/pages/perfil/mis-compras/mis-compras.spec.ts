import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { describe, expect, it } from 'vitest';
import { Envio, EnvioService, Pedido, PedidoService } from '../../../core';
import { envioDePrueba } from '../../../shared/envios/envio-de-prueba';
import { MisCompras } from './mis-compras';

const detalle = (productoId: number, productoNombre: string, parteId: number) => ({
  productoId, productoNombre, parteId, imagen: null, cantidad: 1, precioUnitario: 100, total: 100,
});

const PEDIDO: Pedido = {
  id: 7,
  numero: 'SZ-000007',
  usuarioId: 1,
  fecha: '2026-12-01T15:00:00Z',
  estado: 'CONFIRMADO',
  subtotal: 200,
  costoEnvio: 27,
  total: 227,
  metodoPago: 'Contra entrega',
  detalles: [detalle(4, 'Mouse', 11), detalle(5, 'Teclado', 12)],
  partes: [
    { id: 11, propietarioId: null, tienda: 'SmartZone', subtotal: 100, costoEnvio: 15 },
    { id: 12, propietarioId: 9, tienda: 'Tecno Lima', subtotal: 100, costoEnvio: 12 },
  ],
};

describe('Mis compras · un pedido de varias tiendas', () => {
  function montar(envios: Envio[] | 'falla'): HTMLElement {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: PedidoService, useValue: { mios: () => of([PEDIDO]) } },
        {
          provide: EnvioService,
          useValue: { mios: () => (envios === 'falla' ? throwError(() => new Error()) : of(envios)) },
        },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({ nuevo: '7' }) } },
        },
      ],
    });
    const fixture = TestBed.createComponent(MisCompras);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const paquetes = (el: HTMLElement) =>
    [...el.querySelectorAll('.paquete')].map((p) => p.textContent ?? '');

  it('cada paquete con su tienda, su estado y lo que lleva', () => {
    const [madre, tecno] = paquetes(
      montar([
        envioDePrueba({ id: 1, parteId: 11, estadoEnvio: 'ENTREGADO', aCobrar: 0 }),
        envioDePrueba({ id: 2, parteId: 12, tienda: 'Tecno Lima', aCobrar: 112 }),
      ]),
    );

    expect(madre).toContain('SmartZone');
    expect(madre).toContain('Entregado');
    expect(madre).toContain('Mouse');
    expect(madre).not.toContain('Teclado');
    expect(tecno).toContain('Tecno Lima');
    expect(tecno).toContain('Por enviar');
    expect(tecno).toContain('Teclado');
  });

  it('dice cuánto tener listo para cada repartidor, sin contar lo cancelado', () => {
    const aviso = montar([
      envioDePrueba({ id: 1, parteId: 11, estadoEnvio: 'CANCELADO', aCobrar: 0 }),
      envioDePrueba({ id: 2, parteId: 12, tienda: 'Tecno Lima', aCobrar: 112 }),
    ]).querySelector('.por-pagar')!.textContent;

    expect(aviso).toContain('112.00');
    expect(aviso).not.toContain('227.00');
  });

  it('si no cargan los envíos, la compra se ve igual', () => {
    const el = montar('falla');

    expect(paquetes(el).length).toBe(2);
    expect(el.querySelector('.por-pagar')!.textContent).toContain('227.00');
  });
});
