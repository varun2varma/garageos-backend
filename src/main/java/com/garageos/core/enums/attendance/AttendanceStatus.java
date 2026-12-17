package com.garageos.core.enums.attendance;

/** State of one employee's attendance row for one work date (V94). */
public enum AttendanceStatus {

    /** Checked in, not yet checked out. */
    CHECKED_IN,

    /** Checked in and out. */
    CHECKED_OUT,

    /** Marked absent by an owner or manager; no times. */
    ABSENT
}
