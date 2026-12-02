package br.com.startjob.acesso.core.domain.avisoapp;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@ToString(exclude = {"cliente", "imagem"})
@EqualsAndHashCode(callSuper = true, exclude = {"cliente", "imagem"})
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Setter
@Getter
public class AvisoApp extends BaseDomain {

    private Long id;
    private Cliente cliente;
    private String titulo;
    private String descricao;
    private LocalDateTime dataPublicacao;
    private byte[] imagem;

    public boolean possuiImagem() {
        return imagem != null && imagem.length > 0;
    }

    public String detectarImagemContentType() {
        if (!possuiImagem()) {
            return null;
        }
        if (isPng(imagem)) {
            return "image/png";
        }
        return "image/jpeg";
    }

    public static boolean isImagemPermitida(byte[] content) {
        return isJpeg(content) || isPng(content);
    }

    public static boolean isJpeg(byte[] content) {
        return content != null && content.length >= 2
                && (content[0] & 0xFF) == 0xFF
                && (content[1] & 0xFF) == 0xD8;
    }

    public static boolean isPng(byte[] content) {
        return content != null && content.length >= 4
                && (content[0] & 0xFF) == 0x89
                && content[1] == 0x50
                && content[2] == 0x4E
                && content[3] == 0x47;
    }
}
