package com.garageos.modules.qualitycheck.mapper;

import com.garageos.modules.qualitycheck.dto.response.QualityCheckAttemptResponse;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface QualityCheckAttemptMapper {

    @Mapping(target = "result", expression = "java(attempt.getResult() == null ? null : attempt.getResult().name())")
    QualityCheckAttemptResponse toResponse(QualityCheckAttempt attempt);

    List<QualityCheckAttemptResponse> toResponse(List<QualityCheckAttempt> attempts);
}
