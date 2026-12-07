package br.com.startjob.acesso.core.usecase.administracao;

import br.com.startjob.acesso.core.domain.empresa.Cargo;
import br.com.startjob.acesso.core.domain.empresa.CentroCusto;
import br.com.startjob.acesso.core.domain.empresa.Departamento;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.responsavel.ResponsavelCadastro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ClienteGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.ResponsavelCadastroGateway;
import br.com.startjob.acesso.core.usecase.responsavel.ResponsaveisUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Empresas (com departamentos, centros de custo e cargos) e responsáveis pelo desktop da portaria
 * (DesktopParidadeApi do legado), com o cliente do JWT de estação. Depois de gravar, as estações sincronizam
 * na hora. Empresa de outro cliente não é alterada (no legado o id de outro cliente "transferia" a empresa).
 */
@Component
@RequiredArgsConstructor
public class CadastrosEstacaoUseCase {

    static final int LIMITE_LISTA = 1000;

    private final EmpresaGateway empresaGateway;
    private final ClienteGateway clienteGateway;
    private final ResponsavelCadastroGateway responsavelGateway;
    private final ResponsaveisUseCase responsaveis;
    private final DesktopSyncGateway desktopSyncGateway;

    /** Componentes ativos de uma empresa. */
    public record Componentes(List<Departamento> departamentos, List<CentroCusto> centros, List<Cargo> cargos) {
    }

    public List<Empresa> empresas(Long idCliente) {
        return empresaGateway.buscarEmpresas(idCliente, null, null, PageRequest.of(0, LIMITE_LISTA)).getContent();
    }

    /** Nome, CNPJ e status; os demais dados da empresa ficam como estão. */
    public void salvarEmpresa(Long idCliente, Long id, String nome, String cnpj, String status) {
        if (nome == null || nome.isBlank()) {
            throw new BusinessException("Nome é obrigatório.");
        }
        Status s;
        try {
            s = status == null ? null : Status.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status inválido.");
        }
        Empresa e;
        if (id == null) {
            e = new Empresa();
            e.setCliente(clienteGateway.findById(idCliente)
                    .orElseThrow(() -> new BusinessException("Cliente não encontrado.")));
            e.setStatus(s == null ? Status.ATIVO : s);
            e.setRemovido(false);
            e.setDepartamentos(new ArrayList<>());
            e.setCentros(new ArrayList<>());
            e.setCargos(new ArrayList<>());
        } else {
            e = empresa(idCliente, id);
            if (s != null) {
                e.setStatus(s);
            }
            // Edição só do cabeçalho: os componentes não mudam.
            e.setDepartamentos(null);
            e.setCentros(null);
            e.setCargos(null);
        }
        e.setNome(nome.trim());
        e.setCnpj(cnpj);
        empresaGateway.save(e);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    public Componentes componentes(Long idCliente, Long idEmpresa) {
        Empresa e = empresa(idCliente, idEmpresa);
        return new Componentes(ativos(e.getDepartamentos()), ativos(e.getCentros()), ativos(e.getCargos()));
    }

    /** Acrescenta um departamento (DEPARTAMENTO), centro de custo (CENTRO) ou cargo (CARGO) ativo. */
    public void adicionarComponente(Long idCliente, Long idEmpresa, String tipo, String nome) {
        if (tipo == null || nome == null || nome.isBlank()) {
            throw new BusinessException("Informe o tipo e o nome.");
        }
        Empresa e = empresa(idCliente, idEmpresa);
        String n = nome.trim();
        switch (tipo) {
            case "DEPARTAMENTO" -> {
                Departamento d = new Departamento();
                d.setNome(n);
                d.setStatus(Status.ATIVO);
                e.setDepartamentos(mais(e.getDepartamentos(), d));
                e.setCentros(null);
                e.setCargos(null);
            }
            case "CENTRO" -> {
                CentroCusto c = new CentroCusto();
                c.setNome(n);
                c.setStatus(Status.ATIVO);
                e.setCentros(mais(e.getCentros(), c));
                e.setDepartamentos(null);
                e.setCargos(null);
            }
            case "CARGO" -> {
                Cargo c = new Cargo();
                c.setNome(n);
                c.setStatus(Status.ATIVO);
                e.setCargos(mais(e.getCargos(), c));
                e.setDepartamentos(null);
                e.setCentros(null);
            }
            default -> throw new BusinessException("Tipo inválido.");
        }
        empresaGateway.save(e);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    public List<ResponsavelCadastro> responsaveis(Long idCliente) {
        return responsavelGateway.listar(idCliente, null);
    }

    /** Nome, login, status e senha; os demais dados do responsável ficam como estão. */
    public void salvarResponsavel(Long idCliente, Long id, String nome, String login, String status, String senha) {
        if (nome == null || nome.isBlank()) {
            throw new BusinessException("Nome é obrigatório.");
        }
        Status s;
        try {
            s = status == null ? null : Status.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status inválido.");
        }
        ResponsavelCadastro atual = id == null ? null : responsavelGateway.buscar(idCliente, id)
                .orElseThrow(() -> new BusinessException("Responsável não encontrado."));
        ResponsavelCadastro dados = atual == null
                ? new ResponsavelCadastro(null, nome, null, null, null, null, null, null,
                s == null ? Status.ATIVO : s, login, false, 0)
                : new ResponsavelCadastro(atual.id(), nome, atual.email(), atual.cpf(), atual.rg(), atual.celular(),
                atual.dataNascimento(), atual.descricao(), s == null ? atual.status() : s, login, atual.temSenha(),
                atual.dependentes());
        responsaveis.salvarNoCliente(idCliente, dados, senha);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    private Empresa empresa(Long idCliente, Long id) {
        if (id == null) {
            throw new BusinessException("Cliente e empresa são obrigatórios.");
        }
        return empresaGateway.findById(id)
                .filter(e -> !Boolean.TRUE.equals(e.getRemovido()))
                .filter(e -> e.getCliente() != null && idCliente.equals(e.getCliente().getId()))
                .orElseThrow(() -> new BusinessException("Empresa não encontrada."));
    }

    private static <T extends br.com.startjob.acesso.core.domain.BaseDomain> List<T> ativos(List<T> lista) {
        return lista == null ? List.of() : lista.stream().filter(x -> !Boolean.TRUE.equals(x.getRemovido())).toList();
    }

    private static <T> List<T> mais(List<T> lista, T novo) {
        List<T> r = lista == null ? new ArrayList<>() : new ArrayList<>(lista);
        r.add(novo);
        return r;
    }
}
