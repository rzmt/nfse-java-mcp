package br.com.emissornfse.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Leitor de JSON minimo, para a SDK ler as respostas da Sefin sem dependencias de runtime. Uso
 * interno: a API pode mudar sem aviso.
 *
 * <p>Objetos viram {@code Map<String, Object>}, listas viram {@code List<Object>}, textos viram
 * {@code String}, numeros viram {@code BigDecimal}, e ha ainda {@code Boolean} e {@code null}.
 */
public final class Json {
    private static final int PROFUNDIDADE_MAXIMA = 64;

    private final String texto;
    private int posicao;

    private Json(String texto) {
        this.texto = texto;
    }

    /** Le um documento JSON completo. Lanca {@link IllegalArgumentException} se nao for JSON valido. */
    public static Object parse(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("JSON ausente.");
        }
        Json leitor = new Json(texto);
        leitor.pularEspacos();
        Object valor = leitor.valor(0);
        leitor.pularEspacos();
        if (leitor.posicao != texto.length()) {
            throw leitor.erro("conteudo sobrando depois do JSON");
        }
        return valor;
    }

    /**
     * Le o texto como objeto JSON. Devolve um mapa vazio quando o texto e nulo, nao e JSON ou nao e
     * um objeto, como a pagina HTML que um proxy devolve numa falha de transporte.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> objetoOuVazio(String texto) {
        if (texto == null || texto.isBlank()) {
            return Map.of();
        }
        try {
            Object valor = parse(texto);
            return valor instanceof Map<?, ?> mapa ? (Map<String, Object>) mapa : Map.of();
        } catch (IllegalArgumentException exception) {
            return Map.of();
        }
    }

    /** Primeiro campo presente entre os nomes informados, sem diferenciar maiusculas de minusculas. */
    public static Object campo(Map<String, Object> objeto, String... nomes) {
        if (objeto == null) {
            return null;
        }
        for (String nome : nomes) {
            if (objeto.containsKey(nome)) {
                return objeto.get(nome);
            }
        }
        for (String nome : nomes) {
            for (Map.Entry<String, Object> entrada : objeto.entrySet()) {
                if (entrada.getKey().equalsIgnoreCase(nome)) {
                    return entrada.getValue();
                }
            }
        }
        return null;
    }

    /** Texto de um valor escalar: o proprio texto, ou o numero por extenso; {@code null} nos demais casos. */
    public static String texto(Object valor) {
        if (valor instanceof String string) {
            return string;
        }
        if (valor instanceof BigDecimal numero) {
            return numero.toPlainString();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> objeto(Object valor) {
        return valor instanceof Map<?, ?> mapa ? (Map<String, Object>) mapa : Map.of();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> lista(Object valor) {
        return valor instanceof List<?> lista ? (List<Object>) lista : List.of();
    }

    private Object valor(int profundidade) {
        if (profundidade > PROFUNDIDADE_MAXIMA) {
            throw erro("JSON aninhado demais");
        }
        if (posicao >= texto.length()) {
            throw erro("fim inesperado");
        }
        char atual = texto.charAt(posicao);
        return switch (atual) {
            case '{' -> objeto(profundidade);
            case '[' -> lista(profundidade);
            case '"' -> string();
            case 't' -> literal("true", Boolean.TRUE);
            case 'f' -> literal("false", Boolean.FALSE);
            case 'n' -> literal("null", null);
            default -> numero();
        };
    }

    private Map<String, Object> objeto(int profundidade) {
        Map<String, Object> objeto = new LinkedHashMap<>();
        posicao++;
        pularEspacos();
        if (consumir('}')) {
            return objeto;
        }
        while (true) {
            pularEspacos();
            if (posicao >= texto.length() || texto.charAt(posicao) != '"') {
                throw erro("esperava o nome de um campo");
            }
            String nome = string();
            pularEspacos();
            if (!consumir(':')) {
                throw erro("esperava ':'");
            }
            pularEspacos();
            objeto.put(nome, valor(profundidade + 1));
            pularEspacos();
            if (consumir(',')) {
                continue;
            }
            if (consumir('}')) {
                return objeto;
            }
            throw erro("esperava ',' ou '}'");
        }
    }

    private List<Object> lista(int profundidade) {
        List<Object> lista = new ArrayList<>();
        posicao++;
        pularEspacos();
        if (consumir(']')) {
            return lista;
        }
        while (true) {
            pularEspacos();
            lista.add(valor(profundidade + 1));
            pularEspacos();
            if (consumir(',')) {
                continue;
            }
            if (consumir(']')) {
                return lista;
            }
            throw erro("esperava ',' ou ']'");
        }
    }

    private String string() {
        StringBuilder resultado = new StringBuilder();
        posicao++;
        while (posicao < texto.length()) {
            char atual = texto.charAt(posicao++);
            if (atual == '"') {
                return resultado.toString();
            }
            if (atual != '\\') {
                resultado.append(atual);
                continue;
            }
            if (posicao >= texto.length()) {
                break;
            }
            char escape = texto.charAt(posicao++);
            switch (escape) {
                case '"' -> resultado.append('"');
                case '\\' -> resultado.append('\\');
                case '/' -> resultado.append('/');
                case 'b' -> resultado.append('\b');
                case 'f' -> resultado.append('\f');
                case 'n' -> resultado.append('\n');
                case 'r' -> resultado.append('\r');
                case 't' -> resultado.append('\t');
                case 'u' -> {
                    if (posicao + 4 > texto.length()) {
                        throw erro("escape unicode incompleto");
                    }
                    try {
                        resultado.append((char) Integer.parseInt(texto.substring(posicao, posicao + 4), 16));
                    } catch (NumberFormatException exception) {
                        throw erro("escape unicode invalido");
                    }
                    posicao += 4;
                }
                default -> throw erro("escape invalido");
            }
        }
        throw erro("texto sem aspas de fechamento");
    }

    private Object literal(String palavra, Object valor) {
        if (!texto.startsWith(palavra, posicao)) {
            throw erro("valor invalido");
        }
        posicao += palavra.length();
        return valor;
    }

    private BigDecimal numero() {
        int inicio = posicao;
        while (posicao < texto.length() && "+-0123456789.eE".indexOf(texto.charAt(posicao)) >= 0) {
            posicao++;
        }
        String trecho = texto.substring(inicio, posicao);
        if (trecho.isEmpty() || trecho.length() > 60) {
            throw erro("numero invalido");
        }
        try {
            return new BigDecimal(trecho);
        } catch (NumberFormatException exception) {
            throw erro("numero invalido");
        }
    }

    private boolean consumir(char esperado) {
        if (posicao < texto.length() && texto.charAt(posicao) == esperado) {
            posicao++;
            return true;
        }
        return false;
    }

    private void pularEspacos() {
        while (posicao < texto.length() && Character.isWhitespace(texto.charAt(posicao))) {
            posicao++;
        }
    }

    private IllegalArgumentException erro(String motivo) {
        return new IllegalArgumentException("JSON invalido na posicao " + posicao + ": " + motivo + ".");
    }
}
