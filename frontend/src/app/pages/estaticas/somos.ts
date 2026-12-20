import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import {
  EnvioService,
  Marca,
  MarcaService,
  PreguntaFrecuente,
  PreguntaService,
  TiendaService,
  marcasConProductos,
} from '../../core';
import { PortadaVista } from '../../shared/portada-vista/portada-vista';

/** Quiénes somos: el texto, las preguntas y las marcas que hay guardadas. */
@Component({
  selector: 'app-somos',
  imports: [PortadaVista, RouterLink],
  templateUrl: './somos.html',
  styleUrl: './estaticas.css',
})
export class Somos {
  protected readonly tienda = inject(TiendaService).datos;
  protected readonly preguntas = toSignal(
    inject(PreguntaService)
      .listar()
      .pipe(catchError(() => of([] as PreguntaFrecuente[]))),
    { initialValue: [] },
  );
  protected readonly tarifa = toSignal(
    inject(EnvioService)
      .tarifa()
      .pipe(catchError(() => of(null))),
  );
  private readonly todas = toSignal(
    inject(MarcaService)
      .listar()
      .pipe(catchError(() => of([] as Marca[]))),
    { initialValue: [] },
  );
  protected readonly marcas = computed(() => marcasConProductos(this.todas()));
}
