package br.com.startjob.acesso.dataprovider.entity;

import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@TableGenerator(name = "cadastroExternoIdGenerator", table = "TB_ID_GENERATOR",
        pkColumnName = "GEN_NAME", valueColumnName = "GEN_VALUE", pkColumnValue = "TB_CADASTRO_EXTERNO",
        allocationSize = 50, initialValue = 0)
@Entity
@Table(name = "TB_CADASTRO_EXTERNO")
public class CadastroExternoEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.TABLE, generator = "cadastroExternoIdGenerator")
    @Column(name = "ID_CADASTRO_EXTERNO", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE")
    private PedestreEntity pedestre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_EMPRESA")
    private EmpresaEntity empresa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE_GERADOR")
    private PedestreEntity pedestreGerador;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_CADASTRO_EXTERNO", length = 40)
    private TipoCadastroExterno tipo;

    @Column(name = "TOKEN")
    private Long token;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS_CADASTRO_EXTERNO", length = 30)
    private StatusCadastroExterno statusCadastroExterno;

    @Column(name = "DATA_CADASTRO_FACE")
    private LocalDateTime dataCadastroDaFace;

    @Column(name = "CODIGO_RESULTADO_PROCESSAMENTO")
    private Integer codigoResultadoProcessamento;

    @Column(name = "DESCRICAO_RESULTADO_PROCESSAMENTO", length = 255)
    private String descricaoResultadoProcessamento;

    @Lob
    @Column(name = "PRIMEIRA_FOTO")
    private byte[] primeiraFoto;

    @Lob
    @Column(name = "SEGUNDA_FOTO")
    private byte[] segundaFoto;

    @Lob
    @Column(name = "TERCEIRA_FOTO")
    private byte[] terceiraFoto;

    @Column(name = "IMAGE_WIDTH")
    private Integer imageWidth;

    @Column(name = "IMAGE_HEIGHT")
    private Integer imageHeight;

    @Column(name = "CPF_VISITANTE", length = 20)
    private String cpfVisitante;

    @Column(name = "NOME_VISITANTE", length = 255)
    private String nomeVisitante;

    @Column(name = "OBSERVACAO_TOTEM", length = 500)
    private String observacaoTotem;

    @Column(name = "MOTIVO_RECUSA", length = 500)
    private String motivoRecusa;

    @Column(name = "DATA_DECISAO")
    private LocalDateTime dataDecisao;

    @Column(name = "EMAIL_APP", length = 100)
    private String emailApp;

    @Column(name = "LOGIN_APP", length = 100)
    private String loginApp;

    @Column(name = "SENHA_APP", length = 255)
    private String senhaApp;
}
