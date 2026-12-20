import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it } from 'vitest';
import { BloqueCategoria, EnvioService, Producto, Tienda, TiendaService } from '../../../core';
import { Portada } from './portada';

function bloque(slug: string, totalProductos: number, fotos: (string | null)[] = []): BloqueCategoria {
  return {
    categoria: {
      id: totalProductos, slug, name: slug, description: '', icono: null,
      imagenUrl: `/Img/${slug}.webp`, totalProductos,
    },
    productos: fotos.map((imageUrl, i) => ({ id: totalProductos * 10 + i, name: `${slug} ${i}`, imageUrl }) as Producto),
  };
}

function montar(bloques: BloqueCategoria[]): HTMLElement {
  const vista = TestBed.createComponent(Portada);
  vista.componentRef.setInput('bloques', bloques);
  vista.detectChanges();
  return vista.nativeElement;
}

const enlaces = (el: HTMLElement) =>
  [...el.querySelectorAll('.bento__ficha')].map((ficha) => ficha.getAttribute('href'));

describe('Portada', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: TiendaService,
          useValue: { datos: signal({ titular: 'Mi titular', presentacion: 'Mi frase', portadaUrl: '/a.webp' } as Tienda) },
        },
        { provide: EnvioService, useValue: { tarifa: () => of({ umbralGratis: 350, costo: 9 }) } },
      ],
    }),
  );

  it('el titular, la frase y la foto son los de la tienda', () => {
    const el = montar([]);

    expect(el.querySelector('h1')?.textContent).toBe('Mi titular');
    expect(el.textContent).toContain('Mi frase');
    expect(el.querySelector('.portada__foto img')?.getAttribute('src')).toBe('/a.webp');
  });

  it('abre con las cuatro categorías que más productos tienen, con su foto', () => {
    const el = montar([bloque('audio', 2), bloque('laptops', 5), bloque('mouse', 1), bloque('tablets', 3), bloque('consolas', 4)]);

    expect(enlaces(el).slice(0, 4)).toEqual([
      '/categoria/laptops', '/categoria/consolas', '/categoria/tablets', '/categoria/audio',
    ]);
    expect(el.querySelector('.bento__foto img')?.getAttribute('src')).toBe('/Img/laptops.webp');
  });

  it('el envío gratis anuncia la tarifa del servidor', () => {
    expect(montar([]).querySelector('.bento__ficha--5')?.textContent).toContain('350');
  });

  it('el duelo enfrenta dos productos con foto de la misma categoría y lleva a compararlos', () => {
    const el = montar([bloque('audio', 2, ['/x.webp', null]), bloque('laptops', 5, ['/1.webp', null, '/2.webp'])]);

    expect([...el.querySelectorAll('.bento__duelo img')].map((i) => i.getAttribute('src'))).toEqual(['/1.webp', '/2.webp']);
    expect(el.querySelector('.bento__ficha--6')?.getAttribute('href')).toBe('/comparar?ids=50,52');
  });

  it('sin dos productos que comparar, esa tarjeta no sale', () => {
    expect(montar([bloque('audio', 1, ['/x.webp'])]).querySelector('.bento__ficha--6')).toBeNull();
  });
});
