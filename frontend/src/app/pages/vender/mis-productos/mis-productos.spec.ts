import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it } from 'vitest';
import {
  CategoriaService,
  IaService,
  MarcaService,
  MiTienda,
  ProductoService,
  TiendaAfiliadaService,
} from '../../../core';
import { MisProductos } from './mis-productos';

const TIENDA: MiTienda = {
  nombre: 'Tecno Lima',
  slug: 'tecno-lima',
  descripcion: null,
  logoUrl: null,
  portadaUrl: null,
  informacionEnvio: null,
  costoEnvio: null,
  envioGratisDesde: null,
  estado: 'ACTIVA',
  motivoSuspension: null,
};

describe('Mis productos · la tienda primero', () => {
  function montar(tienda: MiTienda | null): HTMLElement {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: ProductoService, useValue: { mios: () => of([]) } },
        { provide: CategoriaService, useValue: { listar: () => of([]) } },
        { provide: MarcaService, useValue: { listar: () => of([]) } },
        { provide: IaService, useValue: { disponible: () => false } },
        { provide: TiendaAfiliadaService, useValue: { mia: () => of(tienda) } },
      ],
    });
    const fixture = TestBed.createComponent(MisProductos);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const publicar = (el: HTMLElement) =>
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Publicar producto'));

  it('sin tienda pide crearla en vez de dejar publicar y fallar al guardar', () => {
    const el = montar(null);

    expect(el.querySelector('a[href="/vender/mi-tienda"]')).not.toBeNull();
    expect(el.textContent).toContain('crea tu tienda');
    expect(publicar(el)).toBeUndefined();
  });

  it('con la tienda suspendida enseña el motivo y no deja publicar', () => {
    const el = montar({ ...TIENDA, estado: 'SUSPENDIDA', motivoSuspension: 'Fotos que no son tuyas' });

    expect(el.textContent).toContain('Fotos que no son tuyas');
    expect(publicar(el)).toBeUndefined();
  });

  it('con la tienda activa publica y enlaza a su página', () => {
    const el = montar(TIENDA);

    expect(publicar(el)).toBeDefined();
    expect(el.querySelector('a[href="/tienda/tecno-lima"]')).not.toBeNull();
  });
});
