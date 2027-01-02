// Mocha's default timeout is 2 s per test, too tight for the slowest ones on a busy CI runner. Same limit as
// core (core/karma.config.d/mocha-timeout.js).
config.client = config.client || {};
config.client.mocha = Object.assign({}, config.client.mocha, { timeout: 30000 });
