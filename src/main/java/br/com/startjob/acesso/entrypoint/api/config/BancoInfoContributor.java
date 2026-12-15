package br.com.startjob.acesso.entrypoint.api.config;

import br.com.startjob.acesso.core.usecase.relatorio.AvisoMemoriaBanco;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Memória do MySQL em /actuator/info, para o instalador avisar depois de subir a web. O Nginx bloqueia
 * /sistema/actuator/: só responde em 127.0.0.1.
 */
@Component
@RequiredArgsConstructor
public class BancoInfoContributor implements InfoContributor {

    private final AvisoMemoriaBanco avisoMemoriaBanco;

    @Override
    public void contribute(Info.Builder builder) {
        OptionalLong bytes = avisoMemoriaBanco.bufferPoolBytes();
        if (bytes.isEmpty()) {
            return;
        }
        Map<String, Object> banco = new LinkedHashMap<>();
        banco.put("bufferPoolBytes", bytes.getAsLong());
        banco.put("recomendadoBytes", AvisoMemoriaBanco.MINIMO_BYTES);
        banco.put("abaixoDoRecomendado", avisoMemoriaBanco.abaixoDoRecomendado());
        builder.withDetail("banco", banco);
    }
}
