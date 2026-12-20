import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { combineLatest } from 'rxjs';
import { OrdenCatalogo, Producto, TiendaAfiliada, TiendaAfiliadaService } from '../../core';
import { Cargando } from '../../shared/cargando/cargando';
import { LogoTienda } from '../../shared/logo-tienda/logo-tienda';
import { ProductoCard } from '../../shared/producto-card/producto-card';

const ORDENES: readonly { valor: OrdenCatalogo; etiqueta: string }[] = [
  { valor: 'relevancia', etiqueta: 'Más relevantes' },
  { valor: 'precio-asc', etiqueta: 'Precio: de menor a mayor' },
  { valor: 'precio-desc', etiqueta: 'Precio: de mayor a menor' },
  { valor: 'novedad', etiqueta: 'Más nuevos' },
  { valor: 'nombre-asc', etiqueta: 'Nombre: de la A a la Z' },
];

/** La página pública de una tienda afiliada: quién es, cómo envía y lo que vende. */
@Component({
  selector: 'app-tienda-pagina',
  imports: [RouterLink, CurrencyPipe, Cargando, LogoTienda, ProductoCard],
  templateUrl: './tienda-pagina.html',
  styleUrl: './tienda-pagina.css',
})
export class TiendaPagina {
  private ruta = inject(ActivatedRoute);
  private router = inject(Router);
  private titulo = inject(Title);
  private tiendas = inject(TiendaAfiliadaService);

  private static readonly POR_PAGINA = 12;

  protected readonly ordenes = ORDENES;
  protected cargando = signal(true);
  protected cargandoProductos = signal(true);
  protected noDisponible = signal(false);
  protected tienda = signal<TiendaAfiliada | null>(null);
  protected productos = signal<Producto[]>([]);
  protected pagina = signal(0);
  protected totalPaginas = signal(0);
  protected orden = signal<OrdenCatalogo>('relevancia');
  /** «marzo de 2026». La app no carga el idioma español de Angular, y el navegador ya lo sabe. */
  protected desde = computed(() => {
    const t = this.tienda();
    return t
      ? new Intl.DateTimeFormat('es-PE', { month: 'long', year: 'numeric' }).format(new Date(t.creadaEn))
      : '';
  });
  protected paginas = computed(() => Array.from({ length: this.totalPaginas() }, (_, i) => i));

  private slug = '';

  constructor() {
    // La URL manda: así atrás, recargar y compartir el enlace dan la misma vista.
    combineLatest([this.ruta.paramMap, this.ruta.queryParamMap])
      .pipe(takeUntilDestroyed())
      .subscribe(([p, q]) => {
        const orden = ORDENES.find((o) => o.valor === q.get('orden'));
        this.orden.set(orden?.valor ?? 'relevancia');
        this.pagina.set(Math.max(0, Math.trunc(Number(q.get('page'))) || 0));
        const slug = p.get('slug') ?? '';
        if (slug === this.slug) {
          if (!this.noDisponible()) this.cargarProductos();
        } else {
          this.slug = slug;
          this.cargarTienda();
        }
      });
  }

  private cargarTienda(): void {
    this.cargando.set(true);
    this.noDisponible.set(false);
    this.tiendas.obtener(this.slug).subscribe({
      next: (t) => {
        this.tienda.set(t);
        this.titulo.setTitle(`${t.nombre} — SmartZone`);
        this.cargando.set(false);
        this.cargarProductos();
      },
      error: () => {
        this.noDisponible.set(true);
        this.cargando.set(false);
      },
    });
  }

  private cargarProductos(): void {
    this.cargandoProductos.set(true);
    this.tiendas
      .productos(this.slug, this.pagina(), TiendaPagina.POR_PAGINA, this.orden())
      .subscribe({
        next: (p) => {
          this.productos.set(p.content);
          this.totalPaginas.set(p.totalPages);
          this.cargandoProductos.set(false);
        },
        error: () => {
          this.productos.set([]);
          this.totalPaginas.set(0);
          this.cargandoProductos.set(false);
        },
      });
  }

  protected ordenar(orden: string): void {
    this.navegar(orden, 0);
  }

  protected irAPagina(n: number): void {
    if (n < 0 || n >= this.totalPaginas()) return;
    this.navegar(this.orden(), n);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  private navegar(orden: string, page: number): void {
    this.router.navigate([], {
      relativeTo: this.ruta,
      queryParams: {
        ...(orden !== 'relevancia' ? { orden } : {}),
        ...(page > 0 ? { page } : {}),
      },
    });
  }
}
