package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

/**
 * Recebimento de alunos do TOTVS Educacional (POST /restful-services/educacional/alunos do legado), com o token
 * fixo da integração (TOTVS_EDUCACIONAL_TOKEN). No legado o processamento está desligado: o endpoint só confere o
 * token e confirma o recebimento; aqui também, registrando só a quantidade (o corpo tem CPF).
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/educacional")
@Tag(name = "TOTVS Educacional", description = "Recebimento de alunos (integração desligada no legado)")
public class TotvsEducacionalController {

    public record AlunoTotvs(String tabelarm, String codColigada, String nomeColigada, String cnpjColigada,
                             String codFilial, String nomeFilial, String cnpjFilial, String nome, String matricula,
                             String cpf, String codStatus, String status, String nivelEnsino) {
    }

    private final SmartAcessoProperties properties;

    @Operation(summary = "Recebe a lista de alunos (Bearer com o token da integração)")
    @PostMapping("/alunos")
    public ResponseEntity<Map<String, Object>> alunos(@RequestBody(required = false) List<AlunoTotvs> alunos,
                                                      @RequestHeader(value = HttpHeaders.AUTHORIZATION,
                                                              required = false) String authorization) {
        String esperado = properties.getTotvsEducacional().getToken();
        String recebido = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim() : null;
        if (esperado == null || esperado.isBlank() || recebido == null
                || !MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
                recebido.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("status", 401, "mensagem", "Credenciais inválidas"));
        }
        log.info("TOTVS Educacional: {} aluno(s) recebido(s) (processamento desligado, como no legado)",
                alunos == null ? 0 : alunos.size());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("status", 201, "mensagem", "Alunos processados com sucesso."));
    }
}
