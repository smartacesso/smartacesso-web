package br.com.startjob.acesso.core.domain.cadastroexterno;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@ToString(exclude = {"primeiraFoto", "segundaFoto", "terceiraFoto", "senhaApp"})
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Setter
@Getter
public class CadastroExterno extends BaseDomain {

    private Long id;
    private Cliente cliente;
    private Pedestre pedestre;
    private Empresa empresa;
    private Pedestre pedestreGerador;
    private TipoCadastroExterno tipo;
    private Long token;
    private StatusCadastroExterno statusCadastroExterno;
    private LocalDateTime dataCadastroDaFace;
    private Integer codigoResultadoProcessamento;
    private String descricaoResultadoProcessamento;
    private byte[] primeiraFoto;
    private byte[] segundaFoto;
    private byte[] terceiraFoto;
    private Integer imageWidth;
    private Integer imageHeight;
    private String cpfVisitante;
    private String nomeVisitante;
    private String observacaoTotem;
    private String motivoRecusa;
    private LocalDateTime dataDecisao;
    private String emailApp;
    private String loginApp;
    private String senhaApp;
}
