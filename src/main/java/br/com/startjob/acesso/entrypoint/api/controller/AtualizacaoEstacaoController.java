package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.domain.estacao.AtualizacaoEstacao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.estacao.AtualizacaoEstacaoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/estacoes")
@Tag(name = "Estações: atualização", description = "Instalador da estação publicado para a atualização automática")
public class AtualizacaoEstacaoController {

    private final AtualizacaoEstacaoUseCase useCase;

    @Operation(summary = "Instalador publicado para as estações (204 se nenhum)")
    @GetMapping("/atualizacao")
    public ResponseEntity<AtualizacaoEstacao> consultar() {
        return useCase.consultar().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "Publica o instalador da estação; vale no lugar do anterior. reverter=true volta versão")
    @PostMapping(value = "/atualizacao", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AtualizacaoEstacao> publicar(@RequestParam String versao,
                                                       @RequestParam(required = false) AtualizacaoEstacao.Alcance alcance,
                                                       @RequestParam(required = false) List<Long> estacoes,
                                                       @RequestParam(defaultValue = "false") boolean reverter,
                                                       @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new BusinessException("Envie o instalador da estação.");
        }
        try (InputStream in = arquivo.getInputStream()) {
            return ResponseEntity.ok(useCase.publicar(versao, arquivo.getOriginalFilename(), in, alcance, estacoes, reverter));
        }
    }

    public record AlcanceRequest(AtualizacaoEstacao.Alcance alcance, List<Long> estacoes, Boolean reverter) {
    }

    @Operation(summary = "Muda para quem a publicação vale, sem enviar o instalador de novo")
    @org.springframework.web.bind.annotation.PutMapping("/atualizacao")
    public ResponseEntity<AtualizacaoEstacao> alterarAlcance(@org.springframework.web.bind.annotation.RequestBody AlcanceRequest r) {
        return ResponseEntity.ok(useCase.alterarAlcance(r.alcance(), r.estacoes(), Boolean.TRUE.equals(r.reverter())));
    }

    @Operation(summary = "Retira o instalador publicado: as estações param de atualizar")
    @DeleteMapping("/atualizacao")
    public ResponseEntity<Void> remover() {
        useCase.remover();
        return ResponseEntity.noContent().build();
    }

    public record AtualizarAgoraResponse(boolean ok, String detalhe) {
    }

    @Operation(summary = "Manda a estação baixar e instalar agora a versão publicada")
    @PostMapping("/{id}/atualizar-agora")
    public ResponseEntity<AtualizarAgoraResponse> atualizarAgora(@PathVariable Long id) {
        ResultadoComandoDesktop r = useCase.atualizarAgora(id);
        String detalhe = r.isOk() ? "A estação recebeu o pedido e vai instalar agora."
                : switch (String.valueOf(r.detalhe())) {
                    case "estacao_offline" -> "A estação não está conectada ao tempo real agora.";
                    case "timeout" -> "A estação não respondeu a tempo.";
                    default -> "A estação não aceitou o pedido: " + r.detalhe();
                };
        return ResponseEntity.ok(new AtualizarAgoraResponse(r.isOk(), detalhe));
    }
}
