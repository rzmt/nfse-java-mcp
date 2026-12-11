package br.com.emissornfse.xml;

import br.com.emissornfse.Leiaute;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import org.w3c.dom.Document;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;

/**
 * Valida XML da NFS-e Nacional contra os esquemas XSD oficiais, que vao embutidos no jar. Serve para
 * falhar antes do envio, com a mensagem do esquema, em vez de receber a rejeicao E1235 da Sefin.
 *
 * <p>Nenhum esquema e buscado fora do jar: includes e imports so resolvem para os arquivos embutidos.
 */
public final class XsdValidador {

    /** Documento raiz a validar. */
    public enum Documento {
        DPS("DPS"),
        NFSE("NFSe"),
        PEDIDO_REGISTRO_EVENTO("pedRegEvento"),
        EVENTO("evento");

        private final String prefixoArquivo;

        Documento(String prefixoArquivo) {
            this.prefixoArquivo = prefixoArquivo;
        }
    }

    private static final String PASTA = "/br/com/emissornfse/xsd/";
    private static final Set<String> ARQUIVOS_COMUNS = Set.of("xmldsig-core-schema.xsd");
    private static final Map<String, Schema> ESQUEMAS = new ConcurrentHashMap<>();

    private XsdValidador() {
    }

    /** Erros de esquema encontrados no XML; lista vazia quando o XML e valido. */
    public static List<String> validar(String xml, Documento documento, Leiaute leiaute) {
        Objects.requireNonNull(xml, "xml is required");
        Objects.requireNonNull(documento, "documento is required");
        Objects.requireNonNull(leiaute, "leiaute is required");

        List<String> erros = new ArrayList<>();
        try {
            Document dom = parse(xml);
            Validator validador = esquema(documento, leiaute).newValidator();
            validador.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException exception) {
                    // avisos do esquema nao invalidam o documento
                }

                @Override
                public void error(SAXParseException exception) {
                    erros.add(exception.getMessage());
                }

                @Override
                public void fatalError(SAXParseException exception) {
                    erros.add(exception.getMessage());
                }
            });
            validador.validate(new DOMSource(dom));
        } catch (XsdInvalidoException exception) {
            throw exception;
        } catch (Exception exception) {
            erros.add("XML mal formado ou ilegivel: " + exception.getMessage());
        }
        return List.copyOf(erros);
    }

    /** Lanca {@link XsdInvalidoException} com todos os erros quando o XML nao segue o esquema. */
    public static void exigirValido(String xml, Documento documento, Leiaute leiaute) {
        List<String> erros = validar(xml, documento, leiaute);
        if (!erros.isEmpty()) {
            throw new XsdInvalidoException(documento, leiaute, erros);
        }
    }

    private static Schema esquema(Documento documento, Leiaute leiaute) {
        String raiz = documento.prefixoArquivo + "_v" + leiaute.versao() + ".xsd";
        return ESQUEMAS.computeIfAbsent(leiaute.versao() + "/" + raiz, chave -> carregar(raiz, leiaute));
    }

    private static Schema carregar(String raiz, Leiaute leiaute) {
        String pasta = PASTA + "v" + leiaute.versao() + "/";
        try (InputStream entrada = recurso(pasta, raiz)) {
            SchemaFactory fabrica = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            // "file" so libera o protocolo dos nomes relativos; quem entrega os bytes e o resolvedor
            // abaixo, que recusa tudo o que nao estiver embutido no jar.
            fabrica.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file");
            fabrica.setResourceResolver(new ResolvedorEmbutido(pasta, leiaute));
            return fabrica.newSchema(new StreamSource(entrada, raiz));
        } catch (Exception exception) {
            throw new IllegalStateException("Nao foi possivel carregar o esquema " + raiz + ".", exception);
        }
    }

    private static InputStream recurso(String pasta, String nome) {
        InputStream entrada = XsdValidador.class.getResourceAsStream(pasta + nome);
        if (entrada == null) {
            throw new IllegalStateException("Esquema nao encontrado no jar: " + pasta + nome);
        }
        return entrada;
    }

    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        fabrica.setFeature("http://xml.org/sax/features/external-general-entities", false);
        fabrica.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        fabrica.setExpandEntityReferences(false);
        return fabrica.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    /** Entrega includes e imports a partir do jar e recusa qualquer outro endereco. */
    private static final class ResolvedorEmbutido implements LSResourceResolver {
        private final String pasta;
        private final String sufixoVersao;

        private ResolvedorEmbutido(String pasta, Leiaute leiaute) {
            this.pasta = pasta;
            this.sufixoVersao = "_v" + leiaute.versao() + ".xsd";
        }

        @Override
        public LSInput resolveResource(String type, String namespaceURI, String publicId, String systemId,
                                       String baseURI) {
            if (systemId == null) {
                throw new IllegalStateException("Esquema externo sem endereco nao e permitido.");
            }
            String nome = systemId.substring(systemId.lastIndexOf('/') + 1);
            boolean embutido = ARQUIVOS_COMUNS.contains(nome)
                || (nome.endsWith(sufixoVersao) && nome.matches("[A-Za-z]+_v[0-9.]+\\.xsd"));
            if (!embutido) {
                throw new IllegalStateException("Esquema externo nao permitido: " + systemId);
            }
            return new EntradaEmbutida(recurso(pasta, nome), nome, publicId, baseURI);
        }
    }

    private static final class EntradaEmbutida implements LSInput {
        private final InputStream bytes;
        private final String systemId;
        private final String publicId;
        private final String baseUri;

        private EntradaEmbutida(InputStream bytes, String systemId, String publicId, String baseUri) {
            this.bytes = bytes;
            this.systemId = systemId;
            this.publicId = publicId;
            this.baseUri = baseUri;
        }

        @Override
        public InputStream getByteStream() {
            return bytes;
        }

        @Override
        public String getSystemId() {
            return systemId;
        }

        @Override
        public String getPublicId() {
            return publicId;
        }

        @Override
        public String getBaseURI() {
            return baseUri;
        }

        @Override
        public Reader getCharacterStream() {
            return null;
        }

        @Override
        public String getStringData() {
            return null;
        }

        @Override
        public String getEncoding() {
            return null;
        }

        @Override
        public boolean getCertifiedText() {
            return false;
        }

        @Override
        public void setCharacterStream(Reader characterStream) {
        }

        @Override
        public void setByteStream(InputStream byteStream) {
        }

        @Override
        public void setStringData(String stringData) {
        }

        @Override
        public void setSystemId(String systemId) {
        }

        @Override
        public void setPublicId(String publicId) {
        }

        @Override
        public void setBaseURI(String baseURI) {
        }

        @Override
        public void setEncoding(String encoding) {
        }

        @Override
        public void setCertifiedText(boolean certifiedText) {
        }
    }
}
