package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.Sha256
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 32 hexadecimal digits nobody can guess, for the keys and the halves of the seed. `kotlin.random.Random` is not
 * enough: whoever guessed the half of the creator would choose the dice. A UUID comes from the secure generator
 * of each platform but has fixed bits, so two of them are mixed.
 */
@OptIn(ExperimentalUuidApi::class)
internal fun secureHex(): String = Sha256.hex("${Uuid.random()}${Uuid.random()}").take(HEX_DIGITS)

private const val HEX_DIGITS = 32
