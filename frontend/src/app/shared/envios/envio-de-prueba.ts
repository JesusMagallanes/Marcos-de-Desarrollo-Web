import { Envio } from '../../core';

/** Un envío para las pruebas; cada una cambia solo lo que le importa. */
export function envioDePrueba(cambios: Partial<Envio> = {}): Envio {
  return {
    id: 1,
    pedidoId: 7,
    numeroPedido: 'SZ-000007',
    fecha: '2026-12-01T15:00:00Z',
    parteId: 11,
    propietarioId: null,
    tienda: 'SmartZone',
    articulos: [
      {
        productoId: 4,
        productoNombre: 'Mouse',
        imagen: null,
        cantidad: 2,
        precioUnitario: 50,
        total: 100,
        parteId: 11,
      },
    ],
    subtotal: 100,
    costoEnvio: 15,
    contraEntrega: true,
    aCobrar: 115,
    direccion: 'Av. Lima 123, Miraflores',
    estadoEnvio: 'PENDIENTE',
    fechaEnvioProgramado: null,
    fechaEnvioEntregado: null,
    referencia: null,
    telefonoContacto: '999888777',
    receptorNombre: 'Ana Pérez',
    calle: 'Av. Lima',
    numero: '123',
    codigoPostal: '15074',
    distrito: 'Miraflores',
    provincia: 'Lima',
    departamento: 'Lima',
    pais: 'Perú',
    distanciaKm: null,
    minutosEstimados: null,
    distanciaEsEstimada: null,
    ...cambios,
  };
}
