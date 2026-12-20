import { Component, computed, inject } from '@angular/core';
import { TiendaService, contactosDe, redesDe } from '../../core';
import { IconoRed } from '../../shared/icono-red/icono-red';
import { PortadaVista } from '../../shared/portada-vista/portada-vista';

/** Cómo contactar con la tienda: los medios que ha rellenado en el panel, y ninguno más. */
@Component({
  selector: 'app-canales',
  imports: [PortadaVista, IconoRed],
  templateUrl: './canales.html',
  styleUrl: './estaticas.css',
})
export class Canales {
  protected readonly tienda = inject(TiendaService).datos;
  protected readonly contactos = computed(() => contactosDe(this.tienda()));
  protected readonly redes = computed(() => redesDe(this.tienda()));
}
