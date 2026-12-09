package br.com.startjob.acesso.core.domain.rhid;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Configuração completa da integração RHID/TOTVS de um cliente (TB_CONFIG_RHID e TB_DOMINIO_RHID). */
@Data
public class ConfigRhid {
    public static final int INTERVALO_MINUTOS_PADRAO = 60;
    public static final int INTERVALO_MINUTOS_MINIMO = 15;
    public static final int HORA_EXECUCAO_PADRAO = 22;
    public static final String URL_BASE_PADRAO = "https://rhid.com.br/v2";

    private Long id;
    private Long idCliente;
    private String nomeCliente;
    private String email;
    private String senha;
    private String dominio;
    private String urlBase;
    private Integer intervaloMinutos;
    private Boolean exportacaoAutomatica;
    private Boolean persistirPedestres;
    private Boolean somenteQuemUtilizaPonto;
    private RhidSemDominioAcao semDominioAcao;
    private LocalDate ultimaExportacao;
    private String urlTotvs;
    private String usuarioTotvs;
    private String senhaTotvs;
    private String codColigadaTotvs;
    private String codSentencaTotvs;
    private String codSistemaTotvs;
    private LocalDate dataInicioCompleta;
    private Integer horaExecucaoAutomatica;
    private String horasExecucaoAutomatica;
    private Boolean afdExportacaoAutomatica;
    private String afdHorasExecucao;
    private RhidAfdTipo afdTipo;
    private String afdCaminhoDestino;
    private String afdNomeArquivo;
    private RhidAfdModoEscrita afdModoEscrita;
    private String afdIdsEmpresas;
    private Integer afdIdCompany;
    private Integer afdIdDepartament;
    private Integer afdIdCostCenter;
    private Integer afdIdPerson;
    private LocalDate ultimaExportacaoAfd;
    private List<String> dominios = new ArrayList<>();

    public String urlBaseOuPadrao() {
        return urlBase != null && !urlBase.isBlank() ? urlBase.trim() : URL_BASE_PADRAO;
    }

    public boolean temTotvs() {
        return urlTotvs != null && !urlTotvs.isBlank();
    }
}
