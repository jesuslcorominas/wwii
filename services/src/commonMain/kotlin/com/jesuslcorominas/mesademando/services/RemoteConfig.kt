package com.jesuslcorominas.mesademando.services

/**
 * A typed parameter read from the remote configuration. The key carries its [default], the value the app
 * uses until a remote one is active, and whenever there is none. Keys are generic: the app declares them
 * where it uses them.
 */
sealed interface ConfigKey<T : Any> {
    val name: String
    val default: T
}

data class BooleanKey(
    override val name: String,
    override val default: Boolean,
) : ConfigKey<Boolean>

data class LongKey(
    override val name: String,
    override val default: Long,
) : ConfigKey<Long>

data class DoubleKey(
    override val name: String,
    override val default: Double,
) : ConfigKey<Double>

data class StringKey(
    override val name: String,
    override val default: String,
) : ConfigKey<String>

/** Parameters the app can change without a new release. Reading never touches the network. */
interface RemoteConfig {
    /** The active value of [key], or its default. */
    operator fun <T : Any> get(key: ConfigKey<T>): T

    /** Fetches the remote values and activates them; whether any changed. */
    suspend fun fetchAndActivate(): Boolean
}

/**
 * The configuration of the app without a remote service: each key gives the value set in [values] for its
 * name, when it has the key's type, and its default otherwise. Fetching never changes anything.
 */
class LocalRemoteConfig(
    private val values: Map<String, Any> = emptyMap(),
) : RemoteConfig {
    override fun <T : Any> get(key: ConfigKey<T>): T {
        val value = values[key.name] ?: return key.default
        @Suppress("UNCHECKED_CAST")
        return if (key.default::class == value::class) value as T else key.default
    }

    override suspend fun fetchAndActivate(): Boolean = false
}
