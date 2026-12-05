package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * Pedido de exceção feito na portaria para liberar alguém que a catraca negou. Um gestor aprova ou
 * recusa pelo aplicativo; aprovado, vira um acesso com a pessoa. Mesmas colunas do
 * SolicitacaoLiberacaoEntity do legado, que é quem grava. Ver 017-solicitacao-liberacao.
 */
@ToString(exclude = {"cliente", "pedestre", "aprovador", "acesso"})
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_SOLICITACAO_LIBERACAO")
public class SolicitacaoLiberacaoEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_SOLICITACAO", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE")
    private PedestreEntity pedestre;

    @Column(name = "EQUIPAMENTO", length = 100)
    private String equipamento;

    /** Usuário (máquina) da estação que pediu. */
    @Column(name = "ID_ESTACAO")
    private Long idEstacao;

    @Column(name = "MOTIVO", length = 200, nullable = false)
    private String motivo;

    /** PENDENTE, APROVADA ou RECUSADA. */
    @Column(name = "STATUS", length = 20, nullable = false)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_APROVADOR")
    private PedestreEntity aprovador;

    @Column(name = "MOTIVO_DECISAO", length = 200)
    private String motivoDecisao;

    @Column(name = "DATA_PEDIDO", nullable = false)
    private LocalDateTime dataPedido;

    @Column(name = "DATA_DECISAO")
    private LocalDateTime dataDecisao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_ACESSO")
    private AcessoEntity acesso;

    @Column(name = "CARTAO", length = 40)
    private String cartao;
}
