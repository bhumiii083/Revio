package com.revio.common.security;

/** The identity extracted from a verified JWT. This is the only source of "who is calling". */
public record AuthenticatedUser(long userId, String email, String role, ActorType actorType, String tokenType) {

    public boolean isAdmin() {
        return Roles.ADMIN.equals(role);
    }

    public boolean hasRole(String r) {
        return r.equals(role);
    }

    public boolean isService() {
        return Roles.SERVICE.equals(role);
    }
}
