package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.gateway.MemoriaBancoGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * Confere a memória do MySQL (innodb_buffer_pool_size). Com pouca memória cada consulta vai ao disco: na Linea,
 * com 8 MB, a lista de pedestres levava 39 s e o salvar estourava o tempo; com 2 GB caiu para 0,1 s. O valor fica
 * no my.ini do MySQL, fora do alcance da web: aqui só se avisa (log ao subir, tela de saúde e instalador).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AvisoMemoriaBanco {

    /** 2 GB: o mínimo recomendado. */
    public static final long MINIMO_BYTES = 2L * 1024 * 1024 * 1024;
    static final long VALIDADE_MS = 10 * 60_000L;

    private final MemoriaBancoGateway banco;

    private volatile Leitura ultima;

    private record Leitura(OptionalLong bytes, long em) {
    }

    /** Bytes atuais do buffer pool do MySQL (lidos no máximo a cada 10 min); vazio em outro banco. */
    public OptionalLong bufferPoolBytes() {
        Leitura l = ultima;
        long agora = System.currentTimeMillis();
        if (l == null || agora - l.em() > VALIDADE_MS) {
            l = new Leitura(banco.bufferPoolBytes(), agora);
            ultima = l;
        }
        return l.bytes();
    }

    public boolean abaixoDoRecomendado() {
        OptionalLong b = bufferPoolBytes();
        return b.isPresent() && b.getAsLong() < MINIMO_BYTES;
    }

    /** Texto para a tela, ou vazio se está bom ou o banco não é MySQL. */
    public Optional<String> aviso() {
        if (!abaixoDoRecomendado()) {
            return Optional.empty();
        }
        return Optional.of(texto(bufferPoolBytes().getAsLong()));
    }

    static String texto(long bytes) {
        return String.format("O MySQL está com %s de memória para dados (innodb_buffer_pool_size). Com menos de 2 GB "
                + "as listas e o salvar ficam lentos. No servidor: SET GLOBAL innodb_buffer_pool_size = 2147483648; "
                + "e no my.ini, seção [mysqld]: innodb_buffer_pool_size=2G (com G, sem B).", tamanho(bytes));
    }

    static String tamanho(long bytes) {
        long mb = bytes / (1024 * 1024);
        return mb >= 1024 ? String.format("%.1f GB", mb / 1024.0).replace('.', ',') : mb + " MB";
    }

    @EventListener(ApplicationReadyEvent.class)
    public void conferirAoSubir() {
        aviso().ifPresent(log::warn);
    }
}
