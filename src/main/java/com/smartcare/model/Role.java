package com.smartcare.model;

/** Access role of the current session. */
public enum Role {
    /** Not signed in. */
    GUEST,
    /** Patient / guest view: can book and track own appointments only. */
    PATIENT,
    /** RHU staff: full appointment, queue and notification access. */
    ADMIN
}
