import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RUTAS_COMPRAS } from '../compras.routes';
import { CambioEstadoEnvio, Envio, EstadoEnvio, TarifaEnvio } from '../models';

/** Envíos — módulo `compras` del backend. */
@Injectable({ providedIn: 'root' })
export class EnvioService {
  private readonly http = inject(HttpClient);

  /** GET /api/envios — solo EMPLEADO o ADMINISTRADOR. */
  listar(estado?: EstadoEnvio): Observable<Envio[]> {
    let params = new HttpParams();
    if (estado) {
      params = params.set('estado', estado);
    }
    return this.http.get<Envio[]>(RUTAS_COMPRAS.envios.base, { params });
  }

  /** GET /api/envios/mios — los del usuario del token, resuelto del JWT. */
  mios(): Observable<Envio[]> {
    return this.http.get<Envio[]>(RUTAS_COMPRAS.envios.mios);
  }

  /** GET /api/envios/ventas — lo que tiene que enviar el vendedor del token. */
  ventas(): Observable<Envio[]> {
    return this.http.get<Envio[]>(RUTAS_COMPRAS.envios.ventas);
  }

  /** PATCH /api/envios/ventas/{id}/estado — solo los suyos, y sin cancelar. */
  cambiarMiVenta(id: number, estadoEnvio: EstadoEnvio): Observable<Envio> {
    const cuerpo: CambioEstadoEnvio = { estadoEnvio };
    return this.http.patch<Envio>(RUTAS_COMPRAS.envios.estadoVenta(id), cuerpo);
  }

  /** GET /api/envios/tarifa — pública: es la misma que cobra el checkout. */
  tarifa(): Observable<TarifaEnvio> {
    return this.http.get<TarifaEnvio>(RUTAS_COMPRAS.envios.tarifa);
  }

  /** PATCH /api/envios/{id}/estado — EMPLEADO o ADMINISTRADOR. */
  cambiarEstado(id: number, estadoEnvio: EstadoEnvio): Observable<Envio> {
    const cuerpo: CambioEstadoEnvio = { estadoEnvio };
    return this.http.patch<Envio>(RUTAS_COMPRAS.envios.estado(id), cuerpo);
  }
}
