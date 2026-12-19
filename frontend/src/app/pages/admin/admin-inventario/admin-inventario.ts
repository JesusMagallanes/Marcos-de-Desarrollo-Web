import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import {
  ErrorApi,
  EstadoPeticion,
  InventarioService,
  ItemInventario,
  ResumenInventario,
  SituacionStock,
} from '../../../core';
import { Cargando } from '../../../shared/cargando/cargando';
import { ImagenCaida } from '../../../shared/imagen/imagen-caida';
import { StockProducto } from '../../../shared/stock/stock-producto';

const ETIQUETAS: Record<SituacionStock, string> = {
  AGOTADO: 'Agotado',
  BAJO: 'Por reponer',
  NORMAL: 'Con stock',
};

/** Qué hay, qué falta reponer y por qué cambió. Lo que menos tiene sale primero. */
@Component({
  selector: 'app-admin-inventario',
  imports: [Cargando, ImagenCaida, StockProducto],
  templateUrl: './admin-inventario.html',
  styleUrl: '../admin-tabla.css',
})
export class AdminInventario implements OnInit, OnDestroy {
  private inventario = inject(InventarioService);

  protected estado = new EstadoPeticion();
  protected items = signal<ItemInventario[]>([]);
  protected resumen = signal<ResumenInventario | null>(null);

  protected filtro = signal('');
  protected situacion = signal<SituacionStock | null>(null);
  protected pagina = signal(0);
  protected totalPaginas = signal(0);
  protected total = signal(0);

  protected abierto = signal<ItemInventario | null>(null);
  private espera?: ReturnType<typeof setTimeout>;

  ngOnInit(): void {
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.espera);
    this.estado.destruir();
  }

  protected etiqueta(situacion: SituacionStock): string {
    return ETIQUETAS[situacion];
  }

  protected ver(situacion: SituacionStock | null): void {
    this.situacion.set(situacion);
    this.irA(0);
  }

  /** Espera a que se deje de escribir: una petición por búsqueda, no por letra. */
  protected filtrar(texto: string): void {
    this.filtro.set(texto);
    clearTimeout(this.espera);
    this.espera = setTimeout(() => this.irA(0), 300);
  }

  protected irA(pagina: number): void {
    this.pagina.set(pagina);
    this.cargar();
  }

  protected cambiarMinimo(item: ItemInventario, campo: HTMLInputElement): void {
    const minimo = Number(campo.value);
    if (!Number.isInteger(minimo) || minimo < 0 || campo.value.trim() === '') {
      campo.value = String(item.stockMinimo);
      return;
    }
    if (minimo === item.stockMinimo) return;

    this.estado.limpiarError();
    this.inventario.fijarMinimo(item.productoId, minimo).subscribe({
      next: () => {
        this.estado.mostrarAviso(`Avisará con ${minimo} unidades o menos de ${item.nombre}.`);
        this.cargar();
      },
      error: (e: ErrorApi) => {
        campo.value = String(item.stockMinimo);
        this.estado.fallo(e);
      },
    });
  }

  protected cargar(): void {
    this.estado.iniciar();
    this.inventario.listar(this.filtro(), this.situacion(), this.pagina()).subscribe({
      next: (p) => {
        this.items.set(p.content);
        this.totalPaginas.set(p.totalPages);
        this.total.set(p.totalElements);
        this.estado.exito();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
    this.inventario.resumen().subscribe({
      next: (r) => this.resumen.set(r),
      error: () => this.resumen.set(null),
    });
  }
}
