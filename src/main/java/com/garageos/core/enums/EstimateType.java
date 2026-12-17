package com.garageos.core.enums;

/**
 * Kind of estimate on a job card.
 *
 * ORIGINAL: the first estimate of the job (legacy rows default to this).
 * REVISION: a new version of a not-yet-approved estimate; the version it replaces becomes SUPERSEDED.
 * SUPPLEMENTARY: additional work found after the original was approved; the approved original stays immutable.
 */
public enum EstimateType {

    ORIGINAL,

    REVISION,

    SUPPLEMENTARY
}
