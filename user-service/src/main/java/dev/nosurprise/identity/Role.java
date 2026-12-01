package dev.nosurprise.identity;

/**
 * Роли пользователя (§6.1). Хранится строкой в user_roles.role (CHECK-констрейнт).
 */
public enum Role {
    USER,
    ADMIN
}
