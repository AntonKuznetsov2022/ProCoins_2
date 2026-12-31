package ru.procoins.reborn.domain.model

/** Уровень подписки PocketBase. */
enum class SubscriptionTier { FREE, PRO, FAMILY }

/** Состояние подписки из коллекции users_subscriptions. */
enum class SubscriptionStatus { ACTIVE, PAST_DUE, CANCELED, EXPIRED }

/**
 * Подписка пользователя. Записи в users_subscriptions может не быть — это и есть бесплатный
 * уровень: [tier] = [SubscriptionTier.FREE], [status] и [paidUntil] тогда null.
 */
data class Subscription(
    val tier: SubscriptionTier,
    val status: SubscriptionStatus?,
    val paidUntil: Long?,
) {
    companion object {
        /** Отсутствие записи в коллекции users_subscriptions. */
        fun free(): Subscription = Subscription(
            tier = SubscriptionTier.FREE,
            status = null,
            paidUntil = null,
        )
    }
}
