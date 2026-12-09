package br.com.startjob.acesso.core.domain.rhid;

import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catálogos do domínio RHID (empresas, departamentos, cargos, horários e centros de custo) e a resolução dos ids
 * internos de cada funcionário, como RhidCatalogoLoader e RhidCatalogoResolver do legado. A empresa é achada só
 * por CNPJ e criada quando falta.
 */
@Slf4j
public final class CatalogoRhid {

    private static final int PAGINA = 500;

    public record Item(Integer id, String name, String tradingName, String cnpj, Integer timeZone) {
    }

    final List<Item> empresas = new ArrayList<>();
    final List<Item> departamentos = new ArrayList<>();
    final List<Item> cargos = new ArrayList<>();
    final List<Item> horarios = new ArrayList<>();
    final List<Item> centrosCusto = new ArrayList<>();

    public static CatalogoRhid carregar(RhidApiGateway.Sessao rhid) {
        CatalogoRhid c = new CatalogoRhid();
        c.empresas.addAll(listar(rhid, "/customerdb/company.svc/a", true));
        c.departamentos.addAll(listar(rhid, "/customerdb/department.svc/a", false));
        c.cargos.addAll(listar(rhid, "/customerdb/personrole.svc/a", false));
        c.horarios.addAll(listar(rhid, "/customerdb/shift.svc/a", false));
        c.centrosCusto.addAll(listar(rhid, "/customerdb/costcenter.svc/a", false));
        return c;
    }

    public String resumo() {
        return "empresas=" + empresas.size() + ", departamentos=" + departamentos.size() + ", cargos=" + cargos.size()
                + ", horários=" + horarios.size() + ", centros de custo=" + centrosCusto.size();
    }

    /** Preenche idCompany, idShift e, se houver nome com um só resultado, departamento, centro e cargo. */
    public void aplicarIdsInternos(RhidApiGateway.Sessao rhid, FuncionarioExterno f) {
        if (f.getIdCompany() == null) {
            f.setIdCompany(empresa(rhid, f));
        }
        if (f.getIdShift() == null) {
            f.setIdShift(horario(f));
        }
        if (f.getIdDepartment() == null && f.getNomeDepartamento() != null) {
            f.setIdDepartment(porNome(departamentos, f.getNomeDepartamento()));
        }
        if (f.getIdCostCenter() == null && f.getNomeCentroCusto() != null) {
            f.setIdCostCenter(porNome(centrosCusto, f.getNomeCentroCusto()));
        }
        if (f.getIdPersonRole() == null && f.getNomeCargo() != null) {
            f.setIdPersonRole(porNome(cargos, f.getNomeCargo()));
        }
    }

    private Integer empresa(RhidApiGateway.Sessao rhid, FuncionarioExterno f) {
        if (RhidRegras.isCpfInformadoComoCnpj(f.getCnpjEmpresa())) {
            throw new CnpjEmpresaIgnoradoException("CNPJ da empresa inválido — CPF informado no campo CNPJ ("
                    + RhidRegras.numeros(f.getCnpjEmpresa()) + ").");
        }
        String cnpj = RhidRegras.normalizarCnpj14(f.getCnpjEmpresa());
        if (cnpj == null) {
            throw new IllegalStateException("Informe idCompany ou cnpjEmpresa (funcionário " + f.getIdExterno()
                    + "). A busca de empresa no RHID é feita somente por CNPJ.");
        }
        if (!RhidRegras.validaCnpj(cnpj)) {
            throw new IllegalStateException("CNPJ da empresa inválido (funcionário " + f.getIdExterno()
                    + ", documento " + f.getCnpjEmpresa() + ").");
        }
        Item achada = null;
        for (Item e : empresas) {
            if (cnpj.equals(RhidRegras.normalizarCnpj14(e.cnpj())) || cnpj.equals(RhidRegras.normalizarCnpj14(e.name()))
                    || cnpj.equals(RhidRegras.normalizarCnpj14(e.tradingName()))) {
                if (achada != null) {
                    throw new IllegalStateException("Mais de uma empresa RHID com CNPJ " + cnpj + ".");
                }
                achada = e;
            }
        }
        if (achada != null) {
            return achada.id();
        }
        Integer naApi = empresaNaApi(rhid, cnpj);
        if (naApi != null) {
            return naApi;
        }
        int timeZone = timeZonePadrao();
        log.info("Criando empresa no RHID: CNPJ={} timeZone={} funcionário={}", cnpj, timeZone, f.getIdExterno());
        Integer novo = rhid.cadastrarEmpresa(RhidPayloads.criarEmpresa(cnpj, timeZone));
        if (novo == null) {
            throw new IllegalStateException("RHID não retornou ID ao criar empresa para CNPJ " + f.getCnpjEmpresa()
                    + " (funcionário " + f.getIdExterno() + ").");
        }
        empresas.add(new Item(novo, cnpj, cnpj, cnpj, timeZone));
        return novo;
    }

    private Integer empresaNaApi(RhidApiGateway.Sessao rhid, String cnpj) {
        try {
            for (Map<String, Object> linha : rhid.listar("/customerdb/company.svc/a", 0, 50, cnpj).data()) {
                String doc = RhidRegras.normalizarCnpj14(texto(linha.get("cnpj")));
                if (doc == null) {
                    doc = RhidRegras.normalizarCnpj14(texto(linha.get("name")));
                }
                Integer id = inteiro(linha.get("id"));
                if (cnpj.equals(doc) && id != null) {
                    empresas.add(new Item(id, texto(linha.get("name")), texto(linha.get("tradingName")),
                            texto(linha.get("cnpj")), inteiro(linha.get("timeZone"))));
                    return id;
                }
            }
        } catch (RuntimeException e) {
            log.warn("Busca de empresa por CNPJ na API RHID falhou: CNPJ={} erro={}", cnpj, e.getMessage());
        }
        return null;
    }

    /** Fuso de uma empresa já cadastrada; sem nenhuma, Brasília (3). */
    int timeZonePadrao() {
        return empresas.stream().map(Item::timeZone).filter(t -> t != null).findFirst().orElse(3);
    }

    private Integer horario(FuncionarioExterno f) {
        String nome = normalizado(f.getNomeHorario());
        if (nome != null) {
            for (Item h : horarios) {
                if (nome.equals(normalizado(h.name()))) {
                    return h.id();
                }
            }
        }
        if (horarios.isEmpty()) {
            throw new IllegalStateException("Nenhum horário cadastrado no RHID (funcionário " + f.getIdExterno() + ").");
        }
        return horarios.getFirst().id();
    }

    /** Sem resultado único, não vincula. */
    private static Integer porNome(List<Item> itens, String alvo) {
        String nome = normalizado(alvo);
        if (nome == null) {
            return null;
        }
        Item achado = null;
        for (Item i : itens) {
            if (nome.equals(normalizado(i.name()))) {
                if (achado != null) {
                    return null;
                }
                achado = i;
            }
        }
        return achado == null ? null : achado.id();
    }

    private static List<Item> listar(RhidApiGateway.Sessao rhid, String endpoint, boolean empresa) {
        List<Item> itens = new ArrayList<>();
        int start = 0;
        int total = Integer.MAX_VALUE;
        while (start < total) {
            RhidApiGateway.Pagina p = rhid.listar(endpoint, start, PAGINA, "");
            for (Map<String, Object> l : p.data()) {
                Integer id = inteiro(l.get("id"));
                if (id != null) {
                    itens.add(empresa
                            ? new Item(id, texto(l.get("name")), texto(l.get("tradingName")), texto(l.get("cnpj")),
                            inteiro(l.get("timeZone")))
                            : new Item(id, texto(l.get("name")), null, null, null));
                }
            }
            total = p.total() != null ? p.total() : start + p.data().size();
            if (p.data().isEmpty()) {
                break;
            }
            start += PAGINA;
        }
        return itens;
    }

    static Integer inteiro(Object v) {
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String texto(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String normalizado(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        return v.trim().toLowerCase(Locale.ROOT);
    }
}
