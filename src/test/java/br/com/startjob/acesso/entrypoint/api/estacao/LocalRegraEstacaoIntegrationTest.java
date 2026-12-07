package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LocalRegraEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("Local sem UUID ganha o da estação; câmeras e removido; outro cliente é 400")
    void locais() throws Exception {
        ClienteEntity cliente = cliente("loc");
        LocalEntity semUuid = new LocalEntity();
        semUuid.setNome("Bloco A");
        semUuid.setCliente(cliente);
        em.persist(semUuid);
        em.flush();
        String token = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");
        String uuid = UUID.randomUUID().toString();

        enviar("/uploadLocais", token, "[{\"uuid\":\"" + uuid + "\",\"idCliente\":\"" + cliente.getId()
                + "\",\"nome\":\"Bloco A\",\"removido\":\"false\",\"hikvisionDeviceNames\":[\"Cam 1\",\"Cam 2\"]},"
                + "{\"uuid\":\"" + UUID.randomUUID() + "\",\"idCliente\":\"" + cliente.getId()
                + "\",\"nome\":\"Bloco B\",\"removido\":\"true\"}]")
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        List<LocalEntity> locais = em.createQuery("select l from LocalEntity l where l.cliente.id = :c order by l.nome",
                LocalEntity.class).setParameter("c", cliente.getId()).getResultList();
        assertThat(locais).hasSize(2);
        assertThat(locais.get(0).getId()).isEqualTo(semUuid.getId());
        assertThat(locais.get(0).getUuid()).isEqualTo(uuid);
        assertThat(locais.get(0).getHikivisionDeviceNames()).containsExactly("Cam 1", "Cam 2");
        assertThat(locais.get(1).getRemovido()).isTrue();

        enviar("/uploadLocais", token, "[{\"uuid\":\"x\",\"idCliente\":\"999999\",\"nome\":\"Invasor\"}]")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Regra do cliente recebe plano e template; regra de outro cliente não muda")
    void regras() throws Exception {
        ClienteEntity cliente = cliente("reg");
        ClienteEntity outro = cliente("outro");
        RegraEntity minha = regra(cliente);
        RegraEntity alheia = regra(outro);
        em.flush();
        String token = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");

        enviar("/uploadRegras", token, "[{\"id\":" + minha.getId() + ",\"idPlano\":7,\"idTemplate\":3,\"uniqueId\":null},"
                + "{\"id\":" + alheia.getId() + ",\"idPlano\":9}]")
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        assertThat(em.find(RegraEntity.class, minha.getId()).getIdPlano()).isEqualTo(7);
        assertThat(em.find(RegraEntity.class, minha.getId()).getIdTemplate()).isEqualTo(3);
        assertThat(em.find(RegraEntity.class, alheia.getId()).getIdPlano()).isNull();
    }

    private org.springframework.test.web.servlet.ResultActions enviar(String caminho, String token, String corpo)
            throws Exception {
        return mockMvc.perform(post("/restful-services/access" + caminho).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private RegraEntity regra(ClienteEntity c) {
        RegraEntity r = new RegraEntity();
        r.setNome("Comercial");
        r.setStatus(Status.ATIVO);
        r.setTipo(TipoRegra.ACESSO_HORARIO);
        r.setCliente(c);
        em.persist(r);
        return r;
    }
}
