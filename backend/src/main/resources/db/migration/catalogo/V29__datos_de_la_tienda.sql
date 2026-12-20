-- Lo que la web enseña de la tienda, en la base y editable desde el panel.
--
-- El teléfono, el correo, los horarios, las redes y las preguntas frecuentes estaban
-- escritos a mano en el pie, en «Canales de atención», en la cabecera y en el chat, y
-- cada sitio decía una cosa distinta.

ALTER TABLE catalogo.categoria
    ADD COLUMN imagen_url VARCHAR(1000);

-- Las fotos que ya trae la web. Una categoría nueva sale sin foto hasta que se la pongan.
UPDATE catalogo.categoria
SET imagen_url = '/Img/fotos/' || slug || '.webp'
WHERE slug IN ('almacenamiento', 'audio', 'componentes', 'computacion', 'consolas', 'gaming',
               'laptops', 'monitores', 'mouse', 'moviles', 'perifericos', 'sillas-gamer',
               'smartphones', 'tablets', 'teclados', 'tecnologia');

CREATE TABLE catalogo.tienda (
    id                 SMALLINT PRIMARY KEY,
    nombre             VARCHAR(80)  NOT NULL,
    titular            VARCHAR(80)  NOT NULL,
    presentacion       VARCHAR(300) NOT NULL,
    portada_url        VARCHAR(1000),
    descripcion        VARCHAR(2000),
    informacion_envio  VARCHAR(500),
    telefono           VARCHAR(40),
    whatsapp           VARCHAR(15),
    correo             VARCHAR(150),
    horario            VARCHAR(160),
    -- Una tienda, una fila.
    CONSTRAINT ck_tienda_unica CHECK (id = 1)
);

-- Solo las redes que existen. Nace vacía: los enlaces que había llevaban a la portada
-- de Facebook, de Instagram y de TikTok, no a ningún perfil de la tienda.
CREATE TABLE catalogo.tienda_red (
    tienda_id  SMALLINT     NOT NULL REFERENCES catalogo.tienda (id) ON DELETE CASCADE,
    red        VARCHAR(20)  NOT NULL,
    url        VARCHAR(300) NOT NULL,
    PRIMARY KEY (tienda_id, red)
);

CREATE TABLE catalogo.pregunta_frecuente (
    id         BIGSERIAL PRIMARY KEY,
    pregunta   VARCHAR(200)  NOT NULL,
    respuesta  VARCHAR(2000) NOT NULL,
    posicion   INTEGER       NOT NULL DEFAULT 0,
    publicada  BOOLEAN       NOT NULL DEFAULT TRUE
);

-- El contacto es el que ya mostraba el pie de la página.
INSERT INTO catalogo.tienda (id, nombre, titular, presentacion, portada_url, descripcion,
                             informacion_envio, telefono, whatsapp, correo, horario)
VALUES (1, 'SmartZone', 'Arma tu zona',
        'Laptops, componentes, monitores, sonido y todo lo que va en el escritorio.',
        '/Img/fotos/cuarto.webp',
        'En SmartZone trabajamos para que comprar tecnología sea simple: encuentras lo que buscas en pocos pasos, comparas modelos con sus datos reales y sabes desde el principio cuánto vas a pagar.',
        'Entregamos en Lima Metropolitana y enviamos a provincias. El plazo depende de la dirección de entrega.',
        '+51 905 187 817', '51905187817', 'servicioalcliente@gmail.com',
        'Lunes a sábado de 9:00 a 18:00');

INSERT INTO catalogo.pregunta_frecuente (pregunta, respuesta, posicion) VALUES
    ('¿Cuánto tarda en llegar mi pedido?',
     'Depende de tu dirección. En «Mis compras» ves el estado del envío en todo momento, desde que lo preparamos hasta que te lo entregan.', 1),
    ('¿Hacen envíos a todo el país?',
     'Sí. Entregamos en Lima Metropolitana y enviamos a provincias. El costo del envío aparece en el carrito antes de pagar.', 2),
    ('¿Cómo puedo pagar?',
     'Con los métodos que ves en la página «Métodos de pago». Son los mismos que podrás elegir al terminar la compra.', 3);
