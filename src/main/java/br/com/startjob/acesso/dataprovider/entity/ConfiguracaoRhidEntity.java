package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * TB_CONFIG_RHID, com as colunas e os padrões do ConfiguracaoRhidEntity do legado. Os padrões ficam no Java
 * (não no banco) também lá: uma linha gravada por aqui precisa sair completa para o agendador do legado.
 * Enums do legado ficam como texto (EnumType.STRING).
 */
@ToString(exclude = {"cliente", "dominios", "senha", "senhaTotvs", "mapaIdsRhid"})
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_CONFIG_RHID")
public class ConfiguracaoRhidEntity extends BaseEntity {

    public static final int INTERVALO_MINUTOS_PADRAO = 60;

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_CONFIG_RHID", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @OneToMany(mappedBy = "configuracao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DominioRhidEntity> dominios = new ArrayList<>();

    @Column(name = "EMAIL", nullable = false, length = 255)
    private String email;
    @Column(name = "SENHA", length = 255)
    private String senha;
    @Column(name = "DOMINIO")
    private String dominio;
    @Column(name = "URL_BASE", length = 255)
    private String urlBase = "https://rhid.com.br/v2";
    @Column(name = "INTERVALO_MINUTOS")
    private Integer intervaloMinutos = INTERVALO_MINUTOS_PADRAO;
    @Column(name = "EXPORTACAO_AUTOMATICA")
    private Boolean exportacaoAutomatica = Boolean.FALSE;
    @Column(name = "PERSISTIR_PEDESTRES")
    private Boolean persistirPedestres = Boolean.FALSE;
    @Column(name = "SOMENTE_QUEM_UTILIZA_PONTO")
    private Boolean somenteQuemUtilizaPonto = Boolean.FALSE;
    @Column(name = "SEM_DOMINIO_ACAO", length = 20)
    private String semDominioAcao = "ENVIAR_TODOS";
    @Column(name = "ULTIMA_EXPORTACAO")
    private LocalDate ultimaExportacao;
    @Column(name = "URL_TOTVS", length = 500)
    private String urlTotvs;
    @Column(name = "USUARIO_TOTVS", length = 100)
    private String usuarioTotvs;
    @Column(name = "SENHA_TOTVS", length = 255)
    private String senhaTotvs;
    @Column(name = "COD_COLIGADA_TOTVS", length = 10)
    private String codColigadaTotvs = "1";
    @Column(name = "COD_SENTENCA_TOTVS", length = 50)
    private String codSentencaTotvs = "API.PTO.001";
    @Column(name = "COD_SISTEMA_TOTVS", length = 5)
    private String codSistemaTotvs = "A";
    @Column(name = "DATA_INICIO_COMPLETA")
    private LocalDate dataInicioCompleta;
    @Column(name = "HORA_EXECUCAO_AUTOMATICA")
    private Integer horaExecucaoAutomatica = 22;
    @Column(name = "HORAS_EXECUCAO_AUTOMATICA", length = 100)
    private String horasExecucaoAutomatica = "22";
    @Column(name = "AFD_EXPORTACAO_AUTOMATICA")
    private Boolean afdExportacaoAutomatica = Boolean.FALSE;
    @Column(name = "AFD_HORAS_EXECUCAO", length = 100)
    private String afdHorasExecucao = "22";
    @Column(name = "AFD_TIPO", length = 20)
    private String afdTipo = "PORTARIA_1510";
    @Column(name = "AFD_CAMINHO_DESTINO", length = 500)
    private String afdCaminhoDestino;
    @Column(name = "AFD_NOME_ARQUIVO", length = 255)
    private String afdNomeArquivo;
    @Column(name = "AFD_MODO_ESCRITA", length = 20)
    private String afdModoEscrita = "SOBRESCREVER";
    @Column(name = "AFD_IDS_EMPRESAS", length = 500)
    private String afdIdsEmpresas = "[1]";
    @Column(name = "AFD_ID_COMPANY")
    private Integer afdIdCompany;
    @Column(name = "AFD_ID_DEPARTAMENT")
    private Integer afdIdDepartament;
    @Column(name = "AFD_ID_COST_CENTER")
    private Integer afdIdCostCenter;
    @Column(name = "AFD_ID_PERSON")
    private Integer afdIdPerson;
    @Column(name = "ULTIMA_EXPORTACAO_AFD")
    private LocalDate ultimaExportacaoAfd;
    // longtext no MySQL, sem @Lob como no legado.
    @Column(name = "MAPA_IDS_RHID", length = 16777216)
    private String mapaIdsRhid;
}
