import { RevisionFoto } from '../../../shared/ia/revision-foto';
import { ComoCorregir } from '../../../shared/ia/como-corregir';
import { Cargando } from '../../../shared/cargando/cargando';
import { SubirImagen } from '../../../shared/imagen/subir-imagen';
import { StockProducto } from '../../../shared/stock/stock-producto';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  Categoria,
  CategoriaService,
  ErrorApi,
  IaService,
  ImagenSubida,
  Marca,
  MarcaService,
  MiTienda,
  Producto,
  ProductoService,
  TiendaAfiliadaService,
} from '../../../core';

/**
 * Los productos de un colaborador.
 *
 * <p>Lo que distingue esta pantalla del panel de administración es que aquí
 * **publicar no es publicar**: lo que se guarda queda pendiente de revisión y no
 * se ve en la tienda hasta que alguien lo aprueba. Editar algo ya aprobado lo
 * devuelve a la cola, y eso hay que decirlo antes de guardar, no después.
 */
@Component({
  selector: 'app-mis-productos',
  imports: [RouterLink, CurrencyPipe, Cargando, SubirImagen, ComoCorregir, RevisionFoto, StockProducto],
  templateUrl: './mis-productos.html',
  styleUrl: './mis-productos.css',
})
export class MisProductos implements OnInit {
  private productos = inject(ProductoService);
  private categorias = inject(CategoriaService);
  private marcas = inject(MarcaService);
  private tiendas = inject(TiendaAfiliadaService);

  protected cargando = signal(true);
  protected guardando = signal(false);
  protected error = signal('');
  protected lista = signal<Producto[]>([]);
  /** `null`: no la ha creado, y sin tienda no se publica. `undefined`: aún no se sabe. */
  protected tienda = signal<MiTienda | null | undefined>(undefined);
  protected catalogoCategorias = signal<Categoria[]>([]);
  protected catalogoMarcas = signal<Marca[]>([]);

  /** `null` = no hay formulario abierto; `0` = uno nuevo. */
  protected editando = signal<number | null>(null);

  /** Producto cuyo stock se está ajustando. No pasa por revisión: la ficha no cambia. */
  protected ajustando = signal<Producto | null>(null);

  protected nombre = signal('');
  protected descripcion = signal('');
  protected precio = signal('');
  protected stock = signal('');
  protected categoriaId = signal<number | null>(null);
  protected marcaId = signal<number | null>(null);
  protected imagenes = signal('');

  protected ia = inject(IaService);
  protected redactando = signal(false);
  protected avisoRedaccion = signal('');

  /**
   * Borrador de descripción con IA a partir del nombre, la categoría y lo ya
   * escrito. Revisarlo es cosa del vendedor, y además pasa por moderación.
   */
  protected redactar(): void {
    const categoriaId = this.categoriaId();
    if (!this.nombre().trim() || !categoriaId) {
      this.avisoRedaccion.set('Escribe el nombre y elige la categoría primero.');
      return;
    }
    this.redactando.set(true);
    this.avisoRedaccion.set('');
    this.ia
      .redactar({
        nombre: this.nombre().trim(),
        categoriaId,
        marcaId: this.marcaId(),
        notas: this.descripcion().trim() || null,
      })
      .subscribe({
        next: (r) => {
          this.redactando.set(false);
          if (!r) {
            this.avisoRedaccion.set('La IA no pudo redactar ahora. Inténtalo en un momento.');
            return;
          }
          this.descripcion.set(r.descripcion);
          this.avisoRedaccion.set('Borrador listo: revísalo antes de guardar.');
        },
        error: (e: ErrorApi) => {
          this.redactando.set(false);
          this.avisoRedaccion.set(e.mensaje);
        },
      });
  }

  /** La última foto subida, para que la IA la revise. */
  protected ultimaFoto = signal<string | null>(null);

  /** Una foto subida se añade como una línea más; la primera sigue siendo la principal. */
  protected anadirImagen(imagen: ImagenSubida): void {
    this.ultimaFoto.set(imagen.url);
    const actual = this.imagenes().trim();
    this.imagenes.set(actual ? `${actual}
${imagen.url}` : imagen.url);
  }

  protected pendientes = computed(
    () => this.lista().filter((p) => p.estadoModeracion === 'PENDIENTE').length,
  );
  protected rechazados = computed(
    () => this.lista().filter((p) => p.estadoModeracion === 'RECHAZADO').length,
  );

  protected puedeGuardar = computed(
    () =>
      !this.guardando() &&
      this.nombre().trim().length >= 3 &&
      this.descripcion().trim().length > 0 &&
      Number(this.precio()) > 0 &&
      Number(this.stock()) >= 0 &&
      this.categoriaId() !== null,
  );

  ngOnInit(): void {
    this.cargar();
    this.tiendas.mia().subscribe({
      next: (t) => this.tienda.set(t),
      error: (e: ErrorApi) => this.error.set(e.mensaje),
    });
    this.categorias.listar().subscribe({ next: (c) => this.catalogoCategorias.set(c) });
    this.marcas.listar().subscribe({ next: (m) => this.catalogoMarcas.set(m) });
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.productos.mios().subscribe({
      next: (p) => {
        this.lista.set(p);
        this.cargando.set(false);
      },
      error: (e: ErrorApi) => {
        this.error.set(e.mensaje);
        this.cargando.set(false);
      },
    });
  }

  protected nuevo(): void {
    this.editando.set(0);
    this.nombre.set('');
    this.descripcion.set('');
    this.precio.set('');
    this.stock.set('');
    this.categoriaId.set(this.catalogoCategorias()[0]?.id ?? null);
    this.marcaId.set(null);
    this.imagenes.set('');
    this.error.set('');
  }

  protected editar(p: Producto): void {
    this.editando.set(p.id);
    this.nombre.set(p.name);
    this.descripcion.set(p.description);
    this.precio.set(String(p.precio));
    this.stock.set(String(p.stock));
    this.categoriaId.set(p.categoriaId);
    this.marcaId.set(p.marcaId);
    this.imagenes.set((p.imagenes ?? []).join('\n'));
    this.error.set('');
  }

  protected cancelar(): void {
    this.editando.set(null);
    this.error.set('');
  }

  protected guardar(): void {
    const id = this.editando();
    if (id === null || !this.puedeGuardar()) return;

    const dto = {
      name: this.nombre().trim(),
      description: this.descripcion().trim(),
      // El formulario no pide especificaciones: para un vendedor externo la
      // descripción basta, y un campo más es una barrera más.
      specifications: null,
      precio: Number(this.precio()),
      // Al editar no viaja: pisaría las ventas hechas con el formulario abierto.
      ...(id === 0 ? { stock: Number(this.stock()) } : {}),
      categoriaId: this.categoriaId()!,
      marcaId: this.marcaId(),
      imagenes: this.imagenes()
        .split('\n')
        .map((u) => u.trim())
        .filter(Boolean),
    };

    this.guardando.set(true);
    const peticion = id === 0 ? this.productos.crearMio(dto) : this.productos.actualizarMio(id, dto);

    peticion.subscribe({
      next: () => {
        this.guardando.set(false);
        this.editando.set(null);
        this.cargar();
      },
      error: (e: ErrorApi) => {
        this.guardando.set(false);
        this.error.set(e.mensaje);
      },
    });
  }

  protected eliminar(p: Producto): void {
    if (!confirm(`¿Eliminar "${p.name}"? No se puede deshacer.`)) return;

    this.productos.eliminarMio(p.id).subscribe({
      next: () => this.cargar(),
      error: (e: ErrorApi) => this.error.set(e.mensaje),
    });
  }
}
