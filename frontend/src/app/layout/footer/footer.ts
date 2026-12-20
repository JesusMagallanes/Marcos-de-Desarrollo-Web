import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable, catchError, of } from 'rxjs';
import {
  CategoriaService,
  GuiaService,
  MarcaService,
  MetodoPagoService,
  TiendaService,
  contactosDe,
  iconoMetodoPago,
  marcasConProductos,
  redesDe,
} from '../../core';
import { IconoRed } from '../../shared/icono-red/icono-red';

/**
 * El pie de la página. Todo sale de la API: una columna sin nada que enseñar no
 * aparece, así que ningún enlace lleva a un sitio vacío.
 */
@Component({
  selector: 'app-footer',
  imports: [RouterLink, IconoRed],
  templateUrl: './footer.html',
  styleUrl: './footer.css',
})
export class Footer {
  /** Cuántas caben en el pie sin que la columna se vuelva una lista interminable. */
  static readonly MAXIMO_CATEGORIAS = 12;
  static readonly MAXIMO_MARCAS = 6;

  protected readonly anio = new Date().getFullYear();
  protected readonly iconoMetodoPago = iconoMetodoPago;

  protected readonly tienda = inject(TiendaService).datos;
  protected readonly contactos = computed(() => contactosDe(this.tienda()));
  protected readonly redes = computed(() => redesDe(this.tienda()));
  protected readonly reclamos = computed(() => {
    const correo = this.tienda()?.correo;
    return correo ? `mailto:${correo}?subject=Libro%20de%20reclamaciones` : null;
  });

  private readonly categorias = oVacia(inject(CategoriaService).listar());
  private readonly todasLasMarcas = oVacia(inject(MarcaService).listar());
  protected readonly guias = oVacia(inject(GuiaService).listar());
  protected readonly metodosPago = oVacia(inject(MetodoPagoService).listar());

  /**
   * Las categorías del pie: las hojas del árbol que tienen productos.
   *
   * La raíz y las intermedias solo agrupan a otras; para eso está el menú.
   */
  protected readonly categoriasPie = computed(() => {
    const todas = this.categorias();
    const conHijos = new Set(todas.map((c) => c.padreId).filter((id) => id != null));
    return todas
      .filter((c) => c.totalProductos > 0 && !conHijos.has(c.id))
      .sort((a, b) => a.name.localeCompare(b.name, 'es'))
      .slice(0, Footer.MAXIMO_CATEGORIAS);
  });

  protected readonly marcas = computed(() =>
    marcasConProductos(this.todasLasMarcas()).slice(0, Footer.MAXIMO_MARCAS),
  );
}

/** Si una lista no llega, su columna no sale: el pie no puede romper la página. */
function oVacia<T>(lista: Observable<T[]>) {
  return toSignal(lista.pipe(catchError(() => of([] as T[]))), { initialValue: [] as T[] });
}
