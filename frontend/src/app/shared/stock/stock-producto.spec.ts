import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { CacheLecturaService } from '../../core';
import { StockProducto } from './stock-producto';

const VACIA = { content: [], number: 0, size: 20, totalElements: 0, totalPages: 0 };

describe('StockProducto', () => {
  let fixture: ComponentFixture<StockProducto>;
  let http: HttpTestingController;
  let el: HTMLElement;

  function montar(propio: boolean) {
    fixture = TestBed.createComponent(StockProducto);
    fixture.componentRef.setInput('productoId', 7);
    fixture.componentRef.setInput('nombre', 'Monitor');
    fixture.componentRef.setInput('stock', 10);
    fixture.componentRef.setInput('propio', propio);
    fixture.detectChanges();
    el = fixture.nativeElement;
  }

  function escribir(selector: string, valor: string) {
    const campo = el.querySelector(selector) as HTMLInputElement;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  const guardar = () => el.querySelector<HTMLButtonElement>('button[type="submit"]')!;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: CacheLecturaService, useValue: { invalidar: () => Promise.resolve() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('una salida se manda en negativo y con su motivo', () => {
    montar(false);
    http.expectOne((r) => r.url === '/api/productos/7/movimientos').flush(VACIA);

    el.querySelector<HTMLInputElement>('#ajuste-salida')!.click();
    escribir('#ajuste-cantidad', '3');
    escribir('#ajuste-motivo', 'Rotos');
    expect(el.textContent).toContain('Quedarán 7');
    guardar().click();

    const peticion = http.expectOne('/api/productos/7/ajustes');
    expect(peticion.request.body).toEqual({ cantidad: -3, motivo: 'Rotos' });
    peticion.flush({ productoId: 7, stock: 6 });
    http.expectOne((r) => r.url === '/api/productos/7/movimientos').flush(VACIA);
    fixture.detectChanges();
    // Manda el servidor: entre medias pudo venderse una.
    expect(el.textContent).toContain('6 en venta');
  });

  it('no deja sacar más de lo que hay ni guardar sin motivo', () => {
    montar(false);
    http.expectOne((r) => r.url === '/api/productos/7/movimientos').flush(VACIA);

    escribir('#ajuste-cantidad', '3');
    expect(guardar().disabled).toBe(true);
    escribir('#ajuste-motivo', 'Conteo');
    expect(guardar().disabled).toBe(false);

    el.querySelector<HTMLInputElement>('#ajuste-salida')!.click();
    escribir('#ajuste-cantidad', '11');
    expect(guardar().disabled).toBe(true);
  });

  it('el colaborador va por las rutas de sus productos', () => {
    montar(true);
    http.expectOne((r) => r.url === '/api/productos/mios/7/movimientos').flush(VACIA);

    escribir('#ajuste-cantidad', '5');
    escribir('#ajuste-motivo', 'Repuse');
    guardar().click();

    http.expectOne('/api/productos/mios/7/ajustes').flush({ productoId: 7, stock: 15 });
    http.expectOne((r) => r.url === '/api/productos/mios/7/movimientos').flush(VACIA);
  });
});
