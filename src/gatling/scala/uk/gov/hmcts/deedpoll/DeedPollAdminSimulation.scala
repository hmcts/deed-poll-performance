package uk.gov.hmcts.deedpoll

import io.gatling.core.Predef._
import io.gatling.core.structure.{ChainBuilder, ScenarioBuilder}
import uk.gov.hmcts.deedpoll.common.{Environment, Login, Protocol}
import uk.gov.hmcts.deedpoll.scenarios.{Caseworker, Master, TeamLeader}

/**
 * deed-poll-admin's three working personas at once: caseworkers on the case list, Team leaders on the referral
 * queue and management information, and Masters on their referrals.
 *
 * Each virtual user signs in once through IDAM, repeats its journey for DURATION_SECONDS, then signs out. A test
 * user is taken from its persona's file in turn, so several virtual users share an account when the file holds fewer
 * users than USERS. That is fine locally but not for a real run: the app's search, email and upload limits are per
 * IDAM user, so shared accounts measure the rate limiter rather than capacity (see README).
 */
class DeedPollAdminSimulation extends Simulation {

  private val P95_MS = sys.env.getOrElse("P95_MS", "3000").toInt
  private val MAX_FAILED_PERCENT = sys.env.getOrElse("MAX_FAILED_PERCENT", "1").toDouble

  private def persona(name: String, usersFile: String, landing: String, journey: ChainBuilder): ScenarioBuilder =
    scenario(name)
      .feed(csv(Environment.usersFile(usersFile)).circular)
      .exec(Login.signIn(landing))
      .during(Environment.duration) {
        exec(journey)
      }
      .exec(Login.signOut)

  private val caseworkers = persona("Caseworker", "caseworker", Caseworker.Landing, Caseworker.journey)
  private val teamLeaders = persona("Team leader", "team-leader", TeamLeader.Landing, TeamLeader.journey)
  private val masters = persona("Master", "judge", Master.Landing, Master.journey)

  private def injection = rampUsers(Environment.usersPerScenario).during(Environment.rampUp)

  setUp(
    caseworkers.inject(injection),
    teamLeaders.inject(injection),
    masters.inject(injection)
  ).protocols(Protocol.http)
    .assertions(
      global.failedRequests.percent.lte(MAX_FAILED_PERCENT),
      global.responseTime.percentile(95).lte(P95_MS)
    )
}
