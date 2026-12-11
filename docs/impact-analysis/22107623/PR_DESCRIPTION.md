# CR: Limit the number of free transfers in the `highest-fare-in-free-transfer-window` fare calculator

**Student:** WenMing (22107623) · **Branch:** `assignment_WenMing` · **Analysed version:** `Resova137/OpenTripPlanner` @ `f9af348` (`dev-2.x`, 2026-10-20)

> All file paths below are relative to the repository root. Line numbers refer to commit `f9af348`.

---

## A1. Describe and classify the CR

**CR (self-written, no upstream issue):** Add a configuration option `maxFreeTransfers` to the `highest-fare-in-free-transfer-window` fare type. Today a rider can make an **unlimited** number of free transfers inside the free transfer window. After the change, once the number of transfers in the current window exceeds `maxFreeTransfers`, the next boarding starts a new fare window and is charged again. When the option is not set, the limit stays unlimited, so existing deployments keep their current fares.

**Example:** with `freeTransferWindow = 2h30m` and `maxFreeTransfers = 2`, a trip of 4 buses within 2 hours currently costs **1 fare**. After the change, the 4th bus starts a new window, so the trip costs **2 fares**. The fare that `Leg.fareProducts` returns in the GTFS GraphQL API changes.

**Why it is needed (evidence in the code):**
- `HighestFareInFreeTransferWindowFareService.calculateFaresForType()` (`application/src/ext/java/org/opentripplanner/ext/fares/service/gtfs/v1/custom/HighestFareInFreeTransferWindowFareService.java:52-100`) decides only by **time** (`leg.startTime() > freeTransferWindowEndTimeEpochSeconds`, line 66). It never counts transfers.
- Real fare rules do limit transfers, and OTP already models one: `AtlantaFareService.getMaxTransfers()` (`.../custom/AtlantaFareService.java:248-252`, comment *"GCT only allows 3 transfers"*). The generic highest-fare calculator cannot express the same rule, so an agency that needs it would have to write its own fare service class.
- The calculator's configuration is incomplete: both existing options are declared with `.summary("TODO")` in `HighestFareInFreeTransferWindowFareServiceFactory.configure()` (lines 57-67).

**Classification: Perfective** (ISO/IEC 14764). The system has no fault: the current calculator works as designed. The CR adds a new business rule (a configurable transfer limit) that users need, which improves the functionality of the software. It is not adaptive, because the operating environment (Java, GTFS format, data feeds) does not change. It is not preventive, because it does not reduce future maintenance risk; it changes visible fare results.

## A2. Position impact analysis in the maintenance process

Using **IEEE 1219**, impact analysis happens in the **Analysis phase**, which comes after *Problem identification & classification* and before *Design*. In **ISO/IEC 14764** the equivalent activity is **Problem and Modification Analysis**.

- **Input:** the validated and classified modification request (this CR, classified as perfective in A1), together with the current system: source code at `f9af348`, configuration documentation (`doc/user/sandbox/Fares.md`), example configurations, the existing test suite, and the version history.
- **Output / decision supported:** for this CR the analysis produces the impact sets, an effort estimate (B5) and a risk rating. These let the maintainers decide **whether to approve the CR and how to implement it**, for example: is it acceptable to change the constructor of a sandbox class? Should the default keep current behaviour (unlimited)? Which tests must be added or re-run? A change that stays inside the fare sandbox with low risk can be approved and scheduled for the next release.

## A3. Define the impact sets

| Set | Definition (own words) | For this CR |
|---|---|---|
| **SIS** – Starting Impact Set | The components I expect to change directly, identified before any dependency analysis. | `HighestFareInFreeTransferWindowFareService`, `HighestFareInFreeTransferWindowFareServiceFactory`, and `doc/user/sandbox/Fares.md` (see B1). |
| **CIS** – Candidate Impact Set | SIS plus everything that tools and analysis say *might* be affected through dependencies (call, inheritance, data, configuration, co-change). | The 4 modify + 13 retest components in the B3 table, for example `DefaultFareService`, `FaresConfiguration`, `ItineraryFareDataLoader`, `LegImpl.fareProducts()`. |
| **AIS** – Actual Impact Set | The components that really have to change when the CR is implemented. Only known after implementation. | Expected: the 2 SIS classes, `Fares.md`, and `HighestFareInFreeTransferWindowFareServiceTest` (its constructor calls break). |
| **FPIS** – False Positive Impact Set | Items in the CIS that turn out *not* to be affected (CIS − AIS). | For example `QueryTypeImpl.ticketTypes()`, `ItineraryImpl.fares()`, sibling fare services such as `AtlantaFareService` (see B4). |
| **DIS** – Discovered Impact Set | Affected items that the analysis missed and were found later (AIS − CIS). | Candidate: example config `doc/user/examples/ibi/houston/build-config.json`. The docs generator skips `fares` (`BuildConfigurationDocTest.java:36`), so the new key is not documented automatically (see B4). |

## A4. Traceability versus dependency analysis

- **Traceability analysis** follows links *between different kinds of artefacts*: requirement → design → code → test. It needs maintained documentation with explicit links, such as a requirements spec or a traceability matrix.
- **Dependency analysis** follows links *inside the code*: which methods call, inherit from, or read data from the changed element. It works directly on the source code, using call graphs, data flow and version history.

**I mainly rely on dependency analysis.** OpenTripPlanner has no requirements specification or traceability matrix for the fare sandbox. The only "requirement" documentation is a short list of parameters in `doc/user/sandbox/Fares.md:95-102`, and the factory still says `summary("TODO")`. The source code and the git history are the only reliable, up-to-date artefacts, so I trace the impact through calls, inheritance, configuration data and co-change. I use light traceability only for one link: CR → `Fares.md` (the user documentation that must describe the new option).

---

## B1. Identify the SIS

| # | Component (path) | What changes | How I found it |
|---|---|---|---|
| S1 | `application/src/ext/java/org/opentripplanner/ext/fares/service/gtfs/v1/custom/HighestFareInFreeTransferWindowFareService.java` – constructor (l.26-34), new field `maxFreeTransfers` + accessor, `calculateFaresForType()` (l.52-100) | Count transfers in the current window; start a new window when the count exceeds the limit | **Tracing from configuration to code:** started at the fare type string `"highest-fare-in-free-transfer-window"` in `FaresConfiguration.createFactory()` (l.73-75), followed it to the factory and then to the service. Then **read the method**: the loop only compares times (l.66). |
| S2 | `application/src/ext/java/org/opentripplanner/ext/fares/service/gtfs/v1/custom/HighestFareInFreeTransferWindowFareServiceFactory.java` – field, `makeFareService()` (l.38-44), `configure()` (l.55-68) | Read the new JSON key `maxFreeTransfers` with `NodeAdapter` (same pattern as `freeTransferWindow`) and pass it to the service | **Keyword search** for `freeTransferWindow`: every place that handles the existing option needs a matching line for the new one. |
| S3 | `doc/user/sandbox/Fares.md` (l.95-102) | Document the new parameter and its default | **Keyword search** for `highest-fare-in-free-transfer-window` in `doc/`. |

The **comparison class** `AtlantaFareService.getMaxTransfers()` (l.248-252) was found by searching the fare package for "transfers". It shows how a transfer limit is modelled, but it is **not** changed.

## B2. Dependency analysis with tools

### Technique 1 – Static analysis: IntelliJ IDEA 2026.1 *Find Usages* and *Call Hierarchy*

This is dependency-based impact analysis on the **call graph** (Chapter 6): starting from the SIS, I do a **backward search** (who calls / uses the changed method) to build the CIS. In Hassan & Holt's terms this is the **CUD heuristic** (call / use / define relations).

**Find Usages** (Alt+F7) on `HighestFareInFreeTransferWindowFareService` (constructor) and on `HighestFareInFreeTransferWindowFareServiceFactory`:

![IntelliJ Find Usages](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b2-intellij-find-usages.png?raw=true)

*What it shows:* IntelliJ finds **3 usages** of the service constructor `HighestFareInFreeTransferWindowFareService(Collection<FareRuleSet>, Duration, boolean)` in Project Files: one in the factory (`makeFareService()`, l.39) and two in the unit test (`HighestFareInFreeTransferWindowFareServiceTest.createTestCases()`, l.86 and l.213). (A second Find Usages on the factory class, not shown, finds it instantiated only in `FaresConfiguration.createFactory()`, l.75.) So changing the constructor signature breaks exactly **one production caller (inside the SIS) and one test**.

**Call Hierarchy** (Ctrl+Alt+H, *callers*) on `DefaultFareService.calculateFares()`, the public method that calls the overridden `calculateFaresForType()`:

![IntelliJ Call Hierarchy](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b2-intellij-call-hierarchy.png?raw=true)

*What it shows:* `calculateFaresForType()` is reached only through the inherited `DefaultFareService.calculateFares()` (l.103 → l.126). IntelliJ finds two callers of that method: `GtfsFaresService.calculateFares()` and `ItineraryFareDataLoader.create(FareService)`. Expanding `create` gives the chain `GtfsGraphQLIndex.getGraphQLExecutionResult()` (l.29, registers the loader at l.60-61) → `GtfsGraphQLIndex.getGraphQLResponse()` (l.80) → `GtfsGraphQLAPI.getGraphQL()` (the two `@POST` endpoints at l.61 and l.119 under `@Path("/gtfs/v1/")`). So a change in the fare value travels from the SIS all the way to the **HTTP GraphQL endpoint** that clients call. `LegImpl.fareProducts()` (l.111-140) is not in this tree because it reaches the loader through the string key `ItineraryFareDataLoader.KEY`, not a direct call; I found it with Find Usages on `KEY`:

![IntelliJ Find Usages on ItineraryFareDataLoader.KEY](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b2-intellij-datakey-usages.png?raw=true)

*What it shows:* the constant `KEY` of `ItineraryFareDataLoader` has **2 usages**: `GtfsGraphQLIndex.java:60`, where the loader is registered under this key together with `create(requestContext.fareService())` (l.61), and `LegImpl.java:118`, where the `fareProducts()` resolver gets the same loader back by key. This is the only link between the fare calculation and the GraphQL field `Leg.fareProducts`, so `LegImpl` is a ripple level 3 item. Call Hierarchy alone would have missed it. This shows why the analysis used more than one technique. The tree also lists `GtfsFaresService.calculateFares()` (l.27, `faresV1.calculateFares`). That caller only exists for the plain `gtfs` fare type: our factory returns the service directly and never wraps it in `GtfsFaresService`, so this is a false positive of the call graph.

### Technique 2 – Version history: `git log` co-change and `git blame`

This corresponds to the **HIS (historical co-change) heuristic** of Hassan & Holt (Chapter 6): entities that changed together in the past are predicted to change together again. Co-change: for every commit that touched the SIS service class, list the other files changed in the same commit. Commits that touched more than 30 files (mass refactors / repackaging) are excluded as noise.

![git co-change](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b2-git-cochange.png?raw=true)

*What it shows:* of 22 focused commits, the parent `DefaultFareService` changed together with the SIS 9 times, the unit test 8 times, and the factory 5 times. These are strong co-change links and confirm they belong in the CIS. `AtlantaFareService` / `OrcaFareService` also co-change (7×), but only because cross-cutting refactors touched all fare services at once (for example `28e4d853` *"Use Money type extensively in fare calculation"*); there is no call between them, so they are false positives (B4). `SFBayFareServiceImpl`, `DefaultFareServiceImpl` and `HSLFareServiceImpl` no longer exist (historical names), so they are ignored.

`git blame` on the fare loop (`calculateFaresForType()`, l.58-89):

![git blame](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b2-git-blame.png?raw=true)

*What it shows:* the window logic dates from `f3ebddbd` (2022-07-12, *"Port Houston Fare calculator"*). Later commits (2023–2025) only changed types (`Money`), formatting and accessor names. The **business rule itself has not changed since it was ported**, and the Houston example config (`doc/user/examples/ibi/houston/build-config.json`) is the original user of this calculator. I therefore added that config file to the CIS (configuration dependency).

### Technique 3 – AI coding assistant (supporting tool only)

I used Claude Code (AI assistant) to cross-check the results and look for non-Java references. Prompt used:

> *"In the OpenTripPlanner repository at commit f9af348, I plan to add a `maxFreeTransfers` option to `HighestFareInFreeTransferWindowFareService` and its factory. Find every place that depends on these two classes or on the config key `highest-fare-in-free-transfer-window` — including callers, subclasses/superclasses, Dagger wiring, GraphQL resolvers, JSON config files, Markdown docs and tests — and give file paths and line numbers."*

Every suggestion was opened and checked in the code. AI-suggested items are marked 🤖 in the CIS table. One candidate area, the Transmodel GraphQL API, was checked and rejected: `grep` found no `FareService` or `calculateFares` use under `application/src/main/java/org/opentripplanner/apis/transmodel`.

## B3. Build the CIS with ripple levels

Legend: **IJ** = IntelliJ Find Usages / Call Hierarchy · **Git** = git co-change / blame · **TS** = text search (`grep`) · 🤖 = suggested by AI assistant, verified manually.

| # | Component (path : line) | Dependency type | Ripple level | How found | Action |
|---|---|---|---|---|---|
| S1 | `HighestFareInFreeTransferWindowFareService` (`…/v1/custom/…FareService.java:26-100`) | – (SIS) | 0 | Reading code, B1 | **Modify** |
| S2 | `HighestFareInFreeTransferWindowFareServiceFactory` (`…/v1/custom/…FareServiceFactory.java:38-68`) | – (SIS) | 0 | Keyword search, B1 | **Modify** |
| S3 | `doc/user/sandbox/Fares.md:95-102` | – (SIS) | 0 | Keyword search, B1 | **Modify** |
| 1 | `HighestFareInFreeTransferWindowFareServiceTest` (`application/src/ext-test/…/custom/…ServiceTest.java:86, 213`) | call (constructor) | 1 | IJ, Git (8 co-changes) | **Modify** (fix ctor calls, add transfer-limit tests) |
| 2 | `DefaultFareService.calculateFares()` (`…/fares/service/gtfs/v1/DefaultFareService.java:103-126`) | inheritance (template method calls overridden `calculateFaresForType`) | 1 | IJ, Git (9 co-changes) | Retest |
| 3 | `FaresConfiguration.fromConfig()/createFactory()` (`…/ext/fares/FaresConfiguration.java:64-65, 73-75`) | call (creates factory, calls `configure()`) | 1 | IJ | Retest |
| 4 | `ConstructApplicationModule.fareService()` (`application/src/main/java/…/standalone/configure/ConstructApplicationModule.java:15`) | call (`makeFareService()` via `FareServiceFactory` interface) | 1 | IJ (interface implementations) | Retest |
| 5 | `doc/user/examples/ibi/houston/build-config.json:2-5` | configuration | 1 | TS, Git blame, 🤖 | Retest (optional: show new key as example) |
| 6 | `ItineraryFareDataLoader.create()` (`…/ext/fares/ItineraryFareDataLoader.java:22`) | call (`fareService::calculateFares`) | 2 | IJ | Retest |
| 7 | `FareModule.factory()` (`…/ext/fares/configure/FareModule.java:16`) | call (Dagger `@Provides` → `FaresConfiguration.fromConfig`) | 2 | IJ, 🤖 (Dagger wiring) | Retest |
| 8 | `BuildConfig.fareConfig` (`application/src/main/java/…/standalone/config/BuildConfig.java:678`) | data (raw JSON node passed to factory) | 2 | IJ (Find Usages on `fareConfig`) | Retest |
| 9 | `FaresConfigurationTest` (`application/src/ext-test/…/fares/FaresConfigurationTest.java`) | call | 2 | IJ | Retest |
| 10 | `LegImpl.fareProducts()` (`application/src/main/java/…/apis/gtfs/datafetchers/LegImpl.java:111-140`) | call (via DataLoader key) | 3 | IJ (usages of `ItineraryFareDataLoader.KEY`) | Retest |
| 11 | `GtfsGraphQLIndex` (`application/src/main/java/…/apis/gtfs/GtfsGraphQLIndex.java:60-61`) | call (registers DataLoader) | 3 | IJ | Retest |
| 12 | GTFS GraphQL field `Leg.fareProducts` (`application/src/main/resources/…/apis/gtfs/schema.graphqls:928`) | data (API output seen by clients) | 4 | TS, 🤖 | Retest (fare values change, schema does not) |
| 13 | `GraphQLIntegrationTest` (`application/src/test/java/…/apis/gtfs/GraphQLIntegrationTest.java`) | call | 4 | TS | Retest |
| 14 | `GtfsGraphQLAPI.getGraphQL()` (`application/src/main/java/…/apis/gtfs/GtfsGraphQLAPI.java:61, 119`) via `GtfsGraphQLIndex.getGraphQLResponse()` (l.80) | call (HTTP `@POST` endpoint `/gtfs/v1/`) | 4 | IJ (Call Hierarchy) | Retest (end-to-end GraphQL request) |
| FP1 | `QueryTypeImpl.ticketTypes()` (`…/apis/gtfs/datafetchers/QueryTypeImpl.java:812-818`) | data (casts to `DefaultFareService`) | 2 | IJ, 🤖 | None – false positive (B4) |
| FP2 | `ItineraryImpl.fares()` / `Itinerary.fares` (`schema.graphqls:825-827`) | call | 3 | TS, 🤖 | None – false positive (B4) |
| FP3 | `AtlantaFareService`, `OrcaFareService` | co-change | 1 | Git | None – false positive (B4) |
| FP4 | `CombineInterlinedLegsFactory` | call (same `switch` in `createFactory()`) | 1 | IJ | None – false positive (B4) |
| FP5 | `GtfsFaresService.calculateFares()` (`…/ext/fares/service/gtfs/GtfsFaresService.java:27`) | call (`faresV1.calculateFares`) | 2 | IJ (Call Hierarchy) | None – only used by the `gtfs` fare type, not ours |

**Ripple-effect graph** (SIS on the left, propagating outward; grey dashed boxes are false positives):

![Ripple graph](https://github.com/Resova137/OpenTripPlanner/blob/assignment_WenMing/docs/impact-analysis/22107623/b3-ripple-graph.png?raw=true)

## B4. Check your estimate

### Manual trace: SIS → level 1 → level 2

1. **SIS – `HighestFareInFreeTransferWindowFareService.calculateFaresForType()`** (l.52) is `protected` and annotated `@Override`, so nobody calls it directly. It overrides the method declared in its parent `DefaultFareService` (l.175).
2. **Level 1 – `DefaultFareService.calculateFares(Itinerary)`** (l.103). This public method splits the itinerary into fare legs (l.110 `combineInterlinedLegs`, which uses our `shouldCombineInterlinedLegs` override at l.103-108 of the SIS), groups them by feed, and at **l.126** calls `calculateFaresForType(...)`. Because of dynamic dispatch, when the configured service is our subclass, this line runs the SIS code. Any change in the fare value returned there flows straight into the `ItineraryFare` that `calculateFares` returns. → **inheritance dependency, level 1.**
3. **Level 2 – `ItineraryFareDataLoader.create(FareService)`** (l.19-25). At **l.22** the batch loader runs `itineraries.stream().map(fareService::calculateFares)`. The `fareService` here is the singleton built in `ConstructApplicationModule.fareService()` (l.15, `fareServiceFactory.makeFareService()`), which for this fare type is our service. → **call dependency, level 2.**
4. (Continuing:) `GtfsGraphQLIndex` registers that loader (l.60-61) and `LegImpl.fareProducts()` reads `fare.getLegProducts()` / itinerary products (l.128-140), which returns the new price to API clients in `Leg.fareProducts` (level 3–4).

This confirms that the chain is real and that the **only thing that changes along it is the fare value**: no method signature after level 1 changes, so levels 2–4 only need retesting.

### Likely false positive (FPIS)

**`QueryTypeImpl.ticketTypes()`** (`QueryTypeImpl.java:812-818`). IntelliJ lists it as a user of `DefaultFareService` (our parent class), because it casts the fare service to `DefaultFareService` and calls `getFareRulesPerType()`. But the CR does **not** change fare rules: `regularFareRules` are still loaded from GTFS exactly as before (factory `processGtfs()`, l.50-52). `ticketTypes` only lists ticket types and prices from the rules, never the computed itinerary fare, so its output is identical before and after the change.

Two more false positives: **`ItineraryImpl.fares()`** is deprecated and always returns an empty list (`schema.graphqls:825-827`: "always returns an empty list. Use the leg's `fareProducts` instead"), so the new fare can never appear there. **`AtlantaFareService` / `OrcaFareService`** only co-change because of shared refactors, not because they depend on the SIS.

### Possible missing item (DIS)

**`doc/user/examples/ibi/houston/build-config.json`** and the **configuration documentation**. The fare type and its options are referenced only as **JSON strings** (`"type": "highest-fare-in-free-transfer-window"`, `"analyzeInterlinedTransfers": "true"`). The factory reads them with `NodeAdapter` string keys (`adapter.of("maxFreeTransfers")`). IntelliJ's Find Usages works on Java symbols, so it **does not find** this JSON file or the Markdown in `Fares.md`. Also, OTP normally generates the configuration docs from `NodeAdapter` summaries, but `BuildConfigurationDocTest.java:36` explicitly does `.skip("fares", "sandbox/Fares.md")`. So the new key will **not** be documented automatically, and the factory's `summary("TODO")` texts never reach any document. If `Fares.md` is forgotten, users cannot discover the option. Both are typical DIS items: configuration files and string-based lookups that static analysis cannot see.

## B5. Effort, risk and tool reflection

**Size of change:**
- **Modify: 4 components:** `HighestFareInFreeTransferWindowFareService` (~15 lines: field, constructor parameter, accessor, transfer counter in the loop), `HighestFareInFreeTransferWindowFareServiceFactory` (~8 lines: field, `configure()` key, constructor argument), `HighestFareInFreeTransferWindowFareServiceTest` (fix 2 constructor calls, add ~3 tests: limit reached, limit not reached, default = unlimited), `Fares.md` (1 parameter description).
- **Retest: 13 components** (CIS rows 2–14), mainly by running `HighestFareInFreeTransferWindowFareServiceTest`, `FaresConfigurationTest`, the other `ext-test` fare tests, and `GraphQLIntegrationTest`.
- Estimated effort: about **1 developer-day** (half a day for code and tests, half a day for review and documentation).

**Risk: Low.**
- The change is **inside a sandbox feature** (`application/src/ext/…/fares`) and only runs when a deployment selects this fare type in `build-config.json`; the default fare type is `"off"` (`FaresConfiguration.java:60-62`).
- The new option **defaults to unlimited**, so current deployments (for example the Houston config) get the same fares without changing any configuration.
- Only one public signature changes (the service constructor), and IntelliJ shows its only callers are the factory and one test.
- The remaining risk is that a mistake would show **wrong prices to riders** (visible in `Leg.fareProducts`). This is covered by adding unit tests for the boundary cases (exactly `maxFreeTransfers` transfers vs. one more, and window expiry and transfer limit happening at the same leg).

**Tool reflection:**

| Tool | Strength | Limitation |
|---|---|---|
| IntelliJ Find Usages / Call Hierarchy | Precise and type-aware: follows inheritance and interface calls (e.g. `calculateFares` → overridden `calculateFaresForType`), with exact file/line for every caller. | Only sees Java symbols: misses JSON config keys, Markdown docs and string-based `NodeAdapter` lookups (the DIS in B4). Dagger-generated code (`FareModule`) shows no hand-written callers, and it can over-report (FP1 via the shared parent class). |
| git log co-change / git blame | Shows hidden, non-call relationships (tests and parent class that "always change together") and the age/origin of the logic (Houston port, 2022). | Noisy: large refactor commits create false links (Atlanta/Orca); renamed or deleted files appear in the counts; history shows what changed in the past, not what must change now. |
| AI assistant (Claude Code) | Fast at searching non-Java artefacts (JSON examples, docs, Dagger wiring, GraphQL schema) and at proposing candidates across modules. | Its answers are not proof: candidates that look related by name (e.g. the Transmodel API) still have to be checked and rejected in the code, and it gives no screenshot-able tool output of its own. It cannot be the only source of evidence. |
