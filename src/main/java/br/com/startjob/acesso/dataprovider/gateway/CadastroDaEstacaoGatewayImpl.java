package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.pedestre.CadastroDaEstacao;
import br.com.startjob.acesso.core.enumeration.Dedo;
import br.com.startjob.acesso.core.enumeration.Genero;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoQRCode;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.gateway.CadastroDaEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.BiometriaEntity;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.DocumentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.EnderecoEntity;
import br.com.startjob.acesso.dataprovider.entity.EquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.MensagemEquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class CadastroDaEstacaoGatewayImpl implements CadastroDaEstacaoGateway {

    static final String REGRA_VISITANTE = "ACESSO_UNICO_VISITANTE";
    /** Relógios de servidor e estação um pouco diferentes não contam como conflito. */
    private static final long TOLERANCIA_CONFLITO_MIN = 2;

    private final EntityManager em;

    @Override
    @Transactional
    public Resultado gravar(Long idCliente, CadastroDaEstacao c) {
        ClienteEntity cliente = em.getReference(ClienteEntity.class, idCliente);
        PedestreEntity pedestre = null;
        boolean idTempRepetido = idsPorIdTemp(idCliente, c.idTemp()).size() > 1;
        if (idTempRepetido) {
            log.warn("uploadVisitantes: ID_TEMP duplicado, UNIQUE_ID preservado. idTemp={} cliente={}", c.idTemp(), idCliente);
        }

        UUID uniqueId = uuid(c.uniqueId());
        if (uniqueId != null) {
            pedestre = primeiro(em.createQuery("select p from PedestreEntity p where p.uniqueId = :u "
                    + "and p.cliente.id = :c order by p.id", PedestreEntity.class)
                    .setParameter("u", uniqueId).setParameter("c", idCliente).setMaxResults(1).getResultList());
        }
        if (pedestre == null && c.id() != null && c.id() != 0) {
            PedestreEntity porId = em.find(PedestreEntity.class, c.id());
            if (porId != null) {
                String motivo = motivoIdentidadeDivergente(porId, c, idCliente);
                if (motivo != null) {
                    log.warn("[IDENTIDADE] Envio recusado: id={} {} uniqueIdEnviado={}. Nada foi gravado para não "
                            + "sobrescrever outra pessoa.", c.id(), motivo, c.uniqueId());
                    return Resultado.recusado(motivo);
                }
                pedestre = porId;
            }
        }
        boolean novo = false;
        if (pedestre == null) {
            List<Long> porIdTemp = idsPorIdTemp(idCliente, c.idTemp());
            PedestreEntity existente = porIdTemp.isEmpty() ? null : em.find(PedestreEntity.class, porIdTemp.getFirst());
            // O idTemp é o relógio da estação em ms: duas estações podem gerar o mesmo número.
            if (existente != null && !compativel(existente.getUniqueId(), c.uniqueId())) {
                log.info("[IDENTIDADE] idTemp {} pertence ao pedestre {}, não ao enviado ({}). Criando novo.",
                        c.idTemp(), existente.getId(), c.uniqueId());
                existente = null;
                idTempRepetido = false;
            }
            if (existente != null) {
                pedestre = existente;
            } else {
                pedestre = new PedestreEntity();
                pedestre.setCliente(cliente);
                novo = true;
            }
        } else {
            registrarConflito(pedestre, c);
        }

        aplicarDados(pedestre, c, cliente);
        if (!idTempRepetido) {
            pedestre.setUniqueId(resolverUniqueId(pedestre.getUniqueId(), c.uniqueId()));
        }
        if (novo) {
            if (TipoPedestre.VISITANTE.equals(pedestre.getTipo()) && pedestre.getRegras().isEmpty()) {
                adicionarRegraDeVisitante(pedestre, cliente, c.qtdeCreditos());
            }
            em.persist(pedestre);
        } else if (TipoPedestre.VISITANTE.equals(pedestre.getTipo())) {
            alterarCreditos(pedestre, c);
        }
        if (c.equipamentos() != null) {
            aplicarEquipamentos(pedestre, cliente, c.equipamentos());
        }
        gravarBiometrias(pedestre, c.biometrias());
        if (c.reporAcessoVisitante() && TipoPedestre.VISITANTE.equals(pedestre.getTipo())) {
            pedestre.getRegras().forEach(CadastroDaEstacaoGatewayImpl::reporCreditoDeEntrada);
        }
        em.flush();
        return Resultado.gravado(pedestre.getId());
    }

    /** setNovosDadosVisitante do legado. */
    private void aplicarDados(PedestreEntity p, CadastroDaEstacao c, ClienteEntity cliente) {
        if (c.idTemp() != null) {
            p.setIdTemp(c.idTemp());
        }
        p.setNome(c.nome());
        if (c.dataNascimento() != null) {
            p.setDataNascimento(c.dataNascimento().toLocalDate());
        }
        p.setEmail(c.email());
        p.setCpf(c.cpf());
        Genero genero = enumOuNulo(Genero.class, c.genero());
        if (genero != null) {
            p.setGenero(genero);
        }
        p.setRg(c.rg());
        p.setTelefone(c.telefone());
        p.setCelular(c.celular());
        p.setObservacoes(c.observacoes());
        if (c.idLocal() != null) {
            p.setIdLocal(c.idLocal());
        }
        if (!branco(c.uuidLocal())) {
            p.setUuidLocal(c.uuidLocal());
        }
        // O tipo vem antes da empresa: no primeiro envio ele ainda está nulo.
        TipoPedestre tipo = enumOuNulo(TipoPedestre.class, c.tipo());
        if (tipo != null) {
            p.setTipo(tipo);
        }
        aplicarEmpresa(p, c, cliente.getId());
        if (!TipoPedestre.VISITANTE.equals(p.getTipo())) {
            if (c.idDepartamento() != null) {
                p.setDepartamento(doCliente(DepartamentoEntity.class, c.idDepartamento(), cliente.getId()));
            }
            if (c.idCentroCusto() != null) {
                p.setCentroCusto(doCliente(CentroCustoEntity.class, c.idCentroCusto(), cliente.getId()));
            }
            if (c.idCargo() != null) {
                p.setCargo(doCliente(CargoEntity.class, c.idCargo(), cliente.getId()));
            }
        }
        if (c.idUsuario() != null) {
            UsuarioEntity usuario = em.find(UsuarioEntity.class, c.idUsuario());
            if (usuario != null && usuario.getCliente() != null && cliente.getId().equals(usuario.getCliente().getId())) {
                p.setUsuario(usuario);
            }
        }
        if (c.foto() != null && c.foto().length > 0) {
            p.setFoto(c.foto());
        }
        Status status = enumOuNulo(Status.class, c.status());
        if (status != null) {
            p.setStatus(status);
        }
        p.setMatricula(c.matricula());
        p.setCodigoCartaoAcesso(c.numeroCartao());
        p.setSempreLiberado(c.sempreLiberado());
        p.setAcessoLivre(c.acessoLivre());
        p.setHabilitarTeclado(c.habilitarTeclado());
        p.setEnviaSmsAoPassarNaCatraca(c.enviaSmsAoPassarNaCatraca());
        p.setJustificativa(c.justificativa());
        p.setAgendamentoLiberado(c.agendamentoLiberado());
        if (c.luxandIdentifier() != null) {
            p.setLuxandIdentifier(c.luxandIdentifier());
        }
        if (c.qtdeAcessosAntesSinc() != null) {
            p.setQtdAcessoAntesSinc(c.qtdeAcessosAntesSinc());
        }
        aplicarEndereco(p, c.endereco());
        TipoQRCode tipoQr = enumOuNulo(TipoQRCode.class, c.tipoQRCode());
        if (tipoQr != null) {
            p.setTipoQRCode(tipoQr);
        }
        if (c.qrCodeParaAcesso() != null) {
            p.setQrCodeParaAcesso(c.qrCodeParaAcesso().isEmpty() ? null : c.qrCodeParaAcesso());
        }
        if (c.dataCadastroFotoNaHikivision() != null) {
            p.setDataCadastroFotoNaHikivision(c.dataCadastroFotoNaHikivision());
        }
        // Sem as datas, a liberação agendada é apagada, como no legado.
        p.setDataInicioPeriodoAgendamento(c.dataInicioPeriodoAgendamento());
        p.setDataFimPeriodoAgendamento(c.dataFimPeriodoAgendamento());
        aplicarRegras(p, c.regras());
        aplicarDocumentos(p, c.documentos());
        aplicarMensagens(p, c.mensagens());
        if (c.responsaveis() != null) {
            substituirResponsaveis(p, c.responsaveis(), cliente.getId());
        }
    }

    /** Visitante grava a empresa visitada; colaborador, o vínculo em ID_EMPRESA. */
    private void aplicarEmpresa(PedestreEntity p, CadastroDaEstacao c, Long idCliente) {
        if (TipoPedestre.VISITANTE.equals(p.getTipo())) {
            EmpresaEntity ref = null;
            String texto = null;
            if (c.idEmpresaVisitada() != null) {
                ref = doCliente(EmpresaEntity.class, c.idEmpresaVisitada(), idCliente);
            } else if (!branco(c.empresaVisitada())) {
                texto = c.empresaVisitada().trim();
            } else if (c.idEmpresa() != null) {
                ref = doCliente(EmpresaEntity.class, c.idEmpresa(), idCliente);
            } else {
                return;
            }
            p.setEmpresa(null);
            p.setDepartamento(null);
            p.setCargo(null);
            p.setCentroCusto(null);
            if (ref != null) {
                p.setEmpresaVisitadaRef(ref);
                p.setEmpresaVisitada(ref.getNome() != null ? ref.getNome().trim() : null);
            } else {
                p.setEmpresaVisitadaRef(null);
                p.setEmpresaVisitada(texto);
            }
            return;
        }
        if (c.idEmpresa() != null) {
            EmpresaEntity empresa = doCliente(EmpresaEntity.class, c.idEmpresa(), idCliente);
            if (empresa != null) {
                p.setEmpresa(empresa);
                p.setEmpresaVisitada(null);
                p.setEmpresaVisitadaRef(null);
            }
        }
    }

    private void aplicarEndereco(PedestreEntity p, CadastroDaEstacao.Endereco e) {
        if (e == null || e.vazio()) {
            return;
        }
        EnderecoEntity endereco = p.getEndereco() != null ? p.getEndereco() : new EnderecoEntity();
        if (!branco(e.cep())) endereco.setCep(e.cep().trim());
        if (!branco(e.logradouro())) endereco.setLogradouro(e.logradouro().trim());
        if (!branco(e.numero())) endereco.setNumero(e.numero().trim());
        if (!branco(e.complemento())) endereco.setComplemento(e.complemento().trim());
        if (!branco(e.bairro())) endereco.setBairro(e.bairro().trim());
        if (!branco(e.cidade())) endereco.setCidade(e.cidade().trim());
        if (!branco(e.estado())) endereco.setEstado(e.estado().trim());
        p.setEndereco(endereco);
    }

    /** setRegrasVisitante do legado: atualiza o vínculo existente em vez de duplicar. */
    private void aplicarRegras(PedestreEntity p, List<CadastroDaEstacao.Regra> regras) {
        if (regras == null) {
            return;
        }
        List<PedestreRegraEntity> novos = new ArrayList<>();
        for (CadastroDaEstacao.Regra r : regras) {
            if (r.removido()) {
                if (r.idPedestreRegra() != null && removerVinculo(p, r.idPedestreRegra())) {
                    continue;
                }
                PedestreRegraEntity alvo = vinculoExistente(p, null, r.idRegra());
                if (alvo != null) {
                    alvo.setRemovido(true);
                    alvo.setDataRemovido(LocalDateTime.now());
                }
                continue;
            }
            PedestreRegraEntity existente = vinculoExistente(p, r.idPedestreRegra(), r.idRegra());
            PedestreRegraEntity vinculo = existente != null ? existente : new PedestreRegraEntity();
            vinculo.setPedestre(p);
            if (existente == null && r.idRegra() != null) {
                vinculo.setRegra(em.find(RegraEntity.class, r.idRegra()));
            }
            if (r.validade() != null) {
                vinculo.setValidade(r.validade().toLocalDate());
            }
            vinculo.setQtdeTotalDeCreditos(r.qtdeTotalCreditos());
            boolean temLote = !branco(r.loteConsumo()) && r.consumos() != null;
            if (existente != null && temLote) {
                aplicarLoteConsumo(existente, r.loteConsumo(), r.consumos());
            } else {
                vinculo.setQtdeDeCreditos(r.qtdeCreditos());
                if (temLote) {
                    vinculo.setUltimoLoteConsumo(r.loteConsumo());
                    vinculo.setQtdeLoteConsumo(r.consumos());
                }
            }
            vinculo.setDiasValidadeCredito(r.diasValidadeCredito());
            if (r.dataInicioPeriodo() != null) {
                vinculo.setDataInicioPeriodo(r.dataInicioPeriodo().toLocalDate());
            }
            if (r.dataFimPeriodo() != null) {
                vinculo.setDataFimPeriodo(r.dataFimPeriodo().toLocalDate());
            }
            if (existente == null) {
                novos.add(vinculo);
            }
        }
        p.getRegras().addAll(novos);
    }

    /** Lote de consumo idempotente: desconta só o que ainda não foi aplicado desse lote. */
    static long aplicarLoteConsumo(PedestreRegraEntity v, String lote, long consumos) {
        if (lote == null || lote.isEmpty() || consumos <= 0) {
            return 0;
        }
        long jaAplicado = lote.equals(v.getUltimoLoteConsumo()) && v.getQtdeLoteConsumo() != null ? v.getQtdeLoteConsumo() : 0;
        long desconto = consumos - jaAplicado;
        if (desconto <= 0) {
            return 0;
        }
        if (v.getQtdeDeCreditos() != null) {
            v.setQtdeDeCreditos(Math.max(0, v.getQtdeDeCreditos() - desconto));
        }
        v.setUltimoLoteConsumo(lote);
        v.setQtdeLoteConsumo(consumos);
        return desconto;
    }

    private static boolean removerVinculo(PedestreEntity p, Long idVinculo) {
        boolean achou = false;
        for (PedestreRegraEntity pr : p.getRegras()) {
            if (idVinculo.equals(pr.getId())) {
                achou = true;
                if (!Boolean.TRUE.equals(pr.getRemovido())) {
                    pr.setRemovido(true);
                    pr.setDataRemovido(LocalDateTime.now());
                }
            }
        }
        return achou;
    }

    private static PedestreRegraEntity vinculoExistente(PedestreEntity p, Long idVinculo, Long idRegra) {
        for (PedestreRegraEntity pr : p.getRegras()) {
            if (!Boolean.TRUE.equals(pr.getRemovido()) && idVinculo != null && idVinculo.equals(pr.getId())) {
                return pr;
            }
        }
        for (PedestreRegraEntity pr : p.getRegras()) {
            if (!Boolean.TRUE.equals(pr.getRemovido()) && idRegra != null && pr.getRegra() != null
                    && idRegra.equals(pr.getRegra().getId())) {
                return pr;
            }
        }
        return null;
    }

    private static void aplicarDocumentos(PedestreEntity p, List<CadastroDaEstacao.Documento> documentos) {
        if (documentos == null) {
            return;
        }
        for (CadastroDaEstacao.Documento d : documentos) {
            if (d.removido()) {
                if (d.idDocumento() != null) {
                    p.getDocumentos().removeIf(doc -> d.idDocumento().equals(doc.getId()));
                }
                continue;
            }
            DocumentoEntity doc = new DocumentoEntity();
            doc.setPedestre(p);
            doc.setNome(d.nome());
            doc.setValidade(d.validade() == null ? null : d.validade().toLocalDate());
            doc.setArquivo(d.arquivo());
            p.getDocumentos().add(doc);
        }
    }

    private static void aplicarMensagens(PedestreEntity p, List<CadastroDaEstacao.Mensagem> mensagens) {
        if (mensagens == null) {
            return;
        }
        for (CadastroDaEstacao.Mensagem m : mensagens) {
            if (m.removido()) {
                if (m.idMensagem() != null) {
                    p.getMensagensPersonalizadas().removeIf(me -> m.idMensagem().equals(me.getId()));
                }
                continue;
            }
            MensagemEquipamentoEntity me = new MensagemEquipamentoEntity();
            me.setPedestre(p);
            me.setNome(m.nome());
            me.setStatus(enumOuNulo(Status.class, m.status()));
            me.setMensagem(m.mensagem());
            me.setQuantidade(m.quantidade());
            me.setValidade(m.validade() == null ? null : m.validade().toLocalDate());
            p.getMensagensPersonalizadas().add(me);
        }
    }

    /**
     * Troca os responsáveis pela lista da estação. Se algum ainda não existe na web, mantém os atuais e só
     * acrescenta os achados, para não apagar vínculo por causa de um cadastro que ainda vai subir.
     */
    private void substituirResponsaveis(PedestreEntity p, List<CadastroDaEstacao.Responsavel> lista, Long idCliente) {
        List<PedestreEntity> achados = new ArrayList<>();
        Set<Long> vistos = new LinkedHashSet<>();
        int naoAchados = 0;
        for (CadastroDaEstacao.Responsavel r : lista) {
            UUID u = uuid(r.uniqueId());
            if ((r.id() == null || r.id() <= 0) && u == null) {
                continue;
            }
            PedestreEntity responsavel = null;
            if (u != null) {
                responsavel = primeiro(em.createQuery("select p from PedestreEntity p where p.uniqueId = :u "
                        + "and p.cliente.id = :c order by p.id", PedestreEntity.class)
                        .setParameter("u", u).setParameter("c", idCliente).setMaxResults(1).getResultList());
            }
            if (responsavel == null && r.id() != null && r.id() > 0) {
                responsavel = em.find(PedestreEntity.class, r.id());
                if (responsavel != null && (responsavel.getCliente() == null
                        || !idCliente.equals(responsavel.getCliente().getId())
                        || !compativel(responsavel.getUniqueId(), r.uniqueId()))) {
                    responsavel = null;
                }
            }
            if (responsavel == null || responsavel.getId() == null) {
                naoAchados++;
                continue;
            }
            if (responsavel.getId().equals(p.getId()) || !vistos.add(responsavel.getId())) {
                continue;
            }
            achados.add(responsavel);
        }
        if (naoAchados > 0) {
            log.info("[IDENTIDADE] Pedestre {}: {} responsável(is) ainda não existe(m) na web. Vínculos atuais mantidos.",
                    p.getId(), naoAchados);
            Set<Long> atuais = new LinkedHashSet<>();
            p.getResponsaveis().forEach(a -> atuais.add(a.getId()));
            achados.stream().filter(a -> !atuais.contains(a.getId())).forEach(p.getResponsaveis()::add);
            return;
        }
        p.getResponsaveis().clear();
        p.getResponsaveis().addAll(achados);
    }

    /** Equipamentos do visitante: pelo identificador (até o ';') ou pelo nome; cria o que a web não conhece. */
    private void aplicarEquipamentos(PedestreEntity p, ClienteEntity cliente, List<CadastroDaEstacao.Equipamento> lista) {
        List<EquipamentoEntity> doCliente = em.createQuery("select e from EquipamentoEntity e where e.cliente.id = :c "
                        + "and (e.removido = false or e.removido is null) order by e.id", EquipamentoEntity.class)
                .setParameter("c", cliente.getId()).getResultList();
        List<EquipamentoEntity> novosVinculos = new ArrayList<>();
        for (CadastroDaEstacao.Equipamento e : lista) {
            EquipamentoEntity eq = equipamentoPor(doCliente, e.identificador(), e.nome());
            if (eq == null && !e.removido() && !branco(e.identificador())) {
                eq = new EquipamentoEntity();
                eq.setCliente(cliente);
                eq.setIdentificador(e.identificador().trim());
                eq.setNome(!branco(e.nome()) ? e.nome().trim() : e.identificador().trim());
                em.persist(eq);
                doCliente.add(eq);
            }
            if (eq == null) {
                continue;
            }
            EquipamentoEntity alvo = eq;
            List<PedestreEquipamentoEntity> vinculos = p.getId() == null ? List.of()
                    : em.createQuery("select pe from PedestreEquipamentoEntity pe where pe.pedestre.id = :p "
                            + "and pe.equipamento.id = :e", PedestreEquipamentoEntity.class)
                    .setParameter("p", p.getId()).setParameter("e", alvo.getId()).getResultList();
            if (e.removido()) {
                for (PedestreEquipamentoEntity pe : vinculos) {
                    pe.setRemovido(true);
                    pe.setDataRemovido(LocalDateTime.now());
                }
                continue;
            }
            boolean jaTem = novosVinculos.stream().anyMatch(n -> n.getId().equals(alvo.getId()))
                    || vinculos.stream().anyMatch(v -> !Boolean.TRUE.equals(v.getRemovido()))
                    || p.getEquipamentos().stream().anyMatch(v -> v.getEquipamento() != null
                    && alvo.getId().equals(v.getEquipamento().getId()) && !Boolean.TRUE.equals(v.getRemovido()));
            if (jaTem) {
                continue;
            }
            PedestreEquipamentoEntity pe = new PedestreEquipamentoEntity();
            pe.setPedestre(p);
            pe.setEquipamento(alvo);
            pe.setValidade(e.validade() == null ? null : e.validade().toLocalDate());
            p.getEquipamentos().add(pe);
            em.persist(pe);
            novosVinculos.add(alvo);
        }
    }

    private static EquipamentoEntity equipamentoPor(List<EquipamentoEntity> lista, String identificador, String nome) {
        if (!branco(identificador)) {
            for (EquipamentoEntity e : lista) {
                if (e.getIdentificador() != null && (e.getIdentificador().equals(identificador)
                        || antesDoPontoEVirgula(e.getIdentificador()).equals(antesDoPontoEVirgula(identificador)))) {
                    return e;
                }
            }
        }
        if (!branco(nome)) {
            for (EquipamentoEntity e : lista) {
                if (nome.equalsIgnoreCase(e.getNome())) {
                    return e;
                }
            }
        }
        return null;
    }

    private static String antesDoPontoEVirgula(String identificador) {
        String t = identificador.trim();
        int i = t.indexOf(';');
        return i >= 0 ? t.substring(0, i) : t;
    }

    /** O legado acrescentava a mesma digital a cada envio; aqui a repetida (mesmo template) é ignorada. */
    private void gravarBiometrias(PedestreEntity p, List<CadastroDaEstacao.Biometria> biometrias) {
        if (biometrias == null || biometrias.isEmpty()) {
            return;
        }
        List<byte[]> existentes = p.getId() == null ? new ArrayList<>()
                : new ArrayList<>(em.createQuery("select b.template from BiometriaEntity b where b.pedestre.id = :p "
                        + "and (b.removido = false or b.removido is null)", byte[].class)
                .setParameter("p", p.getId()).getResultList());
        for (CadastroDaEstacao.Biometria b : biometrias) {
            if (b.template() == null || b.template().length == 0
                    || existentes.stream().anyMatch(t -> Arrays.equals(t, b.template()))) {
                continue;
            }
            BiometriaEntity nova = new BiometriaEntity();
            nova.setPedestre(p);
            nova.setDedo(dedo(b.dedo()));
            nova.setTemplate(b.template());
            nova.setSample(b.sample());
            em.persist(nova);
            existentes.add(b.template());
        }
    }

    /** Dedo pelo nome do enum ou pela descrição ("Indicador direito"), como Dedo.valueFromImport do legado. */
    static Dedo dedo(String valor) {
        if (branco(valor)) {
            return null;
        }
        for (Dedo d : Dedo.values()) {
            if (d.name().equals(valor.trim()) || d.getDescricao().equals(valor.trim())) {
                return d;
            }
        }
        return null;
    }

    private void adicionarRegraDeVisitante(PedestreEntity p, ClienteEntity cliente, Long qtdeCreditos) {
        RegraEntity regra = primeiro(em.createQuery("select r from RegraEntity r where r.nome = :n and r.cliente.id = :c "
                        + "order by r.id", RegraEntity.class)
                .setParameter("n", REGRA_VISITANTE).setParameter("c", cliente.getId()).setMaxResults(1).getResultList());
        if (regra == null) {
            regra = new RegraEntity();
            regra.setNome(REGRA_VISITANTE);
            regra.setStatus(Status.ATIVO);
            regra.setTipo(TipoRegra.ACESSO_UNICO);
            regra.setTipoPedestre(TipoPedestre.VISITANTE);
            regra.setCliente(cliente);
            em.persist(regra);
        }
        long creditos = qtdeCreditos != null ? qtdeCreditos : 1L;
        PedestreRegraEntity vinculo = new PedestreRegraEntity();
        vinculo.setRegra(regra);
        vinculo.setQtdeDeCreditos(creditos);
        vinculo.setQtdeTotalDeCreditos(creditos);
        vinculo.setPedestre(p);
        p.getRegras().add(vinculo);
    }

    /** Core antigo manda o saldo do vínculo em idRegra/qtdeCreditos; com lote de consumo ele não vale. */
    private static void alterarCreditos(PedestreEntity p, CadastroDaEstacao c) {
        if (c.temLoteDeConsumo() || c.idRegra() == null || c.qtdeCreditos() == null) {
            return;
        }
        for (PedestreRegraEntity pr : p.getRegras()) {
            if (c.idRegra().equals(pr.getId())) {
                pr.setQtdeDeCreditos(c.qtdeCreditos());
                break;
            }
        }
    }

    /** Uma entrada de volta em cada vínculo de crédito (salvamento do visitante na portaria). */
    static void reporCreditoDeEntrada(PedestreRegraEntity v) {
        if (v == null || Boolean.TRUE.equals(v.getRemovido())) {
            return;
        }
        TipoRegra tipo = v.getRegra() != null ? v.getRegra().getTipo() : null;
        if (tipo != null && !tipo.usaCreditos()) {
            return;
        }
        if (tipo == null && v.getQtdeDeCreditos() == null && v.getQtdeTotalDeCreditos() == null) {
            return;
        }
        long cota = 1L;
        if (v.getQtdeTotalDeCreditos() != null && v.getQtdeTotalDeCreditos() > 0) {
            cota = v.getQtdeTotalDeCreditos();
        } else if (v.getRegra() != null && v.getRegra().getQtdeDeCreditos() != null && v.getRegra().getQtdeDeCreditos() > 0) {
            cota = v.getRegra().getQtdeDeCreditos();
        }
        if (v.getQtdeTotalDeCreditos() == null || v.getQtdeTotalDeCreditos() <= 0) {
            v.setQtdeTotalDeCreditos(cota);
        }
        v.setQtdeDeCreditos(cota);
    }

    /** Só registra: a portaria vence. Busque "[CONFLITO-EDICAO]". */
    private static void registrarConflito(PedestreEntity p, CadastroDaEstacao c) {
        if (c.sincronizadoAteWeb() == null || p.getDataAlteracao() == null) {
            return;
        }
        if (p.getDataAlteracao().isAfter(c.sincronizadoAteWeb().plusMinutes(TOLERANCIA_CONFLITO_MIN))) {
            log.warn("[CONFLITO-EDICAO] Portaria vence: pedestre id={} cliente={} alteradoNaWebEm={} "
                            + "estacaoSincronizadaAte={} estacao={}. A alteração feita na web nesse intervalo foi "
                            + "sobrescrita pela edição da portaria.", p.getId(),
                    p.getCliente() != null ? p.getCliente().getId() : null, p.getDataAlteracao(),
                    c.sincronizadoAteWeb(), c.idUsuario());
        }
    }

    /**
     * Cadastro achado pelo id numérico: tem de ser do cliente e da mesma pessoa. Unique ids diferentes ainda
     * passam se CPF, matrícula, cartão ou nome conferirem (UUID antigo na transição). Null se pode atualizar.
     */
    static String motivoIdentidadeDivergente(PedestreEntity porId, CadastroDaEstacao c, Long idCliente) {
        Long doCadastro = porId.getCliente() != null ? porId.getCliente().getId() : null;
        if (doCadastro == null || !doCadastro.equals(idCliente)) {
            return "pertence ao cliente " + doCadastro + ", nao ao cliente " + idCliente;
        }
        String web = porId.getUniqueId() == null ? null : porId.getUniqueId().toString();
        String desktop = limpar(c.uniqueId());
        if (web == null || desktop == null || web.equalsIgnoreCase(desktop)) {
            return null;
        }
        if (mesmoValor(apenasDigitos(porId.getCpf()), apenasDigitos(c.cpf()))
                || mesmoValor(porId.getMatricula(), c.matricula())
                || mesmoValor(porId.getCodigoCartaoAcesso(), c.numeroCartao())
                || mesmoValor(normalizarNome(porId.getNome()), normalizarNome(c.nome()))) {
            return null;
        }
        return "tem uniqueId " + web + " e nenhum dado (CPF, matricula, cartao, nome) confere";
    }

    /** UniqueIdUploadDecisao do legado: o da web vence; sem ele, o da estação; sem os dois, um novo. */
    static UUID resolverUniqueId(UUID web, String desktop) {
        if (web != null) {
            return web;
        }
        UUID d = uuid(desktop);
        return d != null ? d : UUID.randomUUID();
    }

    private static boolean compativel(UUID web, String enviado) {
        UUID e = uuid(enviado);
        return web == null || e == null || web.equals(e);
    }

    private List<Long> idsPorIdTemp(Long idCliente, Long idTemp) {
        if (idTemp == null) {
            return List.of();
        }
        return em.createQuery("select p.id from PedestreEntity p where p.idTemp = :t and p.cliente.id = :c order by p.id",
                        Long.class)
                .setParameter("t", idTemp).setParameter("c", idCliente).getResultList();
    }

    /** Empresa, cargo, centro de custo ou departamento: só se for do cliente do token. */
    private <T> T doCliente(Class<T> tipo, Long id, Long idCliente) {
        T entidade = em.find(tipo, id);
        EmpresaEntity empresa = switch (entidade) {
            case null -> null;
            case EmpresaEntity e -> e;
            case CargoEntity c -> c.getEmpresa();
            case CentroCustoEntity c -> c.getEmpresa();
            case DepartamentoEntity d -> d.getEmpresa();
            default -> null;
        };
        boolean doCliente = empresa != null && empresa.getCliente() != null
                && idCliente.equals(empresa.getCliente().getId());
        return doCliente ? entidade : null;
    }

    private static <T> T primeiro(List<T> lista) {
        return lista.isEmpty() ? null : lista.getFirst();
    }

    private static <E extends Enum<E>> E enumOuNulo(Class<E> tipo, String valor) {
        if (branco(valor)) {
            return null;
        }
        try {
            return Enum.valueOf(tipo, valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static UUID uuid(String valor) {
        String v = limpar(valor);
        if (v == null) {
            return null;
        }
        try {
            return UUID.fromString(v);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String limpar(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return t.isEmpty() || "null".equalsIgnoreCase(t) ? null : t;
    }

    private static boolean mesmoValor(String a, String b) {
        return a != null && b != null && !a.trim().isEmpty() && a.trim().equalsIgnoreCase(b.trim());
    }

    private static String apenasDigitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    private static String normalizarNome(String nome) {
        if (nome == null) {
            return null;
        }
        return Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "").trim()
                .replaceAll("\\s+", " ").toUpperCase();
    }

    private static boolean branco(String s) {
        return s == null || s.trim().isEmpty();
    }


}
