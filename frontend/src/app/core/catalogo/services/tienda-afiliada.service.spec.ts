import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TiendaAfiliadaService } from './tienda-afiliada.service';

describe('TiendaAfiliadaService', () => {
  let servicio: TiendaAfiliadaService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    servicio = TestBed.inject(TiendaAfiliadaService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pide los productos de una tienda por páginas y en el orden elegido', () => {
    servicio.productos('tecno-lima', 2, 12, 'precio-asc').subscribe();

    const req = http.expectOne((r) => r.url === '/api/tiendas/tecno-lima/productos');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('12');
    expect(req.request.params.get('orden')).toBe('precio-asc');
    req.flush({ content: [], number: 2, size: 12, totalElements: 0, totalPages: 0 });
  });

  it('un producto de la tienda madre no tiene tienda afiliada: 204 es null, no un error', () => {
    let vendedor: unknown = 'sin responder';
    servicio.delProducto(7).subscribe((t) => (vendedor = t));

    http.expectOne('/api/productos/7/tienda').flush(null, { status: 204, statusText: 'No Content' });
    expect(vendedor).toBeNull();
  });

  it('suspender manda el motivo, que es lo que leerá el vendedor', () => {
    servicio.suspender(3, 'Vende artículos falsificados').subscribe();

    const req = http.expectOne('/api/tiendas/admin/3/suspender');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ motivo: 'Vende artículos falsificados' });
    req.flush({});
  });
});
