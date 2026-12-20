import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { MiTiendaRequest, TiendaAfiliadaService } from '../../../core';
import { PaginaMiTienda } from './mi-tienda';

describe('Mi tienda · la tarifa de envío', () => {
  function montar() {
    const guardar = vi.fn((r: MiTiendaRequest) =>
      of({ ...r, slug: 'tecno-lima', estado: 'ACTIVA' as const, motivoSuspension: null }),
    );
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: TiendaAfiliadaService, useValue: { mia: () => of(null), guardar } },
      ],
    });
    const fixture = TestBed.createComponent(PaginaMiTienda);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const escribir = (id: string, valor: string) => {
      const campo = el.querySelector<HTMLInputElement>(`#${id}`)!;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
    };
    const enviar = () => el.querySelector('form')!.dispatchEvent(new Event('submit'));
    escribir('mt-nombre', 'Tecno Lima');
    return { escribir, enviar, guardar };
  }

  it('acepta coma o punto y manda números', () => {
    const { escribir, enviar, guardar } = montar();
    escribir('mt-costo', '12,50');
    escribir('mt-gratis', '150');
    enviar();

    expect(guardar.mock.calls[0][0]).toMatchObject({ costoEnvio: 12.5, envioGratisDesde: 150 });
  });

  it('0 es enviar gratis, no «sin tarifa»', () => {
    const { escribir, enviar, guardar } = montar();
    escribir('mt-costo', '0');
    enviar();

    expect(guardar.mock.calls[0][0]).toMatchObject({ costoEnvio: 0, envioGratisDesde: null });
  });

  it('sin costo no manda el umbral: vale la tarifa de SmartZone', () => {
    const { escribir, enviar, guardar } = montar();
    escribir('mt-gratis', '150');
    enviar();

    expect(guardar.mock.calls[0][0]).toMatchObject({ costoEnvio: null, envioGratisDesde: null });
  });

  it('un importe mal escrito no se guarda', () => {
    const { escribir, enviar, guardar } = montar();
    escribir('mt-costo', 'doce');
    enviar();

    expect(guardar).not.toHaveBeenCalled();
  });
});
