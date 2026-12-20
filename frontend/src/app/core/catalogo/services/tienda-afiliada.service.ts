import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Pagina } from '../../shared';
import { RUTAS_CATALOGO } from '../catalogo.routes';
import {
  MiTienda,
  MiTiendaRequest,
  OrdenCatalogo,
  Producto,
  TiendaAfiliada,
  TiendaSupervisada,
} from '../models';

/**
 * Las tiendas de los vendedores: su página, su ficha y la supervisión.
 *
 * Sin caché local a propósito: una tienda suspendida tiene que desaparecer al momento,
 * no cuando venza la copia del navegador.
 */
@Injectable({ providedIn: 'root' })
export class TiendaAfiliadaService {
  private readonly http = inject(HttpClient);
  private readonly rutas = RUTAS_CATALOGO.tiendas;

  listar(page = 0, size = 24): Observable<Pagina<TiendaAfiliada>> {
    return this.http.get<Pagina<TiendaAfiliada>>(this.rutas.base, { params: { page, size } });
  }

  obtener(slug: string): Observable<TiendaAfiliada> {
    return this.http.get<TiendaAfiliada>(this.rutas.porSlug(slug));
  }

  productos(slug: string, page: number, size: number, orden: OrdenCatalogo): Observable<Pagina<Producto>> {
    return this.http.get<Pagina<Producto>>(this.rutas.productos(slug), { params: { page, size, orden } });
  }

  /** Quién vende el producto. `null` si es de la tienda madre. */
  delProducto(productoId: number): Observable<TiendaAfiliada | null> {
    return this.http.get<TiendaAfiliada | null>(this.rutas.delProducto(productoId));
  }

  /** La del vendedor que ha entrado. `null` si todavía no la ha creado. */
  mia(): Observable<MiTienda | null> {
    return this.http.get<MiTienda | null>(this.rutas.mia);
  }

  /** La crea la primera vez y la edita las demás. */
  guardar(dto: MiTiendaRequest): Observable<MiTienda> {
    return this.http.put<MiTienda>(this.rutas.mia, dto);
  }

  supervisar(): Observable<TiendaSupervisada[]> {
    return this.http.get<TiendaSupervisada[]>(this.rutas.admin);
  }

  suspender(id: number, motivo: string): Observable<TiendaSupervisada> {
    return this.http.post<TiendaSupervisada>(this.rutas.suspender(id), { motivo });
  }

  reactivar(id: number): Observable<TiendaSupervisada> {
    return this.http.post<TiendaSupervisada>(this.rutas.reactivar(id), null);
  }
}
