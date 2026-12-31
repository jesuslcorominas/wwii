package com.jesuslcorominas.mesademando.online

/**
 * Compatibility of this version of the game online. It goes up only when the rules, the game data, the format of
 * the actions or the contract change so that the same game could end differently or not be read
 * (docs/online.md, section 8). Every release that touches the engine or the data checks it.
 */
const val ONLINE_COMPAT = 1
