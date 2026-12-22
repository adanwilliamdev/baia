package com.portfolio.baia.user;

public enum Role {
    /** Operador da plataforma: não pertence a nenhum tenant. */
    PLATFORM_ADMIN,
    /** Administra o próprio tenant (usuários, configurações). */
    TENANT_ADMIN,
    /** Usuário comum de um tenant. */
    MEMBER
}
