package br.com.emissornfse.service;

import br.com.emissornfse.http.NfseHttpException;
import br.com.emissornfse.xml.dps.Dps;
import br.com.emissornfse.xml.dps.DpsXmlReader;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Transmite uma DPS ja assinada sem risco de duplicar a nota. Cobre os casos em que o POST fica sem
 * resposta ou com resposta inconclusiva: antes de reenviar, consulta a Sefin pelo Id da DPS para
 * saber se a NFS-e ja existe.
 *
 * <p>Uso esperado na aplicacao:
 *
 * <ol>
 *   <li>assinar a DPS ({@link ContribuinteService#assinar(Dps)}) e <b>gravar o XML assinado</b> antes
 *       de qualquer envio;</li>
 *   <li>chamar {@link #enviar(String)};</li>
 *   <li>se o resultado for {@link ResultadoEmissao.Pendente}, manter o XML gravado e chamar
 *       {@link #retomar(String)} com o mesmo XML mais tarde.</li>
 * </ol>
 *
 * <p>A classe nao guarda estado: quem persiste a DPS pendente e a aplicacao.
 */
public final class TransmissorDps {
    /** Data de emissao posterior a data de processamento: o relogio local esta adiantado. */
    static final String DATA_EMISSAO_NO_FUTURO = "E0008";
    /** A consulta nao encontrou NFS-e para o Id da DPS. */
    static final String DPS_NAO_ENCONTRADA = "E2404";
    static final Duration ESPERA_MAXIMA = Duration.ofSeconds(10);

    /** Pausa antes de reenviar; trocavel nos testes. */
    @FunctionalInterface
    interface Pausa {
        void por(Duration duracao) throws InterruptedException;
    }

    private final CanalSefin sefin;
    private final Pausa pausa;

    public TransmissorDps(ContribuinteService sefin) {
        this(sefin, duracao -> Thread.sleep(duracao.toMillis()));
    }

    TransmissorDps(CanalSefin sefin, Pausa pausa) {
        this.sefin = Objects.requireNonNull(sefin, "sefin is required");
        this.pausa = Objects.requireNonNull(pausa, "pausa is required");
    }

    /** Primeira transmissao de uma DPS assinada. */
    public ResultadoEmissao enviar(String dpsAssinada) {
        return transmitir(dpsAssinada, false);
    }

    /**
     * Nova tentativa de uma DPS cuja transmissao anterior terminou em {@link ResultadoEmissao.Pendente}.
     * Consulta a Sefin primeiro e so reenvia se a nota ainda nao existir.
     */
    public ResultadoEmissao retomar(String dpsAssinada) {
        return transmitir(dpsAssinada, true);
    }

    private ResultadoEmissao transmitir(String xml, boolean retomada) {
        Objects.requireNonNull(xml, "dpsAssinada is required");
        Dps.InfDps dps = DpsXmlReader.read(xml).infDps();
        if (dps.id() == null) {
            throw new IllegalArgumentException("A DPS nao tem o atributo Id.");
        }

        if (retomada) {
            Consulta anterior = consultar(dps);
            if (anterior.autorizada() != null) {
                return anterior.autorizada();
            }
            if (!anterior.naoEncontrada()) {
                return new ResultadoEmissao.Pendente(dps.id(), anterior.motivo(), null, anterior.resposta());
            }
        }

        // Ultima resposta recebida ao enviar: vai junto no resultado pendente, para quem chamou ver
        // o que a Sefin disse mesmo quando a resposta nao tem o formato esperado.
        RespostaSefin envio = null;
        String motivo;
        try {
            envio = RespostaSefin.de(sefin.emitirXml(xml));
            Duration espera = esperaParaReenvio(dps, envio);
            if (espera != null) {
                pausa.por(espera);
                envio = RespostaSefin.de(sefin.emitirXml(xml));
            }

            if (envio.autorizada()) {
                return autorizada(dps, envio);
            }
            if (envio.statusHttp() == 400 && !envio.erros().isEmpty()) {
                if (retomada && !envio.erroUnico(DATA_EMISSAO_NO_FUTURO)) {
                    // Uma autorizacao anterior pode ter ficado visivel entre a consulta e este envio.
                    Consulta conferida = consultar(dps);
                    if (conferida.autorizada() != null) {
                        return conferida.autorizada();
                    }
                    if (!conferida.naoEncontrada()) {
                        return new ResultadoEmissao.Pendente(dps.id(), conferida.motivo(), envio, conferida.resposta());
                    }
                }
                return new ResultadoEmissao.Rejeitada(dps.id(), envio.erros(), envio);
            }
            motivo = "resposta inconclusiva da Sefin ao enviar a DPS (HTTP " + envio.statusHttp() + ")";
        } catch (NfseHttpException exception) {
            motivo = "sem resposta da Sefin ao enviar a DPS";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return new ResultadoEmissao.Pendente(dps.id(), "transmissao interrompida", envio, null);
        }

        Consulta conferida = consultar(dps);
        if (conferida.autorizada() != null) {
            return conferida.autorizada();
        }
        String motivoFinal = conferida.naoEncontrada() ? motivo : motivo + "; " + conferida.motivo();
        return new ResultadoEmissao.Pendente(dps.id(), motivoFinal, envio, conferida.resposta());
    }

    /**
     * O que a consulta pelo Id da DPS permitiu concluir.
     *
     * @param autorizada a nota, se ja existe
     * @param naoEncontrada a Sefin afirmou que nao ha nota para a DPS
     * @param motivo por que a consulta nao permitiu concluir, quando for o caso
     * @param resposta resposta da consulta, ou {@code null} se ela nao teve resposta
     */
    private record Consulta(ResultadoEmissao.Autorizada autorizada, boolean naoEncontrada, String motivo,
                            RespostaSefin resposta) {
    }

    /** Pergunta a Sefin se a DPS ja virou NFS-e. */
    private Consulta consultar(Dps.InfDps dps) {
        try {
            RespostaSefin resposta = RespostaSefin.de(sefin.consultarDps(dps.id()));
            if (resposta.autorizada()) {
                return new Consulta(autorizada(dps, resposta), false, null, resposta);
            }
            if (resposta.statusHttp() == 404 && resposta.erroUnico(DPS_NAO_ENCONTRADA)) {
                return new Consulta(null, true, null, resposta);
            }
            return new Consulta(null, false,
                "consulta inconclusiva da DPS (HTTP " + resposta.statusHttp() + ")", resposta);
        } catch (NfseHttpException exception) {
            return new Consulta(null, false, "sem resposta da Sefin ao consultar a DPS", null);
        }
    }

    private ResultadoEmissao.Autorizada autorizada(Dps.InfDps dps, RespostaSefin resposta) {
        String xml = resposta.nfseXml();
        if (xml == null) {
            xml = buscarXml(resposta.chaveAcesso());
        }
        return new ResultadoEmissao.Autorizada(resposta.chaveAcesso(), xml, dps.id(), resposta.alertas(), resposta);
    }

    // A nota ja existe; se o XML nao vier agora, ele continua disponivel pela consulta da chave.
    private String buscarXml(String chaveAcesso) {
        try {
            return RespostaSefin.de(sefin.consultarNfse(chaveAcesso)).nfseXml();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /**
     * Quanto esperar antes de reenviar a mesma DPS apos a rejeicao E0008, ou {@code null} se nao
     * couber reenvio. A E0008 acontece quando o relogio local esta alguns segundos adiante do relogio
     * da Sefin: basta aguardar a diferenca e reenviar o mesmo XML.
     */
    static Duration esperaParaReenvio(Dps.InfDps dps, RespostaSefin resposta) {
        if (resposta.statusHttp() != 400 || !resposta.erroUnico(DATA_EMISSAO_NO_FUTURO)) {
            return null;
        }
        OffsetDateTime processamento = resposta.dataHoraProcessamento();
        if (processamento == null || dps.dataHoraEmissao() == null || !dps.id().equals(resposta.idDps())) {
            return null;
        }
        Duration atraso = Duration.between(processamento, dps.dataHoraEmissao());
        Duration espera = atraso.plusSeconds(1);
        if (atraso.isNegative() || espera.compareTo(ESPERA_MAXIMA) > 0) {
            return null;
        }
        return espera;
    }
}
