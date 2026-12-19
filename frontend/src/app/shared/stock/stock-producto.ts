import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { ErrorApi, InventarioService, MovimientoStock, TipoMovimiento } from '../../core';

const ETIQUETAS: Record<TipoMovimiento, string> = {
  ALTA: 'Alta',
  RESERVA: 'Venta',
  DEVOLUCION: 'Devolución',
  AJUSTE: 'Ajuste',
};

/** Ajustar el stock de un producto y ver su historial. Lo usan el panel y el colaborador. */
@Component({
  selector: 'app-stock-producto',
  imports: [DatePipe],
  templateUrl: './stock-producto.html',
  styleUrls: ['../../pages/admin/admin-tabla.css', './stock-producto.css'],
})
export class StockProducto implements OnInit {
  private inventario = inject(InventarioService);

  readonly productoId = input.required<number>();
  readonly nombre = input.required<string>();
  readonly stock = input.required<number>();
  /** `true` si lo abre un colaborador: va por las rutas de sus productos. */
  readonly propio = input(false);

  readonly cerrado = output<void>();
  readonly ajustado = output<void>();

  protected actual = linkedSignal(() => this.stock());
  protected entrada = signal(true);
  protected cantidad = signal('');
  protected motivo = signal('');
  protected guardando = signal(false);
  protected error = signal('');

  protected movimientos = signal<MovimientoStock[]>([]);
  protected pagina = signal(0);
  protected hayMas = signal(false);

  protected ajuste = computed(() => {
    const unidades = Number(this.cantidad());
    if (!Number.isInteger(unidades) || unidades <= 0) return 0;
    return this.entrada() ? unidades : -unidades;
  });
  protected resultado = computed(() => this.actual() + this.ajuste());
  protected puedeGuardar = computed(
    () =>
      !this.guardando() &&
      this.ajuste() !== 0 &&
      this.resultado() >= 0 &&
      this.motivo().trim().length > 0,
  );

  ngOnInit(): void {
    this.cargar(0);
  }

  protected etiqueta(tipo: TipoMovimiento): string {
    return ETIQUETAS[tipo];
  }

  protected guardar(evento: Event): void {
    evento.preventDefault();
    if (!this.puedeGuardar()) return;

    this.guardando.set(true);
    this.error.set('');
    const dto = { cantidad: this.ajuste(), motivo: this.motivo().trim() };
    this.inventario.ajustar(this.productoId(), dto, this.propio()).subscribe({
      next: (item) => {
        this.guardando.set(false);
        this.actual.set(item.stock);
        this.cantidad.set('');
        this.motivo.set('');
        this.ajustado.emit();
        this.cargar(0);
      },
      error: (e: ErrorApi) => {
        this.guardando.set(false);
        this.error.set(e.mensaje);
      },
    });
  }

  protected cargar(pagina: number): void {
    this.inventario.movimientos(this.productoId(), this.propio(), pagina).subscribe({
      next: (p) => {
        this.movimientos.update((previos) => (pagina === 0 ? p.content : [...previos, ...p.content]));
        this.pagina.set(p.number);
        this.hayMas.set(p.number + 1 < p.totalPages);
      },
      error: (e: ErrorApi) => this.error.set(e.mensaje),
    });
  }
}
