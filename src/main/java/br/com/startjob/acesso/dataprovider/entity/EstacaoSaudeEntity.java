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
 * Último batimento de cada estação. Mesmas colunas do EstacaoSaudeEntity do legado, que é quem grava
 * enquanto o {@code POST /access/heartbeat} não for migrado. Ver 016-estacao-saude.
 */
@ToString(exclude = "cliente")
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_ESTACAO_SAUDE")
public class EstacaoSaudeEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_ESTACAO_SAUDE", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @Column(name = "ID_ESTACAO", nullable = false)
    private Long idEstacao;

    @Column(name = "NOME_ESTACAO", length = 120)
    private String nomeEstacao;

    @Column(name = "DATA_BATIMENTO", nullable = false)
    private LocalDateTime dataBatimento;

    @Column(name = "CORE_ONLINE")
    private Boolean coreOnline;

    @Column(name = "TOPDATA_ONLINE")
    private Boolean topdataOnline;

    @Column(name = "CATRACAS", length = 2000)
    private String catracas;

    @Column(name = "SYNC_PEDESTRE_EPOCH")
    private Long syncPedestreEpoch;

    @Column(name = "SYNC_LOG_EPOCH")
    private Long syncLogEpoch;

    @Column(name = "SYNC_INTERVALO_MIN")
    private Integer syncIntervaloMin;

    @Column(name = "ULTIMO_EVENTO_HIK_EPOCH")
    private Long ultimoEventoHikEpoch;

    @Column(name = "QTD_NAO_GIROU")
    private Integer qtdNaoGirou;

    @Column(name = "CRITICO")
    private Boolean critico;

    @Column(name = "ALERTA_ENVIADO")
    private Boolean alertaEnviado;

    @Column(name = "VERSAO_CORE", length = 40)
    private String versaoCore;

    @Column(name = "DESVIO_RELOGIO_SEG")
    private Long desvioRelogioSeg;

    @Column(name = "PEND_CADASTROS")
    private Long pendCadastros;

    @Column(name = "PEND_ACESSOS")
    private Long pendAcessos;

    @Column(name = "PEND_CONSUMO_CREDITO")
    private Long pendConsumoCredito;

    @Column(name = "SEM_UNIQUE_ID")
    private Long semUniqueId;

    @Column(name = "TEMPO_REAL_CONECTADO")
    private Boolean tempoRealConectado;

    @Column(name = "MOTIVO_CRITICO", length = 500)
    private String motivoCritico;
}
