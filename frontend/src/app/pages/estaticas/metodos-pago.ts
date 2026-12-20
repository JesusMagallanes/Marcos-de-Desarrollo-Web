import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { EnvioService, MetodoPagoService, iconoMetodoPago } from '../../core';
import { PortadaVista } from '../../shared/portada-vista/portada-vista';

/** Los métodos de pago del checkout y lo que cuesta el envío, tal como se cobran. */
@Component({
  selector: 'app-metodos-pago',
  imports: [PortadaVista],
  templateUrl: './metodos-pago.html',
  styleUrl: './estaticas.css',
})
export class MetodosPago {
  /** `null` si no se pudieron leer, que no es lo mismo que no tener ninguno. */
  protected readonly metodos = toSignal(
    inject(MetodoPagoService)
      .listar()
      .pipe(catchError(() => of(null))),
  );
  protected readonly tarifa = toSignal(
    inject(EnvioService)
      .tarifa()
      .pipe(catchError(() => of(null))),
  );
  protected readonly iconoMetodoPago = iconoMetodoPago;
}
