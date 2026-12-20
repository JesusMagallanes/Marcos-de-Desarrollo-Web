#!/bin/sh
# Crea en el Postgres local el rol con el que corre la aplicación (DB_USER).
#
# El usuario que crea la imagen de Postgres es superusuario, y un superusuario
# se salta Row Level Security sin avisar. Por eso la aplicación entra con otro
# rol y el superusuario queda solo para las migraciones.
#
# Postgres lo ejecuta solo la primera vez, con el volumen vacío. Se puede
# repetir a mano sobre una base que ya existe (por ejemplo, para que coja una
# contraseña nueva del .env):
#
#   docker compose exec postgres sh /docker-entrypoint-initdb.d/crear-rol-aplicacion.sh

set -eu

if [ "$APP_USER" = "$POSTGRES_USER" ]; then
  echo "DB_USER y DB_MIGRACION_USER son el mismo rol: RLS quedará INACTIVO."
  exit 0
fi

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     -v rol="$APP_USER" -v clave="$APP_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I', :'rol')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'rol') \gexec
ALTER ROLE :"rol" LOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE PASSWORD :'clave';

-- Flyway crea las tablas después, con el primer arranque del backend. Los
-- esquemas se adelantan aquí para poder dejar dados los permisos por defecto.
CREATE SCHEMA IF NOT EXISTS usuarios;
CREATE SCHEMA IF NOT EXISTS catalogo;
CREATE SCHEMA IF NOT EXISTS compras;
GRANT USAGE ON SCHEMA usuarios, catalogo, compras TO :"rol";

-- Lo que ya exista, si la base no es nueva...
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA usuarios, catalogo, compras TO :"rol";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA usuarios, catalogo, compras TO :"rol";

-- ...y lo que creen las migraciones.
ALTER DEFAULT PRIVILEGES IN SCHEMA usuarios, catalogo, compras
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"rol";
ALTER DEFAULT PRIVILEGES IN SCHEMA usuarios, catalogo, compras
    GRANT USAGE, SELECT ON SEQUENCES TO :"rol";
SQL
