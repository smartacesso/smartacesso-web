package br.com.startjob.acesso.core.domain.pedestre;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Cargo;
import br.com.startjob.acesso.core.domain.empresa.CentroCusto;
import br.com.startjob.acesso.core.domain.empresa.Departamento;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.endereco.Endereco;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.Genero;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoQRCode;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@ToString(exclude = {"foto", "responsaveis"})
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Setter
@Getter
public class Pedestre extends BaseDomain {

    private Long id;
    private String nome;
    private Status status;
    private String email;
    private String cpf;
    private String rg;
    private String telefone;
    private String celular;
    private String matricula;
    private String codigoCartaoAcesso;
    private String observacoes;
    private TipoQRCode tipoQRCode;
    private String qrCodeParaAcesso;
    private Boolean sempreLiberado;
    private Boolean acessoLivre;
    private Boolean habilitarTeclado;
    private Boolean cadastroFacialObrigatorio;
    private byte[] foto;
    private LocalDateTime dataAlteracaoFoto;
    private LocalDate dataNascimento;
    private TipoPedestre tipo;
    private Genero genero;
    private Boolean enviaSmsAoPassarNaCatraca;
    private String uuidLocal;
    private Endereco endereco;
    private Empresa empresa;
    private Departamento departamento;
    private CentroCusto centroCusto;
    private Cargo cargo;
    private String empresaVisitada;
    private Empresa empresaVisitadaRef;
    private String login;
    private String senha;
    private PerfilAcessoApp perfilApp;
    private Cliente cliente;
    private Usuario usuario;
    private String justificativa;
    private LocalDateTime dataInicioPeriodoAgendamento;
    private LocalDateTime dataFimPeriodoAgendamento;
    private Boolean agendamentoLiberado;
    private Integer qtdAcessoAntesSinc;
    private List<PedestreRegra> regras;
    private List<PedestreEquipamento> equipamentos;
    private List<Documento> documentos;
    private List<Biometria> biometrias;
    private List<MensagemEquipamento> mensagensPersonalizadas;
    private List<HistoricoCota> cotas;
    private List<Pedestre> responsaveis;
    private List<Responsavel> responsaveisEntidade;

    public boolean isVisitante() {
        return TipoPedestre.VISITANTE.equals(this.tipo);
    }

    public boolean isPedestre() {
        return TipoPedestre.PEDESTRE.equals(this.tipo);
    }

    /**
     * Retorna o nome de exibição da empresa visitada, preservando compatibilidade com
     * registros legados que vinculavam visitantes diretamente em {@code empresa}.
     */
    public String getEmpresaVisitadaExibicao() {
        if (empresaVisitada != null && !empresaVisitada.isBlank()) {
            return empresaVisitada.trim();
        }
        if (empresaVisitadaRef != null && empresaVisitadaRef.getNome() != null) {
            return empresaVisitadaRef.getNome().trim();
        }
        if (isVisitante() && empresa != null && empresa.getNome() != null) {
            return empresa.getNome().trim();
        }
        return null;
    }

    /**
     * Resolve o ID da empresa visitada com fallback para vínculo legado em {@code empresa}.
     */
    public Long resolverIdEmpresaVisitada() {
        if (empresaVisitadaRef != null && empresaVisitadaRef.getId() != null) {
            return empresaVisitadaRef.getId();
        }
        if (isVisitante() && empresa != null && empresa.getId() != null) {
            return empresa.getId();
        }
        return null;
    }

    /**
     * Aplica a empresa visitada informada e limpa vínculos organizacionais indevidos de colaborador.
     */
    public void aplicarEmpresaVisitadaInformada(Empresa refCatalogo) {
        if (!isVisitante()) {
            return;
        }
        this.empresa = null;
        this.departamento = null;
        this.cargo = null;
        this.centroCusto = null;
        if (refCatalogo != null && refCatalogo.getId() != null) {
            this.empresaVisitadaRef = refCatalogo;
            this.empresaVisitada = refCatalogo.getNome() != null ? refCatalogo.getNome().trim() : null;
        } else {
            this.empresaVisitadaRef = null;
            this.empresaVisitada = null;
        }
    }

    /**
     * Repõe o crédito de entrada em cada regra ativa de crédito do visitante.
     */
    public void reporCreditoDeEntrada() {
        if (!isVisitante() || this.regras == null) {
            return;
        }
        for (PedestreRegra regra : this.regras) {
            if (regra != null) {
                regra.reporCreditoDeEntrada();
            }
        }
    }
}
