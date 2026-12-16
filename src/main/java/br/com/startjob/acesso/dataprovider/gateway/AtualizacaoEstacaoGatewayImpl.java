package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.estacao.AtualizacaoEstacao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AtualizacaoEstacaoGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Um diretório por cliente: {@code cliente-<id>/atualizacao.json} e o instalador. O arquivo novo é gravado num
 * temporário e só substitui o anterior depois de completo, para a estação nunca baixar um instalador pela metade.
 */
@Slf4j
@Component
public class AtualizacaoEstacaoGatewayImpl implements AtualizacaoEstacaoGateway {

    static final String DADOS = "atualizacao.json";
    static final String INSTALADOR = "SmartAcesso-Setup.exe";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path raiz;

    public AtualizacaoEstacaoGatewayImpl(
            @Value("${smartacesso.atualizacao-estacao.pasta:${smartacesso.dados:./dados}/atualizacoes}") String pasta) {
        this.raiz = Path.of(pasta).toAbsolutePath();
    }

    private Path pasta(Long clienteId) {
        return raiz.resolve("cliente-" + clienteId);
    }

    @Override
    public Optional<AtualizacaoEstacao> buscar(Long clienteId) {
        Path dados = pasta(clienteId).resolve(DADOS);
        if (!Files.exists(dados) || !Files.exists(pasta(clienteId).resolve(INSTALADOR))) {
            return Optional.empty();
        }
        try {
            return Optional.of(JSON.readValue(dados.toFile(), AtualizacaoEstacao.class));
        } catch (RuntimeException e) {
            log.warn("Dados da atualização da estação ilegíveis em {}", dados, e);
            return Optional.empty();
        }
    }

    @Override
    public AtualizacaoEstacao publicar(Long clienteId, String versao, InputStream conteudo,
                                       AtualizacaoEstacao.Alcance alcance, List<Long> estacoes, boolean reverter,
                                       String publicadoPor) {
        Path pasta = pasta(clienteId);
        try {
            Files.createDirectories(pasta);
            Path temp = Files.createTempFile(pasta, "upload-", ".tmp");
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long tamanho;
            try (OutputStream out = new DigestOutputStream(Files.newOutputStream(temp), sha)) {
                tamanho = conteudo.transferTo(out);
            }
            if (!comecaComMz(temp)) {
                Files.deleteIfExists(temp);
                throw new BusinessException("O arquivo não é um instalador do Windows (.exe).");
            }
            AtualizacaoEstacao a = new AtualizacaoEstacao(versao.trim(), "SmartAcesso-Setup-" + versao.trim() + ".exe",
                    HexFormat.of().formatHex(sha.digest()), tamanho, LocalDateTime.now(), publicadoPor, alcance,
                    alcance == AtualizacaoEstacao.Alcance.SELECIONADAS ? List.copyOf(estacoes) : List.of(), reverter);
            Files.move(temp, pasta.resolve(INSTALADOR), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            JSON.writeValue(pasta.resolve(DADOS).toFile(), a);
            log.info("Atualização da estação publicada: cliente={} versao={} tamanho={} sha256={} alcance={} reverter={}",
                    clienteId, a.versao(), tamanho, a.sha256(), alcance, reverter);
            return a;
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível gravar o instalador", e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean comecaComMz(Path arquivo) throws IOException {
        try (InputStream in = Files.newInputStream(arquivo)) {
            byte[] b = in.readNBytes(2);
            return b.length == 2 && b[0] == 'M' && b[1] == 'Z';
        }
    }

    @Override
    public AtualizacaoEstacao salvarDados(Long clienteId, AtualizacaoEstacao dados) {
        JSON.writeValue(pasta(clienteId).resolve(DADOS).toFile(), dados);
        log.info("Alcance da atualização da estação alterado: cliente={} versao={} alcance={} estacoes={} reverter={}",
                clienteId, dados.versao(), dados.alcance(), dados.estacoes(), dados.reverter());
        return dados;
    }

    @Override
    public void remover(Long clienteId) {
        try {
            Files.deleteIfExists(pasta(clienteId).resolve(DADOS));
            Files.deleteIfExists(pasta(clienteId).resolve(INSTALADOR));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Optional<Path> arquivo(Long clienteId) {
        Path p = pasta(clienteId).resolve(INSTALADOR);
        return Files.exists(p) ? Optional.of(p) : Optional.empty();
    }
}
