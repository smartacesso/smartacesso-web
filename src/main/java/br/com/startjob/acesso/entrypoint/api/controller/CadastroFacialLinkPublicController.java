package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.linkfacial.CadastroFacialLinkUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;

/**
 * Página pública do cadastro facial por link (sem login). Cada chamada confere de novo o cliente, o token e o
 * cadastro externo do link.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/public/cadastro-facial")
@Tag(name = "Cadastro facial por link (público)", description = "Pré-cadastro e convite: a pessoa envia a própria foto")
public class CadastroFacialLinkPublicController {

    private final CadastroFacialLinkUseCase useCase;

    public record CpfRequest(Long cliente, Long token, Long idEmpresa, String cpf) {
    }

    public record EnvioRequest(Long cliente, Long token, Long idPedestre, Long idEmpresa, String cpf, String nome,
                               String fotoBase64) {
    }

    @Operation(summary = "Abre o link: modo (PRECADASTRO ou CONVITE), nome ou empresa visitada")
    @GetMapping
    public ResponseEntity<CadastroFacialLinkUseCase.Link> abrir(@RequestParam(required = false) Long cliente,
                                                               @RequestParam(required = false) Long token,
                                                               @RequestParam(required = false) Long idPedestre,
                                                               @RequestParam(required = false) Long idEmpresa) {
        return ResponseEntity.ok(useCase.abrir(cliente, token, idPedestre, idEmpresa));
    }

    @Operation(summary = "Convite: confere se o CPF já tem cadastro de visitante")
    @PostMapping("/cpf")
    public ResponseEntity<CadastroFacialLinkUseCase.Cpf> cpf(@RequestBody CpfRequest r) {
        return ResponseEntity.ok(useCase.conferirCpf(r.cliente(), r.token(), r.idEmpresa(), r.cpf()));
    }

    @Operation(summary = "Envia a foto (JPEG ou PNG em Base64) e cadastra a face nas câmeras")
    @PostMapping("/enviar")
    public ResponseEntity<CadastroFacialLinkUseCase.Resultado> enviar(@RequestBody EnvioRequest r) {
        return ResponseEntity.ok(useCase.enviar(r.cliente(), r.token(), r.idPedestre(), r.idEmpresa(), r.cpf(),
                r.nome(), foto(r.fotoBase64())));
    }

    private static byte[] foto(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        String s = base64.trim();
        int virgula = s.indexOf(',');
        if (s.startsWith("data:") && virgula > 0) {
            s = s.substring(virgula + 1);
        }
        try {
            return Base64.getMimeDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Foto inválida.");
        }
    }
}
