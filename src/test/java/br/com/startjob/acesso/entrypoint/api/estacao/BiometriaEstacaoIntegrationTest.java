package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Dedo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.BiometriaEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BiometriaEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("Grava digital sem duplicar, ignora pedestre de outro cliente e apaga pelo template")
    void digitais() throws Exception {
        ClienteEntity cliente = cliente("bio");
        ClienteEntity outro = cliente("outro");
        PedestreEntity ana = pedestre(cliente, "Ana");
        PedestreEntity alheio = pedestre(outro, "Alheio");
        em.flush();
        String token = jwtService.generateEstacaoToken(3L, cliente.getId(), "Portaria", "portaria");
        String t = Base64.getEncoder().encodeToString(new byte[]{9, 8, 7});

        String corpo = "[{\"idUser\":\"" + ana.getId() + "\",\"finger\":\"Indicador direito\",\"template\":\"" + t
                + "\",\"sample\":null,\"uniqueId\":\"\"},{\"idUser\":\"" + alheio.getId()
                + "\",\"finger\":\"RIGHT_INDEX\",\"template\":\"" + t + "\"}]";
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/restful-services/access/saveBiometry").contentType(MediaType.APPLICATION_JSON)
                    .content(corpo).header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        }
        assertThat(digitais(ana)).hasSize(1);
        assertThat(digitais(ana).getFirst().getDedo()).isEqualTo(Dedo.RIGHT_INDEX);
        assertThat(digitais(alheio)).isEmpty();

        mockMvc.perform(post("/restful-services/access/deleteOneBiometry").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idPedestrian\":" + ana.getId() + ",\"template\":\"" + t + "\"}")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        assertThat(digitais(ana)).isEmpty();

        mockMvc.perform(post("/restful-services/access/deleteOneBiometry").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idPedestrian\":0}").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    private List<BiometriaEntity> digitais(PedestreEntity p) {
        em.flush();
        return em.createQuery("select b from BiometriaEntity b where b.pedestre.id = :p", BiometriaEntity.class)
                .setParameter("p", p.getId()).getResultList();
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setCliente(c);
        em.persist(p);
        return p;
    }
}
