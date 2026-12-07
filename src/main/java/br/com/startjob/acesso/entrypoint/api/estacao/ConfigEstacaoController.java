package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.estacao.BackupEstacao;
import br.com.startjob.acesso.core.domain.estacao.ConfigEstacao;
import br.com.startjob.acesso.core.gateway.ConfigEstacaoGateway;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuração do desktop da estação guardada na web (requestStationConfig/updateStationConfig do
 * legado). O filtro de JWT já conferiu que {@code idUser} é o sub do token: cada estação só lê e altera a
 * própria configuração, inclusive a senha ISAPI.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: configuração", description = "Configuração do desktop guardada na web")
public class ConfigEstacaoController {

    private static final String SEM_DADOS = "See status code";
    private static final String OK_TEXTO = "See status code.";

    private final ConfigEstacaoGateway gateway;
    private final ObjectMapper objectMapper;

    /** StationConfigTO do legado, em Gson: campos nulos não aparecem. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StationConfigTO(String principalMode, String topdataUrl, String hikivisionBaseUrl,
                                  String hikivisionUsername, String hikivisionPassword) {
        static StationConfigTO de(ConfigEstacao c) {
            return new StationConfigTO(c.principalMode(), c.topdataUrl(), c.hikivisionBaseUrl(),
                    c.hikivisionUsername(), c.hikivisionPassword());
        }
    }

    @Operation(summary = "Configuração da estação (ou do usuário logado na estação)")
    @GetMapping(value = "/requestStationConfig", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> requestStationConfig(@RequestParam(value = "idUser", required = false) Long idUser,
                                                  @AuthenticationPrincipal StationPrincipal estacao) {
        if (idUser == null) {
            return semDados(HttpStatus.NOT_FOUND);
        }
        try {
            return gateway.buscar(estacao.clienteId(), idUser)
                    .<ResponseEntity<?>>map(c -> ResponseEntity.ok(StationConfigTO.de(c)))
                    .orElseGet(() -> semDados(HttpStatus.NOT_FOUND));
        } catch (RuntimeException e) {
            log.error("Erro em /access/requestStationConfig", e);
            return semDados(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Operation(summary = "Altera a configuração da estação",
            description = "Campos ausentes não mudam; senha ISAPI em branco não apaga a gravada.")
    @PostMapping(value = "/updateStationConfig", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> updateStationConfig(@RequestParam(value = "idUser", required = false) Long idUser,
                                                 @RequestBody(required = false) JsonNode corpo,
                                                 @AuthenticationPrincipal StationPrincipal estacao) {
        if (idUser == null) {
            return semDados(HttpStatus.NOT_FOUND);
        }
        try {
            JsonNode j = corpo == null || !corpo.isObject() ? null : corpo;
            ConfigEstacao.Alteracao alteracao = new ConfigEstacao.Alteracao(texto(j, "principalMode"),
                    texto(j, "topdataUrl"), texto(j, "hikivisionBaseUrl"), texto(j, "hikivisionUsername"),
                    texto(j, "hikivisionPassword"));
            return gateway.alterar(estacao.clienteId(), idUser, alteracao)
                    .<ResponseEntity<?>>map(c -> ResponseEntity.ok(StationConfigTO.de(c)))
                    .orElseGet(() -> semDados(HttpStatus.NOT_FOUND));
        } catch (RuntimeException e) {
            log.error("Erro em /access/updateStationConfig", e);
            return semDados(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    @Operation(summary = "Guarda o backup de preferências e equipamentos do desktop",
            description = "Texto vazio não apaga o gravado. Com login de usuário, os equipamentos do backup "
                    + "também viram TB_EQUIPAMENTO, como no legado. Não substitui backup de disco nem do MySQL.")
    @PostMapping(value = "/saveBackupByUser", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> saveBackupByUser(@RequestParam(value = "idUser", required = false) Long idUser,
                                                   @RequestBody(required = false) JsonNode corpo,
                                                   @AuthenticationPrincipal StationPrincipal estacao) {
        try {
            JsonNode j = corpo == null || !corpo.isObject() ? null : corpo;
            Long id = idUser != null ? idUser : estacao.usuarioOuEstacaoId();
            gateway.salvarBackup(estacao.clienteId(), id, campoBackup(j, "backupPreferences"),
                            campoBackup(j, "backupDevices"))
                    .filter(g -> g.idUsuario() != null && g.dispositivosGravados() != null)
                    .ifPresent(g -> {
                        List<BackupEstacao.Dispositivo> dispositivos = dispositivos(g.dispositivosGravados());
                        if (dispositivos != null && !dispositivos.isEmpty()) {
                            gateway.sincronizarEquipamentos(estacao.clienteId(), g.idUsuario(), dispositivos);
                        }
                    });
            return ResponseEntity.ok(OK_TEXTO);
        } catch (RuntimeException e) {
            log.error("Erro em /access/saveBackupByUser", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(OK_TEXTO);
        }
    }

    /** backupDevices inválido não derruba a gravação: o legado só registra e responde 200. */
    private List<BackupEstacao.Dispositivo> dispositivos(String json) {
        try {
            JsonNode lista = objectMapper.readTree(json);
            if (lista == null || !lista.isArray()) {
                return List.of();
            }
            List<BackupEstacao.Dispositivo> r = new ArrayList<>();
            for (JsonNode d : lista) {
                if (d != null && d.isObject()) {
                    r.add(new BackupEstacao.Dispositivo(texto(d, "identifier"), texto(d, "manufacturer"),
                            texto(d, "name"), texto(d, "location")));
                }
            }
            return r;
        } catch (RuntimeException e) {
            log.error("backupDevices inválido", e);
            return null;
        }
    }

    /** jsonBackupField do legado: ausente ou null vira "". */
    private static String campoBackup(JsonNode j, String campo) {
        String v = texto(j, campo);
        return v == null ? "" : v;
    }

    private static ResponseEntity<String> semDados(HttpStatus status) {
        return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(SEM_DADOS);
    }

    private static String texto(JsonNode j, String campo) {
        return j == null || !j.has(campo) || j.get(campo).isNull() ? null : j.get(campo).asString();
    }
}
