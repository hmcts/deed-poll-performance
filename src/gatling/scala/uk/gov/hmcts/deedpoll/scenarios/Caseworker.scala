package uk.gov.hmcts.deedpoll.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import uk.gov.hmcts.deedpoll.common.Environment

/**
 * A caseworker's day on the case list, modelled on e2e-tests/tests/deed-polls.spec.ts: the list and its tabs, a
 * search, paging, opening a case, and (only with INCLUDE_WRITES) saving one of its edit tabs.
 *
 * Case and tab links are read off the pages the virtual user is shown, never hard-coded, so the same journey runs on
 * whatever data an environment holds.
 */
object Caseworker {
  val Landing = "/deed-polls"

  private val CaseLink = """href="(/deed-polls/[0-9a-fA-F-]{36})""""
  private val FilterLink = """href="(/deed-polls\?filter=[A-Za-z]+)""""
  private val EditLink = s"""href="(/deed-polls/[0-9a-fA-F-]{36}/edit/(?:${Environment.editTabs.mkString("|")}))""""
  private val EditForm = "form[action*='/edit/']"

  private val searchTerms = csv("data/search-terms.csv").random

  private def think = pause(Environment.thinkMin, Environment.thinkMax)

  val caseList: ChainBuilder =
    exec(
      http("Case list")
        .get(Landing)
        .check(regex(CaseLink).findAll.saveAs("caseHrefs"))
        .check(regex(FilterLink).findAll.optional.saveAs("filterHrefs"))
    )

  val filterTab: ChainBuilder =
    doIf(_.contains("filterHrefs")) {
      exec(http("Case list filter tab").get("#{filterHrefs.random()}"))
    }

  /** A non-blank `q` is what the app's search rate limit counts, so this is the request a limit would refuse. */
  val search: ChainBuilder =
    feed(searchTerms)
      .exec(http("Search").get(Landing).queryParam("q", "#{term}"))

  val nextPage: ChainBuilder =
    exec(http("Case list page 2").get(Landing).queryParam("page", "2"))

  /** One case read plus its referrals and emails reads in api: the app's heaviest common page. */
  val openCase: ChainBuilder =
    exec(http("Case detail").get("#{caseHrefs.random()}"))

  /**
   * Re-posts an edit tab exactly as rendered. An unchanged save writes back what is stored (deed-poll-admin
   * CLAUDE.md, "Case edit form saves"), so this exercises the full write path without changing the case. Disabled
   * controls are dropped because a browser never submits them.
   *
   * The case comes from the EDIT_FILTER tab (Received by default), because api re-checks a case's state rules on
   * every save: a case past enrolment with fewer than two witnesses refuses even an unchanged save.
   */
  val saveEditTab: ChainBuilder =
    exec(
      http("Case list editable tab")
        .get(Landing)
        .queryParam("filter", Environment.editFilter)
        .check(regex(CaseLink).findAll.optional.saveAs("editableCaseHrefs"))
    )
      .doIf(_.contains("editableCaseHrefs")) {
        exec(think)
          .exec(
            http("Case detail for edit")
              .get("#{editableCaseHrefs.random()}")
              .check(regex(EditLink).findAll.optional.saveAs("editHrefs"))
          )
      }
      .doIf(_.contains("editHrefs")) {
      exec(
        http("Edit tab")
          .get("#{editHrefs.random()}")
          .check(css(EditForm, "action").saveAs("editAction"))
          .check(form(EditForm).saveAs("editForm"))
          .check(css(s"$EditForm [disabled]", "name").findAll.optional.saveAs("disabledFields"))
      )
        .exec { session =>
          val disabled = session("disabledFields").asOption[Seq[String]].getOrElse(Nil).toSet
          session.set("editForm", session("editForm").as[Map[String, Any]] -- disabled)
        }
        .pause(Environment.thinkMin, Environment.thinkMax)
        .exec(
          http("Save edit tab unchanged")
            .post("#{editAction}")
            .form("#{editForm}")
            // A refused save re-renders the form at its own address; a saved one redirects to the case.
            .check(currentLocation.transform(!_.contains("/edit/")).is(true))
        )
    }

  val journey: ChainBuilder =
    exec(caseList)
      .exec(think)
      .exec(filterTab)
      .exec(think)
      .exec(search)
      .exec(think)
      .exec(nextPage)
      .exec(think)
      .exec(openCase)
      .exec(think)
      .doIf(_ => Environment.includeWrites) {
        exec(saveEditTab).exec(think)
      }
}
