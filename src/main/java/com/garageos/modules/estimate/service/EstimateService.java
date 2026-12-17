package com.garageos.modules.estimate.service;

import com.garageos.modules.estimate.dto.request.CreateEstimateRequest;
import com.garageos.modules.estimate.dto.request.CreateSupplementaryEstimateRequest;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.estimate.dto.response.EstimateResponse;

import java.util.List;

public interface EstimateService {

    EstimateResponse createEstimate(
            CreateEstimateRequest request);

    EstimateResponse getEstimate(Long id);

    List<EstimateResponse> getAllEstimates();

    EstimateResponse updateEstimate(
            Long id,
            CreateEstimateRequest request);

    void deleteEstimate(Long id);
    EstimateResponse approveEstimate(Long id);

    EstimateResponse rejectEstimate(Long id);
    EstimateResponse createEstimate(String jobCardNumber);
    EstimateResponse approveEstimate(String jobCardNumber);
    EstimateResponse getEstimateByJobCard(Long jobCardId);

    /** POST /estimates/{id}/supplementary: additional work after the original was approved (V97). */
    EstimateResponse createSupplementaryEstimate(Long estimateId, CreateSupplementaryEstimateRequest request);

    /** Every estimate (original, revisions, supplementary) of the job card the given estimate belongs to. */
    List<EstimateResponse> getEstimateHistory(Long estimateId);

    /** Every estimate of a job card, oldest first. */
    List<EstimateResponse> getEstimatesByJobCard(Long jobCardId);

    /** Replaces the job's not-yet-approved primary estimate with a new REVISION (the old one is SUPERSEDED). */
    EstimateResponse reviseEstimate(JobCard jobCard, String reason);
}