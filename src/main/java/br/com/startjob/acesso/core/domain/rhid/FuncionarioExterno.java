package br.com.startjob.acesso.core.domain.rhid;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Funcionário lido da fonte externa (TOTVS ou mock) para exportar ao RHID, como o RhidFuncionarioExternoDTO do
 * legado. Os ids RHID (idCompany, idShift...) são resolvidos pelo catálogo do domínio antes do envio.
 */
@Data
public class FuncionarioExterno {
    /** Identificador na fonte externa (o CPF, na fonte TOTVS); chave do mapa de sincronização. */
    private String idExterno;
    private String nome;
    private String cpf;
    private String pis;
    private String matricula;
    private String email;
    /** 1 ativo, 0 inativo. */
    private Integer status;
    private LocalDateTime dataAdmissao;
    private LocalDateTime dataAlteracao;
    private Integer idCompany;
    private String cnpjEmpresa;
    /** Domínio RHID de destino; vazio segue a configuração "sem domínio". */
    private String nomeDominio;
    private Integer idShift;
    private String nomeHorario;
    private Integer idDepartment;
    private String nomeDepartamento;
    private Integer idCostCenter;
    private String nomeCentroCusto;
    private Integer idPersonRole;
    private String nomeCargo;
    private String idPersonBoss;
    private String numFolha;
    private String ctps;
    private String rg;
    private LocalDate dataNascimento;
    private String cidade;
    private String endereco;
    private String bairro;
    private String uf;
    private String cep;
    private String telefone;
    private Boolean admin;
    /** Se bate ponto (TOTVS AHSTUTILIZAPONTO); ausente ou -1 vale não. */
    private Boolean utilizaPonto;
    private LocalDateTime dataInicioUtilizaPonto;
}
