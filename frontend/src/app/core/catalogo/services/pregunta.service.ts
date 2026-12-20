import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RUTAS_CATALOGO } from '../catalogo.routes';
import { PreguntaFrecuente, PreguntaRequest } from '../models';

/** Preguntas frecuentes — módulo `catalogo` del backend. La caché la pone `cacheInterceptor`. */
@Injectable({ providedIn: 'root' })
export class PreguntaService {
  private readonly http = inject(HttpClient);

  /** GET /api/preguntas — público, solo las publicadas. */
  listar(): Observable<PreguntaFrecuente[]> {
    return this.http.get<PreguntaFrecuente[]>(RUTAS_CATALOGO.preguntas.base);
  }

  /** GET /api/preguntas/admin/todas — incluye las que no están publicadas. */
  listarTodas(): Observable<PreguntaFrecuente[]> {
    return this.http.get<PreguntaFrecuente[]>(RUTAS_CATALOGO.preguntas.todas);
  }

  crear(dto: PreguntaRequest): Observable<PreguntaFrecuente> {
    return this.http.post<PreguntaFrecuente>(RUTAS_CATALOGO.preguntas.base, dto);
  }

  actualizar(id: number, dto: PreguntaRequest): Observable<PreguntaFrecuente> {
    return this.http.put<PreguntaFrecuente>(RUTAS_CATALOGO.preguntas.porId(id), dto);
  }

  eliminar(id: number): Observable<void> {
    return this.http.delete<void>(RUTAS_CATALOGO.preguntas.porId(id));
  }
}
