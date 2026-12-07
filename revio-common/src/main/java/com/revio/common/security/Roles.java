package com.revio.common.security;

/** Role names used in JWT claims. Spring authorities are these prefixed with ROLE_. */
public final class Roles {
    public static final String ADMIN = "ADMIN";
    public static final String DEVELOPER = "DEVELOPER";
    public static final String REVIEWER = "REVIEWER";
    /** Internal service-to-service calls only. Never issued to a user. */
    public static final String SERVICE = "SERVICE";

    private Roles() {}
}
