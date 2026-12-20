import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { PortadaVista } from './portada-vista';

function pintar(foto?: string): HTMLElement {
  const vista = TestBed.createComponent(PortadaVista);
  vista.componentRef.setInput('titulo', 'Laptops');
  vista.componentRef.setInput('foto', foto);
  vista.detectChanges();
  return vista.nativeElement as HTMLElement;
}

describe('PortadaVista', () => {
  it('con foto, la enseña como adorno al lado del título', () => {
    const img = pintar('/Img/fotos/laptops.webp').querySelector('img');
    expect(img?.getAttribute('src')).toBe('/Img/fotos/laptops.webp');
    expect(img?.getAttribute('alt')).toBe('');
  });

  it('sin foto, queda el título solo', () => {
    const vista = pintar();
    expect(vista.querySelector('img')).toBeNull();
    expect(vista.querySelector('h1')?.textContent).toBe('Laptops');
  });
});
