import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { Envio } from '../../core';
import { envioDePrueba } from './envio-de-prueba';
import { CambioDeEnvio, TableroEnvios } from './tablero-envios';

describe('Tablero de envíos', () => {
  function montar(envios: Envio[], puedeCancelar = false) {
    const fixture = TestBed.createComponent(TableroEnvios);
    const cambios = vi.fn<(c: CambioDeEnvio) => void>();
    fixture.componentInstance.cambiar.subscribe(cambios);
    fixture.componentRef.setInput('envios', envios);
    fixture.componentRef.setInput('puedeCancelar', puedeCancelar);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const boton = (texto: string) =>
      [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto));
    return { el, boton, cambios, fixture };
  }

  it('abre por lo que falta enviar y cuenta cada pestaña', () => {
    const { el, boton } = montar([
      envioDePrueba(),
      envioDePrueba({ id: 2, estadoEnvio: 'ENTREGADO', aCobrar: 0 }),
    ]);

    expect(el.querySelectorAll('.tarjeta-envio').length).toBe(1);
    expect(boton('Por enviar')?.textContent).toContain('1');
    expect(boton('Entregados')?.textContent).toContain('1');
  });

  it('dice qué va dentro, a quién y cuánto se cobra en la puerta', () => {
    const texto = montar([envioDePrueba()]).el.querySelector('.tarjeta-envio')!.textContent;

    expect(texto).toContain('2 × Mouse');
    expect(texto).toContain('Ana Pérez');
    expect(texto).toMatch(/Cobrar S\/ 115\.00/);
  });

  it('lo ya pagado no pide cobrar', () => {
    const { el } = montar([envioDePrueba({ contraEntrega: false, aCobrar: 0 })]);

    expect(el.textContent).not.toContain('Cobrar');
  });

  it('el botón ofrece solo el paso que toca', () => {
    const { boton, cambios } = montar([envioDePrueba()]);

    expect(boton('Marcar entregado')).toBeUndefined();
    boton('Marcar en camino')!.click();

    expect(cambios).toHaveBeenCalledWith({
      envio: expect.objectContaining({ id: 1 }),
      estado: 'EN_TRANSITO',
    });
  });

  it('cancelar solo lo ve quien puede, y pide confirmarlo', () => {
    expect(montar([envioDePrueba()]).boton('Cancelar envío')).toBeUndefined();
    TestBed.resetTestingModule();

    const { boton, cambios, fixture } = montar([envioDePrueba()], true);
    boton('Cancelar envío')!.click();
    fixture.detectChanges();
    expect(cambios).not.toHaveBeenCalled();

    boton('Sí, cancelar')!.click();
    expect(cambios).toHaveBeenCalledWith(expect.objectContaining({ estado: 'CANCELADO' }));
  });
});
