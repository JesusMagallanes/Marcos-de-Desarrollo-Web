-- El permiso nuevo para editar los datos de la tienda. Los roles se siembran solo si
-- faltan, así que un administrador que ya existía no lo tendría.
INSERT INTO usuarios.rol_permiso (rol_nombre, permiso)
SELECT nombre, 'TIENDA_GESTIONAR' FROM usuarios.rol WHERE nombre = 'ADMINISTRADOR'
ON CONFLICT DO NOTHING;
