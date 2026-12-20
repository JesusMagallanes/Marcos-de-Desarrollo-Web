import { Type, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it } from 'vitest';
import {
  EnvioService,
  MarcaService,
  MetodoPagoService,
  PreguntaService,
  Tienda,
  TiendaService,
} from '../../core';
import { Canales } from './canales';
import { MetodosPago } from './metodos-pago';
import { Somos } from './somos';

/** Las páginas informativas cuentan lo que hay guardado, no un texto escrito en el HTML. */
describe('Páginas informativas', () => {
  const tienda = signal<Partial<Tienda> | null>(null);

  beforeEach(() => {
    tienda.set({
      nombre: 'SmartZone', descripcion: 'Somos una tienda de prueba', informacionEnvio: 'Llegamos a Ica',
      telefono: '+51 999 111 222', whatsapp: null, correo: 'hola@tienda.pe', horario: 'De lunes a lunes', redes: {},
    });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: TiendaService, useValue: { datos: tienda } },
        { provide: EnvioService, useValue: { tarifa: () => of({ umbralGratis: 350, costo: 9 }) } },
        { provide: MetodoPagoService, useValue: { listar: () => of([{ id: 1, name: 'Contra entrega', description: 'Efectivo al recibir', tipo: 'EFECTIVO' }]) } },
        { provide: PreguntaService, useValue: { listar: () => of([{ id: 4, pregunta: '¿Abren hoy?', respuesta: 'Sí', posicion: 1, publicada: true }]) } },
        { provide: MarcaService, useValue: { listar: () => of([
          { id: 7, name: 'Acer', totalProductos: 2 }, { id: 8, name: 'Nadie', totalProductos: 0 },
        ]) } },
      ],
    });
  });

  function montar<T>(pagina: Type<T>): HTMLElement {
    const fixture = TestBed.createComponent(pagina);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('Canales enseña solo los medios que la tienda tiene', () => {
    const el = montar(Canales);

    expect(el.textContent).toContain('+51 999 111 222');
    expect(el.textContent).toContain('De lunes a lunes');
    expect(el.textContent).not.toContain('WhatsApp');
    expect(el.textContent).not.toContain('Redes');
  });

  it('Métodos de pago enseña los dados de alta y la tarifa de envío', () => {
    const el = montar(MetodosPago);

    expect(el.querySelectorAll('.pago')).toHaveLength(1);
    expect(el.textContent).toContain('Efectivo al recibir');
    expect(el.textContent).toContain('350');
  });

  it('Somos trae su texto, sus preguntas y solo las marcas con productos', () => {
    const el = montar(Somos);

    expect(el.textContent).toContain('Somos una tienda de prueba');
    expect(el.textContent).toContain('¿Abren hoy?');
    expect(el.textContent).toContain('Llegamos a Ica');
    expect([...el.querySelectorAll('.marcas a')].map((a) => a.getAttribute('href'))).toEqual(['/buscar?marca=7']);
  });
});
