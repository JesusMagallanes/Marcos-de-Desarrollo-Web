import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { TiendaAfiliadaService, TiendaSupervisada } from '../../../core';
import { AdminTiendas } from './admin-tiendas';

const TIENDA: TiendaSupervisada = {
  id: 3,
  propietarioId: 9,
  nombre: 'Tecno Lima',
  slug: 'tecno-lima',
  logoUrl: null,
  estado: 'ACTIVA',
  motivoSuspension: null,
  creadaEn: '2026-03-10T12:00:00Z',
  enVenta: 5,
  pendientes: 2,
  total: 8,
  unidades: 40,
};

describe('Panel · Tiendas afiliadas', () => {
  function montar(tienda: TiendaSupervisada = TIENDA) {
    const suspender = vi.fn(() =>
      of({ ...tienda, estado: 'SUSPENDIDA' as const, motivoSuspension: 'Vende copias', enVenta: 0 }),
    );
    const reactivar = vi.fn(() => of({ ...tienda, estado: 'ACTIVA' as const, motivoSuspension: null }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: TiendaAfiliadaService, useValue: { supervisar: () => of([tienda]), suspender, reactivar } },
      ],
    });
    const fixture = TestBed.createComponent(AdminTiendas);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const pulsar = (texto: string) => {
      const boton = [...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === texto);
      expect(boton, `botón «${texto}»`).toBeDefined();
      boton!.click();
      fixture.detectChanges();
    };
    const escribir = (texto: string) => {
      const area = el.querySelector('textarea')!;
      area.value = texto;
      area.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    };
    return { el, pulsar, escribir, suspender, reactivar };
  }

  it('enseña cuánto tiene cada tienda a la venta y cuánto falta revisar', () => {
    const { el } = montar();
    const celdas = [...el.querySelectorAll('tbody td')].map((c) => c.textContent?.trim());

    expect(celdas[0]).toContain('Tecno Lima');
    expect(celdas.slice(1, 4)).toEqual(['5', '2', '40']);
  });

  it('no suspende sin un motivo que el vendedor pueda entender', () => {
    const { pulsar, escribir, suspender, el } = montar();
    pulsar('Suspender');
    escribir('corto');
    pulsar('Suspender tienda');

    expect(suspender).not.toHaveBeenCalled();
    expect(el.textContent).toContain('al menos 10');
  });

  it('con motivo la suspende y la fila cambia sin recargar', () => {
    const { pulsar, escribir, suspender, el } = montar();
    pulsar('Suspender');
    escribir('Vende artículos falsificados');
    pulsar('Suspender tienda');

    expect(suspender).toHaveBeenCalledWith(3, 'Vende artículos falsificados');
    expect(el.querySelector('tbody')?.textContent).toContain('Suspendida');
    expect(el.querySelector('tbody')?.textContent).toContain('Reactivar');
  });

  it('una suspendida se puede reactivar', () => {
    const { pulsar, reactivar, el } = montar({ ...TIENDA, estado: 'SUSPENDIDA', motivoSuspension: 'Vende copias' });
    expect(el.textContent).toContain('Vende copias');
    pulsar('Reactivar');

    expect(reactivar).toHaveBeenCalledWith(3);
    expect(el.querySelector('tbody')?.textContent).toContain('Activa');
  });
});
