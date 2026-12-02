package br.com.startjob.acesso.dataprovider.mapper;

import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;
import br.com.startjob.acesso.dataprovider.entity.DeviceTokenEntity;
import org.mapstruct.Builder;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        uses = {PedestreMapper.class},
        builder = @Builder(disableBuilder = true)
)
public interface DeviceTokenMapper {

    @Mapping(target = "pedestre", qualifiedByName = "pedestreResumo")
    DeviceToken toDomain(final DeviceTokenEntity entity, @Context CycleAvoidingMappingContext context);

    DeviceTokenEntity toEntity(final DeviceToken domain, @Context CycleAvoidingMappingContext context);
}
