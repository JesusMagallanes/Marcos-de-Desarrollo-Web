import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { CacheLecturaService, TTL } from '../../offline';
import { RUTAS_CATALOGO } from '../catalogo.routes';
import { Tienda, TiendaRequest } from '../models';

/**
 * Los datos de la tienda: portada, contacto y redes.
 *
 * Una sola señal para todos: los usan el pie, la cabecera, la portada y las páginas
 * informativas, y tenerlos escritos en cada una fue como acabaron dando teléfonos
 * distintos.
 */
@Injectable({ providedIn: 'root' })
export class TiendaService {
  private readonly http = inject(HttpClient);
  private readonly cache = inject(CacheLecturaService);

  private readonly datosSig = signal<Tienda | null>(null);
  /** `null` mientras no llegan, o si el servidor no responde: quien los pinta deja el hueco. */
  readonly datos = this.datosSig.asReadonly();

  constructor() {
    this.cache
      .obtener('tienda:datos', TTL.tienda, () => this.http.get<Tienda>(RUTAS_CATALOGO.tienda))
      .subscribe({ next: (t) => this.datosSig.set(t), error: () => undefined });
  }

  /** PUT /api/tienda — con permiso TIENDA_GESTIONAR. Lo guardado se ve al momento. */
  actualizar(dto: TiendaRequest): Observable<Tienda> {
    return this.http.put<Tienda>(RUTAS_CATALOGO.tienda, dto).pipe(
      tap((t) => {
        this.datosSig.set(t);
        void this.cache.invalidar('tienda');
      }),
    );
  }
}
