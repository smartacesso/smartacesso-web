package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.sincronismo.PedestreSincronismo;
import br.com.startjob.acesso.core.gateway.PedestreSincronismoGateway;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Blob;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Mesmos filtros da consulta nativa do legado (PedestreEJB.recuperaPedestresControleAcessoComListas*),
 * separada em uma consulta por lista em vez de um join de 85 colunas:
 * <ul>
 *   <li>vínculos de regra com validade nula ou >= agora e não removidos;</li>
 *   <li>horários da regra (sem filtro de removido, como o legado) e horários próprios do vínculo não removidos;</li>
 *   <li>equipamentos não removidos com validade nula ou >= agora;</li>
 *   <li>mensagens ATIVO, não removidas, validade nula ou >= agora;</li>
 *   <li>documentos não removidos (sem o arquivo).</li>
 * </ul>
 * "Agora" é o relógio do servidor, comparado com colunas DATE como o java.util.Date do legado.
 */
@Component
@RequiredArgsConstructor
public class PedestreSincronismoGatewayImpl implements PedestreSincronismoGateway {

    private static final int LOTE = 500;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String NAO_REMOVIDO = "(%1$s.REMOVIDO IS NULL OR %1$s.REMOVIDO = FALSE)";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<Long> idsAlterados(Long clienteId, LocalDateTime desde, String tipo, long depoisDe, Integer limite) {
        boolean filtraTipo = filtraTipo(tipo);
        Query q = em.createNativeQuery("select pd.ID_PEDESTRE from TB_PEDESTRE pd "
                + "where pd.ID_CLIENTE = :cliente and pd.DATA_ALTERACAO >= :desde and pd.ID_PEDESTRE > :depois "
                + (filtraTipo ? "and pd.TIPO_PEDESTRE = :tipo " : "")
                + "order by pd.ID_PEDESTRE asc");
        q.setParameter("cliente", clienteId);
        q.setParameter("desde", desde);
        q.setParameter("depois", depoisDe);
        if (filtraTipo) {
            q.setParameter("tipo", tipo.trim().toUpperCase());
        }
        if (limite != null) {
            q.setMaxResults(limite);
        }
        List<Long> ids = new ArrayList<>();
        for (Object o : q.getResultList()) {
            if (o != null) {
                ids.add(((Number) o).longValue());
            }
        }
        return ids;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PedestreSincronismo> carregar(List<Long> ids, boolean todasDigitais, LocalDateTime desde,
                                              boolean empresaVisitada) {
        List<PedestreSincronismo> resultado = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += LOTE) {
            resultado.addAll(carregarLote(ids.subList(i, Math.min(ids.size(), i + LOTE)), todasDigitais, desde,
                    empresaVisitada));
        }
        return resultado;
    }

    private List<PedestreSincronismo> carregarLote(List<Long> ids, boolean todasDigitais, LocalDateTime desde,
                                                   boolean empresaVisitada) {
        LocalDateTime agora = LocalDateTime.now();
        Map<Long, List<byte[]>> templates = templates(ids, todasDigitais, desde);
        Map<Long, List<VinculoRegra>> vinculos = vinculos(ids, agora);
        Map<Long, List<PedestreSincronismo.Equipamento>> equipamentos = equipamentos(ids, agora);
        Map<Long, List<PedestreSincronismo.Mensagem>> mensagens = mensagens(ids, agora);
        Map<Long, List<PedestreSincronismo.Documento>> documentos = documentos(ids);
        Map<Long, List<PedestreSincronismo.Responsavel>> responsaveis = responsaveis(ids);

        List<Object[]> linhas = linhas(em.createNativeQuery("select pd.ID_PEDESTRE, pd.NOME, pd.CARTAO_ACESSO, "
                        + "pd.STATUS, pd.DATA_NASCIMENTO, pd.DATA_CRIACAO, pd.TIPO_PEDESTRE, pd.EMAIL, pd.CPF, "
                        + "pd.GENERO, pd.RG, pd.TELEFONE, pd.CELULAR, pd.OBSERVACOES, "
                        + "e.CEP, e.LOGRADOURO, e.NUMERO, e.COMPLEMENTO, e.BAIRRO, e.CIDADE, e.ESTADO, "
                        + "pd.MATRICULA, pd.REMOVIDO, pd.SEMPRE_LIBERADO, pd.HABILITAR_TECLADO, pd.ID_TEMP, "
                        + "pd.QR_CODE_PARA_ACESSO, pd.CADASTRO_FACIAL_OBRIGATORIO, "
                        + (empresaVisitada ? "COALESCE(pd.ID_EMPRESA_VISITADA, pd.ID_EMPRESA)" : "pd.ID_EMPRESA") + ", "
                        + "pd.ID_CARGO, pd.ID_CENTRO_CUSTO, pd.ID_DEPARTAMENTO, pd.ENVIAR_SMS_AO_PASSAR_NA_CATRACA, "
                        + "pd.LUXAND_IDENTIFIER, pd.QUANTIDADE_ACESSO_ANTES_SINC, usuario.ID_USUARIO, pd.TIPO_QRCODE, "
                        + "pd.DATA_CADASTRO_FOTO_HIKIVISION, pd.ID_LOCAL, pd.ACESSO_LIVRE, "
                        + "pd.DATA_INICIO_PERIODO_AGENDAMENTO, pd.DATA_FIM_PERIODO_AGENDAMENTO, "
                        + "pd.JUSTIFICATIVA_LIBERADO, pd.UUID_LOCAL, pd.UNIQUE_ID "
                        + "from TB_PEDESTRE pd "
                        + "left join TB_ENDERECO e on e.ID_ENDERECO = pd.ID_ENDERECO "
                        + "left join TB_USUARIO usuario on usuario.ID_USUARIO = pd.ID_USUARIO "
                        + "where pd.ID_PEDESTRE in (:ids) order by pd.ID_PEDESTRE asc")
                .setParameter("ids", ids));

        List<PedestreSincronismo> pedestres = new ArrayList<>(linhas.size());
        for (Object[] c : linhas) {
            Long id = longo(c[0]);
            List<VinculoRegra> doPedestre = vinculos.getOrDefault(id, List.of());
            VinculoRegra primeiro = doPedestre.isEmpty() ? null : doPedestre.getFirst();
            boolean acessoLivre = bool(c[39]);
            pedestres.add(new PedestreSincronismo(
                    id, longo(c[25]), longo(c[35]),
                    c[1] == null ? "" : c[1].toString(),
                    texto(c[2]),
                    c[3] == null ? "ATIVO" : c[3].toString(),
                    dia(c[4]), instante(c[5]),
                    c[6] == null ? "VISITANTE" : c[6].toString(),
                    texto(c[7]), texto(c[8]), texto(c[9]), texto(c[10]), texto(c[11]), texto(c[12]), texto(c[13]),
                    texto(c[21]), bool(c[22]), bool(c[23]), acessoLivre, bool(c[24]),
                    texto(c[26]), bool(c[27]),
                    new PedestreSincronismo.Endereco(texto(c[14]), texto(c[15]), texto(c[16]), texto(c[17]),
                            texto(c[18]), texto(c[19]), texto(c[20])),
                    vazioComoNulo(templates.get(id)),
                    primeiro == null ? null : primeiro.id,
                    primeiro == null ? null : primeiro.qtdeCreditos,
                    primeiro == null ? null : primeiro.diasValidadeCredito,
                    primeiro == null ? null : primeiro.dataInicioPeriodo,
                    primeiro == null ? null : primeiro.dataFimPeriodo,
                    primeiro == null ? null : primeiro.tipoEscala,
                    primeiro == null ? null : primeiro.horarioInicioTurno,
                    texto(c[33]),
                    primeiro != null && primeiro.bloqueado,
                    bool(c[32]),
                    longo(c[38]), texto(c[43]), texto(c[44]),
                    longo(c[28]), longo(c[29]), longo(c[30]), longo(c[31]),
                    vazioComoNulo(horariosPermitidos(doPedestre)),
                    equipamentos.get(id),
                    mensagens.get(id),
                    doPedestre.isEmpty() ? null : doPedestre.stream().map(VinculoRegra::paraDominio).toList(),
                    documentos.get(id),
                    inteiro(c[34]),
                    texto(c[36]),
                    instante(c[37]),
                    instante(c[40]), instante(c[41]),
                    texto(c[42]),
                    // O legado lê agendamentoLiberado da coluna ACESSO_LIVRE (índice 78 da consulta). A estação
                    // espera esse valor; não corrigir só deste lado.
                    acessoLivre,
                    responsaveis.getOrDefault(id, List.of())));
        }
        return pedestres;
    }

    private Map<Long, List<byte[]>> templates(List<Long> ids, boolean todasDigitais, LocalDateTime desde) {
        Query q = em.createNativeQuery("select b.ID_PEDESTRE, b.TEMPLATE from TB_BIOMETRIA b "
                + "where b.ID_PEDESTRE in (:ids) and b.TEMPLATE is not null "
                + (todasDigitais ? "" : "and b.DATA_ALTERACAO >= :desde ")
                + "order by b.ID_PEDESTRE, b.ID_BIOMETRIA");
        q.setParameter("ids", ids);
        if (!todasDigitais) {
            q.setParameter("desde", desde);
        }
        Map<Long, List<byte[]>> porPedestre = new LinkedHashMap<>();
        Map<Long, Set<String>> vistos = new LinkedHashMap<>();
        for (Object[] c : linhas(q)) {
            byte[] template = bytes(c[1]);
            Long id = longo(c[0]);
            // o group by do legado incluía b.TEMPLATE: template repetido desce uma vez só
            if (vistos.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(java.util.Base64.getEncoder().encodeToString(template))) {
                porPedestre.computeIfAbsent(id, k -> new ArrayList<>()).add(template);
            }
        }
        return porPedestre;
    }

    private Map<Long, List<VinculoRegra>> vinculos(List<Long> ids, LocalDateTime agora) {
        Map<Long, VinculoRegra> porId = new LinkedHashMap<>();
        for (Object[] c : linhas(em.createNativeQuery("select rp.ID_PEDESTRE, rp.ID_PEDESTRE_REGRA, r.ID_REGRA, "
                        + "rp.VALIDADE, rp.QTDE_CREDITOS, rp.QTDE_TOTAL_CREDITOS, rp.DIAS_VALIDADE_CREDITO, "
                        + "rp.DATA_INICIO_PERIODO, rp.DATA_FIM_PERIODO, rp.BLOQUEADO, r.TIPO_ESCALA, r.HORARIO_INICIO_TURNO "
                        + "from RE_PEDESTRE_REGRA rp left join TB_REGRA r on r.ID_REGRA = rp.ID_REGRA "
                        + "where rp.ID_PEDESTRE in (:ids) and (rp.VALIDADE IS NULL OR rp.VALIDADE >= :agora) and "
                        + NAO_REMOVIDO.formatted("rp"))
                .setParameter("ids", ids).setParameter("agora", agora))) {
            VinculoRegra v = new VinculoRegra(longo(c[0]), longo(c[1]), longo(c[2]), dia(c[3]), longo(c[4]),
                    longo(c[5]), longo(c[6]), dia(c[7]), dia(c[8]), bool(c[9]), texto(c[10]), instante(c[11]));
            porId.put(v.id, v);
        }
        if (porId.isEmpty()) {
            return Map.of();
        }
        Set<Long> regras = new LinkedHashSet<>();
        porId.values().forEach(v -> {
            if (v.idRegra != null) {
                regras.add(v.idRegra);
            }
        });
        Map<Long, List<Object[]>> horariosDaRegra = new LinkedHashMap<>();
        if (!regras.isEmpty()) {
            for (Object[] c : linhas(em.createNativeQuery("select h.ID_REGRA, h.ID_HORARIO, h.DIAS_SEMANA, "
                            + "h.HORARIO_INI, h.HORARIO_FIM from TB_HORARIO h where h.ID_REGRA in (:regras) "
                            + "order by h.ID_REGRA, h.ID_HORARIO")
                    .setParameter("regras", regras))) {
                horariosDaRegra.computeIfAbsent(longo(c[0]), k -> new ArrayList<>()).add(c);
            }
        }
        for (Object[] c : linhas(em.createNativeQuery("select h.ID_PEDESTRE_REGRA, h.ID_HORARIO, h.NOME, h.STATUS, "
                        + "h.DIAS_SEMANA, h.HORARIO_INI, h.HORARIO_FIM, h.QTDE_CREDITOS from TB_HORARIO h "
                        + "where h.ID_PEDESTRE_REGRA in (:vinculos) and " + NAO_REMOVIDO.formatted("h")
                        + " order by h.ID_PEDESTRE_REGRA, h.ID_HORARIO")
                .setParameter("vinculos", porId.keySet()))) {
            VinculoRegra v = porId.get(longo(c[0]));
            v.horarios.add(new PedestreSincronismo.Horario(longo(c[1]), texto(c[2]), texto(c[3]), texto(c[4]),
                    instante(c[5]), instante(c[6]), longo(c[7]), v.id));
        }
        Map<Long, List<VinculoRegra>> porPedestre = new LinkedHashMap<>();
        porId.values().stream()
                // a primeira linha do legado: agrupado por regra, regra nula antes
                .sorted(Comparator.comparing((VinculoRegra v) -> v.idRegra, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(v -> v.id))
                .forEach(v -> {
                    v.horariosDaRegra.addAll(horariosDaRegra.getOrDefault(v.idRegra, List.of()));
                    porPedestre.computeIfAbsent(v.idPedestre, k -> new ArrayList<>()).add(v);
                });
        return porPedestre;
    }

    private static List<PedestreSincronismo.HorarioPermitido> horariosPermitidos(List<VinculoRegra> vinculos) {
        Map<Long, PedestreSincronismo.HorarioPermitido> porHorario = new LinkedHashMap<>();
        for (VinculoRegra v : vinculos) {
            for (Object[] c : v.horariosDaRegra) {
                porHorario.putIfAbsent(longo(c[1]), new PedestreSincronismo.HorarioPermitido(
                        hora(c[3]), hora(c[4]), c[2] != null ? c[2].toString() : "1234567"));
            }
        }
        return new ArrayList<>(porHorario.values());
    }

    private Map<Long, List<PedestreSincronismo.Equipamento>> equipamentos(List<Long> ids, LocalDateTime agora) {
        return agrupar(linhas(em.createNativeQuery("select ep.ID_PEDESTRE, ep.ID_PEDESTRE_EQUIPAMENTO, "
                        + "teq.IDENTIFICADOR, ep.VALIDADE, teq.NOME from RE_PEDESTRE_EQUIPAMENTO ep "
                        + "join TB_EQUIPAMENTO teq on teq.ID_EQUIPAMENTO = ep.ID_EQUIPAMENTO "
                        + "where ep.ID_PEDESTRE in (:ids) and teq.IDENTIFICADOR is not null and "
                        + NAO_REMOVIDO.formatted("ep") + " and (ep.VALIDADE IS NULL OR ep.VALIDADE >= :agora) "
                        + "order by ep.ID_PEDESTRE, ep.ID_PEDESTRE_EQUIPAMENTO")
                        .setParameter("ids", ids).setParameter("agora", agora)),
                c -> new PedestreSincronismo.Equipamento(longo(c[1]), c[2].toString().split(";")[0], dia(c[3]),
                        texto(c[4])));
    }

    private Map<Long, List<PedestreSincronismo.Mensagem>> mensagens(List<Long> ids, LocalDateTime agora) {
        return agrupar(linhas(em.createNativeQuery("select mp.ID_PEDESTRE, mp.ID_MENSAGEM_EQUIPAMENTO, mp.NOME, "
                        + "mp.STATUS, mp.MENSAGEM, mp.QUANTIDADE, mp.VALIDADE from TB_MENSAGEM_EQUIPAMENTO mp "
                        + "where mp.ID_PEDESTRE in (:ids) and " + NAO_REMOVIDO.formatted("mp")
                        + " and mp.STATUS = 'ATIVO' and (mp.VALIDADE IS NULL OR mp.VALIDADE >= :agora) "
                        + "order by mp.ID_PEDESTRE, mp.ID_MENSAGEM_EQUIPAMENTO")
                        .setParameter("ids", ids).setParameter("agora", agora)),
                c -> new PedestreSincronismo.Mensagem(longo(c[1]), texto(c[2]), texto(c[3]), texto(c[4]),
                        longo(c[5]), dia(c[6])));
    }

    private Map<Long, List<PedestreSincronismo.Documento>> documentos(List<Long> ids) {
        return agrupar(linhas(em.createNativeQuery("select doc.ID_PEDESTRE, doc.ID_DOCUMENTO, doc.NOME, doc.VALIDADE "
                        + "from TB_DOCUMENTO doc where doc.ID_PEDESTRE in (:ids) and " + NAO_REMOVIDO.formatted("doc")
                        + " order by doc.ID_PEDESTRE, doc.ID_DOCUMENTO")
                        .setParameter("ids", ids)),
                c -> new PedestreSincronismo.Documento(longo(c[1]), texto(c[2]), dia(c[3])));
    }

    private Map<Long, List<PedestreSincronismo.Responsavel>> responsaveis(List<Long> ids) {
        List<Object[]> linhas = em.createQuery("select p.id, r.id, r.nome, r.cpf from PedestreEntity p "
                        + "join p.responsaveis r where p.id in :ids", Object[].class)
                .setParameter("ids", ids).getResultList();
        return agrupar(linhas, c -> new PedestreSincronismo.Responsavel(longo(c[1]),
                c[2] != null ? c[2].toString() : "", c[3] != null ? c[3].toString() : ""));
    }

    private static <T> Map<Long, List<T>> agrupar(List<Object[]> linhas, Function<Object[], T> converter) {
        Map<Long, List<T>> porPedestre = new LinkedHashMap<>();
        for (Object[] c : linhas) {
            porPedestre.computeIfAbsent(longo(c[0]), k -> new ArrayList<>()).add(converter.apply(c));
        }
        return porPedestre;
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> linhas(Query q) {
        return (List<Object[]>) q.getResultList();
    }

    private static boolean filtraTipo(String tipo) {
        return tipo != null && !tipo.isBlank() && !"AMBOS".equalsIgnoreCase(tipo.trim());
    }

    private static <T> List<T> vazioComoNulo(Collection<T> lista) {
        return lista == null || lista.isEmpty() ? null : new ArrayList<>(lista);
    }

    private static String texto(Object o) {
        return o == null ? null : o.toString();
    }

    private static Long longo(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof Number n ? n.longValue() : Long.valueOf(o.toString());
    }

    private static Integer inteiro(Object o) {
        Long l = longo(o);
        return l == null ? null : l.intValue();
    }

    /** Como o toBoolean do PedestrianAccessTO: nulo é false. */
    private static boolean bool(Object o) {
        if (o == null) {
            return false;
        }
        if (o instanceof Boolean b) {
            return b;
        }
        if (o instanceof Number n) {
            return n.intValue() == 1;
        }
        String s = o.toString().trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static LocalDateTime instante(Object o) {
        return switch (o) {
            case null -> null;
            case LocalDateTime l -> l;
            case java.sql.Timestamp t -> t.toLocalDateTime();
            case java.sql.Date d -> d.toLocalDate().atStartOfDay();
            case LocalDate d -> d.atStartOfDay();
            case java.util.Date d -> new java.sql.Timestamp(d.getTime()).toLocalDateTime();
            default -> null;
        };
    }

    private static LocalDate dia(Object o) {
        return switch (o) {
            case null -> null;
            case LocalDate d -> d;
            case java.sql.Date d -> d.toLocalDate();
            default -> {
                LocalDateTime l = instante(o);
                yield l == null ? null : l.toLocalDate();
            }
        };
    }

    private static String hora(Object o) {
        LocalDateTime l = instante(o);
        if (l != null) {
            return l.format(HORA);
        }
        return o instanceof java.sql.Time t ? t.toLocalTime().format(HORA) : null;
    }

    private static byte[] bytes(Object o) {
        if (o instanceof byte[] b) {
            return b;
        }
        if (o instanceof Blob blob) {
            try {
                return blob.getBytes(1, (int) blob.length());
            } catch (SQLException e) {
                throw new IllegalStateException("Falha ao ler biometria", e);
            }
        }
        throw new IllegalStateException("Tipo de biometria inesperado: " + o.getClass());
    }

    private static final class VinculoRegra {
        final Long idPedestre;
        final Long id;
        final Long idRegra;
        final LocalDate validade;
        final Long qtdeCreditos;
        final Long qtdeTotalCreditos;
        final Long diasValidadeCredito;
        final LocalDate dataInicioPeriodo;
        final LocalDate dataFimPeriodo;
        final boolean bloqueado;
        final String tipoEscala;
        final LocalDateTime horarioInicioTurno;
        final List<PedestreSincronismo.Horario> horarios = new ArrayList<>();
        final List<Object[]> horariosDaRegra = new ArrayList<>();

        VinculoRegra(Long idPedestre, Long id, Long idRegra, LocalDate validade, Long qtdeCreditos,
                     Long qtdeTotalCreditos, Long diasValidadeCredito, LocalDate dataInicioPeriodo,
                     LocalDate dataFimPeriodo, boolean bloqueado, String tipoEscala, LocalDateTime horarioInicioTurno) {
            this.idPedestre = idPedestre;
            this.id = id;
            this.idRegra = idRegra;
            this.validade = validade;
            this.qtdeCreditos = qtdeCreditos;
            this.qtdeTotalCreditos = qtdeTotalCreditos;
            this.diasValidadeCredito = diasValidadeCredito;
            this.dataInicioPeriodo = dataInicioPeriodo;
            this.dataFimPeriodo = dataFimPeriodo;
            this.bloqueado = bloqueado;
            this.tipoEscala = tipoEscala;
            this.horarioInicioTurno = horarioInicioTurno;
        }

        PedestreSincronismo.PedestreRegra paraDominio() {
            return new PedestreSincronismo.PedestreRegra(id, idRegra, validade, qtdeCreditos, qtdeTotalCreditos,
                    diasValidadeCredito, dataInicioPeriodo, dataFimPeriodo, horarios.isEmpty() ? null : horarios);
        }
    }
}
