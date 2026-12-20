/** Módulo `catalogo` del backend. */
export interface Categoria {
  id: number;
  name: string;
  /** Identificador de la URL pública: /categoria/{slug}. */
  slug: string;
  description: string;
  /** Nombre de ícono de FontAwesome, sin el prefijo (p. ej. "laptop"). */
  icono: string | null;
  /**
   * Categoría que la contiene; null si es raíz del árbol.
   *
   * La taxonomía era plana y pasó a ser jerárquica en la migración V18:
   * «Tecnología › Computación › Laptops». Ver `docs/modelo-datos.md`.
   */
  padreId?: number | null;
  /** Foto de su tarjeta y de su página; sin ella se usa el ícono. */
  imagenUrl: string | null;
  /** Productos publicados en ella y en lo que cuelga de ella. */
  totalProductos: number;
}

export interface CategoriaRequest {
  name: string;
  slug: string;
  description: string;
  icono: string | null;
  imagenUrl?: string | null;
  /** Dónde colgarla. Omitirlo o mandar null la deja como raíz. */
  padreId?: number | null;
}

/** Ícono de respaldo cuando la categoría no trae uno. */
export const ICONO_CATEGORIA_POR_DEFECTO = 'tag';

export function iconoCategoria(categoria: Pick<Categoria, 'icono'>): string {
  return `fa-solid fa-${categoria.icono?.trim() || ICONO_CATEGORIA_POR_DEFECTO}`;
}

/** El backend valida este mismo patrón; se comparte para no duplicarlo. */
export const PATRON_SLUG = /^[a-z0-9-]+$/;

/** Genera un slug a partir del nombre. */
export function generarSlug(nombre: string): string {
  return nombre
    .toLowerCase()
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/(^-|-$)/g, '');
}
