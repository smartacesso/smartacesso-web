package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.BiometriaEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.BiometriaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BiometriaEstacaoGatewayImpl implements BiometriaEstacaoGateway {

    /** A partir daqui o id é o relógio da estação em ms (id provisório). */
    static final long LIMITE_ID_WEB = 1_000_000_000_000L;

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Long localizarPedestre(Long idCliente, String uniqueId, Long id) {
        UUID u = uuid(uniqueId);
        if (u != null) {
            List<Long> ids = em.createQuery("select p.id from PedestreEntity p where p.uniqueId = :u "
                            + "and p.cliente.id = :c order by p.id", Long.class)
                    .setParameter("u", u).setParameter("c", idCliente).setMaxResults(1).getResultList();
            if (!ids.isEmpty()) {
                return ids.getFirst();
            }
        }
        if (id == null || id <= 0 || id >= LIMITE_ID_WEB) {
            return null;
        }
        List<Long> ids = em.createQuery("select p.id from PedestreEntity p where p.id = :id and p.cliente.id = :c",
                        Long.class)
                .setParameter("id", id).setParameter("c", idCliente).getResultList();
        return ids.isEmpty() ? null : ids.getFirst();
    }

    @Override
    @Transactional
    public void gravar(Long idPedestre, String dedo, byte[] template, byte[] sample) {
        PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
        if (p == null) {
            return;
        }
        boolean repetida = em.createQuery("select b.template from BiometriaEntity b where b.pedestre.id = :p "
                        + "and (b.removido = false or b.removido is null)", byte[].class)
                .setParameter("p", idPedestre).getResultList().stream().anyMatch(t -> Arrays.equals(t, template));
        if (!repetida) {
            BiometriaEntity b = new BiometriaEntity();
            b.setPedestre(p);
            b.setDedo(CadastroDaEstacaoGatewayImpl.dedo(dedo));
            b.setTemplate(template);
            b.setSample(sample);
            em.persist(b);
        }
        p.setDataAlteracao(LocalDateTime.now());
    }

    @Override
    @Transactional
    public boolean apagar(Long idCliente, Long idPedestre, byte[] template) {
        PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
        if (p == null || p.getCliente() == null || !idCliente.equals(p.getCliente().getId())) {
            return false;
        }
        List<BiometriaEntity> biometrias = em.createQuery("select b from BiometriaEntity b where b.pedestre.id = :p",
                BiometriaEntity.class).setParameter("p", idPedestre).getResultList();
        for (BiometriaEntity b : biometrias) {
            if (Arrays.equals(template, b.getTemplate())) {
                p.getBiometrias().remove(b);
                em.remove(b);
            }
        }
        p.setDataAlteracao(LocalDateTime.now());
        return true;
    }

    private static UUID uuid(String valor) {
        if (valor == null || valor.isBlank() || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return UUID.fromString(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
