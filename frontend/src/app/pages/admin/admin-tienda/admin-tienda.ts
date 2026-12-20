import { Component, OnDestroy, OnInit, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  ETIQUETA_RED,
  ErrorApi,
  EstadoPeticion,
  PreguntaFrecuente,
  PreguntaRequest,
  PreguntaService,
  REDES_SOCIALES,
  TiendaRequest,
  TiendaService,
} from '../../../core';
import { SubirImagen } from '../../../shared/imagen/subir-imagen';

/**
 * Lo que la web dice de la tienda: portada, contacto, redes y preguntas frecuentes.
 * Un campo vacío hace que ese dato deje de salir en la web.
 */
@Component({
  selector: 'app-admin-tienda',
  imports: [ReactiveFormsModule, SubirImagen],
  templateUrl: './admin-tienda.html',
  styleUrls: ['../admin-tabla.css', './admin-tienda.css'],
})
export class AdminTienda implements OnInit, OnDestroy {
  private fb = inject(FormBuilder).nonNullable;
  private tiendaService = inject(TiendaService);
  private preguntaService = inject(PreguntaService);

  protected readonly redes = REDES_SOCIALES;
  protected readonly etiquetaRed = ETIQUETA_RED;

  protected estado = new EstadoPeticion();
  protected guardando = signal(false);

  private enlace = () =>
    this.fb.control('', [Validators.maxLength(300), Validators.pattern(/^https:\/\/\S+$/)]);

  protected form = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    titular: ['', [Validators.required, Validators.maxLength(80)]],
    presentacion: ['', [Validators.required, Validators.maxLength(300)]],
    portadaUrl: ['', Validators.maxLength(1000)],
    descripcion: ['', Validators.maxLength(2000)],
    informacionEnvio: ['', Validators.maxLength(500)],
    telefono: ['', [Validators.maxLength(40), Validators.pattern(/^[0-9+() -]*$/)]],
    whatsapp: ['', Validators.pattern(/^\+?[0-9 ()-]{10,24}$/)],
    correo: ['', [Validators.email, Validators.maxLength(150)]],
    horario: ['', Validators.maxLength(160)],
    redes: this.fb.group({
      FACEBOOK: this.enlace(),
      INSTAGRAM: this.enlace(),
      TIKTOK: this.enlace(),
      X: this.enlace(),
      YOUTUBE: this.enlace(),
      LINKEDIN: this.enlace(),
    }),
  });

  protected preguntas = signal<PreguntaFrecuente[]>([]);
  protected editando = signal<PreguntaFrecuente | 'nueva' | null>(null);
  protected confirmandoId = signal<number | null>(null);
  protected formPregunta = this.fb.group({
    pregunta: ['', [Validators.required, Validators.maxLength(200)]],
    respuesta: ['', [Validators.required, Validators.maxLength(2000)]],
    posicion: [0, [Validators.required, Validators.min(0), Validators.max(999)]],
    publicada: [true],
  });

  constructor() {
    effect(() => {
      const t = this.tiendaService.datos();
      // Con el formulario a medias no se pisa lo escrito si llega una lectura más fresca.
      if (!t || this.form.dirty) return;
      this.form.reset({
        nombre: t.nombre,
        titular: t.titular,
        presentacion: t.presentacion,
        portadaUrl: t.portadaUrl ?? '',
        descripcion: t.descripcion ?? '',
        informacionEnvio: t.informacionEnvio ?? '',
        telefono: t.telefono ?? '',
        whatsapp: t.whatsapp ?? '',
        correo: t.correo ?? '',
        horario: t.horario ?? '',
        redes: t.redes,
      });
    });
  }

  ngOnInit(): void {
    this.cargarPreguntas();
  }

  ngOnDestroy(): void {
    this.estado.destruir();
  }

  protected ponerPortada(url: string): void {
    this.form.controls.portadaUrl.setValue(url);
    this.form.markAsDirty();
  }

  protected guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.guardando.set(true);
    this.estado.limpiarError();
    const v = this.form.getRawValue();
    const dto: TiendaRequest = {
      ...v,
      portadaUrl: v.portadaUrl || null,
      descripcion: v.descripcion || null,
      informacionEnvio: v.informacionEnvio || null,
      telefono: v.telefono || null,
      whatsapp: v.whatsapp || null,
      correo: v.correo || null,
      horario: v.horario || null,
    };
    this.tiendaService.actualizar(dto).subscribe({
      next: () => {
        this.form.markAsPristine();
        this.guardando.set(false);
        this.estado.mostrarAviso('Datos guardados. Ya se ven en la tienda.');
      },
      error: (e: ErrorApi) => {
        this.guardando.set(false);
        this.estado.fallo(e);
      },
    });
  }

  /* ── preguntas frecuentes ── */

  private cargarPreguntas(): void {
    this.preguntaService.listarTodas().subscribe({
      next: (p) => this.preguntas.set(p),
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  protected abrirPregunta(p: PreguntaFrecuente | null): void {
    const ultima = this.preguntas().reduce((max, x) => Math.max(max, x.posicion), 0);
    this.formPregunta.reset(
      p ?? { pregunta: '', respuesta: '', posicion: ultima + 1, publicada: true },
    );
    this.editando.set(p ?? 'nueva');
  }

  protected guardarPregunta(): void {
    if (this.formPregunta.invalid) {
      this.formPregunta.markAllAsTouched();
      return;
    }
    const actual = this.editando();
    const dto: PreguntaRequest = this.formPregunta.getRawValue();
    const peticion =
      actual && actual !== 'nueva'
        ? this.preguntaService.actualizar(actual.id, dto)
        : this.preguntaService.crear(dto);
    peticion.subscribe({
      next: () => {
        this.editando.set(null);
        this.estado.mostrarAviso('Pregunta guardada.');
        this.cargarPreguntas();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }

  protected eliminarPregunta(id: number): void {
    this.confirmandoId.set(null);
    this.preguntaService.eliminar(id).subscribe({
      next: () => {
        this.estado.mostrarAviso('Pregunta eliminada.');
        this.cargarPreguntas();
      },
      error: (e: ErrorApi) => this.estado.fallo(e),
    });
  }
}
