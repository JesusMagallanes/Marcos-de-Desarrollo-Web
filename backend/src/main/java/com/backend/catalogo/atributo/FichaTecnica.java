package com.backend.catalogo.atributo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.backend.catalogo.producto.Producto;

import lombok.RequiredArgsConstructor;

/**
 * Convierte las especificaciones que se escriben en el panel en atributos.
 *
 * <p>El formulario manda texto —una línea {@code · **Memoria RAM**: 16 GB} por
 * característica— y los filtros y el comparador leen {@code producto_atributo}.
 * Solo la migración V20 rellenaba esa tabla, así que lo que se daba de alta
 * después no aparecía al filtrar.
 *
 * <p>Una característica que no esté en el vocabulario se queda solo en el texto:
 * se enseña en la ficha, pero no se inventa un filtro para ella.
 */
@Component
@RequiredArgsConstructor
public class FichaTecnica {

    private static final int MAX_VALOR = 300;

    private static final Pattern LINEA =
            Pattern.compile("^[\\s·•*-]*([^:*]+?)\\s*\\**\\s*:\\s*\\**\\s*(.+?)\\s*$");

    private static final Pattern NUMERO = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(\\p{L}*)");

    private final AtributoRepository vocabulario;

    /** Deja los atributos del producto como dicen sus especificaciones. */
    public void aplicar(Producto producto) {
        Map<String, Atributo> porNombre = vocabulario.findAll().stream()
                .collect(Collectors.toMap(a -> clave(a.getNombre()), Function.identity(), (a, b) -> a));

        Map<String, ProductoAtributo> nuevos = new LinkedHashMap<>();
        String texto = producto.getSpecifications() == null ? "" : producto.getSpecifications();
        for (String linea : texto.split("\\R")) {
            Matcher partes = LINEA.matcher(linea);
            if (!partes.matches()) {
                continue;
            }
            Atributo atributo = porNombre.get(clave(partes.group(1)));
            if (atributo == null || nuevos.containsKey(atributo.getCodigo())) {
                continue;
            }
            valorDe(atributo, partes.group(2)).ifPresent(valor -> nuevos.put(atributo.getCodigo(),
                    ProductoAtributo.builder()
                            .producto(producto)
                            .atributo(atributo)
                            .valor(valor)
                            .valorNumero(atributo.getTipo() == Atributo.Tipo.NUMERO
                                    ? new BigDecimal(valor) : null)
                            .posicion(nuevos.size())
                            .build()));
        }
        fundir(producto, nuevos);
    }

    /**
     * Se actualiza la fila que ya existía en vez de borrarla y crear otra: la
     * clave es (producto, atributo) y Hibernate inserta antes de borrar.
     */
    private static void fundir(Producto producto, Map<String, ProductoAtributo> nuevos) {
        producto.getAtributos().removeIf(actual -> !nuevos.containsKey(actual.getAtributo().getCodigo()));
        for (ProductoAtributo actual : producto.getAtributos()) {
            ProductoAtributo nuevo = nuevos.remove(actual.getAtributo().getCodigo());
            actual.setValor(nuevo.getValor());
            actual.setValorNumero(nuevo.getValorNumero());
            actual.setPosicion(nuevo.getPosicion());
        }
        producto.getAtributos().addAll(nuevos.values());
        producto.getAtributos().sort(java.util.Comparator.comparing(ProductoAtributo::getPosicion));
    }

    /** Vacío si el valor no encaja con el tipo: un filtro numérico no admite «según modelo». */
    static Optional<String> valorDe(Atributo atributo, String crudo) {
        return switch (atributo.getTipo()) {
            case TEXTO -> Optional.of(crudo.length() > MAX_VALOR ? crudo.substring(0, MAX_VALOR) : crudo);
            case BOOLEANO -> {
                String limpio = clave(crudo);
                yield limpio.matches("si\\b.*") ? Optional.of("Sí")
                        : limpio.matches("no\\b.*") ? Optional.of("No") : Optional.empty();
            }
            case NUMERO -> {
                Matcher m = NUMERO.matcher(crudo);
                yield m.find()
                        ? Optional.of(aUnidad(new BigDecimal(m.group(1).replace(',', '.')), m.group(2),
                                atributo.getUnidad()))
                        : Optional.empty();
            }
        };
    }

    /** «2 TB» y «2048 GB» son el mismo disco: el filtro solo conoce la unidad del vocabulario. */
    private static String aUnidad(BigDecimal numero, String escrita, String unidad) {
        String desde = clave(escrita);
        BigDecimal convertido = numero;
        if ("GB".equals(unidad) && desde.equals("tb")) {
            convertido = numero.multiply(BigDecimal.valueOf(1024));
        } else if ("kg".equals(unidad) && (desde.equals("g") || desde.startsWith("gramo"))) {
            convertido = numero.divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP);
        } else if ("meses".equals(unidad) && desde.startsWith("ano")) {
            convertido = numero.multiply(BigDecimal.valueOf(12));
        }
        return convertido.stripTrailingZeros().toPlainString();
    }

    private static String clave(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }
}
