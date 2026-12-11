package uk.gov.hmcts.deedpoll.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import uk.gov.hmcts.deedpoll.common.Environment

/**
 * A Team leader checking the referral queue and management information, modelled on
 * e2e-tests/tests/referral-queue.spec.ts and management-information.spec.ts.
 *
 * Read only, deliberately: sending referrals moves them to a Master and spends the window's cap, which a load test
 * would exhaust in seconds and which changes what the other scenarios see.
 */
object TeamLeader {
  val Landing = "/deed-polls"

  private val QueueLink = """href="(/deed-polls/referrals/[0-9a-fA-F-]{36}\?case=[0-9a-fA-F-]{36})""""

  private def think = pause(Environment.thinkMin, Environment.thinkMax)

  val referralQueue: ChainBuilder =
    exec(
      http("Referral queue")
        .get("/deed-polls/referrals")
        .check(regex(QueueLink).findAll.optional.saveAs("queueHrefs"))
    )

  val queuedReferral: ChainBuilder =
    doIf(_.contains("queueHrefs")) {
      exec(http("Queued referral check view").get("#{queueHrefs.random()}"))
    }

  /** Four concurrent KPI reads in api behind one page, for the default last 30 days. */
  val managementInformation: ChainBuilder =
    exec(http("Management information").get("/deed-polls/management-information"))

  val journey: ChainBuilder =
    exec(referralQueue)
      .exec(think)
      .exec(queuedReferral)
      .exec(think)
      .exec(managementInformation)
      .exec(think)
}
