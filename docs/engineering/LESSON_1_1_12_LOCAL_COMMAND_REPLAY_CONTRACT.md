# Lesson 1.1.12 — Local Command Reception, Identity and Replay Contract

**Execution classification:** Type A, narrowly scoped, Spring Java 21 / single JVM. **Starting Java main:** \`c24e9ac3599ef73d6039c7b3f4fc8b2b27d2d036\` (89 JUnit, HTTP smoke CI \`46888931233\`). **Starting academy main:** \`8b9e55dbc79e2eea3e083d7c463d7610fa5da910\` (108 Vitest CI \`46890886510\`, 71 desktop Chromium CI \`46890886688\`). The roadmap/blueprint requires a repeated-command mechanism but does **not** authorize production idempotent order intake or a paid checkout.

## Decision and scope

Introduce a **separate opt-in classroom-local command reception ledger** implemented by \`application/simulation/LocalCommandReplayService\`. It wraps only the existing LocalCompositionSimulation, which is an independent process-local teaching application. It is NOT inserted into \`PlaceOrderService\`, \`OrderRepository\`, the HTTP controller, an actual merchant, a bank or a kitchen. No endpoint, external I/O, database, synchronization protocol or commercial policy was introduced. The existing direct \`LocalCompositionSimulation.advance\` remains intact for earlier lessons.

The teaching ledger serves a specific operational question: **if the same command key and same payload reach the same process again, does the local model execute another decision, or return the remembered result?** This is a learning implementation with deliberate fault injection, *not* a production API contract.

A \`Key\` consists of (\`OrderId\`, \`callerScope\`, \`commandId\`), with non-null/nonblank constrained classroom labels. \`callerScope\` is **caller supplied** and has no authentication. Its identity and tenant semantics are unapproved. Different OrderIds are different ledger scopes; the same command ID reused under a different callerScope is not a match. \`Command\` is the exact Java record including \`Action\`, \`Actor\`, \`sourceEvidenceAssumed\` and simulated-provider preset. This exact structural comparison is appropriate for small immutable Java fixtures. It is **not** equivalent to a canonical JSON/Payload digest, approved client identity, payment-provider idempotency token or business intent fingerprint.

The first reception for a key, inside single-JVM \`ConcurrentHashMap.compute\`, calls existing \`LocalCompositionSimulation.advance\` **exactly once** and stores its \`Applied\` or \`Rejected\` outcome. A same-key *identical* Java command returns \`Replayed(original)\`: the precise original immutable outcome is returned without calling \`advance\` again or appending an observation. A same-key *different* command returns \`Conflicted(REPLAY_KEY_PAYLOAD_CONFLICT)\`: no local session action is issued. A different command key is a new reception, not an automatic replay, even if a human considers it a retry; existing domain guards then decide whether any transition is admissible.

\`ReplyDelivery.LOSE_AFTER_LOCAL_DECISION\` is a controllable **caller-transport simulation**. The first command's local outcome is saved, but the caller sees only \`ResponseLost(LOCAL_RESPONSE_LOST_OUTCOME_UNKNOWN_TO_CALLER)\`, containing **no success or rejection result**. A later same-key/same-payload retry can recover the original outcome as \`Replayed\`. This fault is inserted **after the local simulation decision**, not after a network payment effect, remote database commit or actual HTTP request. The receipt may disappear on JVM restart, since it is a process-local map.

The ledger stores rejected outcomes too. Whether a production API should replay a rejection, re-evaluate changing business conditions, or expire an idempotency key is a **policy decision**; this implementation deliberately freezes one key's first local decision for instructional contrast. It is not to be transplanted blindly into money movement.

## Why a map compute is not idempotent commerce

An invocation of an API may be repeated because of double-click, client retry after timeout, gateway retry, process restart, response loss, duplicate message delivery, human resubmission, or a legitimate new operation. These phenomena share the *surface appearance* of repetition but differ in cause, identity and desired effect. The ledger demonstrates how a scoped key can identify identical receptions **for one process lifetime**; it does not decide what a real “same business intent” means.

A \`ConcurrentHashMap.compute\` serializes operations on the **same key inside one JVM**. Its nested \`LocalCompositionSimulation.advance\` already uses same-OrderId \`compute\` to serialize local session updates. These two maps do not form a durable transaction, do not coordinate other JVMs, and do not control external providers. There is no persisted command receipt, retention/expiry contract, client ownership validation, canonical payload hash, rollback protocol or actor authorization. An exception from \`advance\` propagates and no receipt is stored; a real crash between external effect and durable outcome record would require separate protocol design and real fault experiments.

No \`X-Request-ID\` deduplication was introduced. That header remains a correlation/tracing identifier, not an idempotency token. Every repeated valid \`POST /api/orders\` may still allocate a new OrderId and return another intake record. A duplicated HTTP response, a second local order, a second merchant decision, a second payment attempt and a second **captured financial effect** are different phenomena; this application can establish only local order and simulated state evidence, never real capture.

## Command-by-command semantic classification

| Command family | Real current status | Teaching replay behavior | What cannot be claimed |
|---|---|---|---|
| \`PLACE_ORDER\` | **Real** HTTP UC-001 creates a volatile OrderId for each successful request | **Not wrapped**. Repeated POST still creates distinct resources; negative test remains | No customer-intent dedup, retry-safe 201, global “one order” or durable response replay |
| \`MERCHANT_ACCEPT\` | No merchant API or authenticated acceptance; pure/simulated lifecycle only | Same key/payload returns cached local simulated decision; different key may receive terminal-state rejection | Not merchant commitment or one global merchant decision |
| \`SUBMIT_PAYMENT\` / provider observation | No real bank/payment calls; simulated PaymentAttemptId only | Same command key suppresses repeated local teaching action; a new source observation needs a **new command ID** | Cannot prevent duplicate capture or assert an external provider result |
| \`REQUEST_CANCELLATION\` | No real cancellation API or approved cutoff | First same key applies one teaching transition; second identical reception replays; **new key** receives CANCELLATION_STATE under current session | No policy approval, timeout safe real cancellation, durable history or automatic refund |
| \`REQUEST_REFUND\` / provider refund observation | No real refund or liability authority | Under explicit teaching assumptions, repeated scoped key replays first local outcome, and different key is re-judged against current state | Cannot prevent double bank refund or prove settlement; POL-05–07 unresolved |

A duplicate **request** is not necessarily a duplicate **command**: the scope/key/payload relation may differ. A duplicate **command** is not necessarily a duplicate **state transition**: a state machine can reject the second. A duplicate **state transition** is not automatically a duplicate **external effect**: even one local transition could have sent multiple remote commands if coded incorrectly; conversely duplicate events may arise from one effect. Do not infer financial effects from UI receipts, HTTP status or simulator labels.

## Tests: normal, negative, failure and reset/replay

New \`LocalCommandReplayServiceTest\` executes against Spring-managed local services and covers the exact mechanism:
- First accepted teaching command, identical replay returning **the same original outcome reference**, no second local simulated fact.
- Same key/different action or provider preset rejected as \`REPLAY_KEY_PAYLOAD_CONFLICT\` with no new decision.
- Response lost **after** local decision: caller receives no result; later matching retry recovers original, and local history remains length one. A first locally rejected decision can also have its response lost, then replay the same rejection; never invent success.
- Different command IDs are **not** idempotently collapsed and can be rejected by existing state guards, proving distinction between receipt identity and business-intent identity.
- Distinct OrderIds or callerScopes with same commandId do not collide. CallerScope is deliberately **not authenticated**.
- Simulated merchant accept, payment/capture observation and refund initiation/observation replay without adding new assumed facts; new legitimate provider observation under a different ID can resolve earlier local UNKNOWN.
- Malformed keys and command without an initialized session fail closed with no receipt.
- A new local wrapper has no history of the prior wrapper's receipts; a new invocation against the surviving simulation returns a new first result governed by current lifecycle, not a replay. This is **reset evidence**, not a real JVM restart (which would also lose in-memory intake).
- Ten concurrent same-key teaching callers: exactly one first reception and nine replay receptions inside one JVM; exactly one simulated fact. This does not establish network or multi-instance behavior.

Existing tests assert repeated real HTTP POST creates **two distinct** resources, the local fake store can write then throw before a success response, and local same-OrderId writes are create-only. No pre-existing test should be weakened or rebranded as proof of a global result. CI will exercise Maven verify, governance and packaged real HTTP smoke for UC-001, with explicit new JUnit counts.

## Security, authority, retention and alternatives

A production idempotency key must have a trusted scope (tenant/customer/merchant/operation owner), operation type, payload-compatibility rule, retention horizon, atomic storage and result representation, conflict semantics, handling of IN_PROGRESS/UNKNOWN and a command lifecycle. Those requirements are not yet approved in **POL-08** or the other POL-01–POL-10 authority register. A random HTTP correlation ID does not satisfy them.

Alternatives evaluated and deferred: adding an \`Idempotency-Key\` header to public POST, modifying repository save to deduplicate by customer+basket, treating repeated business intent as same without authenticated scope, automatically retrying capture/refund, caching an HTTP 201 without durability, adding Redis/SQL, introducing message IDs or outbox, or claiming exactly-once. Those choices either invent policy or require later database/transport evidence; they also risk conflating a legitimate second order with a double-click.

**Staff review challenge:** If two clients send the same key with a different basket, should they receive 409, 422, or a new attempt? How long is the key retained? If the first operation is still in progress, which result may a retry observe? What if the process crashes after the external effect but before the receipt is saved? Who authenticates the key owner? These are not answered by an in-memory teaching map. Future Phase IV and Cluster 1.2 address the durable and distributed mechanisms when approved and justified.

**Final claim:** for the same exact classroom (\`OrderId\`, callerScope, commandId) and equal local \`Command\` arriving within one running JVM, only one invocation of the existing local simulated transition occurs and subsequent receptions return that first local decision; conflicting payloads do not invoke a new local transition. No additional general guarantee is made.
