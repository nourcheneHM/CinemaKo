package com.cinema.auth;

/**
 * Published inside the transaction that deletes an account. Listeners clean up their own tables with a plain
 * {@code @EventListener}, so everything is deleted together or not at all.
 */
public record AccountDeleted(Long userId) {
}
