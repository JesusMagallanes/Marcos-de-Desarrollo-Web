import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

import 'package:smartzone_movil/main.dart' as app;

/// Compra contra entrega desde la app, de punta a punta: carrito → datos →
/// entrega → método de pago → pantalla de compra realizada.
///
/// Crea un pedido de verdad: usar contra una base de pruebas, con sesión ya
/// iniciada y algo en el carrito.
void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  var superficieConvertida = false;
  Future<void> captura(WidgetTester t, String nombre) async {
    await t.pump(const Duration(milliseconds: 600));
    if (!superficieConvertida && Platform.isAndroid) {
      await binding.convertFlutterSurfaceToImage();
      superficieConvertida = true;
      await t.pump();
    }
    await binding.takeScreenshot(nombre);
    debugPrint('CAPTURA $nombre');
  }

  Future<void> esperar(WidgetTester t, Finder f, {int segundos = 30}) async {
    final fin = DateTime.now().add(Duration(seconds: segundos));
    while (DateTime.now().isBefore(fin)) {
      await t.pump(const Duration(milliseconds: 200));
      if (f.evaluate().isNotEmpty) return;
    }
    throw TestFailure('No apareció: $f');
  }

  Future<void> tocar(WidgetTester t, String paso, Finder f) async {
    debugPrint('PASO $paso');
    FocusManager.instance.primaryFocus?.unfocus();
    await t.pump(const Duration(milliseconds: 400));
    await esperar(t, f);
    await t.ensureVisible(f.first);
    await t.pump(const Duration(milliseconds: 200));
    await t.tap(f.first, warnIfMissed: false);
    await t.pump(const Duration(milliseconds: 400));
    debugPrint('HECHO $paso');
  }

  testWidgets('compra contra entrega', (t) async {
    app.main();
    await esperar(
      t,
      find.byWidgetPredicate((w) => w is Text && (w.data == 'Omitir' || w.data == 'Inicio')),
      segundos: 40,
    );
    if (find.text('Omitir').evaluate().isNotEmpty) await tocar(t, 'omitir', find.text('Omitir'));
    await esperar(t, find.text('Inicio'));
    if (find.text('Entrar').evaluate().isNotEmpty) {
      await tocar(t, 'entrar', find.text('Entrar'));
      await tocar(t, 'iniciar sesion', find.text('Iniciar sesión'));
      final login = find.byType(TextFormField);
      await t.enterText(login.at(0), const String.fromEnvironment('EMAIL', defaultValue: 'admin@smartzone.com'));
      await t.enterText(login.at(1), const String.fromEnvironment('CLAVE', defaultValue: 'SmartZone2026!'));
      await tocar(t, 'ingresar', find.text('Ingresar a SmartZone'));
    }
    await esperar(t, find.text('Perfil'), segundos: 40);

    await tocar(t, 'carrito', find.text('Carrito'));
    await tocar(t, 'continuar compra', find.text('Continuar con la compra'));
    await tocar(t, 'a entrega', find.text('Continuar a entrega'));

    final campos = find.byType(TextFormField);
    final valores = ['Av. Larco', '345', 'Lima', 'Lima', 'Miraflores', '15074', 'Frente al parque'];
    for (var k = 0; k < valores.length && k < campos.evaluate().length; k++) {
      await t.enterText(campos.at(k), valores[k]);
    }
    await tocar(t, 'al pago', find.text('Continuar al pago'));
    await esperar(t, find.text('Contra entrega'));

    await tocar(t, 'formulario tarjeta', find.text('Ver formulario de tarjeta (sin cobro)'));
    await esperar(t, find.text('Número de tarjeta'));
    await captura(t, 'm_compra_tarjeta');
    await t.binding.handlePopRoute();
    await t.pump(const Duration(seconds: 1));

    await tocar(t, 'elegir contra entrega', find.text('Contra entrega'));
    await esperar(t, find.textContaining('Continuar con Contra entrega'));
    await captura(t, 'm_compra_3_pago_elegido');

    await tocar(t, 'confirmar', find.textContaining('Continuar con Contra entrega'));
    await esperar(t, find.textContaining('SZ-'), segundos: 40);
    await captura(t, 'm_compra_realizada');
  });
}
