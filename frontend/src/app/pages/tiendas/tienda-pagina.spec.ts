import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject, Observable, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TiendaAfiliada, TiendaAfiliadaService } from '../../core';
import { TiendaPagina } from './tienda-pagina';

const TIENDA: TiendaAfiliada = {
  nombre: 'Tecno Lima',
  slug: 'tecno-lima',
  descripcion: 'Periféricos para jugar',
  logoUrl: null,
  portadaUrl: null,
  informacionEnvio: 'Enviamos a todo Lima en 48 horas',
  costoEnvio: 12,
  envioGratisDesde: 150,
  creadaEn: '2026-03-10T12:00:00Z',
  totalProductos: 14,
};

describe('Página de una tienda afiliada', () => {
  let query: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let productos: ReturnType<typeof vi.fn>;

  function montar(obtener: () => Observable<TiendaAfiliada> = () => of(TIENDA)) {
    query = new BehaviorSubject(convertToParamMap({}));
    productos = vi.fn(() =>
      of({ content: [], number: 0, size: 12, totalElements: 14, totalPages: 2 }),
    );
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ slug: 'tecno-lima' })), queryParamMap: query },
        },
        { provide: TiendaAfiliadaService, useValue: { obtener, productos } },
      ],
    });
    const fixture = TestBed.createComponent(TiendaPagina);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
  });

  it('enseña quién es y cómo envía', () => {
    const el = montar().nativeElement as HTMLElement;

    expect(el.querySelector('h1')?.textContent).toContain('Tecno Lima');
    expect(el.textContent).toContain('Periféricos para jugar');
    expect(el.textContent).toContain('Enviamos a todo Lima en 48 horas');
    expect(el.querySelector('.ficha-tienda__envio')?.textContent?.replace(/\s+/g, ' ')).toContain(
      'Cuesta S/ 12.00, y es gratis desde S/ 150.00.',
    );
    expect(el.textContent).toContain('14 productos');
    expect(el.textContent).toContain('marzo de 2026');
  });

  it('la página y el orden salen de la URL, para que compartir el enlace funcione', () => {
    const fixture = montar();
    expect(productos).toHaveBeenLastCalledWith('tecno-lima', 0, 12, 'relevancia');

    query.next(convertToParamMap({ page: '1', orden: 'precio-asc' }));
    fixture.detectChanges();
    expect(productos).toHaveBeenLastCalledWith('tecno-lima', 1, 12, 'precio-asc');
  });

  it('cambiar el orden vuelve a la primera página', () => {
    const fixture = montar();
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    const orden = (fixture.nativeElement as HTMLElement).querySelector('select')!;
    orden.value = 'precio-desc';
    orden.dispatchEvent(new Event('change'));

    expect(navegar).toHaveBeenCalledWith(
      [],
      expect.objectContaining({ queryParams: { orden: 'precio-desc' } }),
    );
  });

  it('una tienda que no existe o está suspendida lo dice, y ofrece seguir', () => {
    const el = montar(() => throwError(() => ({ status: 404 }))).nativeElement as HTMLElement;

    expect(el.textContent).toContain('Esta tienda no está disponible');
    expect(el.querySelector('a[href="/tiendas"]')).not.toBeNull();
    expect(productos).not.toHaveBeenCalled();
  });
});
