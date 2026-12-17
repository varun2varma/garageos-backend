package com.garageos.modules.inspectionfinding.service;

import com.garageos.modules.inspectionfinding.dto.request.CreateInspectionFindingRequest;
import com.garageos.modules.inspectionfinding.dto.request.RecommendationRequest;
import com.garageos.modules.inspectionfinding.dto.response.InspectionFindingResponse;
import com.garageos.modules.inspectionmaster.dto.response.InspectionMasterItemResponse;

import java.util.List;

public interface InspectionFindingService {

    InspectionFindingResponse createInspectionFinding(
            Long inspectionId,
            CreateInspectionFindingRequest request);

    InspectionFindingResponse getInspectionFinding(
            Long id);

    List<InspectionFindingResponse> getInspectionFindings(
            Long inspectionId);

    InspectionFindingResponse updateInspectionFinding(
            Long id,
            CreateInspectionFindingRequest request);

    void deleteInspectionFinding(
            Long id);

    void loadInspectionTemplate(
            Long inspectionId);

    /**
     * Loads the inspection checklist when an inspection master matches the vehicle; a vehicle with no matching master
     * (for example one entered manually, not from the vehicle master) starts with an empty checklist instead of
     * failing. Returns whether a checklist was loaded (true also when one was already loaded).
     */
    boolean loadInspectionTemplateIfAvailable(Long jobCardId);

    void completeInspection(Long jobCardId);

    List<InspectionMasterItemResponse> getRecommendations(
            RecommendationRequest request
    );
}