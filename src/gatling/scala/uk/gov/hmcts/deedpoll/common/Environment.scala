package uk.gov.hmcts.deedpoll.common

import scala.concurrent.duration._

/** Everything that differs between the local stack and a deployed environment, read once from the environment. */
object Environment {
  /** deed-poll-admin's own address. The default is `yarn dev` in deed-poll-admin. */
  val baseUrl: String = env("BASE_URL", "http://localhost:3000")

  /**
   * Which user files to read: `<persona>.csv` locally, `<persona>.<USERS_SUFFIX>.csv` for a deployed environment
   * (for example `caseworker.perftest.csv`). Those files hold real test credentials and are gitignored.
   */
  val usersSuffix: Option[String] = sys.env.get("USERS_SUFFIX").filter(_.nonEmpty)

  /** Virtual users each scenario reaches, ramped over `rampUp`, then held for `duration`. */
  val usersPerScenario: Int = env("USERS", "2").toInt
  val rampUp: FiniteDuration = env("RAMP_SECONDS", "10").toInt.seconds
  val duration: FiniteDuration = env("DURATION_SECONDS", "60").toInt.seconds

  /** Think time between pages, so a virtual user paces like a person rather than a loop. */
  val thinkMin: FiniteDuration = env("THINK_MIN_SECONDS", "2").toInt.seconds
  val thinkMax: FiniteDuration = env("THINK_MAX_SECONDS", "5").toInt.seconds

  /** Case edits write to api. Off unless asked for, so a run against a shared environment changes nothing by default. */
  val includeWrites: Boolean = env("INCLUDE_WRITES", "false").toBoolean

  /**
   * Which case edit tabs a write may re-save. Not `application` by default: it carries the case's state, so its
   * unchanged save also re-asserts the state, which is the save most likely to meet a state rule.
   */
  /** The case list tab writes take their case from; see Caseworker.saveEditTab. */
  val editFilter: String = env("EDIT_FILTER", "received")

  val editTabs: Seq[String] = env("EDIT_TABS", "enrolment,refund,signature").split(",").map(_.trim).filter(_.nonEmpty).toSeq

  def usersFile(persona: String): String = usersSuffix.fold(s"data/$persona.csv")(suffix => s"data/$persona.$suffix.csv")

  private def env(name: String, default: String): String = sys.env.get(name).filter(_.nonEmpty).getOrElse(default)
}
