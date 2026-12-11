package br.com.emissornfse.service;

import br.com.emissornfse.NfseContext;
import br.com.emissornfse.http.DanfseClient;
import br.com.emissornfse.http.NfseBinaryResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Download do DANFSe pela API oficial.
 *
 * @deprecated a NT SE/CGNFS-e 008/2026 mandou desligar essa API; gere o PDF a partir do XML da
 *     NFS-e com a biblioteca xml-danfse-br.
 */
@Deprecated
public final class DanfseService {
    private final DanfseClient danfseClient;

    public DanfseService(NfseContext context) {
        this.danfseClient = new DanfseClient(context);
    }

    public NfseBinaryResponse baixarPdf(String chaveAcesso) {
        return danfseClient.baixarPdf(chaveAcesso);
    }

    public NfseBinaryResponse baixarPdf(String chaveAcesso, Path outputPath) {
        Objects.requireNonNull(outputPath, "outputPath is required");
        NfseBinaryResponse response = baixarPdf(chaveAcesso);
        if (response.isSuccessful()) {
            try {
                Path parent = outputPath.toAbsolutePath().normalize().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.write(outputPath, response.body());
            } catch (IOException exception) {
                throw new DanfseServiceException("Nao foi possivel gravar o PDF do DANFSe.", exception);
            }
        }
        return response;
    }
}
