import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { Categoria, CategoriaService } from '../../../core';
import { AdminCategorias } from './admin-categorias';

const categoria = (id: number, name: string, padreId: number | null): Categoria => ({
  id,
  name,
  slug: name.toLowerCase(),
  description: 'x',
  icono: 'laptop',
  padreId,
  imagenUrl: '/Img/fotos/laptops.webp',
  totalProductos: 3,
});

describe('AdminCategorias', () => {
  it('al editar una categoría conserva de quién cuelga y su foto', () => {
    const actualizar = vi.fn(() => of(categoria(2, 'Laptops', 1)));
    TestBed.configureTestingModule({
      providers: [
        {
          provide: CategoriaService,
          useValue: {
            listar: () => of([categoria(1, 'Computacion', null), categoria(2, 'Laptops', 1)]),
            actualizar,
          },
        },
      ],
    });
    const pantalla = TestBed.createComponent(AdminCategorias);
    pantalla.detectChanges();
    const raiz: HTMLElement = pantalla.nativeElement;

    raiz.querySelectorAll<HTMLButtonElement>('tbody .btn-outline-primary')[1].click();
    pantalla.detectChanges();
    raiz.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));

    expect(actualizar).toHaveBeenCalledWith(
      2,
      expect.objectContaining({ padreId: 1, imagenUrl: '/Img/fotos/laptops.webp' }),
    );
  });
});
