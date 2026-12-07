package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RelatoriosEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Relatório por tipo, Excel válido, ocupação e histórico paginado sem INDEFINIDO")
    void relatoriosEHistorico() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("rel");
        cliente.setNomeUnidadeOrganizacional("rel" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        PedestreEntity ana = pessoa(cliente, "Ana", TipoPedestre.PEDESTRE);
        PedestreEntity vera = pessoa(cliente, "Vera", TipoPedestre.VISITANTE);
        LocalDateTime base = LocalDateTime.now().minusHours(1);
        acesso(cliente, ana, base, "ATIVO", "ENTRADA");
        acesso(cliente, vera, base.plusMinutes(1), "ATIVO", "ENTRADA");
        acesso(cliente, null, base.plusMinutes(2), "ATIVO", "ENTRADA");
        acesso(cliente, ana, base.plusMinutes(3), "INDEFINIDO", "ENTRADA");
        em.flush();
        String token = jwtService.generateEstacaoToken(7L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());
        String hoje = LocalDate.now().toString();

        mockMvc.perform(get("/restful-services/access/relatorios/acessos").param("client", c).param("tipo", "PEDESTRE")
                        .param("inicio", hoje).param("fim", hoje).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome").value("Ana"));
        mockMvc.perform(get("/restful-services/access/relatorios/acessos").param("client", c).param("tipo", "MANUAL")
                        .param("inicio", hoje).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)));

        String excel = mockMvc.perform(get("/restful-services/access/relatorios/acessos/excel").param("client", c)
                        .param("tipo", "VISITANTE").param("inicio", hoje).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeArquivo").value("relatorio-visitante.xlsx"))
                .andReturn().getResponse().getContentAsString();
        byte[] xlsx = Base64.getDecoder().decode(objectMapper.readTree(excel).get("base64").asString());
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            boolean temAba = false;
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if ("xl/worksheets/sheet1.xml".equals(e.getName())) {
                    temAba = new String(zip.readAllBytes()).contains("Vera");
                }
            }
            assertThat(temAba).isTrue();
        }

        mockMvc.perform(get("/restful-services/access/relatorios/ocupacao").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        long de = base.minusMinutes(5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long ate = base.plusMinutes(10).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        mockMvc.perform(get("/restful-services/access/requestAccessHistory").param("client", c)
                        .param("from", String.valueOf(de)).param("to", String.valueOf(ate)).param("limit", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].idPedestrian").value(""))
                .andExpect(jsonPath("$[1].pedestreUniqueId").value(vera.getUniqueId().toString()));
        mockMvc.perform(get("/restful-services/access/requestAccessHistory").param("client", c)
                        .param("from", String.valueOf(de)).param("to", String.valueOf(ate)).param("offset", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("ATIVO"));
    }

    private PedestreEntity pessoa(ClienteEntity c, String nome, TipoPedestre tipo) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(tipo);
        p.setCliente(c);
        p.setUniqueId(UUID.randomUUID());
        em.persist(p);
        return p;
    }

    private void acesso(ClienteEntity c, PedestreEntity p, LocalDateTime data, String tipo, String sentido) {
        AcessoEntity a = new AcessoEntity();
        a.setCliente(c);
        a.setPedestre(p);
        a.setData(data);
        a.setTipo(tipo);
        a.setSentido(sentido);
        a.setEquipamento("Catraca");
        em.persist(a);
    }
}
