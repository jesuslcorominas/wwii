// Mocha's default timeout is 2 s per test. Some engine tests in the browser are slow on purpose:
// CombatOddsTest.oddsMatchASeededSimulation runs 280 000 seeded combats to check the odds table,
// and on a busy CI runner that takes longer than 2 s. Fewer runs would loosen its tolerance, so
// the limit is raised instead. Do not lower it.
config.client = config.client || {};
config.client.mocha = Object.assign({}, config.client.mocha, { timeout: 30000 });
