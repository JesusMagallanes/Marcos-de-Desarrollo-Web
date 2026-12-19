import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { acotarTamanoPagina, normalizarBusqueda } from '../../shared/config/limites';
import { Pagina } from '../../shared/models';
import { RUTAS_CATALOGO } from '../catalogo.routes';
import {
  AjusteStockRequest,
  ItemInventario,
  MovimientoStock,
  ResumenInventario,
  SituacionStock,
} from '../models';
import { ProductoService } from './producto.service';

/**
 * Inventario — módulo `catalogo` del backend. Nada se cachea: quien mira esta
 * pantalla necesita el número de ahora.
 *
 * `propio` distingue al colaborador, que solo alcanza sus productos, del personal.
 */
@Injectable({ providedIn: 'root' })
export class InventarioService {
  private readonly http = inject(HttpClient);
  private readonly productos = inject(ProductoService);

  /** GET /api/productos/inventario — lo que menos tiene, primero. */
  listar(
    texto: string,
    situacion: SituacionStock | null,
    page = 0,
    size = 25,
  ): Observable<Pagina<ItemInventario>> {
    let params = new HttpParams()
      .set('page', Math.max(0, page))
      .set('size', acotarTamanoPagina(size));
    const termino = normalizarBusqueda(texto);
    if (termino) params = params.set('q', termino);
    if (situacion) params = params.set('situacion', situacion);
    return this.http.get<Pagina<ItemInventario>>(RUTAS_CATALOGO.inventario.base, { params });
  }

  /** GET /api/productos/inventario/resumen */
  resumen(): Observable<ResumenInventario> {
    return this.http.get<ResumenInventario>(RUTAS_CATALOGO.inventario.resumen);
  }

  /** POST …/{id}/ajustes — 409 si se intenta sacar más de lo que hay. */
  ajustar(productoId: number, dto: AjusteStockRequest, propio = false): Observable<ItemInventario> {
    return this.http
      .post<ItemInventario>(RUTAS_CATALOGO.inventario.ajustes(productoId, propio), dto)
      .pipe(tap(() => this.productos.invalidar()));
  }

  /** PUT /api/productos/{id}/stock-minimo */
  fijarMinimo(productoId: number, minimo: number): Observable<ItemInventario> {
    return this.http.put<ItemInventario>(RUTAS_CATALOGO.inventario.minimo(productoId), { minimo });
  }

  /** GET …/{id}/movimientos — lo último, primero. */
  movimientos(productoId: number, propio = false, page = 0): Observable<Pagina<MovimientoStock>> {
    const params = new HttpParams().set('page', page).set('size', 20);
    return this.http.get<Pagina<MovimientoStock>>(
      RUTAS_CATALOGO.inventario.movimientos(productoId, propio),
      { params },
    );
  }
}
