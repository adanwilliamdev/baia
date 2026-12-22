package com.portfolio.baia.tenant;

/** Plano de cobrança. {@link #UNLIMITED} (-1) significa "sem limite". */
public enum Plan {
    FREE(5, 3),
    PRO(50, 100),
    ENTERPRISE(Plan.UNLIMITED, Plan.UNLIMITED);

    public static final int UNLIMITED = -1;

    private final int maxUsers;
    private final int maxProjects;

    Plan(int maxUsers, int maxProjects) {
        this.maxUsers = maxUsers;
        this.maxProjects = maxProjects;
    }

    public int maxUsers() {
        return maxUsers;
    }

    public int maxProjects() {
        return maxProjects;
    }

    /** Cabe mais um item se o limite for ilimitado ou o uso atual ainda estiver abaixo dele. */
    public static boolean allowsOneMore(int limit, long used) {
        return limit == UNLIMITED || used < limit;
    }
}
