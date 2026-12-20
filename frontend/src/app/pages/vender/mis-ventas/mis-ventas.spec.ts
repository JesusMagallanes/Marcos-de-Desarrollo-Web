import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { EnvioService } from '../../../core';
import { envioDePrueba } from '../../../shared/envios/envio-de-prueba';
import { MisVentas } from './mis-ventas';

describe('Mis ventas', () => {
  it('enseña lo del vendedor y lo mueve por su propia ruta, sin ofrecer cancelar', () => {
    const venta = envioDePrueba({ propietarioId: 9, tienda: 'Tecno Lima' });
    const cambiarMiVenta = vi.fn(() => of({ ...venta, estadoEnvio: 'EN_TRANSITO' as const }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: EnvioService, useValue: { ventas: () => of([venta]), cambiarMiVenta } },
      ],
    });
    const fixture = TestBed.createComponent(MisVentas);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const botones = () => [...el.querySelectorAll('button')];

    expect(el.textContent).toContain('SZ-000007');
    expect(botones().some((b) => b.textContent?.includes('Cancelar envío'))).toBe(false);

    botones().find((b) => b.textContent?.includes('Marcar en camino'))!.click();
    fixture.detectChanges();

    expect(cambiarMiVenta).toHaveBeenCalledWith(1, 'EN_TRANSITO');
    expect(el.textContent).toContain('en camino');
    expect(el.querySelectorAll('.tarjeta-envio').length).toBe(0);
  });
});
