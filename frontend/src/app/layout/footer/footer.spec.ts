import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { describe, expect, it } from 'vitest';
import {
  Categoria,
  CategoriaService,
  GuiaService,
  Marca,
  MarcaService,
  MetodoPago,
  MetodoPagoService,
  Tienda,
  TiendaService,
} from '../../core';
import { Footer } from './footer';

/**
 * El pie solo promete lo que hay. Anunciaba marcas con enlaces vacíos, categorías sin
 * un solo producto y métodos de pago que el checkout no ofrece.
 */
describe('Footer', () => {
  function categoria(id: number, name: string, padreId: number | null, totalProductos = 3): Categoria {
    return { id, name, slug: name.toLowerCase(), description: '', icono: null, padreId, imagenUrl: null, totalProductos };
  }

  function marca(id: number, name: string, totalProductos: number): Marca {
    return { id, name, descripcion: '', categoriaId: null, categoriaIds: [], totalProductos };
  }

  const TIENDA: Tienda = {
    nombre: 'SmartZone',
    titular: '',
    presentacion: '',
    portadaUrl: null,
    descripcion: null,
    informacionEnvio: null,
    telefono: '+51 999 111 222',
    whatsapp: '51999111222',
    correo: 'hola@tienda.pe',
    horario: 'Lunes a sábado',
    redes: { INSTAGRAM: 'https://www.instagram.com/smartzone' },
  };

  function montar(datos: {
    categorias?: Categoria[];
    marcas?: Marca[];
    metodos?: MetodoPago[];
    tienda?: Partial<Tienda> | null;
    caido?: boolean;
  }): HTMLElement {
    const lista = <T>(valor: T[] | undefined) => ({
      listar: () => (datos.caido ? throwError(() => new Error('caído')) : of(valor ?? [])),
    });
    const tienda = datos.tienda === null ? null : { ...TIENDA, ...datos.tienda };
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: CategoriaService, useValue: lista(datos.categorias) },
        { provide: MarcaService, useValue: lista(datos.marcas) },
        { provide: MetodoPagoService, useValue: lista(datos.metodos) },
        { provide: GuiaService, useValue: lista([]) },
        { provide: TiendaService, useValue: { datos: signal(tienda) } },
      ],
    });
    const fixture = TestBed.createComponent(Footer);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const nombres = (el: HTMLElement, selector: string) =>
    Array.from(el.querySelectorAll(`${selector} .pie__nombre`)).map((a) => a.textContent?.trim());

  it('solo enseña hojas con productos, ordenadas y como mucho doce', () => {
    const hojas = Array.from({ length: 14 }, (_, i) =>
      categoria(100 + i, `Hoja ${String.fromCharCode(74 - i)}`, 2),
    );
    const vistas = nombres(
      montar({
        categorias: [
          categoria(1, 'Tecnología', null),
          categoria(2, 'Computación', 1),
          categoria(3, 'Vacía', 2, 0),
          ...hojas,
        ],
      }),
      '.pie__categorias',
    );

    expect(vistas).toHaveLength(12);
    expect(vistas).not.toContain('Computación');
    expect(vistas).not.toContain('Vacía');
    expect(vistas).toEqual([...vistas].sort((a, b) => a!.localeCompare(b!, 'es')));
  });

  it('las marcas son las que tienen productos, de más a menos, y llevan a ellos', () => {
    const el = montar({ marcas: [marca(1, 'Acer', 1), marca(2, 'JBL', 0), marca(3, 'Logitech', 5)] });

    expect(nombres(el, '.pie__marcas')).toEqual(['Logitech', 'Acer']);
    expect(el.querySelector('.pie__marcas a')?.getAttribute('href')).toBe('/buscar?marca=3');
  });

  it('sin marcas con productos, la columna no sale', () => {
    expect(montar({ marcas: [marca(1, 'Acer', 0)] }).querySelector('.pie__marcas')).toBeNull();
  });

  it('el contacto, las redes y los pagos son los guardados', () => {
    const el = montar({
      metodos: [{ id: 1, name: 'Contra entrega', description: '', tipo: 'EFECTIVO' }],
    });

    expect(el.querySelector('a[href="https://wa.me/51999111222"]')).not.toBeNull();
    expect(el.querySelector('a[href="tel:+51999111222"]')).not.toBeNull();
    expect(el.textContent).toContain('Contra entrega');
    expect([...el.querySelectorAll('.pie__redes a')].map((a) => a.getAttribute('href'))).toEqual([
      'https://www.instagram.com/smartzone',
    ]);
  });

  it('lo que la tienda no ha rellenado no se enseña', () => {
    const el = montar({ tienda: { telefono: null, whatsapp: null, correo: null, redes: {} } });

    expect(el.querySelector('a[href^="tel:"]')).toBeNull();
    expect(el.querySelector('a[href^="https://wa.me"]')).toBeNull();
    expect(el.querySelector('a[href^="mailto:"]')).toBeNull();
    expect(el.querySelector('.pie__redes')).toBeNull();
  });

  it('ningún enlace se queda sin destino, ni con el servidor caído', () => {
    const el = montar({ caido: true, tienda: null });

    expect(el.querySelector('a[href=""]')).toBeNull();
    expect(el.textContent).toContain('SmartZone');
  });
});
