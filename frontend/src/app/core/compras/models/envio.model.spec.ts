import { describe, expect, it } from 'vitest';
import {
  CLASE_ESTADO_ENVIO,
  ETIQUETA_ESTADO_ENVIO,
  EstadoEnvio,
  esEstadoFinalEnvio,
  siguienteEstadoEnvio,
} from './envio.model';

/** Los mismos pasos que valida el backend: si se desincronizan, un botón acaba en un 409. */
describe('máquina de estados del envío', () => {
  const TODOS = Object.keys(ETIQUETA_ESTADO_ENVIO) as EstadoEnvio[];

  it('primero sale y luego se entrega', () => {
    expect(siguienteEstadoEnvio('PENDIENTE')).toBe('EN_TRANSITO');
    expect(siguienteEstadoEnvio('EN_TRANSITO')).toBe('ENTREGADO');
  });

  it('lo entregado y lo cancelado no se mueven más', () => {
    expect(TODOS.filter(esEstadoFinalEnvio)).toEqual(['ENTREGADO', 'CANCELADO']);
    expect(siguienteEstadoEnvio('ENTREGADO')).toBeNull();
    expect(siguienteEstadoEnvio('CANCELADO')).toBeNull();
  });

  it('todos los estados tienen etiqueta y clase', () => {
    for (const estado of TODOS) {
      expect(ETIQUETA_ESTADO_ENVIO[estado]).toBeTruthy();
      expect(CLASE_ESTADO_ENVIO[estado]).toBeTruthy();
    }
  });
});
