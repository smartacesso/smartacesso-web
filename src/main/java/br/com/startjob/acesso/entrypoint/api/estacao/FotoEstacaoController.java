package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.gateway.FotoEstacaoGateway;
import br.com.startjob.acesso.core.usecase.sincronismo.SincronismoEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Fotos dos pedestres para a estação (PhotoService do legado). Só devolve pedestres do cliente do token; no
 * legado qualquer id servia.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/photo")
@Tag(name = "API da estação: fotos", description = "Fotos dos pedestres para a estação")
public class FotoEstacaoController {

    private static final int TAMANHO_PADRAO = 48;
    private static final int MAXIMO_POR_PEDIDO = 50;

    private final FotoEstacaoGateway gateway;

    /** PedestrianPhotoTO do legado. */
    public record PedestrianPhotoTO(Long id, String fotoBase64) {
    }

    @Operation(summary = "Teste de vida da API de fotos (público)")
    @GetMapping(value = "/action", produces = MediaType.TEXT_PLAIN_VALUE)
    public String action() {
        return "working";
    }

    @Operation(summary = "Ids com foto alterada desde lastsync, separados por ';'")
    @GetMapping(value = "/query", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> query(@RequestParam(value = "client", required = false) Long client,
                                        @RequestParam(value = "lastsync", required = false) Long lastSync,
                                        @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null || lastSync == null) {
            return ResponseEntity.badRequest().body("");
        }
        try {
            return ResponseEntity.ok(gateway.idsComFotoAlterada(estacao.clienteId(),
                            SincronismoEstacaoUseCase.desde(lastSync)).stream()
                    .map(id -> id + ";").collect(Collectors.joining()));
        } catch (RuntimeException e) {
            log.error("Erro em /photo/query", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("");
        }
    }

    @Operation(summary = "Fotos em Base64 de até 50 ids (separados por ';')",
            description = "resize=true com targetWidth e targetHeight escala a imagem; com só imageSize, gera um "
                    + "quadrado (48 px se não vier). Sem nenhum pedestre achado, 404.")
    @GetMapping(value = "/request", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<PedestrianPhotoTO>> request(@RequestParam(value = "ids", required = false) String ids,
                                                           @RequestParam(value = "resize", required = false) Boolean resize,
                                                           @RequestParam(value = "imageSize", required = false) Integer imageSize,
                                                           @RequestParam(value = "targetWidth", required = false) Integer largura,
                                                           @RequestParam(value = "targetHeight", required = false) Integer altura,
                                                           @AuthenticationPrincipal StationPrincipal estacao) {
        List<PedestrianPhotoTO> r = new ArrayList<>();
        if (ids == null || ids.isEmpty() || resize == null) {
            return ResponseEntity.badRequest().body(r);
        }
        try {
            List<Long> lista = new ArrayList<>();
            for (String s : ids.split(";")) {
                if (lista.size() == MAXIMO_POR_PEDIDO) {
                    break;
                }
                if (!s.isBlank()) {
                    lista.add(Long.valueOf(s.trim()));
                }
            }
            Map<Long, byte[]> fotos = gateway.fotos(estacao.clienteId(), lista);
            if (fotos.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(r);
            }
            fotos.forEach((id, foto) -> {
                if (foto == null) {
                    return;
                }
                byte[] bytes = ajustar(foto, resize, imageSize, largura, altura);
                if (bytes != null && bytes.length > 0) {
                    r.add(new PedestrianPhotoTO(id, Base64.getEncoder().encodeToString(bytes)));
                }
            });
            return ResponseEntity.ok(r);
        } catch (RuntimeException e) {
            log.error("Erro em /photo/request", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(r);
        }
    }

    static byte[] ajustar(byte[] foto, boolean resize, Integer tamanho, Integer largura, Integer altura) {
        if (resize && largura != null && altura != null) {
            return escalar(foto, largura, altura);
        }
        if (resize && tamanho != null) {
            return escalar(foto, tamanho, tamanho);
        }
        return foto;
    }

    /** Imagem ilegível volta como veio, como no legado. */
    private static byte[] escalar(byte[] original, int largura, int altura) {
        try {
            BufferedImage imagem = ImageIO.read(new ByteArrayInputStream(original));
            if (imagem == null) {
                return original;
            }
            int l = largura > 0 ? largura : TAMANHO_PADRAO;
            int a = altura > 0 ? altura : TAMANHO_PADRAO;
            BufferedImage saida = new BufferedImage(l, a, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = saida.createGraphics();
            g.drawImage(imagem.getScaledInstance(l, a, Image.SCALE_DEFAULT), 0, 0, null);
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(saida, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            log.warn("Falha ao redimensionar foto", e);
            return original;
        }
    }
}
