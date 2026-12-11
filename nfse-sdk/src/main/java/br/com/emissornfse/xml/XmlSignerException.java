package br.com.emissornfse.xml;

public class XmlSignerException extends RuntimeException {

    public XmlSignerException(String message) {
        super(message);
    }

    public XmlSignerException(String message, Throwable cause) {
        super(message, cause);
    }
}
