import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { DescubrimientoService } from '../../descubrimiento';
import { RUTAS_COMPRAS } from '../compras.routes';
import { AgregarItemRequest, CambiarCantidadRequest, Carrito, CarritoItem, GrupoDelCarrito, TiendaDelCarrito } from '../models';
// Dependencia cruzada legítima: el carrito solo se pide si hay sesión.
import { AuthService } from '../../usuarios/services/auth.service';

/** Carrito — módulo `compras` del backend. */
@Injectable({ providedIn: 'root' })
export class CarritoService {
  private readonly http = inject(HttpClient);
  private readonly descubrimiento = inject(DescubrimientoService);
  private readonly auth = inject(AuthService);

  private readonly itemsSig = signal<CarritoItem[]>([]);
  private readonly subtotalSig = signal(0);
  private readonly costoEnvioSig = signal(0);
  private readonly totalSig = signal(0);
  private readonly envioGratisDesdeSig = signal(0);
  private readonly tiendasSig = signal<TiendaDelCarrito[]>([]);

  readonly items = this.itemsSig.asReadonly();
  readonly subtotal = this.subtotalSig.asReadonly();

  /*
   * Envío y total tal como los devuelve el backend.
   *
   * Se calculaban aquí, sumando la copia local del umbral y del costo. El
   * problema no era la duplicación en sí: era que el backend cobraba otra cosa
   * —el subtotal pelado— así que el número que el comprador leía antes de pagar
   * y el que se le cobraba salían de dos reglas distintas. Ahora hay una sola, y
   * está donde se cobra.
   */
  readonly costoEnvio = this.costoEnvioSig.asReadonly();
  readonly total = this.totalSig.asReadonly();

  readonly cantidadTotal = computed(() =>
    this.itemsSig().reduce((acc, i) => acc + i.cantidad, 0),
  );
  readonly vacio = computed(() => this.itemsSig().length === 0);

  /** Los productos por tienda: cada una envía lo suyo y lo cobra aparte. */
  readonly grupos = computed<GrupoDelCarrito[]>(() =>
    this.tiendasSig().map((t) => ({
      ...t,
      items: this.itemsSig().filter((i) => i.propietarioId === t.propietarioId),
      faltaParaEnvioGratis: Math.max(0, (t.envioGratisDesde ?? 0) - t.subtotal),
    })),
  );

  /*
   * Cuánto falta para el envío gratis. La resta se hace aquí porque es un mensaje
   * para animar a llenar el carrito; el umbral viene con el carrito.
   */
  readonly faltaParaEnvioGratis = computed(() =>
    Math.max(0, this.envioGratisDesdeSig() - this.subtotalSig()),
  );
  /** Lo mismo en porcentaje, para la barra. */
  readonly avanceEnvioGratis = computed(() =>
    this.envioGratisDesdeSig() ? Math.min(100, (this.subtotalSig() * 100) / this.envioGratisDesdeSig()) : 100,
  );

  /** Sincroniza el estado local. No llama al backend si no hay sesión. */
  refrescar(): void {
    if (!this.auth.autenticado()) {
      this.vaciarLocal();
      return;
    }
    this.obtener().subscribe({ error: () => this.vaciarLocal() });
  }

  /** GET /api/carrito — lo crea vacío si el usuario aún no tenía. */
  obtener(): Observable<Carrito> {
    return this.http.get<Carrito>(RUTAS_COMPRAS.carrito.base).pipe(tap((c) => this.aplicar(c)));
  }

  /**
   * POST /api/carrito/items El backend valida contra catálogo antes de guardar: 404 si
   * el producto no existe, 409 si se pide más de lo que hay en stock.
   */
  agregar(productoId: number, cantidad = 1): Observable<Carrito> {
    const cuerpo: AgregarItemRequest = { productoId, cantidad };
    return this.http.post<Carrito>(RUTAS_COMPRAS.carrito.items, cuerpo).pipe(
      tap((c) => this.aplicar(c)),
      /*
       * Anadir al carrito es una senal muy predictiva, asi que se registra.
       *
       * Va DESPUES de que el backend acepte —dentro del `tap` de exito— y no al
       * pulsar el boton: si el producto se quedo sin stock y la peticion falla,
       * no hubo interes que registrar, hubo un intento fallido.
       *
       * El servicio de descubrimiento traga sus propios errores, asi que esto
       * no puede tumbar la operacion de carrito.
       */
      tap(() => this.descubrimiento.agregadoAlCarrito(productoId)),
    );
  }

  /** PUT /api/carrito/items/{itemId} — 409 si supera el stock disponible. */
  cambiarCantidad(itemId: number, cantidad: number): Observable<Carrito> {
    const cuerpo: CambiarCantidadRequest = { cantidad };
    return this.http
      .put<Carrito>(RUTAS_COMPRAS.carrito.item(itemId), cuerpo)
      .pipe(tap((c) => this.aplicar(c)));
  }

  /**
   * DELETE /api/carrito/items/{itemId} El backend busca por id de ítem Y de carrito a la
   * vez, así que un id ajeno devuelve 404 en vez de borrar el ítem de otro usuario.
   */
  eliminar(itemId: number): Observable<Carrito> {
    return this.http
      .delete<Carrito>(RUTAS_COMPRAS.carrito.item(itemId))
      .pipe(tap((c) => this.aplicar(c)));
  }

  /** DELETE /api/carrito — vacía el carrito entero. */
  vaciar(): Observable<Carrito> {
    return this.http.delete<Carrito>(RUTAS_COMPRAS.carrito.base).pipe(tap((c) => this.aplicar(c)));
  }

  private aplicar(c: Carrito): void {
    this.itemsSig.set(c.items ?? []);
    this.subtotalSig.set(c.subtotal ?? 0);
    this.costoEnvioSig.set(c.costoEnvio ?? 0);
    this.totalSig.set(c.total ?? c.subtotal ?? 0);
    this.envioGratisDesdeSig.set(c.envioGratisDesde ?? 0);
    this.tiendasSig.set(c.tiendas ?? []);
  }

  private vaciarLocal(): void {
    this.itemsSig.set([]);
    this.subtotalSig.set(0);
    this.costoEnvioSig.set(0);
    this.totalSig.set(0);
    this.tiendasSig.set([]);
  }
}
