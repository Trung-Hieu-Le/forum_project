package com.forum.profile;

public enum ProfileStatus {
    ACTIVE,
    /** Disabled (by an admin or by the user): only a banner is shown, except to staff. */
    DISABLED,
    DELETED
}
