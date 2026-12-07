package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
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

import java.util.Base64;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FotoEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("Fotos só do cliente do token; query lista ids; action é público")
    void fotos() throws Exception {
        ClienteEntity cliente = cliente("foto");
        PedestreEntity ana = pedestre(cliente, new byte[]{1, 2, 3});
        PedestreEntity alheio = pedestre(cliente("outro"), new byte[]{4, 5});
        em.flush();
        String token = jwtService.generateEstacaoToken(5L, cliente.getId(), "Portaria", "portaria");

        mockMvc.perform(get("/restful-services/photo/request").param("ids", ana.getId() + ";" + alheio.getId())
                        .param("resize", "false").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ana.getId()))
                .andExpect(jsonPath("$[0].fotoBase64").value(Base64.getEncoder().encodeToString(new byte[]{1, 2, 3})));
        mockMvc.perform(get("/restful-services/photo/request").param("ids", String.valueOf(alheio.getId()))
                        .param("resize", "false").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/restful-services/photo/query").param("client", String.valueOf(cliente.getId()))
                        .param("lastsync", "0").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ana.getId() + ";")))
                .andExpect(content().string(not(containsString(alheio.getId() + ";"))));
        mockMvc.perform(get("/restful-services/photo/action"))
                .andExpect(status().isOk())
                .andExpect(content().string("working"));
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, byte[] foto) {
        PedestreEntity p = new PedestreEntity();
        p.setNome("P");
        p.setStatus(Status.ATIVO);
        p.setCliente(c);
        p.setFoto(foto);
        em.persist(p);
        return p;
    }
}
