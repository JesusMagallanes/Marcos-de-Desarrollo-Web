/// Una línea del carrito. `stockDisponible` viene del backend para poder
/// avisar antes de que el checkout falle por falta de existencias.
class ItemCarrito {
  final int itemId;
  final int productoId;
  final String nombre;
  final double precio;
  final int cantidad;
  final String? imagen;
  final int stockDisponible;

  const ItemCarrito({
    required this.itemId,
    required this.productoId,
    required this.nombre,
    required this.precio,
    required this.cantidad,
    this.imagen,
    required this.stockDisponible,
  });

  double get total => precio * cantidad;
  bool get excedeStock => cantidad > stockDisponible;

  factory ItemCarrito.desdeJson(Map<String, dynamic> j) => ItemCarrito(
        itemId: (j['itemId'] as num).toInt(),
        productoId: (j['productId'] as num).toInt(),
        nombre: (j['nombre'] ?? '') as String,
        precio: _aDouble(j['precio']),
        cantidad: (j['cantidad'] as num?)?.toInt() ?? 0,
        imagen: j['image'] as String?,
        stockDisponible: (j['stockDisponible'] as num?)?.toInt() ?? 0,
      );
}

/// Lo que cobra por enviar cada tienda del carrito: cada una manda su paquete.
class EnvioDeTienda {
  final String tienda;
  final double costoEnvio;

  const EnvioDeTienda({required this.tienda, required this.costoEnvio});

  factory EnvioDeTienda.desdeJson(Map<String, dynamic> j) => EnvioDeTienda(
        tienda: (j['tienda'] ?? '') as String,
        costoEnvio: _aDouble(j['costoEnvio']),
      );
}

/// El backend devuelve el carrito completo tras CADA operación, así que no
/// hace falta pedirlo otra vez después de añadir o quitar.
class Carrito {
  final List<ItemCarrito> items;
  final double subtotal;
  final double costoEnvio;
  final double total;
  final List<EnvioDeTienda> tiendas;

  /// El backend todavía no expone cupones. Estos dos campos se leen si algún
  /// día llegan en la respuesta, pero nunca se inventan en el cliente.
  final String? cuponCodigo;
  final double descuento;

  const Carrito({
    required this.items,
    required this.subtotal,
    this.costoEnvio = 0,
    this.total = 0,
    this.tiendas = const [],
    this.cuponCodigo,
    this.descuento = 0,
  });

  const Carrito.vacio()
      : items = const [],
        subtotal = 0,
        costoEnvio = 0,
        total = 0,
        tiendas = const [],
        cuponCodigo = null,
        descuento = 0;

  bool get estaVacio => items.isEmpty;
  int get unidades => items.fold(0, (n, i) => n + i.cantidad);
  bool get envioGratis => costoEnvio <= 0;

  factory Carrito.desdeJson(Map<String, dynamic> j) => Carrito(
        items: ((j['items'] as List?) ?? const [])
            .map((e) => ItemCarrito.desdeJson(e as Map<String, dynamic>))
            .toList(),
        subtotal: _aDouble(j['subtotal']),
        costoEnvio: _aDouble(j['costoEnvio']),
        total: _aDouble(j['total']),
        tiendas: ((j['tiendas'] as List?) ?? const [])
            .map((e) => EnvioDeTienda.desdeJson(e as Map<String, dynamic>))
            .toList(),
        cuponCodigo: j['cuponCodigo'] as String?,
        descuento: _aDouble(j['descuento']),
      );
}

double _aDouble(dynamic v) {
  if (v == null) return 0;
  if (v is num) return v.toDouble();
  return double.tryParse(v.toString()) ?? 0;
}
