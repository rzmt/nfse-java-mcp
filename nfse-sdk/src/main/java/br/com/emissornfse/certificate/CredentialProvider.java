package br.com.emissornfse.certificate;

@FunctionalInterface
public interface CredentialProvider {
    char[] resolvePassword();
}
