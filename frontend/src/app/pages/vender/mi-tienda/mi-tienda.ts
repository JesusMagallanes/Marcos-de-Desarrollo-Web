import { Component, OnDestroy, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ErrorApi, EstadoPeticion, MiTienda, TiendaAfiliadaService } from '../../../core';
import { Cargando } from '../../../shared/cargando/cargando';
import { SubirImagen } from '../../../shared/imagen/subir-imagen';
import { LogoTienda } from '../../../shared/logo-tienda/logo-tienda';

/** Soles, con hasta dos decimales. Vacío vale: es «no he puesto nada». */
const IMPORTE = Validators.pattern(/^\d{1,6}([.,]\d{1,2})?$/);

function aImporte(texto: string): number | null {
  return texto ? Number(texto.replace(',', '.')) : null;
}

/** El vendedor crea y edita su tienda. */
@Component({
  selector: 'app-mi-tienda',
  imports: [ReactiveFormsModule, RouterLink, Cargando, LogoTienda, SubirImagen],
  templateUrl: './mi-tienda.html',
  styleUrl: './mi-tienda.css',
})
export class PaginaMiTienda implements OnDestroy {
  private tiendas = inject(TiendaAfiliadaService);

  protected estado = new EstadoPeticion(5000);
  protected guardando = signal(false);
  /** `null`: todavía no la ha creado. */
  protected tienda = signal<MiTienda | null>(null);

  protected form = inject(FormBuilder).nonNullable.group({
    nombre: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(120)]],
    descripcion: ['', Validators.maxLength(1000)],
    informacionEnvio: ['', Validators.maxLength(500)],
    costoEnvio: ['', IMPORTE],
    envioGratisDesde: ['', IMPORTE],
    logoUrl: ['', Validators.maxLength(1000)],
    portadaUrl: ['', Validators.maxLength(1000)],
  });

  constructor() {
    this.estado.iniciar();
    this.tiendas.mia().subscribe({
      next: (t) => {
        if (t) this.mostrar(t);
        this.estado.exito();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  ngOnDestroy(): void {
    this.estado.destruir();
  }

  protected guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const nueva = this.tienda() === null;
    this.guardando.set(true);
    this.estado.limpiarError();
    this.tiendas
      .guardar({
        nombre: v.nombre,
        descripcion: v.descripcion || null,
        informacionEnvio: v.informacionEnvio || null,
        costoEnvio: aImporte(v.costoEnvio),
        // Sin tarifa propia vale la de SmartZone, con su propio umbral.
        envioGratisDesde: v.costoEnvio ? aImporte(v.envioGratisDesde) : null,
        logoUrl: v.logoUrl || null,
        portadaUrl: v.portadaUrl || null,
      })
      .subscribe({
        next: (t) => {
          this.mostrar(t);
          this.guardando.set(false);
          this.estado.mostrarAviso(nueva ? 'Tienda creada. Ya puedes publicar productos.' : 'Cambios guardados.');
        },
        error: (e: ErrorApi) => {
          this.guardando.set(false);
          this.estado.fallo(e);
        },
      });
  }

  private mostrar(t: MiTienda): void {
    this.tienda.set(t);
    this.form.reset({
      nombre: t.nombre,
      descripcion: t.descripcion ?? '',
      informacionEnvio: t.informacionEnvio ?? '',
      costoEnvio: t.costoEnvio?.toString() ?? '',
      envioGratisDesde: t.envioGratisDesde?.toString() ?? '',
      logoUrl: t.logoUrl ?? '',
      portadaUrl: t.portadaUrl ?? '',
    });
  }
}
