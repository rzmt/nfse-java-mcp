package br.com.emissornfse.xml.evento;

import br.com.emissornfse.Documentos;
import br.com.emissornfse.Leiaute;
import br.com.emissornfse.internal.ChaveAcesso;
import br.com.emissornfse.xml.dps.DpsXmlBuilder;
import java.io.StringWriter;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

public final class PedidoRegistroEventoXmlBuilder {
    private static final String NAMESPACE = "http://www.sped.fazenda.gov.br/nfse";
    private static final String USE_O_102 = "use o leiaute 1.02 (Leiaute.V1_02 no SDK, --leiaute 1.02 na CLI).";
    /** Pedido de cancelamento no leiaute 1.01. */
    public String buildCancelamento(int tipoAmbiente, CancelamentoNfse cancelamento) {
        return buildCancelamento(tipoAmbiente, Leiaute.V1_01, cancelamento);
    }

    public String buildCancelamento(int tipoAmbiente, Leiaute leiaute, CancelamentoNfse cancelamento) {
        if (!leiaute.aceitaCnpjAlfanumerico() && Documentos.ehCnpjAlfanumerico(cancelamento.cpfCnpjAutor())) {
            throw new PedidoRegistroEventoXmlException(
                "CNPJ alfanumerico do autor so e aceito no leiaute 1.02: " + USE_O_102, null);
        }
        // A chave ja vem normalizada do CancelamentoNfse; aqui entra o formato de cada leiaute.
        String problema = ChaveAcesso.problema(cancelamento.chaveAcesso(), leiaute,
            "A chave de acesso da NFS-e", USE_O_102);
        if (problema != null) {
            throw new PedidoRegistroEventoXmlException(problema, null);
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().newDocument();

            Element root = document.createElementNS(NAMESPACE, "pedRegEvento");
            root.setAttribute("versao", versao(leiaute));
            document.appendChild(root);

            Element infPedReg = element(root, "infPedReg");
            infPedReg.setAttribute("Id", cancelamento.idPedidoRegistroEvento());
            append(infPedReg, "tpAmb", tipoAmbiente);
            append(infPedReg, "verAplic", cancelamento.versaoAplicativo());
            append(
                infPedReg,
                "dhEvento",
                DpsXmlBuilder.formatarDataHora(cancelamento.dataHoraEvento())
            );
            append(infPedReg, cancelamento.autorPessoaJuridica() ? "CNPJAutor" : "CPFAutor", cancelamento.cpfCnpjAutor());
            append(infPedReg, "chNFSe", cancelamento.chaveAcesso());

            Element evento = element(infPedReg, "e101101");
            append(evento, "xDesc", CancelamentoNfse.DESCRICAO_EVENTO);
            append(evento, "cMotivo", cancelamento.codigoMotivo());
            append(evento, "xMotivo", cancelamento.descricaoMotivo());

            return toXml(document);
        } catch (Exception exception) {
            throw new PedidoRegistroEventoXmlException("Nao foi possivel gerar XML de evento.", exception);
        }
    }

    // O leiaute 1.01 aceita "1.00" e "1.01"; a SDK sempre enviou "1.00" e assim continua.
    private static String versao(Leiaute leiaute) {
        return leiaute == Leiaute.V1_02 ? "1.02" : "1.00";
    }

    private static Element element(Element parent, String name) {
        Document document = parent.getOwnerDocument();
        Element element = document.createElement(name);
        parent.appendChild(element);
        return element;
    }

    private static void append(Element parent, String name, Object value) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            return;
        }

        Element element = element(parent, name);
        element.appendChild(parent.getOwnerDocument().createTextNode(value.toString()));
    }

    private static String toXml(Document document) throws Exception {
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        var transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "no");

        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(document), new StreamResult(writer));
        return writer.toString().replace("\n", "").replace("\r", "");
    }
}
