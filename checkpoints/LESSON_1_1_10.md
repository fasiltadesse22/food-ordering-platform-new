# Lesson 1.1.10 — Historical Java No-Split Architecture Checkpoint

**Record status:** ADR 0002 merged and Java post-merge CI verified; documentation-only architecture decision.  
**Roadmap:** Master Roadmap V1; Cluster 1.1, Chapter 2, Part 1.1.10, Type C.  
**Decision authority:** [ADR 0002](../docs/adr/0002-in-process-collaboration-no-premature-split.md); [ADR 0001](../docs/adr/0001-single-deployable-intake.md) remains accepted. This checkpoint records observed execution and excludes invented runtime changes.

## Baseline and change

- Before execution: academy main 9b6b5ab3eb4cbd1f4800275f404c53930b35901d; Java main 71a5172d04f11b26d01f5ba23e1067f0d80e524c (both independently green).
- [Java PR #9](https://github.com/fasiltadesse22/food-ordering-platform-new/pull/9) created ADR 0002 and squash-merged at **8ad83fca330e517563bead38e39cb59da42306da**.
- [Actual post-merge CI 46882519321](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46882519321) completed **SUCCESS**, exact head 8ad83fca330e517563bead38e39cb59da42306da.
- Documentation change only: docs/adr/0002-in-process-collaboration-no-premature-split.md. No Java source/test, API, deployment topology, dependency check or business policy changed.

## Scoped decision and source evidence

Keep one Spring Boot deployable. Source inspected: OrderController maps the actual UC-001 order-request intake; PlaceOrderService invokes local MenuCatalog and OrderRepository ports, with volatile create-only InMemoryOrderRepository. OrderRequestRecorded is emitted locally only after save returns. The optional 1.1.9 LocalCompositionSimulation has its own process-local teaching snapshots and a deterministic SimulatedPaymentPort; it does not write the canonical order or contact external merchant/provider/kitchen sources.

ADR 0002 documents semantic Order/Restaurant/Payment responsibilities, current in-process dependencies, limited import-direction enforcement, local map effect boundaries, and alternatives. Hypothetical remote calls predict network timeouts, lost responses, retries/duplicates, tail latency and operations costs, but no remote service exists to verify these scenarios. Physical module refactoring is deferred because no actual dependency violation warrants it. The ADR includes measurable reconsideration triggers: data/actor ownership, p95/p99/throughput/SLO, release coupling, failure isolation, security authority, and source-owned durable operation contracts.

## Actual verification and negative evidence

[Java post-merge workflow 46882519321](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46882519321), Ubuntu/Temurin 21:
- Governance validator Python fixture tests: passed.
- Repository governance and narrow domain/application import checks: passed.
- Maven verify: **72 JUnit tests, 0 failures, 0 errors, 0 skipped**; BUILD SUCCESS.
- Packaged runnable Spring jar: confirmed.
- Executable HTTP smoke: GET synthetic menu, real POST /api/orders **201** with PENDING merchant and NOT_STARTED payment and the 2500-cent fixture quote, and unavailable-item POST **422**: all passed.

**Claims established:** existing local request intake behavior, local teaching scenario behavior and current static import constraints did not regress during the ADR change. **Claims not established:** owner-aligned build modules, real merchant/payment systems, network failure handling, customer idempotency, durable storage, restart recovery, externally enforced one-shot merchant decision or distributed transaction. No fault-injection infrastructure was added for non-existent remote mechanisms.

## Invariants, limitations and next dependency

Order/Customer/Restaurant IDs, canonical intake response/identity, create-only volatile state, no false post-save fact, immutable local teaching-session facts, existing 1.1.9 guard tests and no external actor authority are preserved. POL-01–POL-10 remain **UNRESOLVED** in the [academy decision register](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/domain/CLUSTER_1_1_LESSON_1_1_5_DECISION_BACKLOG.md).

No new endpoints, modules, physical services, payment integrations, merchant acceptance, Kafka/Saga/outbox, durable storage, or new invariant/persistence work of Lesson 1.1.11 were implemented. ADR implementation checkpoint frozen at 8ad83fca330e517563bead38e39cb59da42306da, with final documentation PR requiring its own independent CI. Lesson 1.1.11 is **NOT STARTED**.
