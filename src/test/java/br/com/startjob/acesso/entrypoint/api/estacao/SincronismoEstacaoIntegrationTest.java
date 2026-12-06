package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.HorarioEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SincronismoEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private String token;

    @BeforeEach
    void dados() {
        cliente = novoCliente("sync");
        token = jwtService.generateEstacaoToken(1L, cliente.getId(), "Portaria", "portaria");
    }

    @Test
    @DisplayName("Usuários: nomes de campo do UserTO, removidos inclusos, sem senha; outro cliente não aparece")
    void usuarios() throws Exception {
        UsuarioEntity ativo = usuario(cliente, "ana", false);
        usuario(cliente, "bia", true);
        usuario(novoCliente("outro"), "caio", false);
        em.flush();
        mockMvc.perform(get("/restful-services/access/requestAllUsers").param("client", id())
                        .param("lastsync", "0").param("version", "3.10").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(ativo.getId()))
                .andExpect(jsonPath("$[0].loginName").value("ana"))
                .andExpect(jsonPath("$[0].perfilAcesso").value("OPERADOR"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].creationDate", matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}\\+0000")))
                .andExpect(jsonPath("$[1].removed").value(true));
    }

    @Test
    @DisplayName("lastsync filtra por DATA_ALTERACAO; sem client responde 404 como o legado")
    void lastSync() throws Exception {
        usuario(cliente, "ana", false);
        em.flush();
        long futuro = LocalDateTime.now().plusMinutes(5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        mockMvc.perform(get("/restful-services/access/requestAllUsers").param("client", id())
                        .param("lastsync", String.valueOf(futuro)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/restful-services/access/requestAllUsers").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Empresas com cargos; regras com horários e datas de dia; locais com câmeras; parâmetros; matriz")
    void cadastros() throws Exception {
        EmpresaEntity empresa = new EmpresaEntity();
        empresa.setNome("Apto 101");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        CargoEntity cargo = new CargoEntity();
        cargo.setNome("Morador");
        cargo.setStatus(Status.ATIVO);
        cargo.setEmpresa(empresa);
        em.persist(cargo);

        RegraEntity regra = new RegraEntity();
        regra.setNome("Horário comercial");
        regra.setStatus(Status.ATIVO);
        regra.setTipo(TipoRegra.ACESSO_HORARIO);
        regra.setCliente(cliente);
        regra.setValidade(LocalDate.of(2027, 1, 31));
        em.persist(regra);
        HorarioEntity h = new HorarioEntity();
        h.setNome("Manhã");
        h.setStatus(Status.ATIVO);
        h.setRegra(regra);
        h.setDiasSemana("1234567");
        h.setHorarioInicio(LocalDateTime.of(1970, 1, 1, 8, 0));
        h.setHorarioFim(LocalDateTime.of(1970, 1, 1, 18, 0));
        em.persist(h);

        LocalEntity local = new LocalEntity();
        local.setNome("Bloco A");
        local.setCliente(cliente);
        local.getHikivisionDeviceNames().add("Cam 1");
        em.persist(local);

        ParametroEntity p = new ParametroEntity();
        p.setNome("Tempo de liberação");
        p.setValor("5");
        p.setCliente(cliente);
        em.persist(p);
        em.flush();

        mockMvc.perform(get("/restful-services/access/requestAllEmpresas").param("client", id())
                        .param("lastsync", "0").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Apto 101"))
                .andExpect(jsonPath("$[0].cargos[0].nome").value("Morador"))
                .andExpect(jsonPath("$[0].departamentos", hasSize(0)));
        mockMvc.perform(get("/restful-services/access/requestAllRegras").param("client", id())
                        .param("lastsync", "0").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].validade").value("2027-01-31"))
                .andExpect(jsonPath("$[0].tipo").value("ACESSO_HORARIO"))
                .andExpect(jsonPath("$[0].uniqueId").isString())
                .andExpect(jsonPath("$[0].horarios[0].diasSemana").value("1234567"))
                .andExpect(jsonPath("$[0].horarios[0].horarioInicio").value(DatasLegado.instante(LocalDateTime.of(1970, 1, 1, 8, 0))));
        String locais = mockMvc.perform(get("/restful-services/access/requestAllLocais").param("client", id())
                        .param("lastsync", "0").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hikivisionDeviceNames[0]").value("Cam 1"))
                .andExpect(jsonPath("$[0].idClient").value(id()))
                .andReturn().getResponse().getContentAsString();
        assertThat(locais).contains("\"uuid\":\"");
        mockMvc.perform(get("/restful-services/access/requestAllParametros").param("client", id())
                        .param("lastsync", "0").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].valor").value("5"));
        mockMvc.perform(get("/restful-services/access/requestMatrizPermissoes").param("client", id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].perfilAcesso").isString())
                .andExpect(jsonPath("$[0].permissoes").isArray());
    }

    @Test
    @DisplayName("Data local vira UTC como o Jackson do legado")
    void formatoDeData() {
        LocalDateTime local = LocalDateTime.of(2026, 12, 5, 8, 0);
        String esperado = local.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of("UTC"))
                .toLocalDateTime().toString().replace("T08", "T08") + ":00.000+0000";
        assertThat(DatasLegado.instante(local)).isEqualTo(esperado);
        assertThat(DatasLegado.dia(LocalDate.of(2027, 1, 31))).isEqualTo("2027-01-31");
    }

    private String id() {
        return String.valueOf(cliente.getId());
    }

    private ClienteEntity novoCliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private UsuarioEntity usuario(ClienteEntity c, String login, boolean removido) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(login);
        u.setLogin(login);
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(PerfilAcesso.OPERADOR);
        u.setCliente(c);
        u.setRemovido(removido);
        em.persist(u);
        return u;
    }
}
