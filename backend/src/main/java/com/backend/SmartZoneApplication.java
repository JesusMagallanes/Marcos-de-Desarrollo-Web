package com.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SmartZone como una sola aplicación.
 *
 * <p>Un proceso, un puerto y un despliegue, con el código separado en módulos:
 *
 * <ul>
 *   <li>{@code usuarios}: cuentas, sesión, roles y alta de colaboradores.
 *   <li>{@code catalogo}: productos, inventario, descubrimiento e IA.
 *   <li>{@code compras}: carrito, checkout, pedidos, pagos y envíos.
 *   <li>{@code shared}: lo transversal, una sola vez.
 *   <li>{@code web}: sirve el bundle de Angular.
 * </ul>
 *
 * <p>Los módulos se llaman por Java, no por HTTP. {@code compras} usa
 * {@code catalogo} a través de {@code CatalogoInterno}; lo que {@code catalogo}
 * necesita saber de las compras lo pide por la interfaz {@code ComprasDelCliente},
 * que implementa {@code compras}. Así la dependencia va en un solo sentido.
 */
@SpringBootApplication
public class SmartZoneApplication {

	public static void main(String[] args) {
		SpringApplication.run(SmartZoneApplication.class, args);
	}

}
