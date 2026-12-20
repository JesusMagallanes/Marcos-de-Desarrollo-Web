// Carga el catálogo de demostración a través de la API, como lo haría el panel.
//
//   node datos/catalogo/cargar.mjs             añade lo que falte
//   node datos/catalogo/cargar.mjs --limpiar   antes borra los productos sin foto
//
// Se puede repetir: un producto que ya existe (mismo nombre) se deja como está.
// Usa ADMIN_EMAIL y ADMIN_PASSWORD del entorno o del .env de la raíz.

import { readFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const AQUI = dirname(fileURLToPath(import.meta.url));
const API = process.env.API_URL ?? 'http://localhost:8080/api';
const SIN_FOTO = '/Img/img.png';
const DIAS_DE_OFERTA = 30;

async function credenciales() {
  const env = { ...process.env };
  const texto = await readFile(join(AQUI, '../../.env'), 'utf8').catch(() => '');
  for (const linea of texto.split(/\r?\n/)) {
    const m = linea.match(/^\s*(ADMIN_EMAIL|ADMIN_PASSWORD)\s*=\s*(.*?)\s*$/);
    if (m) env[m[1]] ??= m[2].replace(/^(['"])(.*)\1$/, '$2');
  }
  if (!env.ADMIN_EMAIL || !env.ADMIN_PASSWORD) {
    throw new Error('Faltan ADMIN_EMAIL y ADMIN_PASSWORD en el entorno o en .env');
  }
  return { email: env.ADMIN_EMAIL, password: env.ADMIN_PASSWORD };
}

let token = '';

async function pedir(metodo, ruta, cuerpo) {
  const esFormulario = cuerpo instanceof FormData;
  const r = await fetch(API + ruta, {
    method: metodo,
    headers: {
      ...(token && { Authorization: `Bearer ${token}` }),
      ...(cuerpo && !esFormulario && { 'Content-Type': 'application/json' }),
    },
    body: esFormulario || !cuerpo ? cuerpo : JSON.stringify(cuerpo),
  });
  if (r.status === 429) {
    await new Promise((seguir) => setTimeout(seguir, 1000 * (Number(r.headers.get('Retry-After')) || 20)));
    return pedir(metodo, ruta, cuerpo);
  }
  const texto = await r.text();
  if (!r.ok) {
    const error = new Error(`${metodo} ${ruta}: ${r.status} ${texto.slice(0, 300)}`);
    error.estado = r.status;
    throw error;
  }
  return texto ? JSON.parse(texto) : null;
}

async function todosLosProductos() {
  const todos = [];
  for (let page = 0; ; page++) {
    const p = await pedir('GET', `/productos?page=${page}&size=50`);
    todos.push(...p.content);
    if (page + 1 >= p.totalPages) return todos;
  }
}

async function subirFoto(clave) {
  const datos = await readFile(join(AQUI, 'fotos', `${clave}.webp`));
  const formulario = new FormData();
  formulario.append('archivo', new Blob([datos], { type: 'image/webp' }), `${clave}.webp`);
  return (await pedir('POST', '/productos/imagenes', formulario)).url;
}

/** Uno de cada categoría por vuelta: la portada destaca los primeros que entraron. */
function intercalar(productos) {
  const grupos = Object.values(Object.groupBy(productos, (p) => p.categoria));
  const salida = [];
  for (let i = 0; grupos.some((g) => i < g.length); i++) {
    for (const g of grupos) if (i < g.length) salida.push(g[i]);
  }
  return salida;
}

const { marcas: descripciones, productos } = JSON.parse(
  await readFile(join(AQUI, 'productos.json'), 'utf8'),
);

token = (await pedir('POST', '/auth/login', await credenciales())).accessToken;

if (process.argv.includes('--limpiar')) {
  const sinFoto = (await todosLosProductos()).filter((p) => !p.imageUrl || p.imageUrl === SIN_FOTO);
  let borrados = 0;
  for (const p of sinFoto) {
    try {
      await pedir('DELETE', `/productos/${p.id}`);
      borrados++;
    } catch (e) {
      if (e.estado !== 409) throw e;
      console.warn(`«${p.name}» ya tiene ventas y no se puede borrar.`);
    }
  }
  console.log(`Borrados ${borrados} de ${sinFoto.length} productos sin foto.`);
}

const categorias = new Map((await pedir('GET', '/categorias')).map((c) => [c.slug, c.id]));
const marcas = new Map((await pedir('GET', '/marcas')).map((m) => [m.name, m.id]));
for (const [name, descripcion] of Object.entries(descripciones)) {
  if (marcas.has(name)) continue;
  const slugs = new Set(productos.filter((p) => p.marca === name).map((p) => p.categoria));
  const categoriaIds = [...slugs].map((s) => categorias.get(s));
  marcas.set(name, (await pedir('POST', '/marcas', { name, descripcion, categoriaIds })).id);
}

const yaEstan = new Set((await todosLosProductos()).map((p) => p.name));
const inicio = new Date();
const fin = new Date(inicio.getTime() + DIAS_DE_OFERTA * 86_400_000);
let creados = 0;
for (const p of intercalar(productos)) {
  if (yaEstan.has(p.name)) continue;
  const imagenes = [];
  for (const clave of p.fotos) imagenes.push(await subirFoto(clave));
  const { id } = await pedir('POST', '/productos', {
    name: p.name,
    description: p.description,
    specifications: Object.entries(p.especificaciones)
      .map(([nombre, valor]) => `· **${nombre}**: ${valor}`)
      .join('\n'),
    precio: p.precio,
    stock: p.stock,
    categoriaId: categorias.get(p.categoria),
    marcaId: p.marca ? marcas.get(p.marca) : null,
    imagenes,
  });
  if (p.descuento) {
    await pedir('POST', '/productos/descuento', {
      productoIds: [id], tipo: 'PORCENTAJE', valor: p.descuento, inicio, fin,
    });
  }
  creados++;
}

console.log(`Creados ${creados} productos; ${productos.length - creados} ya estaban.`);
