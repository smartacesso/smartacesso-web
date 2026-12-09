package br.com.startjob.acesso.core.usecase.rhid;

import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoAfdRhid;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdModoEscrita;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdTipo;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Baixa o AFD de cada domínio no RHID e grava no disco do servidor web, como RhidAfdExportacaoService e
 * RhidAfdArquivoService do legado. Nome do arquivo com {dominio}, {data} e {tipo}; acumular só no layout 1510.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExportarAfdRhidUseCase {

    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Pattern INVALIDOS = Pattern.compile("[\\\\/:*?\"<>|]");

    private final ConfiguracaoRhidGateway configs;
    private final RhidApiGateway rhidApi;

    /** Rotina automática: da última exportação de AFD (ou do dia 1º do mês) até hoje. */
    public ResultadoAfdRhid automatica(Long configId) {
        ConfigRhid c = carregar(configId);
        if (!Boolean.TRUE.equals(c.getAfdExportacaoAutomatica())) {
            throw new IllegalStateException("Exportação automática de AFD desativada para: " + c.getEmail());
        }
        LocalDate ini = c.getUltimaExportacaoAfd() != null ? c.getUltimaExportacaoAfd()
                : LocalDate.now().withDayOfMonth(1);
        return exportar(configId, ini, LocalDate.now());
    }

    public ResultadoAfdRhid exportar(Long configId, LocalDate ini, LocalDate fim) {
        ConfigRhid c = carregar(configId);
        ResultadoAfdRhid r = executar(c, ini, fim);
        if (r.getTotalErros() == 0 && r.getTotalArquivos() > 0) {
            configs.atualizarUltimaExportacaoAfd(c.getId(), fim != null ? fim : LocalDate.now());
        }
        return r;
    }

    private ConfigRhid carregar(Long configId) {
        if (configId == null) {
            throw new IllegalArgumentException("Informe a configuração RHID para exportação do AFD.");
        }
        return configs.carregar(configId)
                .orElseThrow(() -> new IllegalStateException("Configuração RHID não encontrada."));
    }

    ResultadoAfdRhid executar(ConfigRhid c, LocalDate ini, LocalDate fim) {
        ResultadoAfdRhid r = new ResultadoAfdRhid();
        if (c.getEmail() == null || c.getEmail().isBlank()) {
            r.incrementErros();
            r.addMensagem("E-mail RHID não configurado.");
        }
        if (c.getSenha() == null || c.getSenha().isBlank()) {
            r.incrementErros();
            r.addMensagem("Senha RHID não configurada.");
        }
        if (c.getAfdIdsEmpresas() == null || c.getAfdIdsEmpresas().isBlank()) {
            r.incrementErros();
            r.addMensagem("Informe os IDs de empresas para o corpo da requisição AFD (ex.: [1]).");
        }
        if (r.getTotalErros() > 0) {
            return r;
        }
        if (ini == null || fim == null) {
            r.incrementErros();
            r.addMensagem("Informe data inicial e final para exportação do AFD.");
            return r;
        }
        if (fim.isBefore(ini)) {
            r.incrementErros();
            r.addMensagem("Data final do AFD não pode ser anterior à data inicial.");
            return r;
        }
        RhidAfdTipo tipo = c.getAfdTipo() != null ? c.getAfdTipo() : RhidAfdTipo.PORTARIA_1510;
        RhidAfdModoEscrita modo = c.getAfdModoEscrita() != null ? c.getAfdModoEscrita() : RhidAfdModoEscrita.SOBRESCREVER;
        String ids;
        try {
            ids = RhidRegras.normalizarJsonIdsEmpresas(c.getAfdIdsEmpresas());
        } catch (IllegalArgumentException e) {
            r.incrementErros();
            r.addMensagem(e.getMessage());
            return r;
        }
        if (c.getDominios().isEmpty()) {
            r.incrementErros();
            r.addMensagem("Nenhum domínio RHID cadastrado para exportar AFD.");
            return r;
        }
        for (String dominio : c.getDominios()) {
            if (dominio == null || dominio.isBlank()) {
                continue;
            }
            String nome = dominio.trim();
            try {
                RhidApiGateway.Sessao rhid = rhidApi.abrir(c.urlBaseOuPadrao(), c.getEmail(), c.getSenha(), nome);
                if (rhid.login().requerSelecaoDominio()) {
                    r.incrementErros();
                    r.addMensagem("Domínio inválido para AFD: " + nome);
                    continue;
                }
                byte[] conteudo = rhid.baixarAfd(tipo.getCodigoApi(), ini.format(AAAAMMDD), fim.format(AAAAMMDD), ids,
                        c.getAfdIdCompany(), c.getAfdIdDepartament(), c.getAfdIdCostCenter(), c.getAfdIdPerson());
                Path destino = caminho(c, nome, tipo, fim);
                gravar(destino, conteudo, tipo, modo);
                r.incrementDominios();
                r.incrementArquivos();
                r.addMensagem("AFD exportado — domínio " + nome + " → " + destino.toAbsolutePath() + " ("
                        + conteudo.length + " bytes)");
            } catch (IOException | RuntimeException e) {
                Throwable raiz = e;
                while (raiz.getCause() != null) {
                    raiz = raiz.getCause();
                }
                String m = raiz.getMessage() != null ? raiz.getMessage() : e.getClass().getSimpleName();
                r.incrementErros();
                r.addMensagem("Falha AFD domínio " + nome + ": " + m);
                log.warn("Falha exportação AFD domínio {}: {}", nome, m);
            }
        }
        return r;
    }

    static Path caminho(ConfigRhid c, String dominio, RhidAfdTipo tipo, LocalDate data) throws IOException {
        Path dir = c.getAfdCaminhoDestino() == null || c.getAfdCaminhoDestino().isBlank()
                ? Paths.get(System.getProperty("java.io.tmpdir"), "rhid-afd")
                : Paths.get(c.getAfdCaminhoDestino().trim());
        Files.createDirectories(dir);
        String padrao = c.getAfdNomeArquivo() == null || c.getAfdNomeArquivo().isBlank()
                ? "AFD_{dominio}_{data}" + tipo.getExtensaoPadrao() : c.getAfdNomeArquivo().trim();
        String nome = padrao.replace("{dominio}", segmento(dominio))
                .replace("{data}", (data != null ? data : LocalDate.now()).format(AAAAMMDD))
                .replace("{tipo}", tipo.getCodigoApi());
        if (!nome.toLowerCase().endsWith(tipo.getExtensaoPadrao())) {
            nome = nome + tipo.getExtensaoPadrao();
        }
        return dir.resolve(segmento(nome));
    }

    static void gravar(Path caminho, byte[] conteudo, RhidAfdTipo tipo, RhidAfdModoEscrita modo) throws IOException {
        if (conteudo == null || conteudo.length == 0) {
            throw new IllegalArgumentException("Conteúdo AFD vazio — nada a gravar.");
        }
        if (tipo == RhidAfdTipo.PORTARIA_1510 && modo == RhidAfdModoEscrita.ACUMULAR && Files.exists(caminho)) {
            String texto = new String(conteudo, StandardCharsets.UTF_8);
            if (!texto.endsWith(System.lineSeparator())) {
                texto = texto + System.lineSeparator();
            }
            Files.writeString(caminho, texto, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
            return;
        }
        if (tipo == RhidAfdTipo.PORTARIA_671 && modo == RhidAfdModoEscrita.ACUMULAR) {
            throw new IllegalStateException(
                    "Modo acumular não é suportado para layout portaria 671 (arquivo ZIP). Use sobrescrever.");
        }
        Files.write(caminho, conteudo, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    private static String segmento(String v) {
        return v == null || v.isBlank() ? "afd" : INVALIDOS.matcher(v.trim()).replaceAll("_");
    }
}
