import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Parallax } from './parallax';

@Component({
  imports: [Parallax],
  template: `
    <div id="lejos" [appParallax]="0.2"></div>
    <div id="mosaico" [appParallax]="-0.5" [ciclo]="100"></div>
    <div id="tope" [appParallax]="-0.5" [tope]="40"></div>
  `,
})
class Anfitrion {}

describe('Parallax', () => {
  beforeEach(() => {
    vi.stubGlobal('requestAnimationFrame', (f: FrameRequestCallback) => {
      f(0);
      return 0;
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    Object.defineProperty(window, 'matchMedia', { value: undefined, configurable: true });
    desplazarA(0);
  });

  function desplazarA(y: number): void {
    Object.defineProperty(window, 'scrollY', { value: y, configurable: true });
    window.dispatchEvent(new Event('scroll'));
  }

  function crear() {
    const vista = TestBed.createComponent(Anfitrion);
    vista.detectChanges();
    const transform = (id: string) =>
      (vista.nativeElement.querySelector(`#${id}`) as HTMLElement).style.transform;
    return { vista, transform };
  }

  it('retrasa la capa en proporción al scroll', () => {
    const { transform } = crear();
    desplazarA(300);
    expect(transform('lejos')).toBe('translate3d(0, 60.0px, 0)');
  });

  it('da la vuelta al llegar al final del mosaico y no pasa del tope', () => {
    const { transform } = crear();
    desplazarA(250);
    expect(transform('mosaico')).toBe('translate3d(0, -25.0px, 0)');
    expect(transform('tope')).toBe('translate3d(0, -40.0px, 0)');
  });

  it('no mueve nada si el sistema pide menos movimiento', () => {
    Object.defineProperty(window, 'matchMedia', {
      value: () => ({ matches: true }),
      configurable: true,
    });
    const { transform } = crear();
    desplazarA(300);
    expect(transform('lejos')).toBe('');
  });

  it('deja de escuchar al destruirse', () => {
    const { vista } = crear();
    const quitar = vi.spyOn(window, 'removeEventListener');
    vista.destroy();
    expect(quitar).toHaveBeenCalledWith('scroll', expect.any(Function));
  });
});
