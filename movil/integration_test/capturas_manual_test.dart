import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

import 'package:smartzone_movil/main.dart' as app;

/// Recorre las pantallas de la app y saca una captura de cada una para el
/// manual de usuario (docs/manual/). No comprueba nada: si una pantalla no se
/// alcanza, lo dice en el log y sigue con la siguiente.
///
///   flutter drive -d emulator-5554 --driver=test_driver/integration_test.dart \
///     --target=integration_test/capturas_manual_test.dart \
///     --dart-define=CLAVE=...
const _email = String.fromEnvironment('EMAIL', defaultValue: 'admin@smartzone.com');
const _clave = String.fromEnvironment('CLAVE', defaultValue: 'SmartZone2026!');

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  var superficieConvertida = false;
  Future<void> captura(WidgetTester t, String nombre) async {
    await t.pump(const Duration(milliseconds: 800));
    if (!superficieConvertida && Platform.isAndroid) {
      await binding.convertFlutterSurfaceToImage();
      superficieConvertida = true;
      await t.pump();
    }
    await binding.takeScreenshot(nombre);
    debugPrint('CAPTURA $nombre');
  }

  Future<void> esperar(WidgetTester t, Finder f, {int segundos = 20}) async {
    final fin = DateTime.now().add(Duration(seconds: segundos));
    while (DateTime.now().isBefore(fin)) {
      await t.pump(const Duration(milliseconds: 200));
      if (f.evaluate().isNotEmpty) return;
    }
    throw TestFailure('No apareció: $f');
  }

  Future<void> tocar(WidgetTester t, Finder f) async {
    FocusManager.instance.primaryFocus?.unfocus();
    await t.pump(const Duration(milliseconds: 500));
    await esperar(t, f);
    await t.ensureVisible(f.first);
    await t.pump(const Duration(milliseconds: 300));
    await t.tap(f.first, warnIfMissed: false);
    await t.pump(const Duration(milliseconds: 600));
  }

  Future<void> atras(WidgetTester t, [int veces = 1]) async {
    for (var i = 0; i < veces; i++) {
      FocusManager.instance.primaryFocus?.unfocus();
      await t.binding.handlePopRoute();
      await t.pump(const Duration(milliseconds: 800));
    }
  }

  /// Un bloque que no tumba al resto si falla. Antes de empezar vuelve a la
  /// pantalla con la barra inferior, por si el anterior se quedó a medias.
  Future<void> intentar(WidgetTester t, String nombre, Future<void> Function() bloque) async {
    // Para en cuanto haya barra inferior o se esté en el login: pulsar atrás
    // desde la raíz cerraría la app.
    bool enRaiz() =>
        find.text('Inicio').evaluate().isNotEmpty ||
        find.text('Ingresar a SmartZone').evaluate().isNotEmpty;
    for (var i = 0; i < 4 && !enRaiz(); i++) {
      await atras(t);
    }
    try {
      await bloque();
    } catch (e) {
      debugPrint('OMITIDO $nombre: $e');
    }
  }

  testWidgets('capturas para el manual', (t) async {
    app.main();
    await esperar(
      t,
      find.byWidgetPredicate((w) => w is Text && (w.data == 'Omitir' || w.data == 'Inicio')),
      segundos: 40,
    );
    if (find.text('Omitir').evaluate().isNotEmpty) await tocar(t, find.text('Omitir'));
    await esperar(t, find.textContaining('S/ '), segundos: 40);

    if (find.text('Entrar').evaluate().isNotEmpty) {
      await tocar(t, find.text('Entrar'));
      await captura(t, 'm_mi_cuenta_sin_sesion');
      await tocar(t, find.text('Iniciar sesión'));
      await intentar(t, 'registro', () async {
        await tocar(t, find.text('Crear cuenta'));
        await captura(t, 'm_registro');
        await tocar(t, find.text('Iniciar sesión').last);
      });
      final campos = find.byType(TextFormField);
      await t.enterText(campos.at(0), _email);
      await t.enterText(campos.at(1), _clave);
      await tocar(t, find.text('Ingresar a SmartZone'));
      await esperar(t, find.text('Perfil'));
      await tocar(t, find.text('Inicio'));
    }

    await intentar(t, 'buscador', () async {
      await tocar(t, find.textContaining('Buscar laptops'));
      await captura(t, 'm_buscador');
      await t.enterText(find.byType(TextField).first, 'laptop');
      await t.pump(const Duration(seconds: 2));
      await esperar(t, find.textContaining('S/ '));
      await captura(t, 'm_buscador_resultados');
      await atras(t);
    });

    await intentar(t, 'favorito', () async {
      await tocar(t, find.byIcon(Icons.favorite_border));
      await t.pump(const Duration(seconds: 1));
    });

    await intentar(t, 'categorias', () async {
      await tocar(t, find.text('Categorías'));
      await t.pump(const Duration(seconds: 1));
      await captura(t, 'm_categorias');
      await tocar(t, find.text('Laptops'));
      await t.pump(const Duration(seconds: 2));
      await esperar(t, find.textContaining('S/ '));
      await t.pump(const Duration(seconds: 1));
      await captura(t, 'm_categoria_productos');
      await tocar(t, find.byWidgetPredicate(
          (w) => w is Text && (w.data == 'Filtrar y ordenar' || w.data == 'Filtros')));
      await captura(t, 'm_filtros');
      await atras(t, 2);
    });

    await intentar(t, 'perfil', () async {
      await tocar(t, find.text('Perfil'));
      await captura(t, 'm_perfil');
      await tocar(t, find.text('Mis pedidos'));
      await t.pump(const Duration(seconds: 2));
      await captura(t, 'm_pedidos');
      if (find.textContaining('SZ-').evaluate().isNotEmpty) {
        await tocar(t, find.textContaining('SZ-'));
        await t.pump(const Duration(seconds: 2));
        await captura(t, 'm_pedido_detalle');
        await atras(t);
      }
      await atras(t);
      await tocar(t, find.text('Dirección de entrega'));
      await captura(t, 'm_direccion');
      await atras(t);
      await tocar(t, find.text('Mis favoritos'));
      await t.pump(const Duration(seconds: 1));
      await captura(t, 'm_favoritos');
      await atras(t);
    });

    // La compra (pasos, tarjeta y compra realizada) tiene su propia prueba con
    // capturas: compra_contra_entrega_test.dart.
    await intentar(t, 'carrito', () async {
      await tocar(t, find.text('Carrito'));
      await esperar(
        t,
        find.byWidgetPredicate((w) =>
            w is Text &&
            (w.data == 'Continuar con la compra' || w.data == 'Tu carrito está vacío')),
      );
      await t.pump(const Duration(seconds: 2));
      await captura(
        t,
        find.text('Tu carrito está vacío').evaluate().isNotEmpty ? 'm_carrito_vacio' : 'm_carrito',
      );
    });
  });
}
