package br.com.emissornfse.xml.dps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DpsIdGeneratorTest {

    @Test
    void shouldGenerateDpsIdForCnpj() {
        String id = DpsIdGenerator.generate("11.222.333/0001-81", "3129806", "70000", 24);

        assertEquals("DPS312980621122233300018170000000000000000024", id);
        assertEquals(45, id.length());
    }

    // Os quatro testes seguintes vieram do PR #2.
    @Test
    void shouldGenerateDpsIdForAlphanumericCnpj() {
        String id = DpsIdGenerator.generate("12ABC34501DE35", "3129806", "70000", 24);

        assertEquals("DPS3129806212ABC34501DE3570000000000000000024", id);
        assertEquals(45, id.length());
    }

    @Test
    void shouldAcceptMaskedAlphanumericCnpj() {
        assertEquals(
            DpsIdGenerator.generate("12ABC34501DE35", "3129806", "1", 1),
            DpsIdGenerator.generate("12.ABC.345/01DE-35", "3129806", "1", 1));
    }

    @Test
    void shouldUppercaseAlphanumericCnpj() {
        assertEquals(
            DpsIdGenerator.generate("12ABC34501DE35", "3129806", "1", 1),
            DpsIdGenerator.generate("12abc34501de35", "3129806", "1", 1));
    }

    @Test
    void shouldGenerateDpsIdForCpf() {
        String id = DpsIdGenerator.generate("111.444.777-35", "3129806", "1", 1);

        assertEquals("DPS312980610001114447773500001000000000000001", id);
    }

    @Test
    void shouldRejectInvalidDocument() {
        assertThrows(IllegalArgumentException.class, () -> DpsIdGenerator.generate("123", "3129806", "1", 1));
    }

    @Test
    void recusaLetrasNoDigitoVerificadorComOFormatoNaMensagem() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
            () -> DpsIdGenerator.generate("12ABC34501DEXX", "3129806", "1", 1));

        assertTrue(erro.getMessage().contains("12 letras ou digitos seguidos de 2 digitos verificadores"),
            erro.getMessage());
        assertTrue(erro.getMessage().contains("recebido: 14 posicoes"), erro.getMessage());
        assertFalse(erro.getMessage().contains("12ABC34501DEXX"), erro.getMessage());
    }
}
