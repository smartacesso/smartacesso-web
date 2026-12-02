package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.dataprovider.entity.DeviceTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DeviceTokenRepository extends JpaRepository<DeviceTokenEntity, Long> {

    @Query("""
            select d from DeviceTokenEntity d
            where d.fcmToken = :fcmToken
              and (d.removido = false or d.removido is null)
            """)
    List<DeviceTokenEntity> findByFcmToken(@Param("fcmToken") String fcmToken);

    @Query("""
            select d from DeviceTokenEntity d
            where d.pedestre.id = :idPedestre
              and d.fcmToken = :fcmToken
              and (d.removido = false or d.removido is null)
            """)
    List<DeviceTokenEntity> findByPedestreAndFcmToken(
            @Param("idPedestre") Long idPedestre,
            @Param("fcmToken") String fcmToken
    );

    @Query("""
            select d from DeviceTokenEntity d
            left join fetch d.pedestre
            where d.pedestre.id = :idPedestre
              and d.ativo = true
              and (d.removido = false or d.removido is null)
            """)
    List<DeviceTokenEntity> findAtivosByPedestre(@Param("idPedestre") Long idPedestre);
}
