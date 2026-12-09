package br.com.startjob.acesso.core.usecase.importacao;

import br.com.startjob.acesso.core.domain.importacao.LinhaImportacao;
import br.com.startjob.acesso.core.domain.importacao.PlanilhaCsv;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.ImportacaoPessoasGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Importação de pessoas por planilha CSV com cabeçalho: pré-visualização (o que será criado, atualizado ou
 * recusado, linha a linha) e importação das linhas válidas, com relatório. Uma pessoa existente é achada pelo CPF
 * e, sem ele, pela matrícula; campos vazios não apagam o que está gravado. No fim as estações sincronizam.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImportarPessoasUseCase {

    public static final int MAX_LINHAS = 5_000;
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    static final int MAX_NOME = 200;

    /** Cabeçalho aceito (sem acento, minúsculo) → campo. */
    static final Map<String, String> COLUNAS = Map.ofEntries(
            Map.entry("nome", "nome"), Map.entry("cpf", "cpf"), Map.entry("documento", "cpf"),
            Map.entry("matricula", "matricula"), Map.entry("cartao", "cartao"), Map.entry("cartao de acesso", "cartao"),
            Map.entry("email", "email"), Map.entry("e-mail", "email"), Map.entry("celular", "celular"),
            Map.entry("telefone", "telefone"), Map.entry("empresa", "empresa"), Map.entry("departamento", "departamento"),
            Map.entry("cargo", "cargo"), Map.entry("tipo", "tipo"), Map.entry("observacao", "observacao"),
            Map.entry("observacoes", "observacao"));

    private final ImportacaoPessoasGateway gateway;
    private final DesktopSyncGateway desktopSync;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public record Resultado(int total, int criar, int atualizar, int erros, List<LinhaImportacao> linhas,
                            boolean importado) {
    }

    public Resultado previa(byte[] arquivo) {
        Permissoes p = permissoes();
        return resumo(validar(p, arquivo), false);
    }

    public Resultado importar(byte[] arquivo) {
        return aplicar(permissoes(), arquivo);
    }

    private Resultado aplicar(Permissoes p, byte[] arquivo) {
        List<LinhaImportacao> linhas = validar(p, arquivo);
        List<LinhaImportacao> r = new ArrayList<>();
        for (LinhaImportacao l : linhas) {
            if (!l.valida()) {
                r.add(l);
                continue;
            }
            try {
                Long id = gateway.gravar(p.cliente(), l);
                r.add(comId(l, id));
            } catch (RuntimeException e) {
                log.warn("Importação de pessoas: linha {} não gravada: {}", l.numero(), e.getMessage());
                List<String> erros = new ArrayList<>(l.erros());
                erros.add("Não foi possível gravar: " + (e.getMessage() != null ? e.getMessage() : "erro inesperado"));
                r.add(new LinhaImportacao(l.numero(), l.nome(), l.cpf(), l.matricula(), l.cartao(), l.email(),
                        l.celular(), l.telefone(), l.empresa(), l.idEmpresa(), l.departamento(), l.cargo(), l.tipo(),
                        l.observacao(), "ERRO", l.idPessoa(), erros));
            }
        }
        Resultado resultado = resumo(r, true);
        if (resultado.criar() + resultado.atualizar() > 0) {
            desktopSync.notificarSyncImediato(p.cliente());
        }
        return resultado;
    }

    /**
     * Importação pelo desktop da portaria (/access/pedestres/importar): o cliente vem do JWT de estação e a
     * estação pode cadastrar pedestres e visitantes, como no legado.
     */
    public Resultado importarNoCliente(Long cliente, byte[] arquivo) {
        Permissoes p = new Permissoes(cliente, Set.of(WebPermissao.PEDESTRE_EDITAR.getCodigo(),
                WebPermissao.VISITANTE_EDITAR.getCodigo()));
        return aplicar(p, arquivo);
    }

    List<LinhaImportacao> validar(Permissoes p, byte[] arquivo) {
        if (arquivo == null || arquivo.length == 0) {
            throw new BusinessException("Envie a planilha em CSV.");
        }
        if (arquivo.length > MAX_BYTES) {
            throw new BusinessException("A planilha pode ter no máximo 5 MB.");
        }
        List<List<String>> tabela = PlanilhaCsv.ler(arquivo).stream()
                .filter(l -> l.stream().anyMatch(c -> !c.isBlank())).toList();
        if (tabela.isEmpty()) {
            throw new BusinessException("A planilha está vazia.");
        }
        Map<String, Integer> colunas = cabecalho(tabela.getFirst());
        if (!colunas.containsKey("nome")) {
            throw new BusinessException("A primeira linha precisa ter os títulos das colunas, com ao menos \"Nome\". "
                    + "Colunas aceitas: Nome, CPF, Matrícula, Cartão, E-mail, Celular, Telefone, Empresa, "
                    + "Departamento, Cargo, Tipo e Observação.");
        }
        if (tabela.size() - 1 > MAX_LINHAS) {
            throw new BusinessException("A planilha pode ter no máximo " + MAX_LINHAS + " pessoas.");
        }
        Map<String, Integer> cpfs = new HashMap<>();
        Map<String, Integer> matriculas = new HashMap<>();
        Map<String, Integer> cartoes = new HashMap<>();
        Map<String, Optional<Long>> empresas = new HashMap<>();
        List<LinhaImportacao> r = new ArrayList<>();
        for (int i = 1; i < tabela.size(); i++) {
            r.add(linha(p, i + 1, tabela.get(i), colunas, cpfs, matriculas, cartoes, empresas));
        }
        return r;
    }

    private LinhaImportacao linha(Permissoes p, int numero, List<String> celulas, Map<String, Integer> colunas,
                                  Map<String, Integer> cpfs, Map<String, Integer> matriculas,
                                  Map<String, Integer> cartoes, Map<String, Optional<Long>> empresas) {
        List<String> erros = new ArrayList<>();
        String nome = campo(celulas, colunas, "nome");
        if (nome == null) {
            erros.add("Nome é obrigatório.");
        } else if (nome.length() > MAX_NOME) {
            erros.add("Nome com mais de " + MAX_NOME + " caracteres.");
        }
        String cpf = digitos(campo(celulas, colunas, "cpf"));
        if (cpf != null && !cpfValido(cpf)) {
            erros.add("CPF inválido.");
        }
        String matricula = campo(celulas, colunas, "matricula");
        String cartao = campo(celulas, colunas, "cartao");
        if (cartao != null && !cartao.matches("\\d+")) {
            erros.add("Cartão deve ter só números.");
        }
        String email = campo(celulas, colunas, "email");
        if (email != null && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            erros.add("E-mail inválido.");
        }
        TipoPedestre tipo = TipoPedestre.PEDESTRE;
        String tipoTexto = campo(celulas, colunas, "tipo");
        if (tipoTexto != null) {
            String t = semAcento(tipoTexto);
            if (t.startsWith("visit")) {
                tipo = TipoPedestre.VISITANTE;
            } else if (!t.startsWith("pedest") && !t.startsWith("colab") && !t.startsWith("morador")) {
                erros.add("Tipo deve ser Pedestre ou Visitante.");
            }
        }
        if (!p.pode(tipo)) {
            erros.add("Você não tem permissão para cadastrar " + (tipo == TipoPedestre.VISITANTE ? "visitantes"
                    : "pedestres") + ".");
        }
        String empresa = campo(celulas, colunas, "empresa");
        Long idEmpresa = null;
        if (empresa != null) {
            idEmpresa = empresas.computeIfAbsent(empresa.toLowerCase(Locale.ROOT),
                    k -> gateway.empresaPorNome(p.cliente(), empresa)).orElse(null);
            if (idEmpresa == null) {
                erros.add("Empresa \"" + empresa + "\" não encontrada.");
            }
        }
        repetido("CPF", cpf, numero, cpfs, erros);
        repetido("Matrícula", matricula, numero, matriculas, erros);
        repetido("Cartão", cartao == null ? null : cartao.replaceFirst("^0+(?!$)", ""), numero, cartoes, erros);

        Long idPessoa = null;
        if (cpf != null) {
            idPessoa = gateway.porCpf(p.cliente(), cpf).orElse(null);
        }
        if (idPessoa == null && matricula != null) {
            idPessoa = gateway.porMatricula(p.cliente(), matricula).orElse(null);
        }
        if (cartao != null) {
            Long dono = gateway.donoDoCartao(p.cliente(), cartao).orElse(null);
            if (dono != null && !dono.equals(idPessoa)) {
                erros.add("Cartão " + cartao + " já está em uso por outra pessoa.");
            }
        }
        String acao = !erros.isEmpty() ? "ERRO" : idPessoa == null ? "CRIAR" : "ATUALIZAR";
        return new LinhaImportacao(numero, nome, cpf, matricula, cartao, email, campo(celulas, colunas, "celular"),
                campo(celulas, colunas, "telefone"), empresa, idEmpresa, campo(celulas, colunas, "departamento"),
                campo(celulas, colunas, "cargo"), tipo, campo(celulas, colunas, "observacao"), acao, idPessoa, erros);
    }

    private static void repetido(String rotulo, String valor, int numero, Map<String, Integer> vistos,
                                 List<String> erros) {
        if (valor == null) {
            return;
        }
        Integer primeira = vistos.putIfAbsent(valor, numero);
        if (primeira != null) {
            erros.add(rotulo + " repetido na planilha (linha " + primeira + ").");
        }
    }

    static Map<String, Integer> cabecalho(List<String> titulos) {
        Map<String, Integer> r = new HashMap<>();
        for (int i = 0; i < titulos.size(); i++) {
            String campo = COLUNAS.get(semAcento(titulos.get(i)));
            if (campo != null) {
                r.putIfAbsent(campo, i);
            }
        }
        return r;
    }

    private static String campo(List<String> celulas, Map<String, Integer> colunas, String nome) {
        Integer i = colunas.get(nome);
        if (i == null || i >= celulas.size()) {
            return null;
        }
        String v = celulas.get(i).trim();
        return v.isEmpty() ? null : v;
    }

    static String semAcento(String v) {
        return Normalizer.normalize(v.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static String digitos(String v) {
        if (v == null) {
            return null;
        }
        String d = v.replaceAll("\\D", "");
        return d.isEmpty() ? null : d.length() < 11 ? "0".repeat(11 - d.length()) + d : d;
    }

    static boolean cpfValido(String cpf) {
        if (cpf == null || cpf.length() != 11 || cpf.chars().distinct().count() == 1) {
            return false;
        }
        for (int pos = 9; pos <= 10; pos++) {
            int soma = 0;
            for (int i = 0; i < pos; i++) {
                soma += (cpf.charAt(i) - '0') * (pos + 1 - i);
            }
            int d = 11 - soma % 11;
            if ((d >= 10 ? 0 : d) != cpf.charAt(pos) - '0') {
                return false;
            }
        }
        return true;
    }

    private static Resultado resumo(List<LinhaImportacao> linhas, boolean importado) {
        int criar = 0;
        int atualizar = 0;
        int erros = 0;
        for (LinhaImportacao l : linhas) {
            switch (l.acao()) {
                case "CRIAR" -> criar++;
                case "ATUALIZAR" -> atualizar++;
                default -> erros++;
            }
        }
        return new Resultado(linhas.size(), criar, atualizar, erros, linhas, importado);
    }

    private static LinhaImportacao comId(LinhaImportacao l, Long id) {
        return new LinhaImportacao(l.numero(), l.nome(), l.cpf(), l.matricula(), l.cartao(), l.email(), l.celular(),
                l.telefone(), l.empresa(), l.idEmpresa(), l.departamento(), l.cargo(), l.tipo(), l.observacao(),
                l.acao(), id, l.erros());
    }

    record Permissoes(Long cliente, Set<String> codigos) {
        boolean pode(TipoPedestre tipo) {
            return codigos.contains((tipo == TipoPedestre.VISITANTE ? WebPermissao.VISITANTE_EDITAR
                    : WebPermissao.PEDESTRE_EDITAR).getCodigo());
        }
    }

    private Permissoes permissoes() {
        Usuario u = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (u.getCliente() == null || u.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Set<String> codigos = webPermissaoUseCase.resolverPermissoesWeb(u);
        if (!codigos.contains(WebPermissao.PEDESTRE_EDITAR.getCodigo())
                && !codigos.contains(WebPermissao.VISITANTE_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para importar pessoas.");
        }
        return new Permissoes(u.getCliente().getId(), codigos);
    }
}
