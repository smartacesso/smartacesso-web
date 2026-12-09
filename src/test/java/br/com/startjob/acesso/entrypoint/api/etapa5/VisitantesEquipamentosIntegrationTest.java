package br.com.startjob.acesso.entrypoint.api.etapa5;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.CamerasEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VisitantesEquipamentosIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private CamerasEstacaoGateway cameras;

    private ClienteEntity cliente;
    private EmpresaEntity apto;
    private UsuarioEntity porteiro;
    private String token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Visitas");
        cliente.setNomeUnidadeOrganizacional("vis" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        apto = new EmpresaEntity();
        apto.setNome("Apto 12");
        apto.setStatus(Status.ATIVO);
        apto.setCliente(cliente);
        em.persist(apto);
        porteiro = new UsuarioEntity();
        porteiro.setNome("Porteiro João");
        porteiro.setLogin("porteiro.vis." + System.nanoTime());
        porteiro.setSenha("HASH");
        porteiro.setStatus(Status.ATIVO);
        porteiro.setPerfil(PerfilAcesso.ADMINISTRADOR);
        porteiro.setCliente(cliente);
        em.persist(porteiro);
        em.flush();
        token = jwtService.generate(porteiro.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Visitantes: visitas por empresa, tempo médio, recorrentes e CPF parcial")
    void visitantes() throws Exception {
        PedestreEntity vera = visitante("Vera", "52998224725", apto);
        PedestreEntity caio = visitante("Caio", null, null);
        LocalDateTime ontem = LocalDate.now().minusDays(1).atTime(9, 0);
        acesso(vera, ontem, "ENTRADA", "Catraca 1");
        acesso(vera, ontem.plusMinutes(30), "SAIDA", "Catraca 1");
        acesso(vera, ontem.plusHours(3), "ENTRADA", "Catraca 1");
        acesso(vera, ontem.plusHours(4), "SAIDA", "Catraca 1");
        acesso(caio, ontem.plusHours(5), "ENTRADA", "Catraca 2");
        em.flush();

        mockMvc.perform(get("/api/v1/relatorios/visitantes").param("inicio", ontem.toLocalDate().toString())
                        .param("fim", LocalDate.now().toString()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisitas").value(3))
                .andExpect(jsonPath("$.visitantesDistintos").value(2))
                .andExpect(jsonPath("$.tempoMedioMinutos").value(45))
                .andExpect(jsonPath("$.semSaida").value(1))
                .andExpect(jsonPath("$.porEmpresa[0].empresa").value("Apto 12"))
                .andExpect(jsonPath("$.porEmpresa[0].visitas").value(2))
                .andExpect(jsonPath("$.recorrentes", hasSize(1)))
                .andExpect(jsonPath("$.recorrentes[0].nome").value("Vera"))
                .andExpect(jsonPath("$.visitas[0].nome").value("Caio"))
                .andExpect(jsonPath("$.visitas[1].documento").value("52998224725"))
                .andExpect(jsonPath("$.visitas[1].cadastradoPor").value("Porteiro João"));
        mockMvc.perform(get("/api/v1/relatorios/visitantes").param("empresaId", String.valueOf(apto.getId()))
                        .param("inicio", ontem.toLocalDate().toString()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.totalVisitas").value(2));
        mockMvc.perform(get("/api/v1/relatorios/visitantes").param("inicio", "2026-01-01").param("fim", "2026-12-31")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Equipamentos: estado da catraca pelo batimento, último giro e o que só aparece nos acessos")
    void equipamentos() throws Exception {
        EstacaoSaudeEntity e = new EstacaoSaudeEntity();
        e.setCliente(cliente);
        e.setIdEstacao(5L);
        e.setNomeEstacao("Portaria");
        e.setDataBatimento(LocalDateTime.now().minusSeconds(30));
        e.setCoreOnline(true);
        e.setTopdataOnline(true);
        e.setCatracas("Catraca 1:CONNECTED;Catraca 2:DISCONNECTED");
        em.persist(e);
        PedestreEntity ana = visitante("Ana", null, null);
        acesso(ana, LocalDateTime.now().minusMinutes(10), "ENTRADA", "Catraca 1");
        acesso(ana, LocalDateTime.now().minusDays(2), "ENTRADA", "Catraca Antiga");
        em.flush();
        when(cameras.listar(anyLong())).thenReturn(List.of(new CamerasEstacaoGateway.Camera("Face Hall", "1", 5L)));

        mockMvc.perform(get("/api/v1/equipamentos/situacao").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catracas", hasSize(3)))
                .andExpect(jsonPath("$.catracas[0].nome").value("Catraca 2"))
                .andExpect(jsonPath("$.catracas[0].estado").value("DESCONECTADA"))
                .andExpect(jsonPath("$.catracas[1].estado").value("DESCONHECIDO"))
                .andExpect(jsonPath("$.catracas[1].nome").value("Catraca Antiga"))
                .andExpect(jsonPath("$.catracas[2].nome").value("Catraca 1"))
                .andExpect(jsonPath("$.catracas[2].semGiroUmaHora").value(false))
                .andExpect(jsonPath("$.catracas[2].giros24h").value(1))
                .andExpect(jsonPath("$.cameras[0].nome").value("Face Hall"))
                .andExpect(jsonPath("$.cameras[0].estacao").value("Portaria"))
                .andExpect(jsonPath("$.conectadas").value(1))
                .andExpect(jsonPath("$.desconectadas").value(1));
    }

    private PedestreEntity visitante(String nome, String cpf, EmpresaEntity visitada) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setCpf(cpf);
        p.setStatus(Status.ATIVO);
        p.setTipo(TipoPedestre.VISITANTE);
        p.setCliente(cliente);
        p.setEmpresaVisitadaRef(visitada);
        p.setUsuario(porteiro);
        em.persist(p);
        return p;
    }

    private void acesso(PedestreEntity p, LocalDateTime data, String sentido, String equipamento) {
        AcessoEntity a = new AcessoEntity();
        a.setCliente(cliente);
        a.setPedestre(p);
        a.setData(data);
        a.setTipo("ATIVO");
        a.setSentido(sentido);
        a.setEquipamento(equipamento);
        em.persist(a);
    }
}
