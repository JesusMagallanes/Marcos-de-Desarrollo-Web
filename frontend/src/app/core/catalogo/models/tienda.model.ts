/** Los datos de la tienda y sus preguntas frecuentes — módulo `catalogo` del backend. */

export const REDES_SOCIALES = ['FACEBOOK', 'INSTAGRAM', 'TIKTOK', 'X', 'YOUTUBE', 'LINKEDIN'] as const;

export type RedSocial = (typeof REDES_SOCIALES)[number];

export const ETIQUETA_RED: Record<RedSocial, string> = {
  FACEBOOK: 'Facebook',
  INSTAGRAM: 'Instagram',
  TIKTOK: 'TikTok',
  X: 'X',
  YOUTUBE: 'YouTube',
  LINKEDIN: 'LinkedIn',
};

export interface Tienda {
  nombre: string;
  /** El titular de la portada y la frase que lo acompaña. */
  titular: string;
  presentacion: string;
  portadaUrl: string | null;
  descripcion: string | null;
  informacionEnvio: string | null;
  telefono: string | null;
  /** Solo dígitos, con código de país. */
  whatsapp: string | null;
  correo: string | null;
  horario: string | null;
  /** Solo las redes que la tienda tiene. */
  redes: Partial<Record<RedSocial, string>>;
}

export type TiendaRequest = Tienda;

/** Una forma de contactar con la tienda, ya con su enlace. */
export interface Contacto {
  tipo: 'whatsapp' | 'telefono' | 'correo';
  texto: string;
  enlace: string;
}

/** Los contactos que la tienda ha rellenado. Lo que falta, no sale. */
export function contactosDe(tienda: Tienda | null): Contacto[] {
  const lista: Contacto[] = [];
  if (tienda?.whatsapp) {
    lista.push({
      tipo: 'whatsapp',
      texto: 'Escríbenos por WhatsApp',
      enlace: `https://wa.me/${tienda.whatsapp}`,
    });
  }
  if (tienda?.telefono) {
    lista.push({
      tipo: 'telefono',
      texto: tienda.telefono,
      enlace: `tel:${tienda.telefono.replace(/[^0-9+]/g, '')}`,
    });
  }
  if (tienda?.correo) {
    lista.push({ tipo: 'correo', texto: tienda.correo, enlace: `mailto:${tienda.correo}` });
  }
  return lista;
}

/** Las redes de la tienda, en un orden fijo. */
export function redesDe(tienda: Tienda | null): { red: RedSocial; etiqueta: string; url: string }[] {
  return REDES_SOCIALES.flatMap((red) => {
    const url = tienda?.redes?.[red];
    return url ? [{ red, etiqueta: ETIQUETA_RED[red], url }] : [];
  });
}

export interface PreguntaFrecuente {
  id: number;
  pregunta: string;
  respuesta: string;
  posicion: number;
  /** Sin publicar, solo se ve en el panel. */
  publicada: boolean;
}

export type PreguntaRequest = Omit<PreguntaFrecuente, 'id'>;
