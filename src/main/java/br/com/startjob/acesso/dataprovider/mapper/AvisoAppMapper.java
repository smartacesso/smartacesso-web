package br.com.startjob.acesso.dataprovider.mapper;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import org.mapstruct.Builder;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        uses = {ClienteMapper.class},
        builder = @Builder(disableBuilder = true)
)
public interface AvisoAppMapper {

    @Mapping(target = "cliente", qualifiedByName = "clienteResumo")
    AvisoApp toDomain(final AvisoAppEntity entity, @Context CycleAvoidingMappingContext context);

    AvisoAppEntity toEntity(final AvisoApp domain, @Context CycleAvoidingMappingContext context);
}
