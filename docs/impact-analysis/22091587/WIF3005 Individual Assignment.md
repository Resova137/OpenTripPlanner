# WIF3005 Individual Assignment

## Part A

### A1. Describe and classify the CR

**Issue link:** This is a self-written CR; no existing issue.

**Now:** A passenger can be refused a ticket that is valid for their bus company because the system wrongly thinks the bus company does not match the ticket.<br>
**After:** The system compares the full bus company ID (feed + ID) correctly so agency-specific tickets are offered to the right trips.

**Type: Corrective.** The system already promises agency-specific tickets but gives the wrong result so this is a fault being fixed. It is not adaptive as nothing in the environment changes, not perfective as no new feature and not preventive as the fault already affects the result.<br>
**Evidence:** HSLFareService.java lines 75, 86 and 164 compare agency IDs with `!=` which compares object references, not the text.

### A2. Position impact analysis in the maintenance process

**Standard:** ISO/IEC 14764, Problem and Modification Analysis phase.<br>
**Input:** the Change Request (CR1) together with the current source code, tests and git history of OTP<br>
**Decision:** cost (how many classes to change and retest), risk (what else could break) and approval (approve or reject the CR, and choose how to implement it, example one shared helper in FareRuleSet instead of three local fixes)

### A3. Define the impact sets

| Set | Definition | My CR |
| :---: | --- | --- |
| SIS | What I expect to change directly, found first. | HSLFareService, FareRuleSet. |
| CIS | SIS plus everything that may be affected through dependencies. | The 12 rows in the B3 table. |
| DIS | Affected parts that were not in the CIS, found later. | GTFS agency.txt test data |
| AIS | What really changes after the work | HSLFareService, FareRuleSet, HSLFareServiceTest, FareRuleSetTest, agency.txt test data. |
| FPIS | Items that were predicted (in the CIS or DIS) but were not actually modified, including the "retest only" items. | DefaultFareService, HSLFareServiceFactory, AtlantaFareService, OrcaFareService, TicketTypeImpl, FaresConfiguration, ItineraryFareDataLoader, LegImpl (the 8 "retest only" rows of the B3 table). |

### A4. Traceability versus dependency analysis

Traceability analysis follows links between different artifacts across the lifecycle, example requirement → design → code → test case to find which artifacts are affected by a change. Dependency analysis follows links between program entities inside the code, such as calls, data use, control flow and inheritance to find which parts of the program are affected.

I mainly use dependency analysis. OTP has no requirements document linked to HSLFareService, so there are no requirement → code → test links to follow. What I have is the source code and git history, so I follow calls, inheritance (HSLFareService extends DefaultFareService) and shared data (FareRuleSet). The only weak "trace" is the naming link HSLFareService ↔ HSLFareServiceTest.

---

## Part B: Performing the Impact Analysis

### B1 Identify the SIS

**File1:** HSLFareService.java<br>
**Path:** `application/src/ext/java/org/opentripplanner/ext/fares/service/gtfs/v1/custom/HSLFareService.java`<br>
**Class method:** `getBestFareAndId(FareType, List<Leg>, Collection<FareRuleSet>)`

**Change A (line 75):** Fix the wrong `!=` check that compares the agencies of two legs:

Code now:

```java
String agency = null;
agency = leg.agency().getId().getId().toString();
} else if (agency != leg.agency().getId().getId().toString()) {
```

This compares the agency of one leg with the agency of the next leg, to decide if the whole trip uses a single agency (singleAgency). This check itself does not involve FareRuleSet, so it does not use the new helper. However, the same agency variable is reused at line 164, where it is compared with the fare rule's agency, so Change A and Change B are linked: once agency is a FeedScopedId, line 164 can pass it straight to the new helper. Fix: change agency from String to FeedScopedId and compare with equals():

```java
FeedScopedId agency = null;
agency = leg.agency().getId();
} else if (!agency.equals(leg.agency().getId())) {
```

**Change B - line 86 and line 164**<br>
These compare a leg's (or trip's) agency with the agency of a fare rule. Fix: replace the `!=` check with a call to the new FareRuleSet helper (File 2).

**File 2:** FareRuleSet.java<br>
**Path:** `application/src/ext/java/org/opentripplanner/ext/fares/model/FareRuleSet.java`<br>
**Change:** add one helper, e.g.

```java
public boolean appliesToAgency(FeedScopedId agencyId) {
  return !hasAgencyDefined() || agency.equals(agencyId);
}
```

It compares feed + ID together (`FeedScopedId.equals()`). Used only by Change B (lines 86 and 164).

**How I found them:**

1. Read the change request. It mentions HSL fares, so I searched for the file by name:
   ```powershell
   Get-ChildItem -Recurse -Filter "HSLFareService*.java"
   ```
2. Keyword search. I searched for "agency" inside HSLFareService.java and found 3 lines that compare agencies with `!=` (lines 75, 86, 164):
   ```powershell
   Select-String -Path "application\src\ext\java\org\opentripplanner\ext\fares\service\gtfs\v1\custom\HSLFareService.java" -Pattern "agency.*!="
   ```
3. Read the code. Line 75 compares two legs. Lines 86 and 164 call `ruleSet.getAgency()`, so I opened FareRuleSet.java: the agency field (line 11) is a FeedScopedId, so the rule comparison belongs there.

### B2 Dependency analysis with tools

Tools used:

1. VS Code “Find all references”, “Call Hierarchy” and “Type Hierarchy”
2. Git History (log --follow, co-change count, blame).
3. Claude (an AI assistant) was used to explain the code and review drafts. All analysis results were obtained from the tools above and checked against the code.

<p align="center">
  <img src="B2_call_hierarchy_getBestFareAndId.png" alt="Call hierarchy on getBestFareAndId" width="300"><br>
  Call hierarchy on getBestFareAndId
</p>

This shows who calls HSLFareService.getBestFareAndId(). It is called by performSearch(), which is called by calculateFaresForType(), which is called by calculateFares(), all in DefaultFareService (i.e. calculateFares() → calculateFaresForType() → performSearch() → getBestFareAndId()). It also lists calculateCost() (DefaultFareService), with getLegPrice() from AtlantaFareService (line 176) and getRidePrice() from OrcaFareService (line 487) as its callers. These do not actually run HSL's code; see the false positives in B4. The test methods at the bottom (canCalculateHSLFares, legFares, ...) are the tests that run this code and need to be rerun.

<p align="center">
  <img src="B2_type_hierarchy_HSLFareService.png" alt="Type Hierarchy" width="480"><br>
  Type Hierarchy
</p>

This shows the inheritance: Serializable -> FareService -> DefaultFareService -> HSLFareService. HSLFareService overrides a method of DefaultFareService so DefaultFareService is a level-1 dependency and must be retested.

<p align="center">
  <img src="B2_find_references_getBestFareAndId.png" alt="Find All References on getBestFareAndId" width="480"><br>
  Find All References on getBestFareAndId
</p>

This shows the method is defined in HSLFareService (1 result) and called from DefaultFareService (2 calls: "return getBestFareAndId" and "best = getBestFareAndId"). Thus, the only caller is the parent class; no other class calls it directly.

<p align="center">
  <img src="B2_git_log_follow.png" alt="Git log --follow" width="640"><br>
  Git log --follow
</p>

Command: `git log --follow --oneline -- <path>/HSLFareService.java`<br>
This shows the full history of the file, including the time before it was moved. Most recent commits are formatting and package moves (b6362c90a4 "Clean up fares package structure", a035d05675 "Reorganise package structure"), not logic changes.

<p align="center">
  <img src="B2_git_cochange.png" alt="co-change" width="720"><br>
  co-change
</p>

This counts which files changed in the same commits as HSLFareService. The same class appears under 3 paths (HSLFareServiceImpl.java 24, impl/HSLFareService.java 7, service/gtfs/v1/custom/HSLFareService.java 6), which shows the file was renamed and moved. It changes most often with HSLFareServiceTest (12), HSLFareServiceFactory (8) and DefaultFareService (6). It also changes with API classes QueryTypeImpl (7) and GraphQLIntegrationTest (7), which hints that fares reach the GraphQL API. I did not add these two to the CIS as separate rows: the code path to the API is already covered by LegImpl (level 3), and their co-change counts come mostly from large refactoring commits. Other rows are also noisy from big refactoring commits (e.g. DecorateConsolidatedStopNames, SplitEdgeTurnRestrictionsTest).

<p align="center">
  <img src="B2_git_blame_cropped.png" alt="git blame -L 70,90" width="720"><br>
  git blame -L 70,90
</p>

This shows lines 74-75 were last changed by 92cfcc5b9d (Thomas Gran, 2025, "Apply naming accessor conventions to Itinerary and Leg"). That commit only renamed methods, so blame does NOT show who first wrote the `!=` logic. The lines around it come from Viljami Nurminen (2022), the original author.

### B3: CIS Table

| Component | Dependency type | Ripple level | How you found it | Action |
| --- | --- | :---: | --- | --- |
| HSLFareService | — (SIS); call (calls the new FareRuleSet helper) | 0 | Keyword search | Modify |
| FareRuleSet | — (SIS) | 0 | Reading code | Modify |
| DefaultFareService | inheritance (parent of HSLFareService), call (calls getBestFareAndId) | 1 | Type Hierarchy, Call Hierarchy, Find References | Retest only |
| HSLFareServiceFactory | data (writes the agency into FareRuleSet via setAgency(), line 47), co-change | 1 | Find References, co-change (8) | Retest only |
| HSLFareServiceTest | call (calls HSLFareService), co-change | 1 | Call Hierarchy, co-change (12) | Modify |
| FareRuleSetTest | call (calls FareRuleSet) | 1 | Find References | Modify |
| AtlantaFareService | call (uses FareRuleSet, no agency methods) | 1 | Find References | Retest only |
| OrcaFareService | call (uses FareRuleSet, no agency methods) | 1 | Find References | Retest only |
| TicketTypeImpl | call (only getFareAttribute()) | 1 | Find References | Retest only |
| FaresConfiguration | configuration (creates HSLFareServiceFactory for fare config “hsl”, line 76) | 2 | Find References on HSLFareServiceFactory | Retest only |
| ItineraryFareDataLoader | call (calls fareService::calculateFares, line 22) | 2 | Find References on calculateFares | Retest only |
| LegImpl | call (uses ItineraryFareDataLoader to show fares to the passenger) | 3 | Find References on ItineraryFareDataLoader, co-change hint | Retest only |

<p align="center">
  <img src="B3_ripple_graph.png" alt="Figure B3. Ripple effect graph of the CIS" width="640">
</p>

This call graph shows the ripple effect of the change.Each node is a component of the CIS. Every edge is a call relationship (for example, DefaultFareService calls getBestFareAndId(), which HSLFareService overrides, and FaresConfiguration calls new HSLFareServiceFactory()), but the arrows are drawn in the direction of impact: A → B means B calls A, so a change in A may impact B. The ripple spreads left to right from the SIS (H, R) outward: the first column after the SIS is level 1, then I and C (level 2), then L (level 3). The dependency type of each edge is given in the table above.

### B4: Check your estimate

**Path traced by hand (SIS → level 2 → level 3): how the price reaches the passenger**

* **Level 0:** HSLFareService.getBestFareAndId() picks the ticket using the agency check I am fixing.
* **Level 1:** DefaultFareService: calculateFares() (line 103) → calculateFaresForType() (line 175) → performSearch() (line 360) → getBestFareAndId() (line 374). Because HSL overrides this method, the parent's flow runs HSL's code.
* **Level 2:** ItineraryFareDataLoader line 22 calls fareService::calculateFares for each itinerary.
* **Level 3:** LegImpl (GraphQL API) uses ItineraryFareDataLoader to return fares to the app.

So after the fix, the price a passenger sees in the app can change.

**False positive:** AtlantaFareService, OrcaFareService, TicketTypeImpl Find References lists them because they use FareRuleSet. But none of them calls FareRuleSet.hasAgencyDefined() or getAgency() (checked with Select-String; the only hit, AtlantaFareService line 211, is Route.getAgency(), not FareRuleSet). I only ADD a method to FareRuleSet, so they are not affected. Example: TicketTypeImpl only calls getFareAttribute() (lines 15, 25, 33).

**False positive (from Call Hierarchy): AtlantaFareService.getLegPrice() and OrcaFareService.getRidePrice()**. Call Hierarchy lists them under getBestFareAndId(), because both call calculateCost() (AtlantaFareService line 177, OrcaFareService line 492), and calculateCost() calls getBestFareAndId(). But at run time they call it on their own Atlanta or Orca object. Neither class overrides getBestFareAndId(); only HSLFareService (line 43) and DefaultFareService (line 241) define it. So they run DefaultFareService's version, never HSL's code, and my change does not affect them.

**DIS: GTFS agency.txt test data**. Not in my CIS as it did not show in the top 15 of my co-change result, and Find References cannot see data files. (My co-change count uses full file paths, so the agency.txt files in the different test-data folders are counted separately, and none of them is high enough to reach the top 15.) I found it while reading HSLFareServiceTest (already in the CIS): lines 141 and 183 use the SAME agency object for the route and the rule, so `!=` happens to work and the current test passes. Real GTFS data reads the agency ID from agency.txt and from fare_attributes.txt as separate strings, so `!=` fails there. The code confirms this: FareAttributeMapper.java line 45 (application/src/main/java/org/opentripplanner/gtfs/mapping/) builds the rule's agency as a brand-new new FeedScopedId(..., rhs.getAgencyId()), and HSLFareServiceFactory line 47 copies it into the FareRuleSet. Thus, in production the two agency strings are very likely to be different objects. When that happens, `!=` is true and the code runs `continue`, so the agency-specific rule is skipped at lines 86 and 164 even when the agency matches. (OTP has a Deduplicator that can merge equal strings, but it is not currently used for agency IDs, so I cannot say "never". A new test that uses separate String objects can confirm this.) Neither Find References on my SIS nor co-change pointed to this mapper, because it only writes the data my SIS reads. To prove the fix, a new test needs agency IDs that are equal but not the same object, e.g. from GTFS test files.

### B5. SUMMARY

* **To MODIFY: 4** – HSLFareService, FareRuleSet, HSLFareServiceTest, FareRuleSetTest (+ new agency.txt test data from the DIS)
* **To RETEST: 8** – 5 real dependents (DefaultFareService, HSLFareServiceFactory, FaresConfiguration, ItineraryFareDataLoader, LegImpl) + 3 likely false positives (AtlantaFareService, OrcaFareService, TicketTypeImpl), retested once to confirm no change

**Risk: LOW** Only 2 production classes change and the new helper is only called by HSLFareService. Other fare calculators keep their behaviour, and only deployments with fare config "hsl" use this code. To watch, some HSL prices shown in the app will change because tickets that were wrongly refused will now be offered.

**Tool 1 – VS Code Find References / Call Hierarchy / Type Hierarchy**

* Strength: Exact. It shows every real caller and the full call chain from getBestFareAndId up to calculateFares.
* Limitation: Only sees code, not data (missed agency.txt), and cannot tell if a use matters, which gives false positives like TicketTypeImpl. It is also static: it works from method names and inheritance, so it cannot tell which override runs at run time. That is why Call Hierarchy listed Atlanta's getLegPrice() and Orca's getRidePrice() under HSL's getBestFareAndId(), although they run DefaultFareService's version.

**Tool 2 – Git history (log --follow, co-change, blame)**

* Strength: follow found the renames (HSLFareServiceImpl → HSLFareService, impl → service/gtfs/v1/custom) and co-change hinted at API classes the code search did not show directly.
* Limitation: blame shows the last commit that touched a line, not who caused the bug: line 75 points to 92cfcc5b9d, which only renamed methods. Co-change also has noise from big refactoring commits.
