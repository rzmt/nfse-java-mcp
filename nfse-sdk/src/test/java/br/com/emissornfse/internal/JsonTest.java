package br.com.emissornfse.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonTest {

    @Test
    void leObjetosListasEEscalares() {
        Object valor = Json.parse("""
            { "texto": "a\\"b\\\\c\\n\\u00e7", "numero": -12.50, "sim": true, "nao": false, "nada": null,
              "lista": [1, "dois", {"tres": 3}], "vazio": {}, "semItens": [] }
            """);

        Map<String, Object> objeto = Json.objeto(valor);
        assertEquals("a\"b\\c\nç", objeto.get("texto"));
        assertEquals(new BigDecimal("-12.50"), objeto.get("numero"));
        assertEquals(Boolean.TRUE, objeto.get("sim"));
        assertEquals(Boolean.FALSE, objeto.get("nao"));
        assertTrue(objeto.containsKey("nada"));
        assertNull(objeto.get("nada"));
        assertEquals(List.of(BigDecimal.ONE, "dois", Map.of("tres", new BigDecimal("3"))), objeto.get("lista"));
        assertEquals(Map.of(), objeto.get("vazio"));
        assertEquals(List.of(), objeto.get("semItens"));
    }

    @Test
    void campoIgnoraMaiusculasEAceitaNomesAlternativos() {
        Map<String, Object> objeto = Json.objeto(Json.parse("{\"Codigo\":\"E0008\",\"idDPS\":\"DPS1\"}"));

        assertEquals("E0008", Json.campo(objeto, "codigo"));
        assertEquals("DPS1", Json.campo(objeto, "idDps", "idDPS"));
        assertNull(Json.campo(objeto, "ausente"));
    }

    @Test
    void textoDevolveNumeroPorExtensoENuloParaOResto() {
        assertEquals("abc", Json.texto("abc"));
        assertEquals("201", Json.texto(new BigDecimal("201")));
        assertNull(Json.texto(Boolean.TRUE));
        assertNull(Json.texto(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{\"a\":}", "{\"a\":1,}", "[1,2", "\"aberto", "{\"a\":1} sobra", "nulo", "{a:1}",
        "\"\\x\"", "\"\\u12\""})
    void recusaJsonInvalido(String texto) {
        assertThrows(IllegalArgumentException.class, () -> Json.parse(texto));
    }

    @Test
    void recusaAninhamentoExagerado() {
        String profundo = "[".repeat(200) + "]".repeat(200);

        assertThrows(IllegalArgumentException.class, () -> Json.parse(profundo));
    }

    @Test
    void objetoOuVazioNuncaLanca() {
        assertEquals(Map.of(), Json.objetoOuVazio(null));
        assertEquals(Map.of(), Json.objetoOuVazio("   "));
        assertEquals(Map.of(), Json.objetoOuVazio("<html>Bad Gateway</html>"));
        assertEquals(Map.of(), Json.objetoOuVazio("[1,2]"));
        assertEquals(Map.of("a", "b"), Json.objetoOuVazio("{\"a\":\"b\"}"));
    }
}
